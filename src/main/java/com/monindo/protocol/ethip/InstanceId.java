package com.monindo.protocol.ethip;

/**
 * A CIP instance identifier.
 *
 * @param value the number
 */
public record InstanceId(long value) {

    /** Checks the range. */
    public InstanceId {
        if (value < 0 || value > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("instance id out of range: " + value);
        }
    }
}
