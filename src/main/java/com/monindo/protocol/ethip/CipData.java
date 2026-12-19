package com.monindo.protocol.ethip;

import java.util.Arrays;
import java.util.HexFormat;

/**
 * An immutable run of octets: the data of a request or a reply, or the value of an attribute. The octets are in the
 * order of the network. CIP numbers are little-endian: {@link #unsigned(int, int)} reads them.
 *
 * <p>{@link #of(byte[])} and {@link #bytes()} copy the array, so no caller can change the octets of an instance.
 * {@link #toString()} gives the length only, never the octets, so that a log does not hold data from a peer. Use
 * {@link #hex()} when you want to see the octets.
 * {@snippet class=JavadocSnippetsTest region=values}
 */
public final class CipData {

    private static final CipData EMPTY = new CipData(new byte[0]);

    private final byte[] octets;

    private CipData(byte[] octets) {
        this.octets = octets;
    }

    /**
     * Returns data that holds a copy of the octets. A later change of the array does not change the data.
     *
     * @param octets the octets, copied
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
     * Reads an unsigned little-endian number: the octet at {@code offset} is the least significant one. Use it to
     * read the fields of a reply.
     *
     * @param offset index of the first octet, from 0
     * @param size   number of octets, 1 to 4
     * @return the value, 0 to 0xFFFF_FFFF
     * @throws MalformedMessageException if the value does not lie fully inside the data, or if {@code size} is not
     *                                   1 to 4. A reply that is too short causes this failure.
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

    /**
     * Compares the octets.
     *
     * @param other the object to compare
     * @return {@code true} if {@code other} is a {@code CipData} with the same octets in the same order
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof CipData d && Arrays.equals(octets, d.octets);
    }

    /**
     * Returns a hash code of the octets.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Arrays.hashCode(octets);
    }

    /**
     * Returns the length, for example {@code CipData[4 octets]}. The text never holds the octets.
     *
     * @return the text
     */
    @Override
    public String toString() {
        return "CipData[" + octets.length + " octets]";
    }
}
