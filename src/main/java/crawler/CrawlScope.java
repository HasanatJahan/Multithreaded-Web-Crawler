package crawler;

import storage.CrawlTarget;

import java.net.URI;

/**
 * Decides which URLs belong to a crawl: those on the start URL's host, within the depth limit.
 */
final class CrawlScope {
    private final int maxDepth;
    private volatile String host;

    CrawlScope(URI startUrl, int maxDepth) {
        this.host = startUrl.getHost();
        this.maxDepth = maxDepth;
    }

    /**
     * Moves the scope to the host the start URL redirects to. Without this, starting at
     * example.com would end right away on sites that live at www.example.com.
     */
    void followStartRedirect(URI location) {
        host = location.getHost();
    }

    boolean includes(CrawlTarget target) {
        return target.depth() <= maxDepth && isOnSite(target.url());
    }

    boolean isOnSite(URI url) {
        return url.getHost().equals(host);
    }
}
