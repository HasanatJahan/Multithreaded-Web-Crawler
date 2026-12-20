package app;

import Utility.Message;
import crawler.CrawlConfig;
import crawler.CrawlerManager;
import crawler.PageResult;
import network.HttpPageFetcher;
import network.ThrottledPageFetcher;
import web.WebServer;

import java.io.IOException;
import java.util.List;

public class Main {
    private static final int EXIT_FAILURE = 1;
    private static final int EXIT_USAGE = 2;

    public static void main(String[] args) throws InterruptedException {
        CommandLine.Command command;
        try {
            command = CommandLine.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.print(CommandLine.USAGE);
            System.exit(EXIT_USAGE);
            return;
        }

        if (command instanceof CommandLine.Serve serve) {
            serve(serve.port());
        } else if (command instanceof CommandLine.Crawl crawl) {
            crawl(crawl.config());
        }
    }

    private static void serve(int port) {
        try {
            WebServer server = WebServer.start(port, Main::createCrawler);
            System.out.println(Message.SERVER_STARTED.format(server.url()));
        } catch (IOException e) {
            System.err.println(Message.CANNOT_LISTEN.format(port, e.getMessage()));
            System.exit(EXIT_FAILURE);
        }
    }

    private static void crawl(CrawlConfig config) throws InterruptedException {
        long startNanos = System.nanoTime();
        List<PageResult> results = createCrawler(config).crawl(Main::printResult);
        double seconds = (System.nanoTime() - startNanos) / 1e9;

        printSummary(results, seconds);
        if (count(results, PageResult.Status.CRAWLED) == 0) {
            System.exit(EXIT_FAILURE);
        }
    }

    private static CrawlerManager createCrawler(CrawlConfig config) {
        return new CrawlerManager(config, new ThrottledPageFetcher(new HttpPageFetcher(), config.requestDelay()));
    }

    private static void printResult(PageResult result) {
        System.out.printf("%-10s depth=%d %s (%s)%n",
                result.status(), result.target().depth(), result.target().url(), result.detail());
    }

    private static void printSummary(List<PageResult> results, double seconds) {
        System.out.printf("%n%s%n", Message.CRAWL_SUMMARY.format(results.size(), String.format("%.1f", seconds)));
        for (PageResult.Status status : PageResult.Status.values()) {
            System.out.printf("  %-10s %d%n", status, count(results, status));
        }
    }

    private static long count(List<PageResult> results, PageResult.Status status) {
        return results.stream().filter(result -> result.status() == status).count();
    }
}
