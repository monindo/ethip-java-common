package com.monindo.protocol.ethip;

import java.util.Optional;

/** The elementary CIP data types that tag values use. */
public enum CipType {
    /** Boolean, one octet. */
    BOOL(0xC1, 1),
    /** Signed 8-bit. */
    SINT(0xC2, 1),
    /** Signed 16-bit. */
    INT(0xC3, 2),
    /** Signed 32-bit. */
    DINT(0xC4, 4),
    /** Signed 64-bit. */
    LINT(0xC5, 8),
    /** Unsigned 8-bit. */
    USINT(0xC6, 1),
    /** Unsigned 16-bit. */
    UINT(0xC7, 2),
    /** Unsigned 32-bit. */
    UDINT(0xC8, 4),
    /** Unsigned 64-bit, exposed as the same bits in a long. */
    ULINT(0xC9, 8),
    /** IEEE 754 single. */
    REAL(0xCA, 4),
    /** IEEE 754 double. */
    LREAL(0xCB, 8),
    /** 8 bits. */
    BYTE(0xD1, 1),
    /** 16 bits. */
    WORD(0xD2, 2),
    /** 32 bits; also the element of a BOOL array. */
    DWORD(0xD3, 4),
    /** 64 bits. */
    LWORD(0xD4, 8);

    private final int code;
    private final int size;

    CipType(int code, int size) {
        this.code = code;
        this.size = size;
    }

    /**
     * Returns the type code.
     *
     * @return the code
     */
    public int code() {
        return code;
    }

    /**
     * Returns the size of one value in octets.
     *
     * @return the size
     */
    public int size() {
        return size;
    }

    /**
     * Finds a type by its code.
     *
     * @param code type code
     * @return the type, or empty for a code that is not in this list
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
