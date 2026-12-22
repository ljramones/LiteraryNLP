package org.dynamisengine.literarynlp.burrtoken;

import org.dynamisengine.burrtoken.TokenizerDefinition;

/** Builds BurrToken definitions from GGUF tokenizer metadata, passing everything through unchanged. */
public final class BurrTokenDefinitions {
    private BurrTokenDefinitions() {
    }

    /**
     * The BurrToken definition of a GGUF tokenizer: model and pre-tokenizer names, every boolean
     * {@code tokenizer.ggml.*} setting (BurrToken refuses a setting it does not support rather than ignoring it),
     * vocabulary, token types, merges, BOS and EOS ids.
     *
     * @param data GGUF tokenizer metadata
     * @return the definition
     * @throws RuntimeException BurrToken's {@code TokenizerFailure} (for example {@code UNSUPPORTED_RULE}) when it
     *                          refuses the model, the pre-tokenizer, a setting or the data
     */
    public static TokenizerDefinition from(GgufTokenizerData data) {
        return new TokenizerDefinition(data.model(), data.pre(), data.flags(),
                data.tokens().toArray(String[]::new), data.tokenTypeArray(), data.merges().toArray(String[]::new),
                data.bosTokenId(), data.eosTokenId());
    }
}
