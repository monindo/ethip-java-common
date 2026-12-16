package com.monindo.protocol.ethip;

import java.io.Serial;

/** The connection ended, or the client or server was closed, before the request completed. */
public final class ConnectionClosedException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message what happened, without peer data
     */
    public ConnectionClosedException(String message) {
        super(message);
    }
}
