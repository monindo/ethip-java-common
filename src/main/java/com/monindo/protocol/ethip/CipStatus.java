package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The status of a CIP reply: the general status and every extended status word, as received.
 *
 * @param general  general status, 0 to 255
 * @param extended extended status words
 */
public record CipStatus(int general, List<Integer> extended) {

    /** Success. */
    public static final CipStatus SUCCESS = new CipStatus(0, List.of());
    /** General status 0x06: more data follows. */
    public static final int PARTIAL_TRANSFER = 0x06;

    /** Copies the extended words. */
    public CipStatus {
        if (general < 0 || general > 0xFF) {
            throw new IllegalArgumentException("general status out of range: " + general);
        }
        extended = List.copyOf(extended);
    }

    /**
     * A status without extended word.
     *
     * @param general general status
     * @return the status
     */
    public static CipStatus of(int general) {
        return new CipStatus(general, List.of());
    }

    /**
     * A status with one extended word.
     *
     * @param general  general status
     * @param extended extended status word
     * @return the status
     */
    public static CipStatus of(int general, int extended) {
        return new CipStatus(general, List.of(extended));
    }

    /**
     * Returns whether the general status is 0.
     *
     * @return {@code true} on success
     */
    public boolean isSuccess() {
        return general == 0;
    }
}
