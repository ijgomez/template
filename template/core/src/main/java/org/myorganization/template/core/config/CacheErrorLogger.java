package org.myorganization.template.core.config;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

import lombok.extern.slf4j.Slf4j;

/**
 * Keeps the application working when the cache provider fails (typically Redis unavailable):
 * the error is logged as a warning and swallowed, so the cached method runs against the
 * database as if there were no cache.
 *
 * <p>Warnings are rate limited (one per interval, with the number of errors suppressed since the
 * previous one) so an outage does not flood the log on every request.
 *
 * <p>A failed eviction leaves the old value in the provider until its TTL expires; that is the
 * reason every cache has a TTL.
 */
@Slf4j
public class CacheErrorLogger implements CacheErrorHandler {

    private static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(60);

    private final long intervalNanos;
    private final LongSupplier nanoClock;
    private final AtomicLong lastLogNanos;
    private final AtomicLong suppressed = new AtomicLong();
    private volatile boolean logged;

    public CacheErrorLogger() {
        this(DEFAULT_INTERVAL, System::nanoTime);
    }

    CacheErrorLogger(Duration interval, LongSupplier nanoClock) {
        this.intervalNanos = interval.toNanos();
        this.nanoClock = nanoClock;
        this.lastLogNanos = new AtomicLong(nanoClock.getAsLong());
    }

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        report("get", cache, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        report("put", cache, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        report("evict", cache, exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        report("clear", cache, exception);
    }

    private void report(String operation, Cache cache, RuntimeException exception) {
        long now = nanoClock.getAsLong();
        long last = lastLogNanos.get();
        boolean due = !logged || now - last >= intervalNanos;
        if (due && lastLogNanos.compareAndSet(last, now)) {
            logged = true;
            long skipped = suppressed.getAndSet(0);
            log.warn("Cache '{}' is not available ({}): {}. Reading from the database instead"
                            + " ({} similar errors suppressed since the last warning).",
                    cache.getName(), operation, exception.toString(), skipped);
        } else {
            suppressed.incrementAndGet();
        }
    }
}
