package crawler;

import network.FetchResult;
import network.PageFetcher;
import parser.LinkParser;
import storage.CrawlTarget;
import storage.SharedUrlChannel;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Visits URLs from the shared channel, and feeds the links it finds back, until the crawl is
 * finished. Returns the results of the pages this worker visited.
 */
final class CrawlWorker implements Callable<List<PageResult>> {
    private final SharedUrlChannel channel;
    private final CrawlScope scope;
    private final PageFetcher fetcher;
    private final Consumer<PageResult> onPageVisited;

    CrawlWorker(SharedUrlChannel channel, CrawlScope scope, PageFetcher fetcher,
                Consumer<PageResult> onPageVisited) {
        this.channel = channel;
        this.scope = scope;
        this.fetcher = fetcher;
        this.onPageVisited = onPageVisited;
    }

    @Override
    public List<PageResult> call() throws InterruptedException {
        List<PageResult> results = new ArrayList<>();
        Optional<CrawlTarget> next;
        while ((next = channel.take()).isPresent()) {
            try {
                PageResult result = visit(next.get());
                results.add(result);
                onPageVisited.accept(result);
            } finally {
                // Must run even on unexpected exceptions, or the other workers would wait forever.
                channel.markDone();
            }
        }
        return results;
    }

    private PageResult visit(CrawlTarget target) throws InterruptedException {
        FetchResult response;
        try {
            response = fetcher.fetch(target.url());
        } catch (IOException e) {
            return new PageResult(target, PageResult.Status.FAILED, describe(e));
        }

        if (response instanceof FetchResult.Html page) {
            return followLinks(target, page);
        }
        if (response instanceof FetchResult.Redirect redirect) {
            return followRedirect(target, redirect.location());
        }
        if (response instanceof FetchResult.NotHtml other) {
            return new PageResult(target, PageResult.Status.SKIPPED, other.contentType());
        }
        if (response instanceof FetchResult.HttpError error) {
            return new PageResult(target, PageResult.Status.FAILED, "HTTP " + error.statusCode());
        }
        throw new IllegalStateException("Unhandled fetch result: " + response);
    }

    private PageResult followLinks(CrawlTarget target, FetchResult.Html page) {
        Set<URI> links = LinkParser.extractLinks(page.body(), target.url());
        links.forEach(link -> offerIfInScope(new CrawlTarget(link, target.depth() + 1)));
        return new PageResult(target, PageResult.Status.CRAWLED, links.size() + " links");
    }

    private PageResult followRedirect(CrawlTarget target, URI location) {
        // Only the start URL and its own redirects have depth 0, so nothing else is in progress.
        if (target.depth() == 0) {
            scope.followStartRedirect(location);
        }
        offerIfInScope(new CrawlTarget(location, target.depth()));
        return new PageResult(target, PageResult.Status.REDIRECTED, "to " + location);
    }

    private void offerIfInScope(CrawlTarget target) {
        if (scope.includes(target)) {
            channel.offer(target);
        }
    }

    private static String describe(IOException e) {
        String type = e.getClass().getSimpleName();
        return e.getMessage() == null ? type : type + ": " + e.getMessage();
    }
}
