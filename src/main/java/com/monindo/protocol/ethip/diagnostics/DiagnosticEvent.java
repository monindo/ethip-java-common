package com.monindo.protocol.ethip.diagnostics;

import java.util.Objects;

/**
 * One diagnostic event.
 *
 * @param type   what happened
 * @param peer   the peer address as text, empty when there is none
 * @param detail short explanation with control characters escaped
 */
public record DiagnosticEvent(Type type, String peer, String detail) {

    /** The kinds of events. Each kind also has a counter. */
    public enum Type {
        /** A request was sent or received. */
        REQUEST,
        /** A request succeeded. */
        SUCCESS,
        /** A request failed. */
        FAILURE,
        /** A request passed its deadline. */
        TIMEOUT,
        /** A request was sent again. */
        RETRY,
        /** A session opened. */
        SESSION_OPENED,
        /** A session closed. */
        SESSION_CLOSED,
        /** A CIP connection opened. */
        CONNECTION_OPENED,
        /** A CIP connection closed. */
        CONNECTION_CLOSED,
        /** A device answered a discovery. */
        DISCOVERY,
        /** A socket failed. */
        NETWORK_ERROR,
        /** A message that does not decode was dropped or refused. */
        SECURITY_MALFORMED,
        /** A reply that matches no request was dropped. */
        SECURITY_UNMATCHED,
        /** A bound was reached. */
        SECURITY_OVERLOAD,
        /** A datagram was dropped by a rate limit. */
        SECURITY_RATE_LIMITED,
        /** A state-changing service was refused. */
        SECURITY_REFUSED,
        /** A message with unexpected but tolerated content, for example non-zero options. */
        SECURITY_UNEXPECTED,
        /** A listener or handler of the application threw an exception. */
        HANDLER_ERROR
    }

    /** Checks the fields. */
    public DiagnosticEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(peer, "peer");
        Objects.requireNonNull(detail, "detail");
    }
}
