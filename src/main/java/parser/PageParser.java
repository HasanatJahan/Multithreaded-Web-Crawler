package parser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.net.URI;

/**
 * Turns HTML into a {@link ParsedPage}.
 */
public final class PageParser {

    private PageParser() {
    }

    /** @param pageUrl URL the page was fetched from, used to resolve relative links */
    public static ParsedPage parse(String html, URI pageUrl) {
        Document document = Jsoup.parse(html, pageUrl.toString());
        return new ParsedPage(
                document.title(), LinkParser.extractLinks(document), TextParser.extractSentences(document));
    }
}
