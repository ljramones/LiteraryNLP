package org.dynamisengine.literarynlp.editorial;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * One editorial observation. A finding is a question for the author, never a correction: the text is
 * not changed.
 *
 * @param id        deterministic id from the kind and the first cited passage
 * @param kind      what was checked
 * @param severity  {@code WARNING}, {@code UNCERTAIN}, {@code CONSISTENT} or {@code INFO}
 * @param message   plain-English statement
 * @param entities  entities involved
 * @param evidence  cited passages, for and against
 * @param details   kind-specific values (dates, intervals, forms)
 */
public record Finding(String id, Kind kind, Severity severity, String message, List<String> entities,
                      List<Evidence> evidence, Map<String, Object> details) implements JsonWritable {

    /** What was checked. */
    public enum Kind {
        /** Two name spellings differ by a small edit. */
        SPELLING_CANDIDATE,
        /** A journey between two places. */
        TRAVEL,
        /** A stated age against a stated birth year. */
        AGE,
        /** A weather or season clue against the month and place. */
        SEASON,
        /** A date in a non-Gregorian era, kept as written. */
        ERA_DATE,
        /** A year supplied from context for a date written without one. */
        YEAR_INFERRED,
        /** A promise and whether the text shows it kept. */
        PROMISE
    }

    /** How the author should read it. */
    public enum Severity {
        /** Probably an error. */
        WARNING,
        /** Cannot be decided from the text and setting. */
        UNCERTAIN,
        /** Checked and consistent: a control, not a problem. */
        CONSISTENT,
        /** Informational. */
        INFO
    }

    /** Defensive copies. */
    public Finding {
        entities = List.copyOf(entities);
        evidence = List.copyOf(evidence);
        details = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(details));
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("kind", kind.name());
        m.put("severity", severity.name());
        m.put("message", message);
        m.put("entities", entities);
        List<Object> ev = new ArrayList<>();
        for (Evidence e : evidence) {
            ev.add(e.toJson());
        }
        m.put("evidence", ev);
        m.put("details", details);
        return m;
    }
}
