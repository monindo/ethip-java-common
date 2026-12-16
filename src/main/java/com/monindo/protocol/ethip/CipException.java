package com.monindo.protocol.ethip;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/** A CIP reply with a non-zero general status. */
public final class CipException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int general;
    private final int[] extended;

    /**
     * Creates the failure.
     *
     * @param status the CIP status
     */
    public CipException(CipStatus status) {
        this(status, "");
    }

    /**
     * Creates the failure with what the caller can do about it.
     *
     * @param status the CIP status
     * @param detail added to the message; empty for none; without peer text
     */
    public CipException(CipStatus status, String detail) {
        super("CIP general status 0x" + Integer.toHexString(status.general())
                + (detail.isEmpty() ? "" : ": " + detail));
        this.general = status.general();
        this.extended = status.extended().stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Returns the status with its extended words.
     *
     * @return the status
     */
    public CipStatus status() {
        List<Integer> words = new ArrayList<>(extended.length);
        for (int word : extended) {
            words.add(word);
        }
        return new CipStatus(general, words);
    }
}
