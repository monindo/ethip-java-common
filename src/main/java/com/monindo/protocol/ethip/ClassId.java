package com.monindo.protocol.ethip;

/**
 * The number of a CIP object class. For example, class 0x01 is the Identity object, 0x02 the Message Router and 0x04
 * the Assembly object.
 *
 * @param value the number, 0 to 0xFFFF
 * @see CipPath#of(ClassId, InstanceId)
 */
public record ClassId(long value) {

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException if {@code value} is not 0 to 0xFFFF
     */
    public ClassId {
        if (value < 0 || value > 0xFFFFL) {
            throw new IllegalArgumentException("class id out of range: " + value);
        }
    }
}
