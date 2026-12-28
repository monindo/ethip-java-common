package com.monindo.protocol.ethip;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A CIP path (EPATH): the list of segments that tells a device what a request addresses. The device reads the
 * segments in order.
 *
 * <p>Most paths name an object: a class, an instance and sometimes an attribute. {@link #of(ClassId, InstanceId)}
 * and {@link #of(ClassId, InstanceId, AttributeId)} build them. Other paths start with the hops of a route
 * ({@link Port}), name a tag ({@link Symbol}, as {@link TagName#segments()} gives them), carry an
 * {@link ElectronicKey} or carry {@link Data}.
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * <p>The library encodes a path in the padded form: every segment starts on a 16-bit word. A logical segment uses
 * the shortest format that holds its value.
 *
 * @param segments the segments, in the order that the device reads them; copied
 */
public record CipPath(List<Segment> segments) {

    /** One segment of a path. The permitted subtypes are the segment types that the library encodes. */
    public sealed interface Segment permits Logical, Port, Symbol, Data, ElectronicKey {
    }

    /** What the value of a {@link Logical} segment names. */
    public enum LogicalType {
        /** Class id. */
        CLASS(0),
        /** Instance id. */
        INSTANCE(1),
        /** Member id. A tag path uses it for an array index. */
        MEMBER(2),
        /** Connection point, for example an assembly instance in the path of an I/O connection. */
        CONNECTION_POINT(3),
        /** Attribute id. */
        ATTRIBUTE(4);

        private final int code;

        LogicalType(int code) {
            this.code = code;
        }

        /**
         * Returns the value of the logical type field of the segment, as it goes on the network.
         *
         * @return the logical type, 0 to 4
         */
        public int code() {
            return code;
        }
    }

    /**
     * A logical segment: a class, instance, member, connection point or attribute number. The encoder uses the
     * 8-bit, 16-bit or 32-bit format, the shortest that holds the value. A class and an attribute have no 32-bit
     * format.
     *
     * @param type  what the value names
     * @param value the number, 0 to 0xFFFF_FFFF; 0 to 0xFFFF for a class or an attribute
     */
    public record Logical(LogicalType type, long value) implements Segment {
        /**
         * Checks the range.
         *
         * @throws IllegalArgumentException if {@code value} is not 0 to 0xFFFF_FFFF, or is above 0xFFFF for a
         *                                  class or an attribute
         */
        public Logical {
            Objects.requireNonNull(type, "type");
            boolean wide = type != LogicalType.CLASS && type != LogicalType.ATTRIBUTE;
            if (value < 0 || value > (wide ? 0xFFFF_FFFFL : 0xFFFFL)) {
                throw new IllegalArgumentException("logical value out of range: " + value);
            }
        }
    }

    /**
     * A port segment: one hop of a route. The request leaves the current device through {@code port}, to the node
     * at {@code link} on that port. For the backplane of a chassis, the port is 1 and the link is one octet with
     * the slot number.
     *
     * @param port the port number, 1 to 0xFFFF
     * @param link the link address, 1 to 255 octets
     * @see Route
     */
    public record Port(int port, CipData link) implements Segment {
        /**
         * Checks the ranges.
         *
         * @throws IllegalArgumentException if {@code port} is not 1 to 0xFFFF, or if {@code link} does not hold 1 to
         *                                  255 octets
         */
        public Port {
            Objects.requireNonNull(link, "link");
            if (port < 1 || port > 0xFFFF || link.length() < 1 || link.length() > 255) {
                throw new IllegalArgumentException("invalid port segment");
            }
        }
    }

    /**
     * An ANSI extended symbol segment: one part of a tag name, for example {@code Program:Main} or {@code Speed}.
     * {@link TagName#segments()} makes these segments from a full tag name.
     *
     * @param name the symbol, 1 to 255 printable ASCII characters
     */
    public record Symbol(String name) implements Segment {
        /**
         * Checks the text.
         *
         * @throws IllegalArgumentException if {@code name} is empty, is longer than 255 characters, or holds a
         *                                  character that is not printable ASCII
         */
        public Symbol {
            Objects.requireNonNull(name, "name");
            if (name.isEmpty() || name.length() > 255 || !name.chars().allMatch(c -> c >= 0x20 && c < 0x7F)) {
                throw new IllegalArgumentException("symbol must be 1 to 255 printable ASCII characters");
            }
        }
    }

    /**
     * A simple data segment: 16-bit words that the path carries to the addressed object.
     *
     * @param data the words of the segment, an even number of octets
     */
    public record Data(CipData data) implements Segment {
        /**
         * Checks the size.
         *
         * @throws IllegalArgumentException if {@code data} holds an odd number of octets, or more than 510
         */
        public Data {
            Objects.requireNonNull(data, "data");
            if (data.length() % 2 != 0 || data.length() > 510) {
                throw new IllegalArgumentException("data segment holds up to 255 words");
            }
        }
    }

    /**
     * An electronic key: the device that the originator expects. It comes before the class of the path, and a target
     * refuses the request when it is not that device. A value of 0 accepts every value.
     *
     * @param vendorId      vendor id, 0 to 0xFFFF
     * @param deviceType    device type, 0 to 0xFFFF
     * @param productCode   product code, 0 to 0xFFFF
     * @param revisionMajor major revision, 0 to 127
     * @param revisionMinor minor revision, 0 to 0xFF
     * @param compatible    {@code true} to accept a device that can stand in for this revision; the device decides
     */
    public record ElectronicKey(int vendorId, int deviceType, int productCode, int revisionMajor, int revisionMinor,
            boolean compatible) implements Segment {
        /**
         * Checks the ranges.
         *
         * @throws IllegalArgumentException if a value is outside the range of its field
         */
        public ElectronicKey {
            if (vendorId < 0 || vendorId > 0xFFFF || deviceType < 0 || deviceType > 0xFFFF || productCode < 0
                    || productCode > 0xFFFF || revisionMajor < 0 || revisionMajor > 127 || revisionMinor < 0
                    || revisionMinor > 0xFF) {
                throw new IllegalArgumentException("electronic key value out of range");
            }
        }

        /**
         * Returns the exact key of a device, from the identity that the device reports. Use it to make sure that a
         * connection reaches this device and no other one.
         *
         * @param identity identity of the device, for example from a ListIdentity reply
         * @return the key, without compatibility
         * @throws IllegalArgumentException when the major revision is above 127
         */
        public static ElectronicKey of(DeviceIdentity identity) {
            return new ElectronicKey(identity.vendorId(), identity.deviceType(), identity.productCode(),
                    identity.revisionMajor(), identity.revisionMinor(), false);
        }
    }

    /**
     * Copies the segments.
     *
     * @throws NullPointerException if {@code segments} or one of its elements is {@code null}
     */
    public CipPath {
        segments = List.copyOf(segments);
    }

    /**
     * Returns the path to an instance of a class: one logical class segment and one logical instance segment.
     *
     * @param cls      class id
     * @param instance instance id
     * @return the path
     */
    public static CipPath of(ClassId cls, InstanceId instance) {
        return new CipPath(List.of(new Logical(LogicalType.CLASS, cls.value()),
                new Logical(LogicalType.INSTANCE, instance.value())));
    }

    /**
     * Returns the path to an attribute of an instance: logical class, instance and attribute segments.
     *
     * @param cls       class id
     * @param instance  instance id
     * @param attribute attribute id
     * @return the path
     */
    public static CipPath of(ClassId cls, InstanceId instance, AttributeId attribute) {
        return of(cls, instance).then(new Logical(LogicalType.ATTRIBUTE, attribute.value()));
    }

    /**
     * Returns a new path with one more segment at the end. This path does not change.
     *
     * @param segment the segment to add
     * @return the longer path
     */
    public CipPath then(Segment segment) {
        List<Segment> all = new ArrayList<>(segments);
        all.add(segment);
        return new CipPath(all);
    }
}
