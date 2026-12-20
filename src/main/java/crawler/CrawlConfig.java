package crawler;

import java.net.URI;
import java.time.Duration;

/**
 * Settings of one crawl.
 *
 * @param startUrl     normalized URL to start from
 * @param threads      number of concurrent workers
 * @param maxPages     maximum number of URLs to request, including redirects and failures
 * @param maxDepth     maximum number of links to follow from the start URL
 * @param requestDelay minimum time between the starts of two requests
 */
public record CrawlConfig(URI startUrl, int threads, int maxPages, int maxDepth, Duration requestDelay) {
    public static final int DEFAULT_THREADS = 4;
    public static final Duration DEFAULT_REQUEST_DELAY = Duration.ofMillis(200);

    public CrawlConfig {
        requireAtLeast(1, threads, "threads");
        requireAtLeast(1, maxPages, "max pages");
        requireAtLeast(0, maxDepth, "max depth");
        if (requestDelay.isNegative()) {
            throw new IllegalArgumentException("request delay must not be negative");
        }
    }

    private static void requireAtLeast(int minimum, int value, String name) {
        if (value < minimum) {
            throw new IllegalArgumentException(name + " must be at least " + minimum + ", but was " + value);
        }
    }
}
