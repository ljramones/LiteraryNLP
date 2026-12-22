package org.dynamisengine.literarynlp.events;

import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * An action or state with who did it, to whom, whether it happened, and on whose word.
 *
 * <p>Witnessing, hearing a report and asserting are kept apart: {@code stance} says how the text
 * presents the event, {@code source} whose account it is. An event asserted by a character is not
 * established by the narrator, and a reported event is not witnessed by the person who heard of it.
 *
 * @param id          stable id from the trigger ({@code ev:ch1.p1:11-18})
 * @param trigger     the verb
 * @param predicate   lemma of the verb
 * @param subject     subject entity id, or null
 * @param subjectText subject text as written, or null when none was found
 * @param subjectCandidates entities a subject pronoun or name may refer to, when it is ambiguous
 * @param object      object entity id, or null
 * @param objectText  object text as written, or null
 * @param polarity    whether the text says it happened
 * @param modality    actual, speculative, hypothetical or future
 * @param stance      how the text presents it
 * @param source      whose account: "NARRATOR", an entity id, or "UNKNOWN"
 * @param experiencer for recollection, who remembers; for hearsay, who heard; else null
 * @param time        a time expression attached to the event, or null
 * @param sentence    the sentence containing the event
 * @param evidence    cited reasons for stance, polarity and modality
 */
public record Event(String id, Citation trigger, String predicate, String subject, String subjectText,
                    List<String> subjectCandidates, String object, String objectText, Polarity polarity,
                    Modality modality, Stance stance, String source, String experiencer, TimeExpression time,
                    Citation sentence, List<Evidence> evidence) implements JsonWritable {

    /** Whether the text says the event happened. */
    public enum Polarity {
        /** It happened (or is said to). */
        POSITIVE,
        /** It did not. */
        NEGATIVE
    }

    /** Reality status. */
    public enum Modality {
        /** Presented as fact. */
        ACTUAL,
        /** Hedged: "perhaps", "might have". */
        SPECULATIVE,
        /** Conditional or counterfactual: "if", "would have". */
        HYPOTHETICAL,
        /** Promised, planned or predicted: "will", "shall". */
        FUTURE
    }

    /** How the text presents the event. */
    public enum Stance {
        /** The narrator states it. */
        NARRATED,
        /** A character perceives it directly. */
        WITNESSED,
        /** A character hears a report (the hearing itself). */
        HEARSAY,
        /** The content of a report: someone else's account. */
        REPORTED,
        /** Remembered by a character. */
        RECOLLECTION,
        /** Said by a character in dialogue; not established by the narrator. */
        ASSERTED_BY_CHARACTER
    }

    /** Defensive copies. */
    public Event {
        subjectCandidates = List.copyOf(subjectCandidates);
        evidence = List.copyOf(evidence);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("trigger", trigger.toJson());
        m.put("predicate", predicate);
        if (subject != null) {
            m.put("subject", subject);
        }
        if (subjectText != null) {
            m.put("subjectText", subjectText);
        }
        if (!subjectCandidates.isEmpty()) {
            m.put("subjectCandidates", subjectCandidates);
        }
        if (object != null) {
            m.put("object", object);
        }
        if (objectText != null) {
            m.put("objectText", objectText);
        }
        m.put("polarity", polarity.name());
        m.put("modality", modality.name());
        m.put("stance", stance.name());
        m.put("source", source);
        if (experiencer != null) {
            m.put("experiencer", experiencer);
        }
        if (time != null) {
            m.put("time", time.toJson());
        }
        m.put("sentence", sentence.toJson());
        java.util.List<Object> ev = new java.util.ArrayList<>();
        for (Evidence e : evidence) {
            ev.add(e.toJson());
        }
        m.put("evidence", ev);
        return m;
    }
}
