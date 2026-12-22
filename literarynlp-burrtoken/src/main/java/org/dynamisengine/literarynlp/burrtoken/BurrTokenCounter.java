package org.dynamisengine.literarynlp.burrtoken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.dynamisengine.burrtoken.EncodeOptions;
import org.dynamisengine.burrtoken.Tokenizer;
import org.dynamisengine.burrtoken.TokenizerDefinition;
import org.dynamisengine.literarynlp.source.TextUnits;

/**
 * Exact model-token counts through BurrToken 1.1.0, for a tokenizer read from a GGUF file.
 *
 * <p>Opening a file refuses it, with {@link TokenizerRefusedException}, when its family is not
 * {@linkplain TokenizerFamilies.Status#EXACT_PARITY exact-parity} here, when BurrToken refuses its data, when it does
 * not match a pinned identity, or when llama.cpp reference files lie next to it and any case differs. A refused file
 * is never counted some other way.
 *
 * <p>Counting encodes with no BOS, no special-token parsing (a control-token name in a manuscript is ordinary text,
 * so a passage cannot inject a control token; user-defined tokens are still matched, as llama.cpp matches them) and
 * no dropped bytes: exactly the options under which parity was checked. BurrToken's {@code EncodeOptions.RAW} is not used, because it prepends BOS. Instances are immutable and
 * safe to share between threads.
 */
public final class BurrTokenCounter implements ModelTokenCounter {
    /** No BOS, no special-token parsing, no dropped bytes: the options parity was checked under. */
    static final EncodeOptions COUNT_OPTIONS = ParityCheck.REFERENCE_OPTIONS;

    private final Tokenizer tokenizer;
    private final TokenizerFamilies.Family family;
    private final ParityReport localParity;

    private BurrTokenCounter(Tokenizer tokenizer, TokenizerFamilies.Family family, ParityReport localParity) {
        this.tokenizer = tokenizer;
        this.family = family;
        this.localParity = localParity;
    }

    /**
     * Opens a GGUF tokenizer for counting.
     *
     * @param gguf a GGUF model or vocabulary file; only its tokenizer metadata is read
     * @return the counter
     * @throws TokenizerRefusedException if the family needs a native tokenizer or BurrToken refuses the file
     * @throws IOException               if the file cannot be read or is not GGUF
     */
    public static BurrTokenCounter open(Path gguf) throws IOException {
        return open(gguf, null);
    }

    /**
     * Opens a GGUF tokenizer for counting, but only if BurrToken's identity of it equals a pin.
     *
     * @param gguf                a GGUF model or vocabulary file
     * @param expectedTokenizerId the pinned {@link #tokenizerId()}, or {@code null} for no pin
     * @return the counter
     * @throws TokenizerRefusedException if refused, including on an identity mismatch
     * @throws IOException               if the file cannot be read or is not GGUF
     */
    public static BurrTokenCounter open(Path gguf, String expectedTokenizerId) throws IOException {
        Objects.requireNonNull(gguf, "gguf");
        GgufTokenizerData data = GgufTokenizerReader.read(gguf);
        TokenizerFamilies.Family family = TokenizerFamilies.classify(data.model(), data.pre());
        if (!family.counts()) {
            throw new TokenizerRefusedException(family.label(), family.reason());
        }
        Tokenizer tokenizer = prepare(data, family, expectedTokenizerId);
        ParityReport parity = null;
        if (LlamaCppReference.exists(gguf)) {
            parity = ParityCheck.run(family.label(), tokenizer, LlamaCppReference.read(gguf));
            if (!parity.isExact()) {
                throw new TokenizerRefusedException(family.label(), "the reference files next to "
                        + gguf.getFileName() + " show differences: " + parity.summary());
            }
        }
        return new BurrTokenCounter(tokenizer, family, parity);
    }

    /**
     * Opens a GGUF tokenizer, or returns a counter that is {@linkplain ModelTokenCounter#unavailable unavailable}
     * with the reason when the file is refused or cannot be read. Never throws for a refusal.
     */
    public static ModelTokenCounter openOrUnavailable(Path gguf) {
        try {
            return open(gguf);
        } catch (TokenizerRefusedException e) {
            return ModelTokenCounter.unavailable(e.getMessage());
        } catch (IOException e) {
            return ModelTokenCounter.unavailable("cannot read tokenizer " + gguf.getFileName() + ": " + e.getMessage());
        }
    }

