package summary;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WordsTest {

    @Test
    void splitsIntoLowerCaseWordsWithoutContractionEndings() {
        assertEquals(List.of("it", "bob", "2nd", "café", "don"), Words.of("It's Bob’s 2nd café! Don't"));
    }

    @Test
    void handlesLongRunsOfSymbols() {
        assertEquals(List.of("before", "after"), Words.of("Before " + "-".repeat(100_000) + " after"));
        assertEquals(List.of("smile"), Words.of("😀".repeat(50_000) + " smile"));
    }
}
