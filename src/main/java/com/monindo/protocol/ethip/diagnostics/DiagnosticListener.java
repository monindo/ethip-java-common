package com.monindo.protocol.ethip.diagnostics;

/**
 * Receives the diagnostic events of a client or a server. Give it to the builder of the client or of the server.
 *
 * <p>The listener runs on the callback executor, never on the network thread. A slow listener does not slow the
 * protocol: when too many events wait for it, the library drops the new ones (the counters still count them). An
 * exception that the listener throws does not stop the protocol; the library counts it as a
 * {@link DiagnosticEvent.Type#HANDLER_ERROR}.
 * {@snippet class=JavadocSnippetsTest region=listener}
 */
@FunctionalInterface
public interface DiagnosticListener {

    /**
     * Receives one event. The library calls it for each event, unless too many events already wait for the
     * listener.
     *
     * @param event the event
     */
    void onEvent(DiagnosticEvent event);
}
