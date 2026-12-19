package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.ArrayList;
import java.util.List;

/** Padded EPATH encoding. */
public final class EPath {

    /** Largest path: the size field counts up to 255 words. */
    public static final int MAX_OCTETS = 510;
    private static final int MAX_SEGMENTS = 64;
    private static final int ELECTRONIC_KEY = 0x34;
    private static final int KEY_FORMAT = 4;
    private static final int COMPATIBLE = 0x80;

    private EPath() {
    }

    /**
     * Encodes a path, with a pad octet where a segment needs one.
     *
     * @param path the path
     * @return the octets, an even number
     * @throws IllegalArgumentException if the octets are more than {@link #MAX_OCTETS}
     */
    public static byte[] encode(CipPath path) {
        Octets.Writer w = new Octets.Writer();
        for (CipPath.Segment s : path.segments()) {
            switch (s) {
                case CipPath.Logical l -> logical(w, l);
                case CipPath.Port p -> port(w, p);
                case CipPath.Symbol y -> {
                    w.u8(0x91).u8(y.name().length()).latin1(y.name());
                    w.zeros(y.name().length() % 2);
                }
                case CipPath.ElectronicKey k -> w.u8(ELECTRONIC_KEY).u8(KEY_FORMAT).u16(k.vendorId())
                        .u16(k.deviceType()).u16(k.productCode())
                        .u8(k.revisionMajor() | (k.compatible() ? COMPATIBLE : 0)).u8(k.revisionMinor());
                case CipPath.Data d -> w.u8(0x80).u8(d.data().length() / 2).data(d.data());
            }
        }
        if (w.size() > MAX_OCTETS) {
            throw new IllegalArgumentException("path too long");
        }
        return w.toBytes();
    }

    private static void logical(Octets.Writer w, CipPath.Logical l) {
        int type = 0x20 | l.type().code() << 2;
        if (l.value() <= 0xFF) {
            w.u8(type).u8((int) l.value());
        } else if (l.value() <= 0xFFFF) {
            w.u8(type | 1).u8(0).u16((int) l.value());
        } else {
            w.u8(type | 2).u8(0).u32(l.value());
        }
    }

    private static void port(Octets.Writer w, CipPath.Port p) {
        int start = w.size();
        boolean longLink = p.link().length() > 1;
        boolean extendedPort = p.port() >= 15;
        w.u8((longLink ? 0x10 : 0) | (extendedPort ? 15 : p.port()));
        if (longLink) {
            w.u8(p.link().length());
        }
        if (extendedPort) {
            w.u16(p.port());
        }
        w.data(p.link());
        w.zeros((w.size() - start) % 2);
    }

    /**
     * Decodes a padded path.
     *
     * @param octets the octets of the path
     * @return the path
     * @throws MalformedMessageException if a segment is unknown, not valid or truncated, or there are more than 64
     *                                   segments
     */
    public static CipPath decode(byte[] octets) {
        Octets.Reader r = new Octets.Reader(octets);
        List<CipPath.Segment> out = new ArrayList<>();
        while (r.remaining() > 0) {
            if (out.size() >= MAX_SEGMENTS) {
                throw new MalformedMessageException("too many path segments");
            }
            out.add(segment(r));
        }
        return new CipPath(out);
    }

    private static CipPath.Segment segment(Octets.Reader r) {
        int head = r.u8();
        return switch (head >>> 5) {
            case 0 -> portSegment(r, head);
            case 1 -> logicalSegment(r, head);
            case 4 -> {
                if (head == 0x91) {
                    int length = r.u8();
                    String name = r.latin1(length);
                    r.skip(length % 2);
                    yield symbol(name);
                }
                if (head == 0x80) {
                    yield new CipPath.Data(r.data(r.u8() * 2));
                }
                throw new MalformedMessageException("unknown data segment");
            }
            default -> throw new MalformedMessageException("unknown segment type");
        };
    }

    private static CipPath.Segment symbol(String name) {
        if (name.isEmpty() || !name.chars().allMatch(c -> c >= 0x20 && c < 0x7F)) {
            throw new MalformedMessageException("invalid symbol");
        }
        return new CipPath.Symbol(name);
    }

    private static CipPath.Segment portSegment(Octets.Reader r, int head) {
        int start = r.position() - 1;
        int linkLength = (head & 0x10) != 0 ? r.u8() : 1;
        int port = head & 0x0F;
        if (port == 15) {
            port = r.u16();
        }
        if (port == 0 || linkLength == 0) {
            throw new MalformedMessageException("invalid port segment");
        }
        CipPath.Port segment = new CipPath.Port(port, r.data(linkLength));
        r.skip((r.position() - start) % 2);
        return segment;
    }

    private static CipPath.Segment key(Octets.Reader r) {
        if (r.u8() != KEY_FORMAT) {
            throw new MalformedMessageException("unsupported electronic key format");
        }
        int vendor = r.u16();
        int deviceType = r.u16();
        int product = r.u16();
        int major = r.u8();
        return new CipPath.ElectronicKey(vendor, deviceType, product, major & ~COMPATIBLE, r.u8(),
                (major & COMPATIBLE) != 0);
    }

    private static CipPath.Segment logicalSegment(Octets.Reader r, int head) {
        if (head == ELECTRONIC_KEY) {
            return key(r);
        }
        CipPath.LogicalType type = switch ((head >>> 2) & 7) {
            case 0 -> CipPath.LogicalType.CLASS;
            case 1 -> CipPath.LogicalType.INSTANCE;
            case 2 -> CipPath.LogicalType.MEMBER;
            case 3 -> CipPath.LogicalType.CONNECTION_POINT;
            case 4 -> CipPath.LogicalType.ATTRIBUTE;
            default -> throw new MalformedMessageException("unsupported logical segment");
        };
        return switch (head & 3) {
            case 0 -> new CipPath.Logical(type, r.u8());
            case 1 -> {
                r.skip(1);
                yield new CipPath.Logical(type, r.u16());
            }
            case 2 -> {
                if (type == CipPath.LogicalType.CLASS || type == CipPath.LogicalType.ATTRIBUTE) {
                    throw new MalformedMessageException("32-bit form not allowed");
                }
                r.skip(1);
                yield new CipPath.Logical(type, r.u32());
            }
            default -> throw new MalformedMessageException("reserved logical format");
        };
    }
}
