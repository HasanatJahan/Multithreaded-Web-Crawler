package parser;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LinkParserTest {
    private static final URI PAGE_URL = URI.create("https://example.com/wiki/page");

    @Test
    void resolvesRelativeLinks() {
        assertLinks("<a href='/wiki/Sal_Khan'>x</a> <a href='other'>x</a> <a href='?p=2'>x</a>",
                "https://example.com/wiki/Sal_Khan",
                "https://example.com/wiki/other",
                "https://example.com/wiki/page?p=2");
    }

    @Test
    void honoursTheBaseElement() {
        assertLinks("<head><base href='https://example.com/docs/'></head><a href='intro'>x</a>",
                "https://example.com/docs/intro");
    }

    @Test
    void returnsEachPageOnce() {
        assertLinks("<a href='/a'>x</a> <a href='/a#history'>x</a> <a href='https://EXAMPLE.com/a'>x</a>",
                "https://example.com/a");
    }

    @Test
    void ignoresUrlsThatAreNotHttpLinks() {
        assertLinks("""
                <img src="https://example.com/logo.png">
                <script>var api = "https://example.com/api";</script>
                https://example.com/plain-text
                <!-- <a href="https://example.com/comment">x</a> -->
                <a href="mailto:someone@example.com">x</a>
                <a href="javascript:void(0)">x</a>
                <a name="anchor">x</a>
                """);
    }

    @Test
    void toleratesMalformedHtmlAndUrls() {
        assertLinks("<div><a href='http://[broken'>x<a href=/ok>x</div></span>", "https://example.com/ok");
    }

    @Test
    void findsNothingInAnEmptyPage() {
        assertLinks("");
    }

    private static void assertLinks(String html, String... expected) {
        assertEquals(List.of(expected),
                PageParser.parse(html, PAGE_URL).links().stream().map(URI::toString).toList());
    }
}
