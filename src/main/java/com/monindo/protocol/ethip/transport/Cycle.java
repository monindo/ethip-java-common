package com.monindo.protocol.ethip.transport;

import java.time.Duration;

/**
 * A periodic task on an event loop. The period does not drift: each run is planned from the previous plan. A run
 * that is more than one period late does not cause a burst: the missed periods are skipped. Loop thread only.
 */
public final class Cycle {

    private final EventLoop loop;
    private final long periodNanos;
    private final Runnable task;
    private EventLoop.Timer timer;
    private long next;
    private boolean cancelled;

    private Cycle(EventLoop loop, Duration period, Runnable task) {
        this.loop = loop;
        this.periodNanos = period.toNanos();
        this.task = task;
        this.next = System.nanoTime();
    }

    /**
     * Runs the task soon, then once per period.
     *
     * @param loop   the loop that runs the task
     * @param period the period, more than zero
     * @param task   the task; an exception from it does not end the cycle
     * @return the cycle, to cancel it
     * @throws IllegalArgumentException if the period is zero or negative
     */
    public static Cycle start(EventLoop loop, Duration period, Runnable task) {
        if (period.isZero() || period.isNegative()) {
            throw new IllegalArgumentException("period must be positive");
        }
        Cycle c = new Cycle(loop, period, task);
        c.timer = loop.schedule(Duration.ZERO, c::run);
        return c;
    }

    private void run() {
        long now = System.nanoTime();
        next += periodNanos;
        if (next - now <= 0) {
            next = now + periodNanos;
        }
        // Planned before the task: a task that fails does not end the cycle.
        timer = loop.schedule(Duration.ofNanos(next - now), this::run);
        if (!cancelled) {
            task.run();
        }
    }

    /** Stops the cycle. The task does not run again. */
    public void cancel() {
        cancelled = true;
        timer.cancel();
    }
}
