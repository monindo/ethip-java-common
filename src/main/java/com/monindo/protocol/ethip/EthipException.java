package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * Base class of the failures that the libraries report. Messages never hold octets received from a peer.
 */
public class EthipException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates a failure.
     *
     * @param message what failed, without peer data
     */
    public EthipException(String message) {
        super(message);
    }

    /**
     * Creates a failure with its cause.
     *
     * @param message what failed, without peer data
     * @param cause   the underlying failure
     */
    public EthipException(String message, Throwable cause) {
        super(message, cause);
    }
}
