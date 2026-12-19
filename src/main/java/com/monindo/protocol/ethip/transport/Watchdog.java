package com.monindo.protocol.ethip.transport;

import java.time.Duration;

/** Runs an action once when nothing kicked it for too long. Loop thread only. */
public final class Watchdog {

    private final EventLoop loop;
    private final long timeoutNanos;
    private final Runnable expired;
    private EventLoop.Timer timer;
    private long deadline;
    private long planned;
    private boolean done;

    private Watchdog(EventLoop loop, Duration timeout, Runnable expired) {
        this.loop = loop;
        this.timeoutNanos = timeout.toNanos();
        this.expired = expired;
    }

    /**
     * Starts the watch.
     *
     * @param first   time to the first kick
     * @param timeout longest silence after a kick
     * @param loop    the loop that runs the check
     * @param expired the action, run once on the loop thread
     * @return the watchdog
     */
    public static Watchdog start(EventLoop loop, Duration first, Duration timeout, Runnable expired) {
        Watchdog w = new Watchdog(loop, timeout, expired);
        w.deadline = System.nanoTime() + first.toNanos();
        w.plan(System.nanoTime());
        return w;
    }

    /** Moves the deadline to the timeout from now. Does nothing after expiry or {@link #cancel()}. */
    public void kick() {
        long now = System.nanoTime();
        deadline = now + timeoutNanos;
        // The timer that is planned fires later than the new deadline: plan it again.
        if (!done && planned - deadline > 0) {
            timer.cancel();
            plan(now);
        }
    }

    private void plan(long now) {
        planned = deadline;
        timer = loop.schedule(Duration.ofNanos(Math.max(0, deadline - now)), this::check);
    }

    private void check() {
        long now = System.nanoTime();
        if (deadline - now > 0) {
            plan(now);
        } else if (!done) {
            done = true;
            expired.run();
        }
    }

    /** Stops the watch. The action does not run. */
    public void cancel() {
        done = true;
        timer.cancel();
    }
}
