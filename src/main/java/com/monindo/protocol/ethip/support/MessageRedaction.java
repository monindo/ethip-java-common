package com.monindo.protocol.ethip.support;

import com.monindo.protocol.ethip.CipType;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Removes what an anomaly report must not show from a copy of a received message, before the copy leaves the thread
 * that received it: IP addresses, tag names and other symbols, process data, and the data that the library cannot
 * type from the message alone (attribute values, structure values, PCCC data, unknown services). Every change keeps
 * the length, so the redacted message keeps its structure and decodes as far as the original did, unless the anomaly
 * is inside a redacted value.
 *
 * <p>The walk is lenient: it never throws and stops where the message stops making sense. Data that it cannot follow
 * is redacted. Unicast IPv4 addresses become documentation addresses (192.0.2.x), the same original giving the same
 * replacement within one report; ports, the any address, the broadcast address and multicast groups are kept. Numbers
 * stay: session handles, connection ids, class, instance and attribute ids, status codes, identities and the values of
 * typed tags. Not exported: shared by the client and the server.
 */
public final class MessageRedaction {

    /** Where a message starts. */
    public enum Layer {
        /** An encapsulation message: the 24-octet header and its data, on TCP or UDP. */
        ENCAPSULATION("encapsulation"),
        /** A class 1 datagram: a Common Packet Format list without encapsulation header. */
        IO("io"),
        /** A Message Router request or reply alone. */
        CIP("cip");

        private final String label;

        Layer(String label) {
            this.label = label;
        }

        /** {@return the name of the layer in a report} */
        public String label() {
            return label;
        }
    }

    /**
     * Octets that were changed, and why ({@code address}, {@code symbol}, ...).
     *
     * @param offset the offset of the first octet changed
     * @param length the number of octets changed
     * @param why    the reason: {@link #ADDRESS}, {@link #SYMBOL}, {@link #SERVICE_DATA} or {@link #IO_DATA}
     */
    public record Redaction(int offset, int length, String why) {
    }

    /** A redacted copy. */
    public static final class Redacted {

        private final byte[] octets;
        private final List<Redaction> redactions;

        private Redacted(byte[] octets, List<Redaction> redactions) {
            this.octets = octets;
            this.redactions = List.copyOf(redactions);
        }

        /**
         * The redacted octets (a copy).
         *
         * @return a new array
         */
        public byte[] octets() {
            return octets.clone();
        }

        /** {@return the octets that were changed, in order} */
        public List<Redaction> redactions() {
            return redactions;
        }
    }

    /** The address replacements of one report: the same original gives the same documentation address. */
    public static final class Pseudonyms {

        private static final int FIRST = 10;
        private static final int LAST = 254;
        private final Map<String, Integer> numbers = new HashMap<>();

        /** No replacement yet. */
        public Pseudonyms() {
        }

        /** The replacement of an IPv4 address: 192.0.2.n, n counted from 10. */
        byte[] replace(byte[] ipv4) {
            int n = numbers.computeIfAbsent(HexFormat.of().formatHex(ipv4),
                    k -> Math.min(LAST, FIRST + numbers.size()));
            return new byte[] {(byte) 192, 0, 2, (byte) n};
        }

        /**
         * The replacement of a socket address, as text: {@code 192.0.2.n:port}.
         *
         * @param address the original address
         * @return the replacement; an IPv6 address becomes an address of 2001:db8::/32
         */
        public String address(InetSocketAddress address) {
            if (address.getAddress() instanceof Inet4Address v4) {
                byte[] r = replace(v4.getAddress());
                return "192.0.2." + (r[3] & 0xFF) + ":" + address.getPort();
            }
            return "[2001:db8::" + Integer.toHexString(numbers.computeIfAbsent(address.getAddress().toString(),
                    k -> Math.min(LAST, FIRST + numbers.size()))) + "]:" + address.getPort();
        }
    }

    /** Why octets changed: an IP address. */
    public static final String ADDRESS = "address";
    /** Why octets changed: a tag name or another symbol. */
    public static final String SYMBOL = "symbol";
    /** Why octets changed: the data of a service, which can hold process values. */
    public static final String SERVICE_DATA = "service-data";
    /** Why octets changed: the application data of a class 1 datagram. */
    public static final String IO_DATA = "io-data";

