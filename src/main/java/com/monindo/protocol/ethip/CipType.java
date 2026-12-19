package com.monindo.protocol.ethip;

import java.util.Optional;

/**
 * The elementary CIP data types that tag values use. Each type has a code, which goes on the network before the
 * value, and a fixed size.
 *
 * <p>{@link CipValue.Integral} holds the integer and bit string types in a {@code long}. {@link CipValue.Floating}
 * holds {@link #REAL} and {@link #LREAL} in a {@code double}. {@link CipValue.Bool} holds {@link #BOOL}.
 *
 * @see CipValue
 */
public enum CipType {
    /** Boolean, one octet. Any value other than 0 is true. */
    BOOL(0xC1, 1),
    /** Signed 8-bit integer, -128 to 127. */
    SINT(0xC2, 1),
    /** Signed 16-bit integer, -32768 to 32767. */
    INT(0xC3, 2),
    /** Signed 32-bit integer, the usual integer type of a Logix controller. */
    DINT(0xC4, 4),
    /** Signed 64-bit integer. */
    LINT(0xC5, 8),
    /** Unsigned 8-bit integer, 0 to 255. */
    USINT(0xC6, 1),
    /** Unsigned 16-bit integer, 0 to 65535. */
    UINT(0xC7, 2),
    /** Unsigned 32-bit integer, 0 to 4294967295. */
    UDINT(0xC8, 4),
    /**
     * Unsigned 64-bit integer. The {@code long} of {@link CipValue.Integral} holds the same 64 bits, so a value
     * above {@link Long#MAX_VALUE} is negative: use {@link Long#toUnsignedString(long)} to show it.
     */
    ULINT(0xC9, 8),
    /** IEEE 754 single precision floating point number (32 bits). */
    REAL(0xCA, 4),
    /** IEEE 754 double precision floating point number (64 bits). */
    LREAL(0xCB, 8),
    /** Bit string of 8 bits. */
    BYTE(0xD1, 1),
    /** Bit string of 16 bits. */
    WORD(0xD2, 2),
    /** Bit string of 32 bits. A Logix controller also stores a BOOL array in elements of this type. */
    DWORD(0xD3, 4),
    /** Bit string of 64 bits. */
    LWORD(0xD4, 8);

    private final int code;
    private final int size;

    CipType(int code, int size) {
        this.code = code;
        this.size = size;
    }

    /**
     * Returns the type code that goes on the network, for example 0xC4 for {@link #DINT}.
     *
     * @return the code, 0xC1 to 0xD4
     */
    public int code() {
        return code;
    }

    /**
     * Returns the size of one value on the network.
     *
     * @return the size in octets: 1, 2, 4 or 8
     */
    public int size() {
        return size;
    }

    /**
     * Finds a type by its code.
     *
     * @param code type code, as it comes from the network
     * @return the type, or empty for a code that is not in this list, for example a structure or a string type
     */
    public static Optional<CipType> ofCode(int code) {
        for (CipType t : values()) {
            if (t.code == code) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }
}
