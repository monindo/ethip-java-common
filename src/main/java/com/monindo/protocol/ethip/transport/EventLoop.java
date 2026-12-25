package com.monindo.protocol.ethip.transport;

import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.support.Diagnostics;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.RejectedExecutionException;

/**
 * One selector thread with its tasks and timers. All channel state of an instance is confined to this thread.
 */
public final class EventLoop implements AutoCloseable {

    private static final long CLOSE_WAIT_MILLIS = 5_000;
    /** Cancelled timers that may wait for their deadline before the queue is cleaned. */
    static final int CANCELLED_TIMERS = 64;

    private static final String TASK = "task";

    /** Handles the ready events of one channel. */
    public interface Handler {
        /**
         * The channel is ready for the operations of its key.
         *
         * @param key the key of the channel
         * @throws IOException if an operation fails; the loop then calls {@link #abort(String)}
         */
        void ready(SelectionKey key) throws IOException;

        /**
         * Closes the channel after a failure or when the loop ends.
         *
         * @param reason why the channel closes, for diagnostics
         */
        void abort(String reason);
    }

    /** A pending timer. */
    public static final class Timer implements Comparable<Timer> {

        private final EventLoop loop;
        private final long deadline;
        private final long order;
        private Runnable task;
        private boolean queued = true;

        private Timer(EventLoop loop, long deadline, long order, Runnable task) {
            this.loop = loop;
            this.deadline = deadline;
            this.order = order;
            this.task = task;
        }

        /** Loop thread only. A timer that already ran, or that is already cancelled, does not change. */
        public void cancel() {
            if (task != null) {
                task = null;
                if (queued) {
                    loop.timerCancelled();
                }
            }
        }

        @Override
        public int compareTo(Timer o) {
            long d = deadline - o.deadline;
            return d != 0 ? Long.signum(d) : Long.compare(order, o.order);
        }

        @Override
        public boolean equals(Object o) {
            return this == o;
        }

        @Override
        public int hashCode() {
            return Long.hashCode(order);
        }
    }

    private final Selector selector;
    private final Thread thread;
    private final Diagnostics diagnostics;
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
    private final PriorityQueue<Timer> timers = new PriorityQueue<>();
    private long timerOrder;
    private int cancelledTimers;
    private volatile boolean closing;
    /** The queued tasks ran for the last time: a task that is added later never runs. */
    private volatile boolean drained;