    /** Most redactions in one report; the octets after the last one are blanked. */
    public static final int MAX_REDACTIONS = 256;

    private static final int HEADER = 24;
    private static final int MAX_ITEMS = 16;
    private static final int MAX_SERVICES = 200;
    private static final int MAX_DEPTH = 4;
    private static final int MAX_SEGMENTS = 64;
    private static final byte TEXT = 'x';
    private static final String PROGRAM = "Program:";

    private static final int CONNECTION_MANAGER = 0x06;
    private static final int MESSAGE_ROUTER = 0x02;
    private static final int PCCC_OBJECT = 0x67;
    private static final int SYMBOL_CLASS = 0x6B;
    private static final int TEMPLATE_CLASS = 0x6C;
    private static final int CHANGE_CLASS = 0xAC;
    private static final int STRUCTURE = 0x02A0;
    /** Octets of a request before the connection path size: Forward_Open, Large_Forward_Open, Forward_Close. */
    private static final int FORWARD_OPEN_HEAD = 35;
    private static final int LARGE_FORWARD_OPEN_HEAD = 39;
    private static final int FORWARD_CLOSE_HEAD = 10;
    /** Octets at the start of a reply that name the connection and hold no application data. */
    private static final int OPENED_HEAD = 26;
    private static final int REFUSED_OPEN_HEAD = 10;
    private static final int FORWARD_CLOSED_HEAD = 10;

    private final Pseudonyms pseudonyms;
    private final byte[] b;
    private final int end;
    private final List<Redaction> redactions = new ArrayList<>();
    private boolean full;

    private MessageRedaction(byte[] octets, Pseudonyms pseudonyms) {
        this.b = octets;
        this.end = octets.length;
        this.pseudonyms = pseudonyms;
    }

    /**
     * A redacted copy of {@code data[0, length)}. The caller keeps its own array.
     *
     * @param pseudonyms the address replacements of the report, shared with its peer address
     * @param data   the octets
     * @param length the number of octets to copy from the start
     * @param layer  the layer of the octets
     * @return the redacted copy
     */
    public static Redacted redact(byte[] data, int length, Layer layer, Pseudonyms pseudonyms) {
        MessageRedaction r = new MessageRedaction(Arrays.copyOf(data, length), pseudonyms);
        int safe = layer == Layer.ENCAPSULATION ? Math.min(HEADER, length) : 0;
        try {
            switch (layer) {
                case ENCAPSULATION -> r.encapsulation();
                case IO -> r.items(0, r.end, true);
                case CIP -> r.message(0, r.end, 0);
            }
        } catch (RuntimeException e) {
            // Defensive: a walk that fails redacts all that it could not follow.
            r.full = false;
            r.redactions.removeIf(x -> x.offset() + x.length() > safe);
            r.blank(safe, r.end, SERVICE_DATA);
        }
        return new Redacted(r.b, r.redactions);
    }

    // ---- octets --------------------------------------------------------------------------------------------------

    private int u8(int p) {
        return p >= 0 && p < end ? b[p] & 0xFF : 0;
    }

    private int u16(int p) {
        return u8(p) | u8(p + 1) << 8;
    }

    private long u32(int p) {
        return u16(p) | (long) u16(p + 2) << 16;
    }

    /** Sets {@code [from, to)} to zero. */
    private void blank(int from, int to, String why) {
        int f = Math.max(0, from);
        int t = Math.min(to, end);
        if (f >= t || full) {
            return;
        }
        if (redactions.size() >= MAX_REDACTIONS - 1) {
            Arrays.fill(b, f, end, (byte) 0);
            add(f, end - f, SERVICE_DATA);
            full = true;
            return;
        }
        Arrays.fill(b, f, t, (byte) 0);
        add(f, t - f, why);
    }

    /** Replaces each printable character of {@code [from, to)} with {@code x}. Other octets stay. */
    private void text(int from, int to, String why) {
        int f = Math.max(0, from);
        int t = Math.min(to, end);
        if (f >= t || full) {
            return;
        }
        if (redactions.size() >= MAX_REDACTIONS - 1) {
            blank(f, end, why);
            return;
        }
        for (int i = f; i < t; i++) {
            if (b[i] >= 0x20 && b[i] < 0x7F) {
                b[i] = TEXT;
            }
        }
        add(f, t - f, why);
    }

