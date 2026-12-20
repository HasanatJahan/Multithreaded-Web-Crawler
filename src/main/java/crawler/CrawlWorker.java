package crawler;

import Utility.Message;
import network.FetchResult;
import network.PageFetcher;
import parser.PageParser;
import parser.ParsedPage;
import storage.CrawlTarget;
import storage.SharedUrlChannel;
import summary.KeySentences;
import summary.TextFingerprint;
import summary.Words;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Visits URLs from the shared channel, and feeds the links it finds back, until the crawl is
 * finished. Returns the results of the pages this worker visited.
 */
final class CrawlWorker implements Callable<List<PageResult>> {
    private static final int KEY_SENTENCES_PER_PAGE = 3;
    private static final int BYTES_PER_MEGABYTE = 1024 * 1024;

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
                Visit visit = visit(next.get());
                results.add(visit.result());
                // Report first, so that a page is never reported after the pages found through it.
                onPageVisited.accept(visit.result());
                visit.found().stream().filter(scope::includes).forEach(channel::offer);
            } finally {
                // Must run even on unexpected exceptions, or the other workers would wait forever.
                channel.markDone();
            }
        }
        return results;
    }

    /** @param found targets the page led to, whether or not they are in scope */
    private record Visit(PageResult result, List<CrawlTarget> found) {

        static Visit deadEnd(CrawlTarget target, PageResult.Status status, String detail) {
            return new Visit(PageResult.withoutPage(target, status, detail), List.of());
        }
    }

    private Visit visit(CrawlTarget target) throws InterruptedException {
        FetchResult response;
        try {
            response = fetcher.fetch(target.url());
        } catch (IOException e) {
            return Visit.deadEnd(target, PageResult.Status.FAILED, describe(e));
        }

        if (response instanceof FetchResult.Html page) {
            return processPage(target, page);
        }
        if (response instanceof FetchResult.Redirect redirect) {
            return processRedirect(target, redirect.location());
        }
        if (response instanceof FetchResult.NotHtml other) {
            return Visit.deadEnd(target, PageResult.Status.SKIPPED, other.contentType());
        }
        if (response instanceof FetchResult.TooLarge tooLarge) {
            return Visit.deadEnd(target, PageResult.Status.SKIPPED,
                    Message.DETAIL_TOO_LARGE.format(tooLarge.limitBytes() / BYTES_PER_MEGABYTE));
        }
        if (response instanceof FetchResult.HttpError error) {
            return Visit.deadEnd(target, PageResult.Status.FAILED, Message.DETAIL_HTTP_STATUS.format(error.statusCode()));
        }
        throw new IllegalStateException("Unhandled fetch result: " + response);
    }

    private Visit processPage(CrawlTarget target, FetchResult.Html response) {
        ParsedPage page = PageParser.parse(response.body(), target.url());
        List<String> words = Words.of(String.join(" ", page.sentences()));
        PageContent content = new PageContent(
                page.title(),
                KeySentences.select(page.sentences(), KEY_SENTENCES_PER_PAGE),
                words.size(),
                page.links().stream().filter(scope::isOnSite).collect(Collectors.toUnmodifiableSet()),
                TextFingerprint.of(words));
        return new Visit(
                new PageResult(target, PageResult.Status.CRAWLED, Message.DETAIL_LINKS.format(page.links().size()), content),
                page.links().stream().map(link -> new CrawlTarget(link, target.depth() + 1)).toList());
    }

    private Visit processRedirect(CrawlTarget target, URI location) {
        // Only the start URL and its own redirects have depth 0, so nothing else is in progress.
        if (target.depth() == 0) {
            scope.followStartRedirect(location);
        }
        return new Visit(
                PageResult.withoutPage(target, PageResult.Status.REDIRECTED, Message.DETAIL_REDIRECT.format(location)),
                List.of(new CrawlTarget(location, target.depth())));
    }

    private static String describe(IOException e) {
        String type = e.getClass().getSimpleName();
        return e.getMessage() == null ? type : type + ": " + e.getMessage();
    }
}
