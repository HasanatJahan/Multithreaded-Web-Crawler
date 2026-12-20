package parser;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Extracts the sentences of a page's main text, leaving out menus, footers and other page furniture.
 */
final class TextParser {
    private static final String PARAGRAPHS = "p";
    private static final String PAGE_FURNITURE =
            "nav, header, footer, aside, form, figure, [role=navigation], [aria-hidden=true], [hidden]";
    // A superscript with a link is a footnote marker such as "[1]", unlike the 2 in "x²".
    private static final String FOOTNOTE_MARKERS = "sup:has(a)";
    private static final double MAX_LINK_SHARE = 0.5;
    private static final int MIN_TEXT_BLOCK_LENGTH = 80;

    // BreakIterator ends a sentence after these, although they rarely end one.
    private static final Pattern ENDS_WITH_ABBREVIATION = Pattern.compile(
            "(^|.*[\\s(])(\\p{Lu}|Mr|Mrs|Ms|Dr|Prof|St|Jr|Sr|vs|No|Inc|Ltd|Co|etc|e\\.g|i\\.e|U\\.S|U\\.K)\\.\\s*$",
            Pattern.DOTALL);

    private TextParser() {
    }

    static List<String> extractSentences(Document document) {
        List<String> sentences = sentencesOf(document.select(PARAGRAPHS));
        // Some pages, often older ones, put their text straight into a div or a table cell.
        return sentences.isEmpty() ? sentencesOf(textBlocks(document)) : sentences;
    }

    private static List<Element> textBlocks(Document document) {
        return document.body().getAllElements().stream()
                .filter(element -> element.ownText().length() >= MIN_TEXT_BLOCK_LENGTH)
                .toList();
    }

    private static List<String> sentencesOf(List<Element> paragraphs) {
        return paragraphs.stream()
                .filter(paragraph -> paragraph.closest(PAGE_FURNITURE) == null)
                .filter(paragraph -> !isMostlyLinks(paragraph))
                .map(TextParser::textWithoutFootnotes)
                .flatMap(text -> splitIntoSentences(text).stream())
                .filter(sentence -> !sentence.isEmpty())
                .toList();
    }

    private static boolean isMostlyLinks(Element paragraph) {
        return paragraph.select("a").text().length() > paragraph.text().length() * MAX_LINK_SHARE;
    }

    private static String textWithoutFootnotes(Element paragraph) {
        Element copy = paragraph.clone();
        copy.select(FOOTNOTE_MARKERS).remove();
        return copy.text();
    }

    private static List<String> splitIntoSentences(String text) {
        List<String> sentences = new ArrayList<>();
        BreakIterator boundaries = BreakIterator.getSentenceInstance(Locale.ENGLISH);
        boundaries.setText(text);
        int start = boundaries.first();
        for (int end = boundaries.next(); end != BreakIterator.DONE; end = boundaries.next()) {
            String sentence = text.substring(start, end);
            boolean isLast = end == text.length();
            if (isLast || !ENDS_WITH_ABBREVIATION.matcher(sentence).matches()) {
                sentences.add(sentence.strip());
                start = end;
            }
        }
        return sentences;
    }
}
