package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * No answer arrived before the deadline of the request. The request timeout of the client limits sets the deadline.
 *
 * <p>The request can still have reached the device, and the device can have done it. After a write that times out,
 * read the value again before you decide what to do. The client never sends a write again by itself.
 */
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
