package web;

import audit.AuditReport;
import crawler.PageResult;

import java.net.URI;
import java.util.List;

/**
 * One line of the response to a crawl request. Field names are the contract with app.js, which tells
 * the messages apart by their first field.
 */
sealed interface CrawlMessage {

    /** The first line. The ID lets the client stop the crawl. */
    record Started(String crawlId) implements CrawlMessage {
    }

    record PageVisited(URI url, PageResult.Status status, String detail, String title, int wordCount,
                       List<String> keySentences) implements CrawlMessage {

        static PageVisited of(PageResult result) {
            return new PageVisited(result.target().url(), result.status(), result.detail(),
                    result.content().title(), result.content().wordCount(), result.content().keySentences());
        }
    }

    /** The last line, also when the crawl was stopped. If it is missing, the crawl failed. */
    record Finished(AuditReport report) implements CrawlMessage {
    }
}