    private void add(int offset, int length, String why) {
        if (!redactions.isEmpty()) {
            Redaction last = redactions.get(redactions.size() - 1);
            if (last.why().equals(why) && last.offset() + last.length() == offset) {
                redactions.set(redactions.size() - 1, new Redaction(last.offset(), last.length() + length, why));
                return;
            }
        }
        redactions.add(new Redaction(offset, length, why));
    }

    /** A unicast IPv4 address at {@code p}, in network order, becomes its documentation address. */
    private void address(int p) {
        if (p + 4 > end || full) {
            return;
        }
        int first = b[p] & 0xFF;
        boolean any = first == 0 && b[p + 1] == 0 && b[p + 2] == 0 && b[p + 3] == 0;
        boolean broadcast = (b[p] & b[p + 1] & b[p + 2] & b[p + 3]) == (byte) 0xFF;
        if (any || broadcast || first >= 224 && first <= 239) {
            return;
        }
        byte[] replacement = pseudonyms.replace(Arrays.copyOfRange(b, p, p + 4));
        System.arraycopy(replacement, 0, b, p, 4);
        add(p, 4, ADDRESS);
    }

    // ---- encapsulation and items ---------------------------------------------------------------------------------

    private void encapsulation() {
        if (end < HEADER) {
            return;
        }
        int command = u16(0);
        int dataEnd = Math.min(end, HEADER + u16(2));
        switch (command) {
            case 0x0004, 0x0063, 0x0064 -> items(HEADER, dataEnd, false);
            case 0x0065, 0x0066 -> {
                // RegisterSession: protocol version and options.
            }
            case 0x006F, 0x0070 -> {
                if (dataEnd - HEADER >= 6) {
                    items(HEADER + 6, dataEnd, false);
                }
            }
            default -> blank(HEADER, dataEnd, SERVICE_DATA);
        }
        blank(dataEnd, end, SERVICE_DATA);
    }

    /** A Common Packet Format list in {@code [p, e)}. */
    private void items(int p, int e, boolean io) {
        if (p + 2 > e) {
            return;
        }
        int count = u16(p);
        p += 2;
        for (int i = 0; i < count && i < MAX_ITEMS; i++) {
            if (p + 4 > e) {
                return;
            }
            int type = u16(p);
            int length = u16(p + 2);
            int s = p + 4;
            item(type, s, Math.min(e, s + length), io);
            p = s + length;
            if (p >= e) {
                return;
            }
        }
        blank(p, e, SERVICE_DATA);
    }

    private void item(int type, int s, int e, boolean io) {
        switch (type) {
            case 0x00A1, 0x8002 -> {
                // Connected and sequenced address: connection id and sequence number.
            }
            case 0x00B2 -> message(s, e, 0);
            case 0x00B1 -> {
                if (io) {
                    blank(s + 2, e, IO_DATA);
                } else {
                    message(s + 2, e, 0);
                }
            }
            case 0x8000, 0x8001 -> address(s + 4);
            case 0x000C -> address(s + 6);
            case 0x0100 -> {
                // ListServices: version, capabilities and the name of the service.
            }
            default -> blank(s, e, SERVICE_DATA);
        }
    }

    // ---- Message Router --------------------------------------------------------------------------------------------

    private void message(int s, int e, int depth) {
        if (s >= e) {
            return;
        }
        if (depth > MAX_DEPTH) {
            blank(s, e, SERVICE_DATA);
            return;
        }
        if ((u8(s) & 0x80) != 0) {
            reply(s, e, depth);
        } else {
            request(s, e, depth);
        }
    }

    /** What the walk learnt from a path. */
    private record Path(int classId, boolean symbolic) {
    }

