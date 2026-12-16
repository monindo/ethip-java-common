package com.monindo.protocol.ethip;

import java.util.Objects;

/** One value of a tag. */
public sealed interface CipValue {

    /**
     * A boolean. Any non-zero octet on the wire is true.
     *
     * @param value the value
     */
    record Bool(boolean value) implements CipValue {
    }

    /**
     * An integer or bit string.
     *
     * @param type  the data type
     * @param value the value; unsigned types up to 32 bits are positive
     */
    record Integral(CipType type, long value) implements CipValue {
        /** Checks that the value fits the type. */
        public Integral {
            Objects.requireNonNull(type, "type");
            if (type == CipType.BOOL || type == CipType.REAL || type == CipType.LREAL) {
                throw new IllegalArgumentException("not an integer type: " + type);
            }
            if (type.size() < 8) {
                int bits = type.size() * 8;
                boolean signed = type == CipType.SINT || type == CipType.INT || type == CipType.DINT;
                long min = signed ? -(1L << (bits - 1)) : 0;
                long max = signed ? (1L << (bits - 1)) - 1 : (1L << bits) - 1;
                if (value < min || value > max) {
                    throw new IllegalArgumentException(value + " does not fit " + type);
                }
            }
        }
    }

    /**
     * A floating point value.
     *
     * @param type  REAL or LREAL
     * @param value the value
     */
    record Floating(CipType type, double value) implements CipValue {
        /** Checks the type. */
        public Floating {
            if (type != CipType.REAL && type != CipType.LREAL) {
                throw new IllegalArgumentException("not a floating point type: " + type);
            }
        }
    }

    /**
     * The octets of a structure, or of an array of one structure type.
     *
     * @param handle structure handle
     * @param data   the octets as sent
     */
    record Structure(int handle, CipData data) implements CipValue {
        /** Checks the handle. */
        public Structure {
            Objects.requireNonNull(data, "data");
            if (handle < 0 || handle > 0xFFFF) {
                throw new IllegalArgumentException("structure handle out of range");
            }
        }
    }
}
