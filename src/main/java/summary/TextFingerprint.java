package summary;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Compares texts by the word sequences they share, to find pages with largely the same content.
 */
public final class TextFingerprint {
    public static final TextFingerprint EMPTY = new TextFingerprint(new int[0]);

    // Five words in a row are specific to a text, yet few enough that small edits leave most intact.
    private static final int SEQUENCE_LENGTH = 5;

    /** Sorted and distinct, so two fingerprints can be compared in one pass. */
    private final int[] sequenceHashes;

    private TextFingerprint(int[] sequenceHashes) {
        this.sequenceHashes = sequenceHashes;
    }

    public static TextFingerprint of(List<String> words) {
        return new TextFingerprint(IntStream.rangeClosed(0, words.size() - SEQUENCE_LENGTH)
                .map(start -> String.join(" ", words.subList(start, start + SEQUENCE_LENGTH)).hashCode())
                .sorted()
                .distinct()
                .toArray());
    }

    /**
     * @return share of word sequences in common (the Jaccard index), from 0 for nothing in common to
     * 1 for the same text. 0 if either text is too short to compare.
     */
    public double similarity(TextFingerprint other) {
        int[] ours = sequenceHashes;
        int[] theirs = other.sequenceHashes;
        if (ours.length == 0 || theirs.length == 0) {
            return 0;
        }
        int shared = 0;
        for (int i = 0, j = 0; i < ours.length && j < theirs.length; ) {
            if (ours[i] == theirs[j]) {
                shared++;
                i++;
                j++;
            } else if (ours[i] < theirs[j]) {
                i++;
            } else {
                j++;
            }
        }
        return (double) shared / (ours.length + theirs.length - shared);
    }
}
