package app.newstracker.common;

import java.time.Duration;

/**
 * Spaces calls evenly so that at most {@code permits} happen per {@code period}.
 * Callers block until their slot comes up (cheap on virtual threads).
 */
public final class RateLimiter {

    private final long intervalNanos;
    private long nextSlot = System.nanoTime();

    public RateLimiter(int permits, Duration period) {
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be positive");
        }
        this.intervalNanos = period.toNanos() / permits;
    }

    public void acquire() {
        long waitNanos;
        synchronized (this) {
            long now = System.nanoTime();
            long slot = Math.max(now, nextSlot);
            nextSlot = slot + intervalNanos;
            waitNanos = slot - now;
        }
        if (waitNanos > 0) {
            try {
                Thread.sleep(Duration.ofNanos(waitNanos));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for rate limit", e);
            }
        }
    }
}
