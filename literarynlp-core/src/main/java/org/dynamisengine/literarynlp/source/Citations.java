package org.dynamisengine.literarynlp.source;

import java.util.Comparator;

/** Creates citations against a book and verifies them later. */
public final class Citations {
    private Citations() {
    }

    /**
     * Cites {@code [start, end)} (UTF-16) of a paragraph, filling in every unit and the digest.
     *
     * @throws IllegalArgumentException if the paragraph is unknown or either offset is not a valid boundary
     */
    public static Citation of(Book book, String paragraphId, int start, int end) {
        Paragraph paragraph = book.paragraph(paragraphId)
                .orElseThrow(() -> new IllegalArgumentException("unknown paragraph " + paragraphId));
        String text = paragraph.text();
        if (start < 0 || end > text.length() || end < start) {
            throw new IllegalArgumentException("span [" + start + "," + end + ") outside paragraph " + paragraphId
                    + " of length " + text.length());
        }
        if (!TextUnits.isBoundary(text, start) || !TextUnits.isBoundary(text, end)) {
            throw new IllegalArgumentException("span [" + start + "," + end + ") of " + paragraphId
                    + " splits a character, a CRLF pair or a combining sequence");
        }
        String chapterId = book.location(paragraphId).orElseThrow().chapterId();
        return new Citation(book.documentId(), chapterId, paragraphId, paragraph.digest(), start, end,
                TextUnits.codePointIndex(text, start), TextUnits.codePointIndex(text, end),
                TextUnits.utf8Index(text, start), TextUnits.utf8Index(text, end),
                text.substring(start, end));
    }

    /** Cites a span given in code points, as Python tools report it. */
    public static Citation ofCodePoints(Book book, String paragraphId, int startCodePoint, int endCodePoint) {
        String text = book.paragraph(paragraphId)
                .orElseThrow(() -> new IllegalArgumentException("unknown paragraph " + paragraphId)).text();
        return of(book, paragraphId, TextUnits.utf16Index(text, startCodePoint), TextUnits.utf16Index(text, endCodePoint));
    }

    /** Cites a span given in UTF-8 bytes. */
    public static Citation ofUtf8(Book book, String paragraphId, int startByte, int endByte) {
        String text = book.paragraph(paragraphId)
                .orElseThrow(() -> new IllegalArgumentException("unknown paragraph " + paragraphId)).text();
        return of(book, paragraphId, TextUnits.utf16IndexFromUtf8(text, startByte), TextUnits.utf16IndexFromUtf8(text, endByte));
    }

    /**
     * Checks a citation against a book: the paragraph must exist with the same digest, all three
     * offset pairs must agree, the span must sit on valid boundaries, and the recorded text must
     * equal the paragraph slice.
     */
    public static CitationCheck verify(Book book, Citation citation) {
        if (!book.documentId().equals(citation.documentId())) {
            return new CitationCheck(CitationCheck.Status.WRONG_DOCUMENT, "citation is for document " + citation.documentId());
        }
        var paragraph = book.paragraph(citation.paragraphId());
        if (paragraph.isEmpty()) {
            return new CitationCheck(CitationCheck.Status.UNKNOWN_PARAGRAPH, "no paragraph " + citation.paragraphId());
        }
        String text = paragraph.get().text();
        if (!paragraph.get().digest().equals(citation.paragraphDigest())) {
            return new CitationCheck(CitationCheck.Status.STALE,
                    "paragraph " + citation.paragraphId() + " changed since the citation was made");
        }
        if (!book.location(citation.paragraphId()).orElseThrow().chapterId().equals(citation.chapterId())) {
            return new CitationCheck(CitationCheck.Status.MALFORMED, "paragraph is not in chapter " + citation.chapterId());
        }
        if (citation.end() > text.length()) {
            return new CitationCheck(CitationCheck.Status.MALFORMED, "span runs past the paragraph end");
        }
        if (!TextUnits.isBoundary(text, citation.start()) || !TextUnits.isBoundary(text, citation.end())) {
            return new CitationCheck(CitationCheck.Status.MALFORMED, "span splits a character or combining sequence");
        }
        if (TextUnits.codePointIndex(text, citation.start()) != citation.startCodePoint()
                || TextUnits.codePointIndex(text, citation.end()) != citation.endCodePoint()) {
            return new CitationCheck(CitationCheck.Status.MALFORMED, "code-point offsets disagree with UTF-16 offsets");
        }
        if (TextUnits.utf8Index(text, citation.start()) != citation.startUtf8()
                || TextUnits.utf8Index(text, citation.end()) != citation.endUtf8()) {
            return new CitationCheck(CitationCheck.Status.MALFORMED, "UTF-8 offsets disagree with UTF-16 offsets");
        }
        if (!text.substring(citation.start(), citation.end()).equals(citation.text())) {
            return new CitationCheck(CitationCheck.Status.TEXT_MISMATCH, "cited text differs from the paragraph slice");
        }
        return new CitationCheck(CitationCheck.Status.VALID, "exact round trip");
    }

    /** Orders citations as they appear in the book; citations to unknown paragraphs sort last. */
    public static Comparator<Citation> readingOrder(Book book) {
        return Comparator.<Citation>comparingInt(c -> book.location(c.paragraphId())
                        .map(Book.ParagraphLocation::globalIndex).orElse(Integer.MAX_VALUE))
                .thenComparingInt(Citation::start)
                .thenComparingInt(Citation::end);
    }
}
