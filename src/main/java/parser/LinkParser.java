package parser;

import Utility.UrlNormalizer;
import org.jsoup.Jsoup;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extracts the links of an HTML page.
 */
public final class LinkParser {

    private LinkParser() {
    }

    /**
     * @param html    page content
     * @param pageUrl URL the page was fetched from, used to resolve relative links
     * @return distinct, normalized http(s) links in document order
     */
    public static Set<URI> extractLinks(String html, URI pageUrl) {
        return Jsoup.parse(html, pageUrl.toString())
                .select("a[href]")
                .stream()
                .map(link -> UrlNormalizer.normalize(link.absUrl("href")))
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
