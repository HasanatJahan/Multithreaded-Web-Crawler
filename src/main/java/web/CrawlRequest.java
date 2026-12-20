package web;

import Utility.Message;
import Utility.UrlNormalizer;
import audit.ContentAudit;
import crawler.CrawlConfig;

/**
 * Body of a crawl request. Fields are null if the client left them out.
 */
record CrawlRequest(String url, Integer maxPages, Integer maxDepth) {

    /** @throws IllegalArgumentException with a message for the user if a value is missing or invalid */
    CrawlConfig toConfig() {
        if (url == null || maxPages == null || maxDepth == null) {
            throw new IllegalArgumentException(Message.CRAWL_FIELDS_REQUIRED.format());
        }
        if (maxPages > ContentAudit.MAX_PAGES) {
            throw new IllegalArgumentException(
                    Message.TOO_LARGE.format(Message.SETTING_MAX_PAGES.format(), ContentAudit.MAX_PAGES, maxPages));
        }
        return new CrawlConfig(
                UrlNormalizer.normalize(url)
                        .orElseThrow(() -> new IllegalArgumentException(Message.INVALID_URL.format(url))),
                CrawlConfig.DEFAULT_THREADS, maxPages, maxDepth, CrawlConfig.DEFAULT_REQUEST_DELAY);
    }
}
