package org.dynamisengine.literarynlp.eval;

import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Paragraph;

/**
 * A label anchor: a paragraph, an exact text and the 1-based occurrence of that text in the paragraph.
 *
 * @param paragraphId paragraph identifier
 * @param text        exact text
 * @param occurrence  1-based occurrence
 */
public record Anchor(String paragraphId, String text, int occurrence) {

    /** Reads {@code {"p":..., "text":..., "occ":...}}. */
    public static Anchor fromJson(Map<String, Object> m) {
        return new Anchor(Json.str(m, "p"), Json.str(m, "text"), Json.integer(m, "occ", 1));
    }

    /**
     * Resolves the anchor to a citation.
     *
     * @throws IllegalArgumentException when the paragraph or the occurrence does not exist
     */
    public Citation resolve(Book book) {
        Paragraph p = book.paragraph(paragraphId)
                .orElseThrow(() -> new IllegalArgumentException("unknown paragraph " + paragraphId));
        int from = -1;
        for (int k = 0; k < occurrence; k++) {
            from = p.text().indexOf(text, from + 1);
            if (from < 0) {
                throw new IllegalArgumentException("anchor not found: " + this);
            }
        }
        return Citations.of(book, paragraphId, from, from + text.length());
    }

    /** The span as {@code paragraph:start-end}, for set comparison. */
    public String key(Book book) {
        Citation c = resolve(book);
        return c.paragraphId() + ":" + c.start() + "-" + c.end();
    }
}
