package com.monindo.protocol.ethip.diagnostics;

import java.util.Map;

/**
 * A snapshot of the event counters of a client or a server: how many events of each type occurred since it started.
 * The counters include the events that the listener did not get. The snapshot does not change later.
 * {@snippet class=JavadocSnippetsTest region=statistics}
 *
 * @param counts number of events of each type; copied. A type without an entry has the count 0.
 */
public record Statistics(Map<DiagnosticEvent.Type, Long> counts) {

    /**
     * Copies the counters.
     *
     * @throws NullPointerException if {@code counts}, one of its keys or one of its values is {@code null}
     */
    public Statistics {
        counts = Map.copyOf(counts);
    }

    /**
     * Returns the number of events of one type.
     *
     * @param type event type
     * @return the number of events, 0 when there was none
     */
    public long count(DiagnosticEvent.Type type) {
        return counts.getOrDefault(type, 0L);
    }
}
