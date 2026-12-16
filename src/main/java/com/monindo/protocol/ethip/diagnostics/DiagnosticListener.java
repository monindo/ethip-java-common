package com.monindo.protocol.ethip.diagnostics;

/**
 * Receives diagnostic events. It runs on the callback executor. A slow or throwing listener does not affect
 * protocol processing.
 */
@FunctionalInterface
public interface DiagnosticListener {

    /**
     * Called for each event that the bounded sink accepts.
     *
     * @param event the event
     */
    void onEvent(DiagnosticEvent event);
}
