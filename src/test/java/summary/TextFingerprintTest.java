package summary;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextFingerprintTest {
    private static final String TEXT = "The crawler visits every page on the site and records what each page "
            + "says, which links it has and how many words of real text it contains, so that problems stand out.";

    @Test
    void ratesTheSameTextAsIdentical() {
        assertEquals(1.0, fingerprint(TEXT).similarity(fingerprint(TEXT.toUpperCase())));
    }

    @Test
    void ratesASmallEditAsVerySimilar() {
        String edited = TEXT.replace("problems stand out", "problems become obvious");

        assertTrue(fingerprint(TEXT).similarity(fingerprint(edited)) > 0.8);
    }

    @Test
    void ratesUnrelatedTextsAsDifferent() {
        String other = "Bees pollinate most of the crops that people eat, and farmers rent hives in spring.";

        assertEquals(0.0, fingerprint(TEXT).similarity(fingerprint(other)));
    }

    @Test
    void ratesTheSameWordsInAnotherOrderAsDifferent() {
        List<String> reversed = new ArrayList<>(Words.of(TEXT));
        Collections.reverse(reversed);

        assertEquals(0.0, fingerprint(TEXT).similarity(TextFingerprint.of(reversed)));
    }

    @Test
    void cannotCompareTextsShorterThanAWordSequence() {
        assertEquals(0.0, fingerprint("Too short").similarity(fingerprint("Too short")));
        assertEquals(0.0, TextFingerprint.EMPTY.similarity(fingerprint(TEXT)));
    }

    private static TextFingerprint fingerprint(String text) {
        return TextFingerprint.of(Words.of(text));
    }
}
