package org.dynamisengine.literarynlp.burrtoken;

import java.util.List;
import java.util.Objects;

/**
 * Which tokenizer families this adapter will count with, and why the others are refused.
 *
 * <p>A family is a GGUF {@code tokenizer.ggml.model} with its {@code tokenizer.ggml.pre}. Only families for which
 * BurrToken 1.1.0 reproduced llama.cpp's reference token ids exactly, on every reference case available on this
 * machine, are {@link Status#EXACT_PARITY}. Everything else is {@link Status#NATIVE_TOKENIZER_REQUIRED}: the adapter
 * refuses it and never estimates. {@code ParityTest} re-checks every exact-parity entry against the reference pairs
 * on each build, so this table cannot silently outlive its evidence.
 */
public final class TokenizerFamilies {
    /** Whether the adapter counts with a family. */
    public enum Status {
        /** BurrToken matched the reference ids exactly on every local reference case. */
        EXACT_PARITY,
        /** No exact parity was shown here; counting needs the model's own (native) tokenizer. */
        NATIVE_TOKENIZER_REQUIRED
    }

    /**
     * One family and its status.
     *
     * @param model  GGUF {@code tokenizer.ggml.model}
     * @param pre    GGUF {@code tokenizer.ggml.pre}, or {@code null} when the file names none
     * @param status whether the adapter counts with it
     * @param reason the evidence for exact parity, or why counting needs a native tokenizer
     */
    public record Family(String model, String pre, Status status, String reason) {
        /** Null checks. */
        public Family {
            Objects.requireNonNull(model, "model");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }

        /** {@code model/pre}. */
        public String label() {
            return model + "/" + (pre == null ? "(none)" : pre);
        }

        /** True when the adapter counts with this family. */
        public boolean counts() {
            return status == Status.EXACT_PARITY;
        }
    }

    private static final String REFERENCE = "llama.cpp b12977 test-tokenizer-0 reference pair";

    private static final List<Family> KNOWN = List.of(
            new Family("gpt2", "gpt-2", Status.EXACT_PARITY,
                    "46/46 exact against the ggml-vocab-gpt-2 " + REFERENCE),
            new Family("gpt2", "qwen2", Status.EXACT_PARITY,
                    "46/46 exact against the ggml-vocab-qwen2 " + REFERENCE),
            new Family("gpt2", "llama-bpe", Status.EXACT_PARITY,
                    "46/46 exact for the Llama 3.2 1B vocabulary against the ggml-vocab-llama-bpe " + REFERENCE
                            + " (a Llama 3 file whose 128,000 ordinary tokens, types and merges are identical; only"
                            + " control-token names differ), and 164/164 encodes against native llama.cpp b12977 on"
                            + " the dev story. BurrToken accepts only the Llama 3.1/3.2 vocabulary and refuses the"
                            + " Llama 3 file itself"),
            new Family("gpt2", "smollm", Status.NATIVE_TOKENIZER_REQUIRED,
                    "BurrToken 1.1.0 supports smollm, but no reference pair is available here, so parity was not"
                            + " verified"),
            new Family("gpt2", "gpt-4o", Status.NATIVE_TOKENIZER_REQUIRED,
                    "BurrToken 1.1.0 supports gpt-4o (o200k), but no reference pair is available here, so parity"
                            + " was not verified"));

    private TokenizerFamilies() {
    }

    /** Every family named explicitly, exact-parity ones first. */
    public static List<Family> known() {
        return KNOWN;
    }

    /**
     * The status of a family. Anything not listed in {@link #known()} needs a native tokenizer; the reason names
     * what BurrToken lacks for it.
     *
     * @param model GGUF {@code tokenizer.ggml.model}
     * @param pre   GGUF {@code tokenizer.ggml.pre}, or {@code null}
     */
    public static Family classify(String model, String pre) {
        Objects.requireNonNull(model, "model");
        for (Family f : KNOWN) {
            if (f.model().equals(model) && Objects.equals(f.pre(), pre)) {
                return f;
            }
        }
        String reason = switch (model) {
            case "bert" -> "WordPiece (BERT) vocabulary: BurrToken 1.1.0 has no WordPiece encoder";
            case "llama" -> "SentencePiece vocabulary: BurrToken 1.1.0 has no SentencePiece encoder (planned)";
            case "t5" -> "Unigram (T5) vocabulary: BurrToken 1.1.0 has no Unigram encoder";
            case "gpt2" -> pre == null
                    ? "byte-level BPE file that names no pre-tokenizer; BurrToken refuses to guess its splitting rules"
                    : "byte-level BPE with pre-tokenizer '" + pre + "', which BurrToken 1.1.0 refuses by name";
            default -> "tokenizer model '" + model + "' is not supported by BurrToken 1.1.0";
        };
        return new Family(model, pre, Status.NATIVE_TOKENIZER_REQUIRED, reason);
    }
}
