package summary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Picks the sentences that best represent a text, word for word and without any AI.
 *
 * <p>This is a variant of the SumBasic algorithm: a sentence is as important as its words are frequent
 * in the text. After each pick, the words it used count for less, so the next pick covers something new.
 */
public final class KeySentences {
    // Questions are left out, because they rarely make sense without their answer.
    private static final Pattern ENDS_LIKE_A_STATEMENT = Pattern.compile(".*[.!][\"'”’)]*$", Pattern.DOTALL);
    private static final int MIN_WORDS = 6;
    private static final int MAX_LENGTH = 400;
    // Without this, a short sentence wins as soon as it contains one or two frequent words.
    private static final int MIN_SCORED_WORDS = 10;
    // A word used only once says little about the topic, but in a short text many words are.
    private static final double SINGLE_USE_WEIGHT = 0.25;
    private static final double ALREADY_COVERED_FACTOR = 0.1;

    // Sentences that open like this usually refer to one the reader does not see.
    private static final Set<String> DEPENDENT_OPENINGS = Set.of(
            "he", "she", "it", "they", "his", "her", "its", "their", "this", "these", "that", "those",
            "such", "but", "and", "or", "so", "also", "however", "therefore", "thus", "then", "instead");
    private static final double DEPENDENT_OPENING_FACTOR = 0.5;
    // Pages tend to say what they are about at the start.
    private static final double FIRST_SENTENCE_FACTOR = 2.0;

    // Frequent in any English text, so they say nothing about this one.
    private static final Set<String> STOP_WORDS = Set.of(("a about above after again against all also am an and any "
            + "are as at be because been before being below between both but by can could did do does doing down "
            + "during each few for from further had has have having he her here hers him his how i if in into is it "
            + "its just may me might more most must my no nor not now of off on once one only or other our out over "
            + "own s same she should so some such t than that the their them then there these they this those "
            + "through to too under until up us very was we were what when where which while who whom why will with "
            + "would you your don doesn didn isn aren wasn weren won wouldn couldn shouldn hasn haven").split(" "));

    private KeySentences() {
    }

    /** @return at most {@code count} of the given sentences, in their original order */
    public static List<String> select(List<String> sentences, int count) {
        List<Candidate> candidates = candidates(sentences);
        Map<String, Double> wordWeights = wordWeights(candidates);

        List<Candidate> selected = new ArrayList<>();
        while (selected.size() < count && !candidates.isEmpty()) {
            Candidate best = candidates.stream()
                    .max(Comparator.comparingDouble(candidate -> candidate.score(wordWeights)))
                    .orElseThrow();
            selected.add(best);
            candidates.remove(best);
            best.words().stream().distinct()
                    .forEach(word -> wordWeights.computeIfPresent(word, (key, weight) -> weight * ALREADY_COVERED_FACTOR));
        }
        return selected.stream()
                .sorted(Comparator.comparingInt(Candidate::position))
                .map(Candidate::text)
                .toList();
    }

    private static List<Candidate> candidates(List<String> sentences) {
        List<String> readable = sentences.stream().distinct().filter(KeySentences::isReadable).toList();
        return new ArrayList<>(IntStream.range(0, readable.size())
                .mapToObj(position -> Candidate.of(readable.get(position), position))
                .filter(candidate -> !candidate.words().isEmpty())
                .toList());
    }

    private static boolean isReadable(String sentence) {
        return sentence.length() <= MAX_LENGTH
                && Words.of(sentence).size() >= MIN_WORDS
                && ENDS_LIKE_A_STATEMENT.matcher(sentence).matches();
    }

    private static Map<String, Double> wordWeights(List<Candidate> candidates) {
        Map<String, Double> weights = new HashMap<>();
        candidates.stream()
                .flatMap(candidate -> candidate.words().stream())
                .forEach(word -> weights.merge(word, 1.0, Double::sum));
        weights.replaceAll((word, uses) -> uses == 1 ? SINGLE_USE_WEIGHT : uses);
        return weights;
    }

    /** @param words the sentence's words without stop words */
    private record Candidate(String text, int position, boolean hasDependentOpening, List<String> words) {

        static Candidate of(String text, int position) {
            List<String> words = Words.of(text);
            return new Candidate(text, position, DEPENDENT_OPENINGS.contains(words.get(0)),
                    words.stream().filter(word -> !STOP_WORDS.contains(word)).toList());
        }

        double score(Map<String, Double> wordWeights) {
            double totalWeight = words.stream().mapToDouble(wordWeights::get).sum();
            return totalWeight / Math.max(words.size(), MIN_SCORED_WORDS)
                    * (position == 0 ? FIRST_SENTENCE_FACTOR : 1)
                    * (hasDependentOpening ? DEPENDENT_OPENING_FACTOR : 1);
        }
    }
}
