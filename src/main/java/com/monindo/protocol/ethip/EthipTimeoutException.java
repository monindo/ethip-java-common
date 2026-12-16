package com.monindo.protocol.ethip;

import java.io.Serial;

/** A request that got no answer before its deadline. */
public final class EthipTimeoutException extends EthipException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message what happened, without peer data
     */
    public EthipTimeoutException(String message) {
        super(message);
    }
}
