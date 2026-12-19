package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * The base class of the failures that come from the network or from a device. The subclasses tell the cause; the
 * <a href="package-summary.html#exceptions">package description</a> lists them with what to do.
 *
 * <p>The exceptions are unchecked. A method that returns a {@link java.util.concurrent.CompletionStage} does not
 * throw them: the stage completes exceptionally with them.
 *
 * <p>The messages never hold octets or text that a peer sent, so you can log them as they are. When a setting of the
 * library can change the outcome, the message names that setting.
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
     * @param cause   the failure that caused this one, for example an {@link java.io.IOException}
     */
    public EthipException(String message, Throwable cause) {
        super(message, cause);
    }
}
