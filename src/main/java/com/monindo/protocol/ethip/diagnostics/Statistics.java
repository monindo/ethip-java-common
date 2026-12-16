package com.monindo.protocol.ethip.diagnostics;

import java.util.Map;

/**
 * A snapshot of the event counters.
 *
 * @param counts number of events of each type since the start
 */
public record Statistics(Map<DiagnosticEvent.Type, Long> counts) {

    /** Copies the counters. */
    public Statistics {
        counts = Map.copyOf(counts);
    }

    /**
     * Returns one counter.
     *
     * @param type event type
     * @return the number of events, 0 when none
     */
    public long count(DiagnosticEvent.Type type) {
        return counts.getOrDefault(type, 0L);
    }
}
