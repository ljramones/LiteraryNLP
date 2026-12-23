package org.dynamisengine.literarynlp.interview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * A question for the author, with the exact passages, the competing explanations, and what each
 * answer would change in the retrospective view.
 *
 * @param id           stable id from the subject
 * @param kind         what is asked about
 * @param score        ranking score; higher is asked first
 * @param prompt       the question in words
 * @param rationale    why it is ranked where it is
 * @param evidence     the passages, cited exactly
 * @param explanations competing explanations, the leading one first
 * @param status       OPEN or DEFERRED
 * @param anchors      entity id to the text of its first mention, for decisions
 */
public record Question(String id, Kind kind, double score, String prompt, String rationale, List<Evidence> evidence,
                       List<Explanation> explanations, String status, Map<String, String> anchors) implements JsonWritable {

    /** What is asked about. */
    public enum Kind {
        /** Who spoke a line. */
        SPEAKER,
        /** Who a name refers to. */
        MENTION,
        /** Whether two characters are one person. */
        IDENTITY,
        /** Whether a near-spelling is a typo, a variant or another name. */
        SPELLING,
        /** Whether an editorial finding is an error. */
        FINDING
    }

    /**
     * One competing explanation, as a possible answer.
     *
     * @param id       explanation id within the question
     * @param text     the explanation in words
     * @param type     the decision type choosing it records
     * @param payload  the assertion it makes
     * @param evidence passages that support it, or none
     * @param effect   what choosing it would change, or null when not computed
     */
    public record Explanation(String id, String text, Decision.Type type, Map<String, String> payload,
                              List<Evidence> evidence, Effect effect) {
        /** Defensive copies; payload members in key order, so the output never depends on the map given (F2). */
        public Explanation {
            payload = Collections.unmodifiableMap(new LinkedHashMap<>(new java.util.TreeMap<>(payload)));
            evidence = List.copyOf(evidence);
        }

        Explanation withEffect(Effect e) {
            return new Explanation(id, text, type, payload, evidence, e);
        }
    }

    /**
     * The effect of an answer on the retrospective view, as a difference from the current view. The
     * first-reading journals are never affected.
     *
     * @param changes   one line per change
     * @param speakers  quotations whose speaker changes
     * @param mentions  mentions whose referent changes
     * @param findingsAdded   finding ids that would appear
     * @param findingsRemoved finding ids that would go
     * @param reinterpretationsAdded   reinterpretation ids that would appear
     * @param reinterpretationsRemoved reinterpretation ids that would go
     */
    public record Effect(List<String> changes, List<String> speakers, List<String> mentions, List<String> findingsAdded,
                         List<String> findingsRemoved, List<String> reinterpretationsAdded,
                         List<String> reinterpretationsRemoved) {
        /** Defensive copies. */
        public Effect {
            changes = List.copyOf(changes);
            speakers = List.copyOf(speakers);
            mentions = List.copyOf(mentions);
            findingsAdded = List.copyOf(findingsAdded);
            findingsRemoved = List.copyOf(findingsRemoved);
            reinterpretationsAdded = List.copyOf(reinterpretationsAdded);
            reinterpretationsRemoved = List.copyOf(reinterpretationsRemoved);
        }

        /** Number of changes. */
        public int size() {
            return speakers.size() + mentions.size() + findingsAdded.size() + findingsRemoved.size()
                    + reinterpretationsAdded.size() + reinterpretationsRemoved.size();
        }

        Object toJson() {
            Map<String, Object> m = Json.obj();
            m.put("changes", changes);
            m.put("speakers", speakers);
            m.put("mentions", mentions);
            m.put("findingsAdded", findingsAdded);
            m.put("findingsRemoved", findingsRemoved);
            m.put("reinterpretationsAdded", reinterpretationsAdded);
            m.put("reinterpretationsRemoved", reinterpretationsRemoved);
            m.put("firstReadingJournals", "unchanged");
            return m;
        }
    }

    /** Defensive copies. */
    public Question {
        evidence = List.copyOf(evidence);
        explanations = List.copyOf(explanations);
        anchors = Collections.unmodifiableMap(new LinkedHashMap<>(anchors));
    }

    Question withExplanations(List<Explanation> e) {
        return new Question(id, kind, score, prompt, rationale, evidence, e, status, anchors);
    }

    Question withScore(double s, String why) {
        return new Question(id, kind, s, prompt, why, evidence, explanations, status, anchors);
    }

    /** The explanation with an id. */
    public Explanation explanation(String explanationId) {
        for (Explanation e : explanations) {
            if (e.id().equals(explanationId)) {
                return e;
            }
        }
        throw new IllegalArgumentException("question " + id + " has no explanation " + explanationId);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("kind", kind.name());
        m.put("score", Math.round(score * 10) / 10.0);
        m.put("status", status);
        m.put("prompt", prompt);
        m.put("rationale", rationale);
        List<Object> ev = new ArrayList<>();
        for (Evidence e : evidence) {
            ev.add(e.toJson());
        }
        m.put("evidence", ev);
        List<Object> ex = new ArrayList<>();
        for (Explanation e : explanations) {
            Map<String, Object> x = Json.obj();
            x.put("id", e.id());
            x.put("text", e.text());
            x.put("decision", e.type().name());
            x.put("payload", new LinkedHashMap<String, Object>(e.payload()));
            List<Object> eev = new ArrayList<>();
            for (Evidence v : e.evidence()) {
                eev.add(v.toJson());
            }
            x.put("evidence", eev);
            if (e.effect() != null) {
                x.put("effect", e.effect().toJson());
            }
            ex.add(x);
        }
        m.put("explanations", ex);
        return m;
    }
}
