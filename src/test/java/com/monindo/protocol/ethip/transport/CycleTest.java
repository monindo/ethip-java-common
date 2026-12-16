package com.monindo.protocol.ethip.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.support.Diagnostics;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Periodic sending and the silence watch. Lower bounds only: a loaded machine makes timers late, never early. */
class CycleTest {

    private static EventLoop loop() {
        return EventLoop.start("test", new Diagnostics(e -> {
        }, Runnable::run));
    }

    @Test
    void aCycleRunsUntilItIsCancelledAndSurvivesAFailingTask() throws Exception {
        try (EventLoop loop = loop()) {
            AtomicInteger runs = new AtomicInteger();
            CompletableFuture<Void> five = new CompletableFuture<>();
            CompletableFuture<Cycle> started = new CompletableFuture<>();
            long begin = System.nanoTime();
            loop.execute(() -> started.complete(Cycle.start(loop, Duration.ofMillis(5), () -> {
                if (runs.incrementAndGet() == 5) {
                    five.complete(null);
                }
                throw new IllegalStateException("task fails");
            })));
            five.get(5, TimeUnit.SECONDS);
            assertThat(Duration.ofNanos(System.nanoTime() - begin)).isGreaterThanOrEqualTo(Duration.ofMillis(19));
            CompletableFuture<Integer> at = new CompletableFuture<>();
            Cycle cycle = started.get();
            loop.execute(() -> {
                cycle.cancel();
                at.complete(runs.get());
            });
            int last = at.get(5, TimeUnit.SECONDS);
            Thread.sleep(30);
            assertThat(runs.get()).isEqualTo(last);
        }
    }

    @Test
    void aPeriodMustBePositive() {
        try (EventLoop loop = loop()) {
            assertThatThrownBy(() -> Cycle.start(loop, Duration.ZERO, () -> {
            })).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void aWatchdogWaitsForSilenceAndFiresOnce() throws Exception {
        try (EventLoop loop = loop()) {
            AtomicInteger fired = new AtomicInteger();
            CompletableFuture<Long> expired = new CompletableFuture<>();
            CompletableFuture<Watchdog> started = new CompletableFuture<>();
            // A long first wait, then a short timeout: the kick must move the timer earlier.
            loop.execute(() -> started.complete(Watchdog.start(loop, Duration.ofSeconds(30), Duration.ofMillis(100),
                    () -> {
                        fired.incrementAndGet();
                        expired.complete(System.nanoTime());
                    })));
            Watchdog watchdog = started.get(5, TimeUnit.SECONDS);
            long[] lastKick = new long[1];
            for (int i = 0; i < 10; i++) {
                CompletableFuture<Void> kicked = new CompletableFuture<>();
                loop.execute(() -> {
                    lastKick[0] = System.nanoTime();
                    watchdog.kick();
                    kicked.complete(null);
                });
                kicked.get(5, TimeUnit.SECONDS);
                Thread.sleep(5);
            }
            long at = expired.get(5, TimeUnit.SECONDS);
            assertThat(at - lastKick[0]).isGreaterThanOrEqualTo(Duration.ofMillis(100).toNanos());
            Thread.sleep(150);
            assertThat(fired.get()).isOne();
        }
    }

    @Test
    void aCancelledWatchdogDoesNothing() throws Exception {
        try (EventLoop loop = loop()) {
            AtomicInteger fired = new AtomicInteger();
            loop.execute(() -> Watchdog.start(loop, Duration.ofMillis(10), Duration.ofMillis(10),
                    fired::incrementAndGet).cancel());
            Thread.sleep(60);
            assertThat(fired.get()).isZero();
        }
    }
}
