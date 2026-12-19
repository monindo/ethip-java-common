package com.monindo.protocol.ethip;

/**
 * The number of an instance of a CIP class. Instances start at 1. Instance 0 addresses the class itself, for
 * example to read a class attribute.
 *
 * @param value the number, 0 to 0xFFFF_FFFF
 * @see CipPath#of(ClassId, InstanceId)
 */
public record InstanceId(long value) {

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException if {@code value} is not 0 to 0xFFFF_FFFF
     */
    public InstanceId {
        if (value < 0 || value > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("instance id out of range: " + value);
        }
    }
}
