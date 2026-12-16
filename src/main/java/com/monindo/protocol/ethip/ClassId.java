package com.monindo.protocol.ethip;

/**
 * A CIP class identifier.
 *
 * @param value the number
 */
public record ClassId(long value) {

    /** Checks the range. */
    public ClassId {
        if (value < 0 || value > 0xFFFFL) {
            throw new IllegalArgumentException("class id out of range: " + value);
        }
    }
}
