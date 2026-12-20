package app;

import Utility.UrlNormalizer;
import crawler.CrawlConfig;

import java.net.URI;
import java.time.Duration;

/**
 * Translates command line arguments into a command for {@link Main}.
 */
final class CommandLine {
    private static final String SERVE = "serve";
    private static final int DEFAULT_PORT = 8080;
    private static final int MAX_PORT = 65_535;
    private static final int DEFAULT_MAX_PAGES = 50;
    private static final int DEFAULT_MAX_DEPTH = 2;

    static final String USAGE = """
            Usage: <start-url> [options]   crawl a site and print each URL
              --threads N     concurrent workers (default %d)
              --max-pages N   maximum URLs to request (default %d)
              --max-depth N   maximum links to follow from the start URL (default %d)
              --delay-ms N    minimum delay between requests in milliseconds (default %d)

            Usage: serve [options]         start the web interface on this computer
              --port N        port to listen on (default %d)
            """.formatted(CrawlConfig.DEFAULT_THREADS, DEFAULT_MAX_PAGES, DEFAULT_MAX_DEPTH,
            CrawlConfig.DEFAULT_REQUEST_DELAY.toMillis(), DEFAULT_PORT);

    sealed interface Command {
    }

    record Crawl(CrawlConfig config) implements Command {
    }

    record Serve(int port) implements Command {
    }

    private CommandLine() {
    }

    /** @throws IllegalArgumentException with a message for the user if the arguments are invalid */
    static Command parse(String[] args) {
        if (args.length == 0) {
            throw new IllegalArgumentException("Missing start URL");
        }
        return args[0].equals(SERVE) ? parseServe(args) : parseCrawl(args);
    }

    private static Serve parseServe(String[] args) {
        int port = DEFAULT_PORT;
        for (int i = 1; i < args.length; i += 2) {
            switch (args[i]) {
                case "--port" -> port = intValue(args, i);
                default -> throw unknownOption(args[i]);
            }
        }
        if (port < 1 || port > MAX_PORT) {
            throw new IllegalArgumentException("port must be between 1 and " + MAX_PORT + ", but was " + port);
        }
        return new Serve(port);
    }

    private static Crawl parseCrawl(String[] args) {
        URI startUrl = UrlNormalizer.normalize(args[0])
                .orElseThrow(() -> new IllegalArgumentException("Not a valid http(s) URL: " + args[0]));

        int threads = CrawlConfig.DEFAULT_THREADS;
        int maxPages = DEFAULT_MAX_PAGES;
        int maxDepth = DEFAULT_MAX_DEPTH;
        Duration delay = CrawlConfig.DEFAULT_REQUEST_DELAY;
        for (int i = 1; i < args.length; i += 2) {
            switch (args[i]) {
                case "--threads" -> threads = intValue(args, i);
                case "--max-pages" -> maxPages = intValue(args, i);
                case "--max-depth" -> maxDepth = intValue(args, i);
                case "--delay-ms" -> delay = Duration.ofMillis(intValue(args, i));
                default -> throw unknownOption(args[i]);
            }
        }
        return new Crawl(new CrawlConfig(startUrl, threads, maxPages, maxDepth, delay));
    }

    private static IllegalArgumentException unknownOption(String option) {
        return new IllegalArgumentException("Unknown option: " + option);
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
