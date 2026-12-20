package crawler;

import network.PageFetcher;
import storage.CrawlTarget;
import storage.SharedUrlChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
        CompletionService<List<PageResult>> workers = new ExecutorCompletionService<>(threadPool);
        try {
            // CrawlWorker keeps its state local to call(), so all threads can share one instance.
            for (int i = 0; i < config.threads(); i++) {
                workers.submit(worker);
            }
            // Taking workers as they finish, not in order, notices a failure while the others still run.
            List<PageResult> results = new ArrayList<>();
            for (int i = 0; i < config.threads(); i++) {
                results.addAll(workers.take().get());
            }
            return results;
        } catch (ExecutionException e) {
            throw new IllegalStateException("A crawl worker failed unexpectedly", e.getCause());
        } finally {
            // Stops the other workers after a failure. No effect once all of them have finished.
            threadPool.shutdownNow();
        }
    }
}
