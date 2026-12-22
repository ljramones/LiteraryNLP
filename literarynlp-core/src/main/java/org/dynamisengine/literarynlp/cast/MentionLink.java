package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Which entity a mention refers to, or why that is not known.
 *
 * @param mentionId  the mention
 * @param status     linked, ambiguous or unresolved
 * @param entityId   the entity when linked, else null
 * @param basis      the rule that decided the link or the ambiguity
 * @param candidates for an ambiguous mention, every plausible entity with its own evidence
 * @param evidence   cited reasons for the link
 */
public record MentionLink(String mentionId, Status status, String entityId, String basis, List<Candidate> candidates,
                          List<Evidence> evidence) implements JsonWritable {

    /** Resolution states. */
    public enum Status {
        /** Linked to one entity. */
        LINKED,
        /** Two or more entities are plausible; the system does not choose. */
        AMBIGUOUS,
        /** No plausible entity. */
        UNRESOLVED
    }

    /**
     * A plausible entity for an ambiguous mention.
     *
     * @param entityId the entity
     * @param evidence cited reasons for and against
     */
    public record Candidate(String entityId, List<Evidence> evidence) implements JsonWritable {
        /** Defensive copy. */
        public Candidate {
            evidence = List.copyOf(evidence);
        }

        @Override
        public Object toJson() {
            Map<String, Object> m = Json.obj();
            m.put("entity", entityId);
            m.put("evidence", toJsonList(evidence));
            return m;
        }
    }

    /** Defensive copies. */
    public MentionLink {
        candidates = List.copyOf(candidates);
        evidence = List.copyOf(evidence);
    }

    /** A linked mention. */
    public static MentionLink linked(String mentionId, String entityId, String basis, List<Evidence> evidence) {
        return new MentionLink(mentionId, Status.LINKED, entityId, basis, List.of(), evidence);
    }

    /** An ambiguous mention. */
    public static MentionLink ambiguous(String mentionId, String basis, List<Candidate> candidates) {
        return new MentionLink(mentionId, Status.AMBIGUOUS, null, basis, candidates, List.of());
    }

    /** An unresolved mention. */
    public static MentionLink unresolved(String mentionId, String basis) {
        return new MentionLink(mentionId, Status.UNRESOLVED, null, basis, List.of(), List.of());
    }

    /** Candidate entity ids, or the linked entity alone. */
    public List<String> candidateIds() {
        if (status == Status.LINKED) {
            return List.of(entityId);
        }
        List<String> ids = new ArrayList<>();
        for (Candidate c : candidates) {
            ids.add(c.entityId());
        }
        return ids;
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("mention", mentionId);
        m.put("status", status.name());
        if (entityId != null) {
            m.put("entity", entityId);
        }
        m.put("basis", basis);
        if (!candidates.isEmpty()) {
            m.put("candidates", toJsonList(candidates));
        }
        if (!evidence.isEmpty()) {
            m.put("evidence", toJsonList(evidence));
        }
        return m;
    }

    static List<Object> toJsonList(List<? extends JsonWritable> items) {
        List<Object> out = new ArrayList<>(items.size());
        for (JsonWritable w : items) {
            out.add(w.toJson());
        }
        return out;
    }
}
