package org.dynamisengine.literarynlp.source;

/**
 * Outcome of verifying a citation against a book.
 *
 * @param status outcome
 * @param reason human-readable explanation
 */
public record CitationCheck(Status status, String reason) {
    /** Verification outcomes. Only {@code VALID} citations may be shown as evidence. */
    public enum Status {
        /** Paragraph unchanged, offsets agree in all units and the text round-trips exactly. */
        VALID,
        /** The paragraph text changed after the citation was made. */
        STALE,
        /** The citation names a paragraph the book does not have. */
        UNKNOWN_PARAGRAPH,
        /** The citation belongs to another document. */
        WRONG_DOCUMENT,
        /** Offsets are inconsistent, out of range, or split a character. */
        MALFORMED,
        /** Offsets are consistent but the recorded text is not the paragraph slice. */
        TEXT_MISMATCH
    }

    /** True only for {@link Status#VALID}. */
    public boolean isValid() {
        return status == Status.VALID;
    }
}
