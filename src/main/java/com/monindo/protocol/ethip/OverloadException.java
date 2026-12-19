package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * A bound of the library was reached, and the library refused the request before it sent it. Examples: too many
 * requests wait for one device, or the client already talks to its largest number of devices.
 *
 * <p>The message names the bound. Send fewer requests at a time, or raise the bound in the limits of the client or
 * of the server. The bounds protect the application from a slow, faulty or hostile peer.
 */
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
