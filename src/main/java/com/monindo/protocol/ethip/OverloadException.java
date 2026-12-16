package com.monindo.protocol.ethip;

import java.io.Serial;

/** A bound was reached: the request was refused. */
public final class OverloadException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message what happened, without peer data
     */
    public OverloadException(String message) {
        super(message);
    }
}
