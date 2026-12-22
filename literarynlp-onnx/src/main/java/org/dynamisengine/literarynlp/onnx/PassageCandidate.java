package org.dynamisengine.literarynlp.onnx;

import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * A passage that might be the one an author paraphrased: a lead to check, never a confirmed citation.
 *
 * <p>The citation is exact (it points at real text and verifies against the book), but the claim
 * that this is the passage the author meant is only a similarity score from a learned model. Every
 * candidate therefore {@linkplain #requiresConfirmation() requires confirmation}: by the author
 * reading it, or by locating exact wording with the core {@code QuoteLocator}, which never guesses
 * between repeated wordings. Passages with identical text receive identical scores and are all
 * returned; the finder never picks one of them.
 *
 * @param rank      1-based position in the ranking
 * @param score     cosine similarity between the paraphrase and the passage, in [-1, 1]
 * @param citation  the exact passage (a sentence or a paragraph)
 * @param unit      what was compared
 * @param truncated whether the passage was longer than the model reads, so only its beginning was
 *                  compared
 * @param model     identifier of the model that produced the score
 */
public record PassageCandidate(int rank, double score, Citation citation, PassageFinder.Unit unit,
                               boolean truncated, String model) implements JsonWritable {

    /** Validation. */
    public PassageCandidate {
        Objects.requireNonNull(citation, "citation");
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(model, "model");
        if (rank < 1) {
            throw new IllegalArgumentException("rank is 1-based");
        }
    }

    /** Always true: a similarity match is a candidate for the author to confirm, never a finding. */
    public boolean requiresConfirmation() {
        return true;
    }

    /** JSON form, with {@code "status": "candidate"} and {@code "requiresConfirmation": true}. */
    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("status", "candidate");
        m.put("requiresConfirmation", true);
        m.put("rank", rank);
        m.put("score", score);
        m.put("unit", unit.name().toLowerCase(java.util.Locale.ROOT));
        m.put("truncated", truncated);
        m.put("model", model);
        m.put("citation", citation.toJson());
        return m;
    }
}
