package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * The device refused the encapsulated message itself: the encapsulation status of the reply is not 0. The device did
 * not read the CIP request inside.
 *
 * <p>Usual causes: the device does not support the command, the session is not valid any more, or the message is
 * too long. When the session is not valid any more, the client closes it, and its next request opens a new one.
 */
public final class EncapsulationException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The encapsulation status of the reply. */
    private final long status;

    /**
     * Creates the failure.
     *
     * @param status the encapsulation status, kept as received
     */
    public EncapsulationException(long status) {
        super("encapsulation status 0x" + Long.toHexString(status));
        this.status = status;
    }

    /**
     * Returns the encapsulation status, as the device sent it.
     *
     * @return the status, 0 to 0xFFFF_FFFF
     */
    public long status() {
        return status;
    }
}
