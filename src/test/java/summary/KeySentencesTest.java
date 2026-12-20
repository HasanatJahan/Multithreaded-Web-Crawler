package summary;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class KeySentencesTest {
    private static final String OPENING = "Bees pollinate most of the crops that people eat every day.";
    private static final String ON_TOPIC = "Without bees, farmers would lose crops because few insects pollinate as well.";
    private static final String OFF_TOPIC = "Yesterday somebody parked a rusty bicycle beside our quiet old library.";

    @Test
    void prefersSentencesAboutTheMainTopic() {
        String alsoOnTopic = "Some farmers even rent bees, since no other insects work as hard.";

        List<String> selected = KeySentences.select(List.of(OPENING, OFF_TOPIC, ON_TOPIC, alsoOnTopic), 2);

        assertEquals(2, selected.size());
        assertFalse(selected.contains(OFF_TOPIC), selected.toString());
    }

    @Test
    void keepsTheOriginalOrder() {
        List<String> sentences = List.of(OFF_TOPIC, ON_TOPIC, OPENING);

        assertEquals(sentences, KeySentences.select(sentences, 3));
    }

    @Test
    void doesNotPickTheSameContentTwice() {
        String repetition = "Bees pollinate most crops that people eat every single day.";
        String newAspect = "Pesticides and shrinking meadows threaten wild bees across Europe.";

        assertEquals(List.of(OPENING, newAspect),
                KeySentences.select(List.of(OPENING, repetition, newAspect), 2));
    }

    @Test
    void avoidsSentencesThatDependOnThePreviousOne() {
        String dependent = "They pollinate crops, and crops need bees to pollinate them well.";
        String independent = "Honey bees pollinate crops, and crops need bees to pollinate them well.";

        assertEquals(List.of(OPENING, independent),
                KeySentences.select(List.of(OPENING, dependent, independent), 2));
    }

    @Test
    void ignoresWhatIsNotAReadableStatement() {
        String question = "Why do bees pollinate so many of the crops that people eat?";
        String tooShort = "Bees pollinate crops.";
        String fragment = "Bees, crops, farmers, meadows, pesticides, honey and more";
        String tooLong = "Bees pollinate crops" + " and more crops".repeat(40) + ".";

        assertEquals(List.of(OPENING),
                KeySentences.select(List.of(question, tooShort, fragment, tooLong, OPENING), 3));
    }

    @Test
    void returnsRepeatedSentencesOnce() {
        assertEquals(List.of(OPENING), KeySentences.select(List.of(OPENING, OPENING), 2));
    }

    @Test
    void returnsNothingForAnEmptyText() {
        assertEquals(List.of(), KeySentences.select(List.of(), 3));
    }
}
