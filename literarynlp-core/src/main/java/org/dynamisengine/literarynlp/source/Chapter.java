package org.dynamisengine.literarynlp.source;

import java.util.List;
import java.util.Objects;

/**
 * An ordered chapter of paragraphs.
 *
 * @param id         stable identifier, unique within the book
 * @param title      chapter title as written (may be empty)
 * @param paragraphs paragraphs in reading order, empty paragraphs included
 */
public record Chapter(String id, String title, List<Paragraph> paragraphs) {
    /** Validates and defensively copies the paragraph list. */
    public Chapter {
        Ids.requireValid(id, "chapter");
        Objects.requireNonNull(title, "title");
        paragraphs = List.copyOf(paragraphs);
    }
}
