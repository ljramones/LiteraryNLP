package org.dynamisengine.literarynlp.burrtoken;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dynamisengine.burrtoken.EncodeOptions;
import org.dynamisengine.burrtoken.Tokenizer;

/**
 * Compares BurrToken with reference token ids, case by case and id by id. There is no tolerance: one different id,
 * one id too many or too few, or a refusal makes a case a mismatch.
 */
public final class ParityCheck {
    /**
     * The options of llama.cpp's test-tokenizer-0 and of Hugging Face {@code add_special_tokens=False}: no BOS, no
     * special-token parsing. Bytes a vocabulary lacks are refused, never dropped.
     */
    public static final EncodeOptions REFERENCE_OPTIONS = new EncodeOptions(false, false, false);

    private ParityCheck() {
    }

    /**
     * Encodes every case and compares ids exactly; also checks the byte and decode round trips.
     *
     * @param family    {@code model/pre} label for the report
     * @param tokenizer a prepared BurrToken tokenizer
     * @param cases     reference cases
     * @return the report
     */
    public static ParityReport run(String family, Tokenizer tokenizer, List<ReferenceCase> cases) {
        int exact = 0;
        int refused = 0;
        int bytesRoundTrip = 0;
        int decodeRoundTrip = 0;
        List<ParityReport.Mismatch> mismatches = new ArrayList<>();
        for (ReferenceCase c : cases) {
            int[] actual;
            try {
                actual = tokenizer.encode(c.text(), REFERENCE_OPTIONS);
            } catch (RuntimeException e) {
                refused++;
                mismatches.add(new ParityReport.Mismatch(c.index(), c.text(), c.expectedIds(), List.of(),
                        BurrTokenFailures.describe(e)));
                continue;
            }
            if (Arrays.equals(actual, c.expectedArray())) {
                exact++;
            } else {
                mismatches.add(new ParityReport.Mismatch(c.index(), c.text(), c.expectedIds(),
                        Arrays.stream(actual).boxed().toList(), ""));
            }
            if (Arrays.equals(concatenatedBytes(tokenizer, actual), c.text().getBytes(StandardCharsets.UTF_8))) {
                bytesRoundTrip++;
            }
            if (tokenizer.decode(actual, false).equals(c.text())) {
                decodeRoundTrip++;
            }
        }
        return new ParityReport(family, tokenizer.definitionId(), tokenizer.encoderPath().name(), cases.size(),
                exact, refused, bytesRoundTrip, decodeRoundTrip, mismatches);
    }

    /** The raw bytes of each token, joined, with special tokens rendered as nothing. */
    static byte[] concatenatedBytes(Tokenizer tokenizer, int[] ids) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int id : ids) {
            out.writeBytes(tokenizer.tokenBytes(id, false));
        }
        return out.toByteArray();
    }
}
