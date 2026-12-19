package com.monindo.protocol.ethip;

import java.io.Serial;

/**
 * A message from the peer does not decode: a length, a count or a value does not follow the protocol or is over a
 * bound of the library. The library refuses the message.
 *
 * <p>This failure means that the peer does not follow the protocol. When the reply of a device causes it, turn on
 * the anomaly reports of the client to get a report that you can send. {@link CipData#unsigned(int, int)} also
 * throws it when the data is too short for the value.
 */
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
