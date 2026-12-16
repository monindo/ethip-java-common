package com.monindo.protocol.ethip;

import java.util.Arrays;
import java.util.HexFormat;

/** An immutable run of octets: request data, reply data or an attribute value. */
public final class CipData {

    private static final CipData EMPTY = new CipData(new byte[0]);

    private final byte[] octets;

    private CipData(byte[] octets) {
        this.octets = octets;
    }

    /**
     * Copies octets.
     *
     * @param octets the source, copied
     * @return the data
     */
    public static CipData of(byte[] octets) {
        return octets.length == 0 ? EMPTY : new CipData(octets.clone());
    }

    /**
     * Returns data with no octet.
     *
     * @return the empty data
     */
    public static CipData empty() {
        return EMPTY;
    }

    /**
     * Returns a copy of the octets.
     *
     * @return the octets
     */
    public byte[] bytes() {
        return octets.clone();
    }

    /**
     * Returns the number of octets.
     *
     * @return the length
     */
    public int length() {
        return octets.length;
    }

    /**
     * Reads a little-endian unsigned number.
     *
     * @param offset first octet
     * @param size   1 to 4 octets
     * @return the value
     * @throws MalformedMessageException if the data is too short
     */
    public long unsigned(int offset, int size) {
        if (offset < 0 || size < 1 || size > 4 || offset > octets.length - size) {
            throw new MalformedMessageException("value outside the data");
        }
        long v = 0;
        for (int i = size - 1; i >= 0; i--) {
            v = v << 8 | (octets[offset + i] & 0xFF);
        }
        return v;
    }

    /**
     * Returns the octets as lower-case hexadecimal.
     *
     * @return the hexadecimal text
     */
    public String hex() {
        return HexFormat.of().formatHex(octets);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CipData d && Arrays.equals(octets, d.octets);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(octets);
    }

    @Override
    public String toString() {
        return "CipData[" + octets.length + " octets]";
    }
}
