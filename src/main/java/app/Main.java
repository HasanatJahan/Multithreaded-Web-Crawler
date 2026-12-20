package app;

import crawler.CrawlConfig;
import crawler.CrawlerManager;
import crawler.PageResult;
import network.HttpPageFetcher;
import network.ThrottledPageFetcher;

import java.util.List;

public class Main {
    private static final int EXIT_NOTHING_CRAWLED = 1;
    private static final int EXIT_USAGE = 2;

    public static void main(String[] args) throws InterruptedException {
        CrawlConfig config;
        try {
            config = CommandLine.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.print(CommandLine.USAGE);
            System.exit(EXIT_USAGE);
            return;
        }

        CrawlerManager manager = new CrawlerManager(
                config, new ThrottledPageFetcher(new HttpPageFetcher(), config.requestDelay()));

        long startNanos = System.nanoTime();
        List<PageResult> results = manager.crawl(Main::printResult);
        double seconds = (System.nanoTime() - startNanos) / 1e9;

        printSummary(results, seconds);
        if (count(results, PageResult.Status.CRAWLED) == 0) {
            System.exit(EXIT_NOTHING_CRAWLED);
        }
    }

    private static void printResult(PageResult result) {
        System.out.printf("%-10s depth=%d %s (%s)%n",
                result.status(), result.target().depth(), result.target().url(), result.detail());
    }

    private static void printSummary(List<PageResult> results, double seconds) {
        System.out.printf("%nRequested %d URLs in %.1f s%n", results.size(), seconds);
        for (PageResult.Status status : PageResult.Status.values()) {
            System.out.printf("  %-10s %d%n", status, count(results, status));
        }
    }

    private static long count(List<PageResult> results, PageResult.Status status) {
        return results.stream().filter(result -> result.status() == status).count();
    }
}
