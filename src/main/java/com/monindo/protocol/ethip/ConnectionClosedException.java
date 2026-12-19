package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * The connection ended before the request completed: the peer closed the TCP connection, the network failed, the
 * connection could not open, or the application closed the client or the server.
 *
 * <p>A request that was already sent can have reached the device. The client can send a read again by itself (see
 * the retries of the client builder). It never sends a write again: read the value first, then decide.
 */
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
