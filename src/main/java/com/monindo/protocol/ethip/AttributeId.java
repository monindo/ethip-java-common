package com.monindo.protocol.ethip;

/**
 * A CIP attribute identifier.
 *
 * @param value the number
 */
public record AttributeId(long value) {

    /** Checks the range. */
    public AttributeId {
        if (value < 0 || value > 0xFFFFL) {
            throw new IllegalArgumentException("attribute id out of range: " + value);
        }
    }
}
