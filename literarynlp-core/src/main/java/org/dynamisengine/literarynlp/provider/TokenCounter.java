package org.dynamisengine.literarynlp.provider;

import org.dynamisengine.literarynlp.contract.Outcome;

/**
 * Optional RET-02 SPI: exact model-token counting over a complete serialized request (template,
 * separators, control tokens and content, after concatenation). Implementations declare the target
 * tokenizer they reproduce; LiteraryNLP never estimates tokens from words.
 */
public interface TokenCounter extends Provider {
    /** Identifier of the tokenizer this counter reproduces exactly, e.g. {@code llama-3.2}. */
    String tokenizer();

    /** Exact token count of the complete serialized request, or a refusal. */
    Outcome<Long> count(String serializedRequest);
}
