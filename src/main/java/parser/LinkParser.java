package parser;

import Utility.UrlNormalizer;
import org.jsoup.nodes.Document;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extracts the links of an HTML page.
 */
final class LinkParser {

    private LinkParser() {
    }

    /** @return distinct, normalized http(s) links in document order */
    static Set<URI> extractLinks(Document document) {
        return document.select("a[href]")
                .stream()
                .map(link -> UrlNormalizer.normalize(link.absUrl("href")))
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
