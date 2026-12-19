package com.monindo.protocol.ethip;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/**
 * The device answered with a CIP error: the general status of the reply is not 0. The request reached the device,
 * and the device refused it.
 *
 * <p>{@link #status()} gives the general status and the extended status words, as the device sent them. The
 * message gives the general status in hexadecimal. When the library knows what you can change, the message also
 * says it, for example the setting to use. The message never holds text from the device.
 *
 * @see CipStatus
 */
public final class CipException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The general status of the reply. */
    private final int general;
    /** The extended status words of the reply, in order. */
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
     * Creates the failure, with a hint about what the caller can change.
     *
     * @param status the CIP status
     * @param detail added to the message, or empty for none. Never put text from a peer in it.
     */
    public CipException(CipStatus status, String detail) {
        super("CIP general status 0x" + Integer.toHexString(status.general())
                + (detail.isEmpty() ? "" : ": " + detail));
        this.general = status.general();
        this.extended = status.extended().stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Returns the status of the reply, with its extended words.
     *
     * @return the status; its general status is never 0
     */
    public CipStatus status() {
        List<Integer> words = new ArrayList<>(extended.length);
        for (int word : extended) {
            words.add(word);
        }
        return new CipStatus(general, words);
    }
}
