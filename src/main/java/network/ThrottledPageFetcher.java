package network;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Spaces out requests across all threads. A crawl stays on one host, so a single schedule
 * is enough to be polite to that host.
 */
public final class ThrottledPageFetcher implements PageFetcher {
    private final PageFetcher delegate;
    private final long delayNanos;
    private long nextSlot = System.nanoTime();

    /** @param delay minimum time between the starts of two requests */
    public ThrottledPageFetcher(PageFetcher delegate, Duration delay) {
        this.delegate = delegate;
        this.delayNanos = delay.toNanos();
    }

    @Override
    public FetchResult fetch(URI url) throws IOException, InterruptedException {
        // Sleeping outside the lock lets other threads reserve their own slots meanwhile.
        TimeUnit.NANOSECONDS.sleep(reserveSlot());
        return delegate.fetch(url);
    }

    /** @return nanoseconds to wait until the reserved slot */
    private synchronized long reserveSlot() {
        long now = System.nanoTime();
        long wait = Math.max(0, nextSlot - now);
        nextSlot = now + wait + delayNanos;
        return wait;
    }
}
