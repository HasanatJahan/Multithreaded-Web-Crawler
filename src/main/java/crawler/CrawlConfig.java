package crawler;

import Utility.Message;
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
        requireAtLeast(1, threads, Message.SETTING_THREADS);
        requireAtLeast(1, maxPages, Message.SETTING_MAX_PAGES);
        requireAtLeast(0, maxDepth, Message.SETTING_MAX_DEPTH);
        if (requestDelay.isNegative()) {
            throw new IllegalArgumentException(Message.NEGATIVE_DELAY.format());
        }
    }

    private static void requireAtLeast(int minimum, int value, Message setting) {
        if (value < minimum) {
            throw new IllegalArgumentException(Message.TOO_SMALL.format(setting.format(), minimum, value));
        }
    }
}
