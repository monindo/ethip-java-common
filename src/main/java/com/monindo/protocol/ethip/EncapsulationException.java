package com.monindo.protocol.ethip;

import java.io.Serial;

/** A reply with a non-zero encapsulation status. */
public final class EncapsulationException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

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
     * Returns the encapsulation status.
     *
     * @return the status
     */
    public long status() {
        return status;
    }
}
