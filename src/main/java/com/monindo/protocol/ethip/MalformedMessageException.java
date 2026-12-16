package com.monindo.protocol.ethip;

import java.io.Serial;

/** Octets from a peer that do not decode. */
public final class MalformedMessageException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message what is wrong, without peer data
     */
    public MalformedMessageException(String message) {
        super(message);
    }
}
