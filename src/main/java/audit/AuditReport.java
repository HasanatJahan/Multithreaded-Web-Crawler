package audit;

import java.net.URI;
import java.util.List;

/**
 * Content problems found on a crawled site. Every list is sorted, most important first.
 *
 * @param pagesCrawled               number of HTML pages the audit is based on
 * @param thinPageWords              pages with fewer words of main text count as thin
 * @param duplicateSimilarityPercent pages with at least this share of text in common count as duplicates
 * @param duplicateContent           groups of pages with largely the same text, each sorted by URL
 */
public record AuditReport(
        int pagesCrawled,
        int thinPageWords,
        int duplicateSimilarityPercent,
        List<BrokenLink> brokenLinks,
        List<ThinPage> thinPages,
        List<List<URI>> duplicateContent,
        List<URI> missingTitles,
        List<SharedTitle> sharedTitles) {

    /** @param linkedFrom crawled pages that link to the URL, empty for the start URL */
    public record BrokenLink(URI url, String reason, List<URI> linkedFrom) {
    }

    public record ThinPage(URI url, int wordCount) {
    }

    public record SharedTitle(String title, List<URI> urls) {
    }
}
