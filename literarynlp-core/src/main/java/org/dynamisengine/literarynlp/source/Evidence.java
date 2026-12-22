package org.dynamisengine.literarynlp.source;

import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;

/**
 * One cited reason for or against a finding.
 *
 * @param direction whether the passage supports or weighs against the finding
 * @param rule      short machine-readable name of the rule that produced it
 * @param note      plain-English explanation for the author
 * @param citation  the exact passage
 */
public record Evidence(Direction direction, String rule, String note, Citation citation) implements JsonWritable {

    /** Whether evidence supports or weighs against a finding. */
    public enum Direction {
        /** Supports the finding. */
        FOR,
        /** Weighs against the finding. */
        AGAINST
    }

    /** Null checks. */
    public Evidence {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(citation, "citation");
    }

    /** Supporting evidence. */
    public static Evidence supports(String rule, String note, Citation citation) {
        return new Evidence(Direction.FOR, rule, note, citation);
    }

    /** Contrary evidence. */
    public static Evidence against(String rule, String note, Citation citation) {
        return new Evidence(Direction.AGAINST, rule, note, citation);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("direction", direction.name());
        m.put("rule", rule);
        m.put("note", note);
        m.put("citation", citation.toJson());
        return m;
    }
}
