package crawler;

import summary.TextFingerprint;

import java.net.URI;
import java.util.List;
import java.util.Set;

/**
 * What a crawled page contains, as far as a content audit needs it.
 *
 * @param title        page title, or an empty string if it has none
 * @param keySentences most representative sentences in document order, empty if the page has no prose
 * @param wordCount    words in the page's main text, without menus and footers
 * @param siteLinks    links to pages on the crawled site, whether or not they were crawled
 * @param fingerprint  for comparing the main text with that of other pages
 */
public record PageContent(String title, List<String> keySentences, int wordCount, Set<URI> siteLinks,
                          TextFingerprint fingerprint) {

    /** For URLs that did not lead to a page. */
    public static final PageContent NONE = new PageContent("", List.of(), 0, Set.of(), TextFingerprint.EMPTY);
}
