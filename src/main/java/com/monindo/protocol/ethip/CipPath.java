package com.monindo.protocol.ethip;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A CIP path (EPATH), as a list of segments.
 *
 * @param segments the segments in order
 */
public record CipPath(List<Segment> segments) {

    /** The segments of a path. */
    public sealed interface Segment permits Logical, Port, Symbol, Data, ElectronicKey {
    }

    /** The logical segment types. */
    public enum LogicalType {
        /** Class id. */
        CLASS(0),
        /** Instance id. */
        INSTANCE(1),
        /** Member id, used for array elements. */
        MEMBER(2),
        /** Connection point. */
        CONNECTION_POINT(3),
        /** Attribute id. */
        ATTRIBUTE(4);

        private final int code;

        LogicalType(int code) {
            this.code = code;
        }

        /**
         * Returns the wire value.
         *
         * @return the logical type bits
         */
        public int code() {
            return code;
        }
    }

    /**
     * A logical segment. The encoder picks the shortest form.
     *
     * @param type  what the value names
     * @param value the value
     */
    public record Logical(LogicalType type, long value) implements Segment {
        /** Checks the range. */
        public Logical {
            Objects.requireNonNull(type, "type");
            if (value < 0 || value > 0xFFFF_FFFFL) {
                throw new IllegalArgumentException("logical value out of range: " + value);
            }
        }
    }

    /**
     * A port segment: one hop of a route.
     *
     * @param port the port number
     * @param link the link address, for a backplane one octet with the slot
     */
    public record Port(int port, CipData link) implements Segment {
        /** Checks the range. */
        public Port {
            Objects.requireNonNull(link, "link");
            if (port < 1 || port > 0xFFFF || link.length() < 1 || link.length() > 255) {
                throw new IllegalArgumentException("invalid port segment");
            }
        }
    }

    /**
     * An ANSI extended symbol segment.
     *
     * @param name the symbol, ASCII
     */
    public record Symbol(String name) implements Segment {
        /** Checks the text. */
        public Symbol {
            Objects.requireNonNull(name, "name");
            if (name.isEmpty() || name.length() > 255 || !name.chars().allMatch(c -> c >= 0x20 && c < 0x7F)) {
                throw new IllegalArgumentException("symbol must be 1 to 255 printable ASCII characters");
            }
        }
    }

    /**
     * A simple data segment.
     *
     * @param data the words of the segment
     */
    public record Data(CipData data) implements Segment {
        /** Checks the size. */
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
     * @param vendorId      vendor id
     * @param deviceType    device type
     * @param productCode   product code
     * @param revisionMajor major revision, 0 to 127
     * @param revisionMinor minor revision
     * @param compatible    true to accept a device that can stand in for this revision; the device decides
     */
    public record ElectronicKey(int vendorId, int deviceType, int productCode, int revisionMajor, int revisionMinor,
            boolean compatible) implements Segment {
        /** Checks the ranges. */
        public ElectronicKey {
            if (vendorId < 0 || vendorId > 0xFFFF || deviceType < 0 || deviceType > 0xFFFF || productCode < 0
                    || productCode > 0xFFFF || revisionMajor < 0 || revisionMajor > 127 || revisionMinor < 0
                    || revisionMinor > 0xFF) {
                throw new IllegalArgumentException("electronic key value out of range");
            }
        }

        /**
         * The exact key of a device, as its identity reports it.
         *
         * @param identity identity of the device
         * @return the key, without compatibility
         * @throws IllegalArgumentException when the major revision is above 127
         */
        public static ElectronicKey of(DeviceIdentity identity) {
            return new ElectronicKey(identity.vendorId(), identity.deviceType(), identity.productCode(),
                    identity.revisionMajor(), identity.revisionMinor(), false);
        }
    }

    /** Copies the segments. */
    public CipPath {
        segments = List.copyOf(segments);
    }

    /**
     * Path to a class and instance.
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
     * Path to an attribute.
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
     * Returns this path with one more segment.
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
