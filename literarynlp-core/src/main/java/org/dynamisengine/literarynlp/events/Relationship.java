package org.dynamisengine.literarynlp.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * A relationship between two entities, or between an entity and an alias.
 *
 * @param id       stable id from the two ends and the relation
 * @param a        first entity (for directed relations, the parent, the elder role)
 * @param relation SIBLING, PARENT_OF, SPOUSE, AUNT_UNCLE_OF, COUSIN, FRIEND, ALIAS or RELATED
 * @param b        second entity, or for ALIAS the alias text when no entity bears it
 * @param stance   who says so: NARRATED or ASSERTED_BY_CHARACTER
 * @param source   "NARRATOR" or the speaking entity
 * @param evidence cited passages
 */
public record Relationship(String id, String a, String relation, String b, Event.Stance stance, String source,
                           List<Evidence> evidence) implements JsonWritable {

    /** Defensive copy. */
    public Relationship {
        evidence = List.copyOf(evidence);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("id", id);
        m.put("a", a);
        m.put("relation", relation);
        m.put("b", b);
        m.put("stance", stance.name());
        m.put("source", source);
        List<Object> ev = new ArrayList<>();
        for (Evidence e : evidence) {
            ev.add(e.toJson());
        }
        m.put("evidence", ev);
        return m;
    }
}
