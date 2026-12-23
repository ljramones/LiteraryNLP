package org.dynamisengine.literarynlp.interview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * One author decision, as stored in the append-only decision log. A decision is self-contained: it
 * carries the question kind and the entities it refers to, and the passages the author saw, so it can
 * be replayed against a later revision without regenerating questions.
 *
 * @param id         decision id ({@code d1}, {@code d2}, ...)
 * @param seq        position in the log, from 1
 * @param questionId question answered, or for {@link Type#REVOKE} the question of the revoked decision
 * @param kind       question kind
 * @param type       what the author did
 * @param answer     id of the explanation chosen, or null
 * @param payload    what the decision asserts (quote, speaker, mention, entity, a, b, same, verdict, ...)
 * @param note       the author's note, or empty
 * @param citations  the passages shown with the question, checked on replay
 * @param anchors    entity id to the exact text of its first mention, checked on replay
 * @param revokes    for {@link Type#REVOKE}, the decision withdrawn; otherwise null
 */
public record Decision(String id, int seq, String questionId, Question.Kind kind, Type type, String answer,
                       Map<String, String> payload, String note, List<Citation> citations, Map<String, String> anchors,
                       String revokes) implements JsonWritable {

    /** Schema of one log line. */
    public static final String SCHEMA = "literarynlp.decision.v1";

    /** What the author did. */
    public enum Type {
        /** The leading explanation is right. */
        CONFIRM,
        /** Another explanation, or the author's own answer, is right. */
        CORRECT,
        /** Not now; keep asking, lower in the list. */
        DEFER,
        /** The text is meant to stay open; stop asking and keep the reading unresolved. */
        DELIBERATELY_AMBIGUOUS,
        /** Withdraw an earlier decision. */
        REVOKE
    }

    /** Defensive copies; payload members in key order, so the output never depends on the map given (F2). */
    public Decision {
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(new java.util.TreeMap<>(payload)));
        citations = List.copyOf(citations);
        anchors = Collections.unmodifiableMap(new LinkedHashMap<>(anchors));
        note = note == null ? "" : note;
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("schema", SCHEMA);
        m.put("id", id);
        m.put("seq", seq);
        m.put("question", questionId);
        m.put("kind", kind.name());
        m.put("type", type.name());
        if (answer != null) {
            m.put("answer", answer);
        }
        m.put("payload", new LinkedHashMap<String, Object>(payload));
        m.put("note", note);
        List<Object> cs = new ArrayList<>();
        for (Citation c : citations) {
            cs.add(c.toJson());
        }
        m.put("citations", cs);
        m.put("anchors", new LinkedHashMap<String, Object>(anchors));
        if (revokes != null) {
            m.put("revokes", revokes);
        }
        return m;
    }

    /** Reads one log line. */
    public static Decision fromJson(Map<String, Object> m) {
        if (!SCHEMA.equals(m.get("schema"))) {
            throw new IllegalArgumentException("not a " + SCHEMA + " record");
        }
        Map<String, String> payload = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Json.object(m, "payload").entrySet()) {
            payload.put(e.getKey(), String.valueOf(e.getValue()));
        }
        List<Citation> cs = new ArrayList<>();
        for (Map<String, Object> c : Json.objects(m, "citations")) {
            cs.add(Citation.fromJson(c));
        }
        Map<String, String> anchors = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Json.object(m, "anchors").entrySet()) {
            anchors.put(e.getKey(), String.valueOf(e.getValue()));
        }
        return new Decision(Json.str(m, "id"), Json.integer(m, "seq"), Json.str(m, "question"),
                Question.Kind.valueOf(Json.str(m, "kind")), Type.valueOf(Json.str(m, "type")),
                Json.str(m, "answer", null), payload, Json.str(m, "note", ""), cs, anchors, Json.str(m, "revokes", null));
    }
}