    private EventLoop(String name, Diagnostics diagnostics) {
        this.diagnostics = diagnostics;
        try {
            this.selector = Selector.open();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.thread = Thread.ofPlatform().name(name).daemon(true).unstarted(this::run);
    }

    /**
     * Starts a loop on a new daemon thread.
     *
     * @param name        the name of the thread
     * @param diagnostics where the loop reports a failed task or handler
     * @return the loop
     * @throws java.io.UncheckedIOException if the selector cannot be opened
     */
    public static EventLoop start(String name, Diagnostics diagnostics) {
        EventLoop loop = new EventLoop(name, diagnostics);
        loop.thread.start();
        return loop;
    }

    /** {@return {@code true} if the current thread is the thread of this loop} */
    public boolean inLoop() {
        return Thread.currentThread() == thread;
    }

    /**
     * Runs a task on the loop thread. A task that this method accepts always runs, also when the loop closes.
     *
     * @throws RejectedExecutionException when the loop is closed
     * @param task the task
     */
    public void execute(Runnable task) {
        if (closing) {
            throw new RejectedExecutionException("closed");
        }
        tasks.add(task);
        selector.wakeup();
        // The loop may have ended between the check and the add: do not leave the task waiting forever.
        if (drained && tasks.remove(task)) {
            throw new RejectedExecutionException("closed");
        }
    }

    /**
     * Loop thread only.
     *
     * @param delay the time before the task runs
     * @param task  the task
     * @return the timer, to cancel it
     */
    public Timer schedule(Duration delay, Runnable task) {
        Timer t = new Timer(this, System.nanoTime() + delay.toNanos(), timerOrder++, task);
        timers.add(t);
        return t;
    }

    /**
     * A peer decides how often some timers start and stop. Without this, each cancelled one would stay until its
     * deadline.
     */
    private void timerCancelled() {
        cancelledTimers++;
        if (cancelledTimers > CANCELLED_TIMERS && cancelledTimers > timers.size() / 2) {
            timers.removeIf(t -> t.task == null);
            cancelledTimers = 0;
        }
    }

    /** {@return the number of timers in the queue, with the cancelled ones that are still there} */
    int queuedTimers() {
        return timers.size();
    }

    /**
     * Loop thread only.
     *
     * @param channel the channel, in non-blocking mode
     * @param ops     the operations to select, as in {@link SelectionKey}
     * @param handler the handler of the ready events
     * @return the key
     * @throws ClosedChannelException if the channel or the loop is closed
     */
    public SelectionKey register(SelectableChannel channel, int ops, Handler handler) throws ClosedChannelException {
        if (closing) {
            // The loop would never serve the channel, and the caller must close it.
            throw new ClosedChannelException();
        }
        return channel.register(selector, ops, handler);
    }

    private void run() {
        try {
            while (!closing) {
                long wait = 1_000;
                Timer next = timers.peek();
                if (next != null) {
                    long nanos = next.deadline - System.nanoTime();
                    wait = nanos <= 0 ? 0 : Math.min(wait, nanos / 1_000_000 + 1);
                }
                if (!tasks.isEmpty() || wait == 0) {
                    selector.selectNow();
                } else {
                    selector.select(wait);
                }
                dispatch();
                runTasks();
                runTimers();
            }
        } catch (IOException e) {
            diagnostics.emit(DiagnosticEvent.Type.NETWORK_ERROR, "", "selector failed: " + e.getMessage());
        } finally {
            closing = true;
            shutdown();
        }
    }

    private void dispatch() {
        List<SelectionKey> ready = new ArrayList<>(selector.selectedKeys());
        selector.selectedKeys().clear();
        for (SelectionKey key : ready) {
            Handler h = (Handler) key.attachment();
            try {
                if (key.isValid()) {
                    h.ready(key);
                }
            } catch (IOException e) {
                diagnostics.count(DiagnosticEvent.Type.NETWORK_ERROR);
                abort(h, "I/O error: " + e.getMessage());
            } catch (RuntimeException e) {
                // A defect must not end the loop or touch other peers.
                diagnostics.emit(DiagnosticEvent.Type.HANDLER_ERROR, "", "channel handler failed: " + e);
                abort(h, "internal error");
            }
        }
    }

    /** The close handler of one channel must not end the loop either. */
    private void abort(Handler handler, String reason) {
        safely("close handler", () -> handler.abort(reason));
    }

    private void runTasks() {
        Runnable r;
        while ((r = tasks.poll()) != null) {
            safely(TASK, r);
        }
    }

    private void runTimers() {
        long now = System.nanoTime();
        Timer t;
        while ((t = timers.peek()) != null && t.deadline - now <= 0) {
            timers.poll();
            t.queued = false;
            if (t.task != null) {
                safely(TASK, t.task);
            } else {
                cancelledTimers--;
            }
        }
    }

    /** Runs code whose defect must not end the loop. */
    void safely(String what, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            diagnostics.emit(DiagnosticEvent.Type.HANDLER_ERROR, "", what + " failed: " + e);
        }
    }

    private void shutdown() {
        // Tasks that are already queued run first, so that their callers get an answer.
        runTasks();
        drained = true;
        // A task that was added before the flag was set does not see it.
        runTasks();
        for (SelectionKey key : new ArrayList<>(selector.keys())) {
            abort((Handler) key.attachment(), "closed");
        }
        try {
            selector.close();
        } catch (IOException e) {
            diagnostics.count(DiagnosticEvent.Type.NETWORK_ERROR);
        }
    }

    /** Ends the loop, closes its channels and waits for the thread, unless called from the loop itself. */
    @Override
    public void close() {
        closing = true;
        selector.wakeup();
        if (!inLoop()) {
            try {
                thread.join(CLOSE_WAIT_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
