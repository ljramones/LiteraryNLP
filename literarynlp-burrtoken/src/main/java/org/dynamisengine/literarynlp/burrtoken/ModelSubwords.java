package org.dynamisengine.literarynlp.burrtoken;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A text's model tokens with their exact locations.
 *
 * @param tokenizerId identity of the tokenizer
 * @param text        the encoded text
 * @param subwords    the tokens in order; their byte spans tile the text's UTF-8 without gaps or overlaps
 */
public record ModelSubwords(String tokenizerId, String text, List<ModelSubword> subwords) {
    /** Copies the list. */
    public ModelSubwords {
        Objects.requireNonNull(tokenizerId, "tokenizerId");
        Objects.requireNonNull(text, "text");
        subwords = List.copyOf(subwords);
    }

    /** Number of model tokens. */
    public int count() {
        return subwords.size();
    }

    /** The token ids in order. */
    public int[] ids() {
        return subwords.stream().mapToInt(ModelSubword::tokenId).toArray();
    }

    /**
     * The subwords whose UTF-16 span overlaps {@code [start, end)}, for example a LiteraryNLP linguistic token. An
     * empty range overlaps nothing.
     */
    public List<ModelSubword> overlapping(int start, int end) {
        if (start < 0 || end < start || end > text.length()) {
            throw new IndexOutOfBoundsException("range [" + start + "," + end + ") outside the text");
        }
        List<ModelSubword> out = new ArrayList<>();
        for (ModelSubword s : subwords) {
            if (s.start() < end && start < s.end()) {
                out.add(s);
            }
        }
        return out;
    }
}
