package org.dynamisengine.literarynlp.burrtoken;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The result of encoding every reference case of one vocabulary with BurrToken and comparing ids exactly.
 *
 * @param family          {@code model/pre} of the vocabulary
 * @param definitionId    BurrToken's identity of the prepared definition
 * @param encoderPath     which BurrToken code encoded ({@code VECTOR}, {@code SCALAR} or {@code REFERENCE})
 * @param cases           number of reference cases
 * @param exact           cases whose ids matched exactly
 * @param refused         cases BurrToken refused with an error (counted as mismatches)
 * @param bytesRoundTrip  cases whose concatenated token bytes reproduce the input's UTF-8 exactly
 * @param decodeRoundTrip cases where BurrToken's {@code decode(ids, false)} returns the input exactly
 * @param mismatches      every case that did not match, in file order
 */
public record ParityReport(String family, String definitionId, String encoderPath, int cases, int exact,
                           int refused, int bytesRoundTrip, int decodeRoundTrip, List<Mismatch> mismatches) {

    /** Copies the mismatch list. */
    public ParityReport {
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(definitionId, "definitionId");
        Objects.requireNonNull(encoderPath, "encoderPath");
        mismatches = List.copyOf(mismatches);
    }

    /** True when every case matched exactly. A file with no cases is not evidence of parity. */
    public boolean isExact() {
        return cases > 0 && exact == cases;
    }

    /** The first case that did not match, if any. */
    public Optional<Mismatch> firstMismatch() {
        return mismatches.isEmpty() ? Optional.empty() : Optional.of(mismatches.getFirst());
    }

    /** One line for logs and the parity table. */
    public String summary() {
        return family + ": " + exact + "/" + cases + " exact, " + refused + " refused, bytes round-trip "
                + bytesRoundTrip + "/" + cases + ", decode round-trip " + decodeRoundTrip + "/" + cases + ", path "
                + encoderPath + firstMismatch().map(m -> ", first mismatch " + m.describe()).orElse("");
    }

    /**
     * A case whose ids differed from the reference.
     *
     * @param caseIndex index of the case in the reference file
     * @param text      the input text
     * @param expected  reference ids
     * @param actual    BurrToken's ids; empty when it refused
     * @param refusal   BurrToken's failure code and message when it refused, otherwise empty
     */
    public record Mismatch(int caseIndex, String text, List<Integer> expected, List<Integer> actual, String refusal) {
        /** Copies the id lists. */
        public Mismatch {
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(refusal, "refusal");
            expected = List.copyOf(expected);
            actual = List.copyOf(actual);
        }

        /** The case with its text escaped so control characters stay visible. */
        public String describe() {
            return "#" + caseIndex + " " + escape(text) + " expected " + expected
                    + (refusal.isEmpty() ? " got " + actual : " refused: " + refusal);
        }

        private static String escape(String s) {
            StringBuilder b = new StringBuilder("\"");
            s.codePoints().forEach(cp -> {
                if (cp == '\n') {
                    b.append("\\n");
                } else if (cp == '\t') {
                    b.append("\\t");
                } else if (cp == '\r') {
                    b.append("\\r");
                } else if (cp == '"' || cp == '\\') {
                    b.append('\\').appendCodePoint(cp);
                } else if (cp < 0x20 || cp == 0x7F) {
                    b.append(String.format("\\u%04X", cp));
                } else {
                    b.appendCodePoint(cp);
                }
            });
            return b.append('"').toString();
        }
    }
}
