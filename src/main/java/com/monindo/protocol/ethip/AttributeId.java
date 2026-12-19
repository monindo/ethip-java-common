package com.monindo.protocol.ethip;

/**
 * The number of an attribute of a CIP object. For example, attribute 1 of the Identity object holds the vendor id.
 *
 * @param value the number, 0 to 0xFFFF
 * @see CipPath#of(ClassId, InstanceId, AttributeId)
 */
public record AttributeId(long value) {

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException if {@code value} is not 0 to 0xFFFF
     */
    public AttributeId {
        if (value < 0 || value > 0xFFFFL) {
            throw new IllegalArgumentException("attribute id out of range: " + value);
        }
    }
}