    private static Tokenizer prepare(GgufTokenizerData data, TokenizerFamilies.Family family, String pin) {
        try {
            TokenizerDefinition definition = BurrTokenDefinitions.from(data);
            return pin == null ? Tokenizer.prepare(definition) : Tokenizer.prepare(definition, pin);
        } catch (RuntimeException e) {
            String hint = "";
            if ("llama-bpe".equals(data.pre()) && !data.tokens().contains("<|eom_id|>")) {
                hint = " (BurrToken's llama-bpe profile accepts only the Llama 3.1/3.2 vocabulary; this file has no"
                        + " <|eom_id|> control token, as in Llama 3)";
            }
            throw new TokenizerRefusedException(family.label(),
                    "BurrToken 1.1.0 refused the file: " + BurrTokenFailures.describe(e) + hint);
        }
    }

    @Override
    public Result count(String text) {
        Objects.requireNonNull(text, "text");
        try {
            return new Count(tokenizer.encode(text, COUNT_OPTIONS).length, tokenizer.definitionId());
        } catch (RuntimeException e) {
            return new Unavailable("BurrToken refused the text: " + BurrTokenFailures.describe(e));
        }
    }

    @Override
    public Optional<String> tokenizerId() {
        return Optional.of(tokenizer.definitionId());
    }

    /** The family counted with, and the evidence for its parity. */
    public TokenizerFamilies.Family family() {
        return family;
    }

    /** Which BurrToken code encodes: {@code VECTOR}, {@code SCALAR} or {@code REFERENCE}. */
    public String encoderPath() {
        return tokenizer.encoderPath().name();
    }

    /** The parity check run against reference files next to the GGUF file, when there were any. */
    public Optional<ParityReport> localParity() {
        return Optional.ofNullable(localParity);
    }

    /**
     * The model tokens of a text, each located in UTF-8 bytes and UTF-16 code units of that text.
     *
     * <p>The locations are derived, not estimated: BurrToken exposes no offsets, but its raw token bytes laid end to
     * end must reproduce the text's UTF-8 exactly (byte-level BPE with no normalisation). That is checked on every
     * call; if it ever failed, this method would throw rather than return approximate spans.
     *
     * @param text the exact text
     * @return the located subwords
     * @throws IllegalArgumentException if BurrToken refuses the text (for example an unpaired surrogate)
     * @throws IllegalStateException    if the token bytes do not reproduce the text
     */
    public ModelSubwords subwords(String text) {
        Objects.requireNonNull(text, "text");
        int[] ids;
        try {
            ids = tokenizer.encode(text, COUNT_OPTIONS);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("BurrToken refused the text: " + BurrTokenFailures.describe(e), e);
        }
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        int[] floor16 = new int[utf8.length + 1];
        int[] ceil16 = new int[utf8.length + 1];
        boolean[] startsCodePoint = new boolean[utf8.length + 1];
        int b = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int n = TextUnits.utf8Length(cp);
            int width = Character.charCount(cp);
            for (int k = 0; k < n; k++) {
                floor16[b + k] = i;
                ceil16[b + k] = k == 0 ? i : i + width;
                startsCodePoint[b + k] = k == 0;
            }
            b += n;
            i += width;
        }
        floor16[utf8.length] = text.length();
        ceil16[utf8.length] = text.length();
        startsCodePoint[utf8.length] = true;

        List<ModelSubword> out = new ArrayList<>(ids.length);
        int at = 0;
        for (int i = 0; i < ids.length; i++) {
            byte[] piece = tokenizer.tokenBytes(ids[i], false);
            int end = at + piece.length;
            if (end > utf8.length || !Arrays.equals(utf8, at, end, piece, 0, piece.length)) {
                throw new IllegalStateException("token " + i + " does not reproduce the text at byte " + at);
            }
            int start16 = floor16[at];
            int end16 = ceil16[end];
            boolean split = !startsCodePoint[at] || !startsCodePoint[end];
            boolean citable = !split && TextUnits.isBoundary(text, start16) && TextUnits.isBoundary(text, end16);
            out.add(new ModelSubword(i, ids[i], at, end, start16, end16, split, citable));
            at = end;
        }
        if (at != utf8.length) {
            throw new IllegalStateException("tokens cover " + at + " of " + utf8.length + " bytes");
        }
        return new ModelSubwords(tokenizer.definitionId(), text, out);
    }

    @Override
    public String toString() {
        return "BurrTokenCounter[" + family.label() + ", " + tokenizer.definitionId() + ", " + encoderPath() + "]";
    }
}
