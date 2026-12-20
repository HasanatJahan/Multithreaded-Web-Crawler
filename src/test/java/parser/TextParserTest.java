package parser;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextParserTest {

    @Test
    void splitsParagraphsIntoSentences() {
        assertSentences("<p>One is here. Is two here? Three\n  <b>is</b> here!</p><p>No full stop</p>",
                "One is here.", "Is two here?", "Three is here!", "No full stop");
    }

    @Test
    void doesNotSplitAfterAbbreviations() {
        assertSentences("<p>Dr. Ada B. Smith moved to the U.S. Navy in 1950. She left later.</p>",
                "Dr. Ada B. Smith moved to the U.S. Navy in 1950.", "She left later.");
    }

    @Test
    void leavesOutPageFurniture() {
        assertSentences("""
                <header><p>Welcome back.</p></header>
                <nav><p>Choose a page.</p></nav>
                <main><p>The real text.</p><aside><p>Related offers.</p></aside></main>
                <form><p>Enter your name.</p></form>
                <p hidden>Not visible.</p>
                <footer><p>All rights reserved.</p></footer>
                """, "The real text.");
    }

    @Test
    void leavesOutParagraphsThatAreMostlyLinks() {
        assertSentences("<p><a href='/a'>Previous chapter.</a> <a href='/b'>Next.</a></p><p>See <a href='/c'>this</a> for more.</p>",
                "See this for more.");
    }

    @Test
    void removesFootnoteMarkersButKeepsOtherSuperscripts() {
        assertSentences("<p>Energy is mc<sup>2</sup>.<sup><a href='#1'>[1]</a></sup></p>", "Energy is mc2.");
    }

    @Test
    void readsTextOutsideOfParagraphsIfThereAreNone() {
        String text = "This old page puts all of its text straight into a table cell without any paragraph.";

        assertSentences("<table><tr><td>Menu</td><td>" + text + "<br><br>It goes on.</td></tr></table>",
                text, "It goes on.");
    }

    @Test
    void readsEachTextBlockOnceAndWithoutPageFurniture() {
        String intro = "This introduction sits straight in the body and is long enough to count as text.";
        String cell = "This table cell holds the main text of the old page and is long enough as well.";

        assertSentences("<body>" + intro + "<table><tr><td><nav>Home About Contact</nav></td><td>" + cell
                + "</td></tr></table></body>", intro, cell);
    }

    @Test
    void findsNothingInAnEmptyPage() {
        assertSentences("");
    }

    private static void assertSentences(String html, String... expected) {
        assertEquals(List.of(expected), PageParser.parse(html, URI.create("https://example.com/")).sentences());
    }
}
