package org.dynamisengine.literarynlp.source;

import java.util.Objects;

/**
 * One paragraph of a book: a stable identifier and its exact text. The text may be empty, and is
 * never trimmed, normalised or re-encoded; offsets elsewhere in the library index into it.
 *
 * @param id   stable identifier, unique within the book
 * @param text exact paragraph text
 */
public record Paragraph(String id, String text) {
    /** Validates the identifier and keeps the text exactly as given. */
    public Paragraph {
        Ids.requireValid(id, "paragraph");
        Objects.requireNonNull(text, "text");
    }

    /** SHA-256 of the paragraph's UTF-8 text, as {@code sha256:<hex>}. Citations record it to detect edits. */
    public String digest() {
        return Digests.sha256(text);
    }

    /** True for an empty paragraph, which is kept in place and addressable. */
    public boolean isEmpty() {
        return text.isEmpty();
    }
}
