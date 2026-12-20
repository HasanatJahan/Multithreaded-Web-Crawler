package crawler;

import network.PageFetcher;
import storage.CrawlTarget;
import storage.SharedUrlChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Runs a crawl: starts the workers, waits until they run out of work, and collects their results.
 */
public final class CrawlerManager {
    private final CrawlConfig config;
    private final PageFetcher fetcher;

    public CrawlerManager(CrawlConfig config, PageFetcher fetcher) {
        this.config = config;
        this.fetcher = fetcher;
    }

    /**
     * Blocks until the crawl is finished.
     *
     * @param onPageVisited called after each page, concurrently from the worker threads
     * @return results of all visited pages, in no particular order
     */
    public List<PageResult> crawl(Consumer<PageResult> onPageVisited) throws InterruptedException {
        SharedUrlChannel channel = new SharedUrlChannel(config.maxPages());
        channel.offer(new CrawlTarget(config.startUrl(), 0));
        CrawlScope scope = new CrawlScope(config.startUrl(), config.maxDepth());
        CrawlWorker worker = new CrawlWorker(channel, scope, fetcher, onPageVisited);

        ExecutorService threadPool = Executors.newFixedThreadPool(config.threads());
        try {
            List<PageResult> results = new ArrayList<>();
            // CrawlWorker keeps its state local to call(), so all threads can share one instance.
            for (Future<List<PageResult>> finished
                    : threadPool.invokeAll(Collections.nCopies(config.threads(), worker))) {
                results.addAll(finished.get());
            }
            return results;
        } catch (ExecutionException e) {
            throw new IllegalStateException("A crawl worker failed unexpectedly", e.getCause());
        } finally {
            threadPool.shutdownNow();
        }
    }
}