    private void request(int s, int e, int depth) {
        if (s + 2 > e) {
            return;
        }
        int service = u8(s);
        int pathEnd = s + 2 + 2 * u8(s + 1);
        Path path = path(s + 2, Math.min(pathEnd, e));
        if (pathEnd >= e) {
            return;
        }
        int d = pathEnd;
        boolean cm = path.classId() == CONNECTION_MANAGER;
        boolean logix = path.symbolic() || path.classId() == SYMBOL_CLASS || path.classId() == TEMPLATE_CLASS
                || path.classId() == CHANGE_CLASS;
        if (cm && service == 0x52) {
            unconnectedSend(d, e, depth);
        } else if (cm && (service == 0x54 || service == 0x5B)) {
            pathAt(d + (service == 0x5B ? LARGE_FORWARD_OPEN_HEAD : FORWARD_OPEN_HEAD), e, 1);
        } else if (cm && service == 0x4E) {
            pathAt(d + FORWARD_CLOSE_HEAD, e, 2);
        } else if (service == 0x0A && path.classId() == MESSAGE_ROUTER) {
            multiple(d, e, depth, false);
        } else if (service == 0x4B && path.classId() == PCCC_OBJECT) {
            pccc(d, e);
        } else if (logix && (service == 0x4D || service == 0x53)) {
            values(d, e, true, service == 0x53);
        } else if (service == 0x01 || service == 0x03 || service == 0x05 || service == 0x0E
                || logix && (service == 0x4C || service == 0x52 || service == 0x4E || service == 0x55)) {
            // Attribute ids, a reset type, element counts, offsets and masks.
        } else {
            blank(d, e, SERVICE_DATA);
        }
    }

    private void reply(int s, int e, int depth) {
        if (s + 4 > e) {
            return;
        }
        int service = u8(s) & 0x7F;
        int general = u8(s + 2);
        int d = s + 4 + 2 * u8(s + 3);
        if (d >= e) {
            return;
        }
        boolean data = general == 0 || general == 0x06;
        switch (service) {
            case 0x0A -> multiple(d, e, depth, true);
            case 0x4C -> values(d, e, false, false);
            case 0x52 -> {
                if (data) {
                    values(d, e, false, false);
                }
                // Otherwise a routing failure: the size of the path that remains.
            }
            case 0x55 -> instances(d, e);
            case 0x54, 0x5B -> blank(d + (general == 0 ? OPENED_HEAD : REFUSED_OPEN_HEAD), e, SERVICE_DATA);
            case 0x4E -> blank(d + FORWARD_CLOSED_HEAD, e, SERVICE_DATA);
            case 0x4B -> pcccReply(d, e);
            case 0x03 -> blank(d + 2, e, SERVICE_DATA);
            default -> blank(d, e, SERVICE_DATA);
        }
    }

    /** An EPATH in {@code [s, e)}: symbols and the text of port links are redacted. */
    private Path path(int s, int e) {
        int classId = -1;
        boolean symbolic = false;
        int p = s;
        for (int n = 0; p < e && n < MAX_SEGMENTS; n++) {
            int head = u8(p);
            switch (head >>> 5) {
                case 0 -> {
                    int q = p + 1;
                    int link = 1;
                    if ((head & 0x10) != 0) {
                        link = u8(q);
                        q++;
                    }
                    if ((head & 0x0F) == 15) {
                        q += 2;
                    }
                    if (link > 1) {
                        text(q, Math.min(e, q + link), ADDRESS);
                    }
                    q += link;
                    p = q + (q - p) % 2;
                }
                case 1 -> {
                    if (head == 0x34) {
                        p += 10;
                        continue;
                    }
                    int format = head & 3;
                    if (format == 3) {
                        blank(p + 1, e, SERVICE_DATA);
                        return new Path(classId, symbolic);
                    }
                    long value = format == 0 ? u8(p + 1) : format == 1 ? u16(p + 2) : u32(p + 2);
                    if ((head >>> 2 & 7) == 0 && classId < 0 && p + (format == 0 ? 2 : 4) <= e) {
                        classId = (int) Math.min(value, Integer.MAX_VALUE);
                    }
                    p += format == 0 ? 2 : format == 1 ? 4 : 6;
                }
                case 3 -> {
                    int size = head & 0x1F;
                    if (size == 0) {
                        blank(p + 1, e, SERVICE_DATA);
                        return new Path(classId, true);
                    }
                    text(p + 1, Math.min(e, p + 1 + size), SYMBOL);
                    symbolic = true;
                    p += 1 + size + (1 + size) % 2;
                }
                case 4 -> {
                    if (head == 0x91) {
                        int length = u8(p + 1);
                        int ns = p + 2;
                        int kept = startsWithProgram(ns, Math.min(e, ns + length)) ? PROGRAM.length() : 0;
                        text(ns + kept, Math.min(e, ns + length), SYMBOL);
                        symbolic = true;
                        p = ns + length + length % 2;
                    } else if (head == 0x80) {
                        int words = u8(p + 1);
                        blank(p + 2, Math.min(e, p + 2 + 2 * words), SERVICE_DATA);
                        p += 2 + 2 * words;
                    } else {
                        blank(p + 1, e, SERVICE_DATA);
                        return new Path(classId, symbolic);
                    }
                }
                default -> {
                    blank(p + 1, e, SERVICE_DATA);
                    return new Path(classId, symbolic);
                }
            }
        }
        if (p < e) {
            blank(p, e, SERVICE_DATA);
        }
        return new Path(classId, symbolic);
    }

