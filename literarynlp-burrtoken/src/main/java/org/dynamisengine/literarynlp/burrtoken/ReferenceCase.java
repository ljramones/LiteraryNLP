package org.dynamisengine.literarynlp.burrtoken;

import java.util.List;
import java.util.Objects;

/**
 * One reference tokenization: an input text and the token ids it must produce, with no BOS and no special-token
 * parsing.
 *
 * @param index       zero-based position in the reference file
 * @param text        the input text, exactly as stored
 * @param expectedIds the reference token ids
 */
public record ReferenceCase(int index, String text, List<Integer> expectedIds) {
    /** Copies the ids. */
    public ReferenceCase {
        Objects.requireNonNull(text, "text");
        expectedIds = List.copyOf(expectedIds);
    }

    /** The expected ids as a fresh array. */
    public int[] expectedArray() {
        return expectedIds.stream().mapToInt(Integer::intValue).toArray();
    }
}
