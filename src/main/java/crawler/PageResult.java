package crawler;

import storage.CrawlTarget;

/**
 * Outcome of visiting one URL.
 *
 * @param detail  human-readable explanation, e.g. the number of links or the reason of a failure
 * @param content {@link PageContent#NONE} unless the URL was crawled
 */
public record PageResult(CrawlTarget target, Status status, String detail, PageContent content) {

    public enum Status {
        CRAWLED, REDIRECTED, SKIPPED, FAILED
    }

    static PageResult withoutPage(CrawlTarget target, Status status, String detail) {
        return new PageResult(target, status, detail, PageContent.NONE);
    }
}
