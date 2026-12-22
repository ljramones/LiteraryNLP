package org.dynamisengine.literarynlp.burrtoken;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * The tokenizer metadata of one GGUF file, as stored: no tensor data, nothing normalised or inferred.
 *
 * @param ggufVersion     GGUF format version (2 or 3)
 * @param architecture    {@code general.architecture}, or {@code null} when absent
 * @param name            {@code general.name}, or {@code null} when absent
 * @param model           {@code tokenizer.ggml.model}, such as {@code gpt2} (byte-level BPE), {@code llama}
 *                        (SentencePiece) or {@code bert} (WordPiece)
 * @param pre             {@code tokenizer.ggml.pre}, the pre-tokenizer family such as {@code llama-bpe}, or
 *                        {@code null} when absent
 * @param tokens          {@code tokenizer.ggml.tokens}, in id order
 * @param tokenTypes      {@code tokenizer.ggml.token_type}, in id order; empty when absent
 * @param merges          {@code tokenizer.ggml.merges}, in rank order; empty when absent
 * @param bosTokenId      {@code tokenizer.ggml.bos_token_id}, or -1 when absent
 * @param eosTokenId      {@code tokenizer.ggml.eos_token_id}, or -1 when absent
 * @param flags           every boolean {@code tokenizer.ggml.*} setting, keyed without the {@code tokenizer.ggml.}
 *                        prefix (for example {@code add_bos_token}), in key order
 * @param namedTokenIds   every other integer {@code tokenizer.ggml.*_token_id} key (eot, eom, padding, fim, ...),
 *                        keyed without the prefix, in key order; kept for diagnostics, BurrToken does not take them
 */
public record GgufTokenizerData(int ggufVersion, String architecture, String name, String model, String pre,
                                List<String> tokens, List<Integer> tokenTypes, List<String> merges,
                                int bosTokenId, int eosTokenId, Map<String, Boolean> flags,
                                Map<String, Long> namedTokenIds) {

    /** Requires a model name and a vocabulary; copies every collection. */
    public GgufTokenizerData {
        Objects.requireNonNull(model, "model");
        tokens = List.copyOf(tokens);
        tokenTypes = List.copyOf(tokenTypes);
        merges = List.copyOf(merges);
        flags = Collections.unmodifiableSortedMap(new TreeMap<>(flags));
        namedTokenIds = Collections.unmodifiableSortedMap(new TreeMap<>(namedTokenIds));
    }

    /** The family label used throughout this module: {@code model/pre}, for example {@code gpt2/llama-bpe}. */
    public String family() {
        return model + "/" + (pre == null ? "(none)" : pre);
    }

    /** Vocabulary size. */
    public int vocabularySize() {
        return tokens.size();
    }

    /** The token types as a fresh array, in id order. */
    public int[] tokenTypeArray() {
        int[] out = new int[tokenTypes.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = tokenTypes.get(i);
        }
        return out;
    }

    @Override
    public String toString() {
        return "GgufTokenizerData[" + family() + ", v" + ggufVersion + ", " + tokens.size() + " tokens, "
                + merges.size() + " merges, bos=" + bosTokenId + ", eos=" + eosTokenId + ", flags=" + flags + "]";
    }
}
