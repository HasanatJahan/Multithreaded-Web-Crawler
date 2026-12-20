package app;

import Utility.UrlNormalizer;
import crawler.CrawlConfig;

import java.net.URI;
import java.time.Duration;

/**
 * Translates command line arguments into a crawl configuration.
 */
final class CommandLine {
    private static final int DEFAULT_THREADS = 4;
    private static final int DEFAULT_MAX_PAGES = 50;
    private static final int DEFAULT_MAX_DEPTH = 2;
    private static final int DEFAULT_DELAY_MS = 200;

    static final String USAGE = """
            Usage: <start-url> [options]
              --threads N     concurrent workers (default %d)
              --max-pages N   maximum URLs to request (default %d)
              --max-depth N   maximum links to follow from the start URL (default %d)
              --delay-ms N    minimum delay between requests in milliseconds (default %d)
            """.formatted(DEFAULT_THREADS, DEFAULT_MAX_PAGES, DEFAULT_MAX_DEPTH, DEFAULT_DELAY_MS);

    private CommandLine() {
    }

    /** @throws IllegalArgumentException with a message for the user if the arguments are invalid */
    static CrawlConfig parse(String[] args) {
        if (args.length == 0) {
            throw new IllegalArgumentException("Missing start URL");
        }
        URI startUrl = UrlNormalizer.normalize(args[0])
                .orElseThrow(() -> new IllegalArgumentException("Not a valid http(s) URL: " + args[0]));

        int threads = DEFAULT_THREADS;
        int maxPages = DEFAULT_MAX_PAGES;
        int maxDepth = DEFAULT_MAX_DEPTH;
        int delayMs = DEFAULT_DELAY_MS;
        for (int i = 1; i < args.length; i += 2) {
            switch (args[i]) {
                case "--threads" -> threads = intValue(args, i);
                case "--max-pages" -> maxPages = intValue(args, i);
                case "--max-depth" -> maxDepth = intValue(args, i);
                case "--delay-ms" -> delayMs = intValue(args, i);
                default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
            }
        }
        return new CrawlConfig(startUrl, threads, maxPages, maxDepth, Duration.ofMillis(delayMs));
    }

    private static int intValue(String[] args, int optionIndex) {
        String option = args[optionIndex];
        if (optionIndex + 1 == args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        String value = args[optionIndex + 1];
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a whole number for " + option + ": " + value, e);
        }
    }
}
