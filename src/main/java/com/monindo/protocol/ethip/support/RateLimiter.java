package com.monindo.protocol.ethip.support;

import java.util.HashMap;
import java.util.Map;

/**
 * A fixed one-second window with a total bound and a bound per key. The key table is bounded by the total. Used by
 * one thread.
 */
public final class RateLimiter {

    private static final long WINDOW_NANOS = 1_000_000_000L;

    private final int total;
    private final int perKey;
    private final Map<Object, Integer> used = new HashMap<>();
    private long windowStart;
    private int count;

    /**
     * A limiter.
     *
     * @param total  the most actions in one window
     * @param perKey the most actions of one key in one window
     */
    public RateLimiter(int total, int perKey) {
        this.total = total;
        this.perKey = perKey;
    }

    /**
     * Counts one action, if the window allows it.
     *
     * @param key      peer
     * @param nowNanos {@code System.nanoTime()}
     * @return whether one more action is allowed now
     */
    public boolean acquire(Object key, long nowNanos) {
        if (nowNanos - windowStart >= WINDOW_NANOS) {
            windowStart = nowNanos;
            count = 0;
            used.clear();
        }
        if (count >= total || used.getOrDefault(key, 0) >= perKey) {
            return false;
        }
        count++;
        used.merge(key, 1, Integer::sum);
        return true;
    }
}
