package com.monindo.protocol.ethip.support;

import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.diagnostics.DiagnosticListener;
import com.monindo.protocol.ethip.diagnostics.Statistics;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/** Counts events and hands them to the listener through a bounded sink. */
public final class Diagnostics {

    /** Events that wait for the listener at most; more are counted only. */
    public static final int PENDING_LIMIT = 256;
    private static final int DETAIL_LIMIT = 160;

    private final Map<DiagnosticEvent.Type, LongAdder> counters = new EnumMap<>(DiagnosticEvent.Type.class);
    private final AtomicInteger pending = new AtomicInteger();
    private final DiagnosticListener listener;
    private final Executor executor;

    /**
     * @param listener receiver of the events
     * @param executor executor that runs the listener
     */
    public Diagnostics(DiagnosticListener listener, Executor executor) {
        this.listener = Objects.requireNonNull(listener, "listener");
        this.executor = Objects.requireNonNull(executor, "executor");
        for (DiagnosticEvent.Type t : DiagnosticEvent.Type.values()) {
            counters.put(t, new LongAdder());
        }
    }

    /** Counts an event without telling the listener. */
    public void count(DiagnosticEvent.Type type) {
        counters.get(type).increment();
    }

    /** Counts an event and offers it to the listener. Never blocks and never throws. */
    public void emit(DiagnosticEvent.Type type, String peer, String detail) {
        count(type);
        if (pending.incrementAndGet() > PENDING_LIMIT) {
            pending.decrementAndGet();
            return;
        }
        DiagnosticEvent event = new DiagnosticEvent(type, sanitize(peer), sanitize(detail));
        try {
            executor.execute(() -> deliver(event));
        } catch (RejectedExecutionException e) {
            pending.decrementAndGet();
        }
    }

    private void deliver(DiagnosticEvent event) {
        try {
            listener.onEvent(event);
        } catch (RuntimeException e) {
            count(DiagnosticEvent.Type.HANDLER_ERROR);
        } finally {
            pending.decrementAndGet();
        }
    }

    public Statistics statistics() {
        Map<DiagnosticEvent.Type, Long> m = new EnumMap<>(DiagnosticEvent.Type.class);
        counters.forEach((k, v) -> m.put(k, v.sum()));
        return new Statistics(m);
    }

    /** Escapes control and non-ASCII characters and bounds the length, so peer text cannot forge log lines. */
    public static String sanitize(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length() && sb.length() < DETAIL_LIMIT; i++) {
            char c = text.charAt(i);
            if (c >= 0x20 && c < 0x7F) {
                sb.append(c);
            } else {
                sb.append(String.format("\\u%04x", (int) c));
            }
        }
        return sb.toString();
    }
}
