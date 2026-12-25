package com.monindo.protocol.ethip;

import java.util.Objects;

/**
 * One typed value of a tag: a boolean, an integer or bit string, a floating point number, or the octets of a
 * structure. The interface is sealed, so a {@code switch} on a value can cover every case:
 * {@snippet class=JavadocSnippetsTest region=match}
 *
 * <p>The constructors check that the value fits its type:
 * {@snippet class=JavadocSnippetsTest region=refused}
 *
 * @see TagValue
 * @see CipType
 */
public sealed interface CipValue {

    /**
     * A {@link CipType#BOOL} value. When the library reads a value, any octet other than 0 is true.
     *
     * @param value the value
     */
    record Bool(boolean value) implements CipValue {
    }

    /**
     * An integer or a bit string: every type of {@link CipType} except {@link CipType#BOOL}, {@link CipType#REAL}
     * and {@link CipType#LREAL}.
     *
     * <p>The value must fit the type: for example -128 to 127 for {@link CipType#SINT}, 0 to 65535 for
     * {@link CipType#UINT}. An unsigned type up to 32 bits always has a value of 0 or more. A 64-bit type accepts any
     * {@code long}; for {@link CipType#ULINT} and {@link CipType#LWORD}, the {@code long} holds the same 64 bits.
     *
     * @param type  the data type
     * @param value the value
     */
    record Integral(CipType type, long value) implements CipValue {
        /**
         * Checks that the value fits the type.
         *
         * @throws IllegalArgumentException if {@code type} is not an integer or bit string type, or if
         *                                  {@code value} is outside the range of the type
         * @throws NullPointerException     if {@code type} is {@code null}
         */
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
     * A floating point value. A {@link CipType#REAL} value goes on the network as 32 bits, so it loses the precision
     * that a {@code float} does not hold. A small value can become 0.
     *
     * <p>A finite {@link CipType#REAL} value must stay finite as a {@code float}: 1e39 is refused, because the device
     * would receive infinity. NaN and the two infinities are accepted. {@link CipType#LREAL} accepts any
     * {@code double}.
     *
     * @param type  {@link CipType#REAL} or {@link CipType#LREAL}
     * @param value the value; the record keeps this {@code double} and does not round it
     */
    record Floating(CipType type, double value) implements CipValue {
        /**
         * Checks the type, and that the value fits it.
         *
         * @throws IllegalArgumentException if {@code type} is not {@link CipType#REAL} or {@link CipType#LREAL}, or if
         *                                  {@code type} is {@link CipType#REAL} and a finite {@code value} is too
         *                                  large for a {@code float}
         */
        public Floating {
            if (type != CipType.REAL && type != CipType.LREAL) {
                throw new IllegalArgumentException("not a floating point type: " + type);
            }
            // The result of the cast decides: a value just above Float.MAX_VALUE still rounds to it.
            if (type == CipType.REAL && Double.isFinite(value) && Float.isInfinite((float) value)) {
                throw new IllegalArgumentException(value + " does not fit " + type);
            }
        }
    }

    /**
     * The octets of a structure, or of an array of one structure type, as the controller sends them. The library
     * does not decode the members: the structure template of the controller gives their offsets and types.
     *
     * @param handle structure handle: the controller's checksum of the structure definition, 0 to 0xFFFF
     * @param data   the octets as sent
     */
    record Structure(int handle, CipData data) implements CipValue {
        /**
         * Checks the handle.
         *
         * @throws IllegalArgumentException if {@code handle} is not 0 to 0xFFFF
         * @throws NullPointerException     if {@code data} is {@code null}
         */
        public Structure {
            Objects.requireNonNull(data, "data");
            if (handle < 0 || handle > 0xFFFF) {
                throw new IllegalArgumentException("structure handle out of range");
            }
        }
    }
}
