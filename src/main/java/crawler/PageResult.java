package crawler;

import storage.CrawlTarget;

/**
 * Outcome of visiting one URL.
 *
 * @param detail human-readable explanation, e.g. the number of links or the reason of a failure
 */
public record PageResult(CrawlTarget target, Status status, String detail) {

    public enum Status {
        CRAWLED, REDIRECTED, SKIPPED, FAILED
    }
}
