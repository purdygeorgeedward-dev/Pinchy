/* Pinchy: cooperative GitHub API rate pacing. GPL-3.0. */
package me.zhanghai.android.files.provider.github.client;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;
import java.util.concurrent.locks.ReentrantLock;

/** One process-wide budget, shared by every repository and queued upload. No credentials stored. */
public final class GitHubRequestPacer {
    public static final long WRITE_SPACING_MILLIS = 1100;
    public static final int WRITES_PER_HOUR = 450;
    public static final int FILES_PER_BATCH = 10;
    private static final long HOUR_MILLIS = 3_600_000L;
    private static final long WAIT_SLICE_MILLIS = 15_000L;
    public static final long MAX_AUTO_WAIT_MILLIS = 65 * 60_000L;

    public interface Clock { long nowMillis(); }
    public interface Sleeper { void sleep(long millis) throws InterruptedException; }
    public interface WaitListener { void waiting(long remainingMillis); }

    private final Clock clock;
    private final ReentrantLock requestLock = new ReentrantLock(true);
    private final ArrayDeque<Long> writes = new ArrayDeque<>();
    private long nextWrite = Long.MIN_VALUE;
    private long serverBlockedUntil = Long.MIN_VALUE;

    public GitHubRequestPacer() { this(() -> System.nanoTime() / 1_000_000L); }
    public GitHubRequestPacer(Clock clock) { this.clock = clock; }

    /** Returns holding the lock. Caller must release in finally after response headers or error. */
    public void acquire(boolean mutation, Sleeper sleeper, WaitListener listener) throws IOException {
        boolean reported = false;
        try {
            while (true) {
                requestLock.lockInterruptibly();
                long now = clock.nowMillis();
                while (!writes.isEmpty() && now - writes.peekFirst() >= HOUR_MILLIS) {
                    writes.removeFirst();
                }
                long delay = remaining(serverBlockedUntil, now);
                if (mutation) {
                    delay = Math.max(delay, remaining(nextWrite, now));
                    if (writes.size() >= WRITES_PER_HOUR) {
                        delay = Math.max(delay, remaining(writes.peekFirst() + HOUR_MILLIS, now));
                    }
                }
                if (delay == 0) {
                    if (mutation) writes.addLast(now);
                    try {
                        if (reported) listener.waiting(0);
                    } catch (RuntimeException | Error e) {
                        requestLock.unlock();
                        throw e;
                    }
                    return;
                }
                // Never hold the request lock while waiting. A read may proceed during write pacing.
                requestLock.unlock();
                if (delay > MAX_AUTO_WAIT_MILLIS) {
                    throw new IOException("GitHub asked for an extended cooldown. Try again in about "
                            + (delay / 60_000L + 1L) + " minutes.");
                }
                if (delay >= 2_000 || reported) {
                    reported = true;
                    listener.waiting(delay);
                }
                sleeper.sleep(Math.min(delay, WAIT_SLICE_MILLIS));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            InterruptedIOException cancelled = new InterruptedIOException("GitHub upload cancelled");
            cancelled.initCause(e);
            throw cancelled;
        }
    }

    public void release(boolean mutation) {
        if (mutation) nextWrite = clock.nowMillis() + WRITE_SPACING_MILLIS;
        requestLock.unlock();
    }

    /** A server cooldown applies to every request, not just the job that encountered it. */
    public void deferFor(long millis) {
        requestLock.lock();
        try {
            long now = clock.nowMillis();
            long delay = Math.max(0L, Math.min(millis, 86_400_000L * 30));
            serverBlockedUntil = Math.max(serverBlockedUntil, now + delay);
        } finally {
            requestLock.unlock();
        }
    }

    private static long remaining(long deadline, long now) {
        return deadline <= now ? 0 : deadline - now;
    }

    /** Authoritative headers first; exponential cooldown for repeated secondary throttling. */
    public static long retryWaitMillis(Long retryAfterSeconds, boolean exhausted,
                                      Long resetEpochSeconds, long wallSeconds, int attempt) {
        long seconds = 0;
        if (retryAfterSeconds != null && retryAfterSeconds >= 0) {
            seconds = Math.max(1, Math.min(retryAfterSeconds, 30L * 86400));
        }
        if (exhausted && resetEpochSeconds != null) {
            long resetDelay = resetEpochSeconds <= wallSeconds ? 1
                    : resetEpochSeconds > wallSeconds + 30L * 86400 ? 30L * 86400
                    : resetEpochSeconds - wallSeconds + 1;
            seconds = Math.max(seconds, resetDelay);
        }
        long backoff = 60L << Math.min(5, Math.max(0, attempt));
        if (seconds == 0 || (attempt > 0 && !exhausted)) seconds = Math.max(seconds, backoff);
        return seconds * 1000L;
    }

    public static int batches(int changedFiles) {
        return changedFiles <= 0 ? 0 : (changedFiles - 1) / FILES_PER_BATCH + 1;
    }
    public static int batchForIndex(int zeroBasedIndex) { return zeroBasedIndex / FILES_PER_BATCH + 1; }
    public static int batchFileCount(int total, int completedBeforeBatch) {
        return Math.min(FILES_PER_BATCH, Math.max(0, total - completedBeforeBatch));
    }
}