    private boolean startsWithProgram(int s, int e) {
        if (e - s <= PROGRAM.length()) {
            return false;
        }
        for (int i = 0; i < PROGRAM.length(); i++) {
            if (Character.toLowerCase(u8(s + i)) != Character.toLowerCase(PROGRAM.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** A path whose size field is at {@code sizeAt}; {@code gap} octets from the size field to the path. */
    private void pathAt(int sizeAt, int e, int gap) {
        if (sizeAt >= e) {
            return;
        }
        int s = sizeAt + gap;
        int pe = s + 2 * u8(sizeAt);
        path(s, Math.min(pe, e));
        blank(pe, e, SERVICE_DATA);
    }

    private void unconnectedSend(int d, int e, int depth) {
        if (d + 4 > e) {
            return;
        }
        int size = u16(d + 2);
        int s = d + 4;
        message(s, Math.min(e, s + size), depth + 1);
        int p = s + size + size % 2;
        if (p < e) {
            pathAt(p, e, 2);
        }
    }

    private void multiple(int d, int e, int depth, boolean replies) {
        if (d + 2 > e) {
            return;
        }
        int count = u16(d);
        int table = 2 + 2 * count;
        if (count > MAX_SERVICES || d + table > e) {
            blank(d + 2, e, SERVICE_DATA);
            return;
        }
        int size = e - d;
        for (int i = 0; i < count; i++) {
            int from = u16(d + 2 + 2 * i);
            int to = i + 1 < count ? u16(d + 4 + 2 * i) : size;
            if (from < table || to < from || to > size) {
                blank(d + table, e, SERVICE_DATA);
                return;
            }
        }
        for (int i = 0; i < count; i++) {
            int from = u16(d + 2 + 2 * i);
            int to = i + 1 < count ? u16(d + 4 + 2 * i) : size;
            if (replies) {
                reply(d + from, d + to, depth + 1);
            } else {
                request(d + from, d + to, depth + 1);
            }
        }
    }

    /**
     * Tag values: a type, for a write an element count and for a fragment an offset, then the values. Values of an
     * elementary type stay; those of a structure or another type are redacted.
     */
    private void values(int d, int e, boolean write, boolean fragmented) {
        if (d + 2 > e) {
            return;
        }
        int type = u16(d);
        int p = d + 2 + (type == STRUCTURE ? 2 : 0) + (write ? 2 : 0) + (fragmented ? 4 : 0);
        if (type == STRUCTURE || CipType.ofCode(type).isEmpty()) {
            blank(p, e, SERVICE_DATA);
        }
    }

    /** The pages of the tag list: instance, name length, name, type. */
    private void instances(int d, int e) {
        int p = d;
        while (p + 6 <= e) {
            int length = u16(p + 4);
            int s = p + 6;
            text(s, Math.min(e, s + length), SYMBOL);
            p = s + length + 2;
        }
        blank(p, e, SERVICE_DATA);
    }

    /** PCCC: the requestor id and the command header stay; the addresses and the data do not. */
    private void pccc(int d, int e) {
        int id = u8(d);
        blank(d + Math.max(id, 1) + 5, e, SERVICE_DATA);
    }

    private void pcccReply(int d, int e) {
        int id = u8(d);
        int p = d + Math.max(id, 1) + 4;
        blank(u8(p - 3) == 0xF0 ? p + 1 : p, e, SERVICE_DATA);
    }
}
