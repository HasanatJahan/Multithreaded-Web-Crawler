package summary;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Splits text into words. Shared, so that every measure of a text counts words the same way.
 */
public final class Words {
    // Two simple patterns, as one pattern repeating a choice between them recurses once per
    // character and overflows the stack on long runs of symbols.
    private static final Pattern CONTRACTION_ENDING = Pattern.compile("['’]\\p{L}{1,2}\\b");
    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private Words() {
    }

    /** @return the words of the text in lower case and in order, with "it's" counted as "it" */
    public static List<String> of(String text) {
        String withoutContractionEndings = CONTRACTION_ENDING.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ");
        return NOT_A_WORD.splitAsStream(withoutContractionEndings).filter(word -> !word.isEmpty()).toList();
    }
}
