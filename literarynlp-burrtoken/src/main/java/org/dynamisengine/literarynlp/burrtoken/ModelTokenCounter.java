package org.dynamisengine.literarynlp.burrtoken;

import java.util.Objects;
import java.util.Optional;

/**
 * Counts a language model's tokens in a text exactly, or says why it cannot.
 *
 * <p>A count is always the model tokenizer's own number for the exact text given, tagged with the tokenizer's
 * identity. There is no estimate: no words-times-a-factor, no characters-divided-by-four. When a counter cannot
 * count, it returns {@link Unavailable} with the reason.
 *
 * <p>Model tokens (subwords) are distinct from LiteraryNLP's linguistic tokens ({@code text.Token}) and from
 * document offsets ({@code source.Citation}); a count says nothing about either.
 */
public interface ModelTokenCounter {

    /**
     * Counts the model tokens of {@code text} as it would sit inside a prompt: no BOS or EOS and no chat template.
     * Control-token names written in the text (such as {@code <|eot_id|>}) count as ordinary text and never become
     * control tokens; a vocabulary's user-defined tokens are matched as the model's own tokenizer matches them.
     *
     * @param text the exact text
     * @return a {@link Count} or an {@link Unavailable}
     */
    Result count(String text);

    /** The identity of the tokenizer this counter counts with, or empty when it can count nothing. */
    Optional<String> tokenizerId();

    /** A counter that can count nothing, for the given reason. */
    static ModelTokenCounter unavailable(String reason) {
        Objects.requireNonNull(reason, "reason");
        Unavailable result = new Unavailable(reason);
        return new ModelTokenCounter() {
            @Override
            public Result count(String text) {
                return result;
            }

            @Override
            public Optional<String> tokenizerId() {
                return Optional.empty();
            }

            @Override
            public String toString() {
                return "ModelTokenCounter.unavailable[" + reason + "]";
            }
        };
    }

    /** The outcome of counting. */
    sealed interface Result permits Count, Unavailable {
    }

    /**
     * An exact count.
     *
     * @param tokens      number of model tokens
     * @param tokenizerId identity of the tokenizer that produced it
     */
    record Count(int tokens, String tokenizerId) implements Result {
        /** Rejects negative counts. */
        public Count {
            if (tokens < 0) {
                throw new IllegalArgumentException("negative token count");
            }
            Objects.requireNonNull(tokenizerId, "tokenizerId");
        }
    }

    /**
     * No count, and why.
     *
     * @param reason plain-English reason
     */
    record Unavailable(String reason) implements Result {
        /** Null check. */
        public Unavailable {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
