package summary;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Splits text into words. Shared, so that every measure of a text counts words the same way.
 */
public final class Words {
    // Includes the ending of contractions and possessives, so "it's" counts as "it".
    private static final Pattern NOT_A_WORD = Pattern.compile("(['’]\\p{L}{1,2}\\b|[^\\p{L}\\p{N}])+");

    private Words() {
    }

    /** @return the words of the text in lower case and in order */
    public static List<String> of(String text) {
        return NOT_A_WORD.splitAsStream(text.toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
    }
}
