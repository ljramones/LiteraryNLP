package org.dynamisengine.literarynlp.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.events.Relationship;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.text.Segmenter;

/**
 * Everything the library derives from one text, with no author knowledge. Analysing the same text
 * twice gives an identical result; analysing a prefix sees nothing beyond the prefix.
 *
 * @param book          the analysed text
 * @param segmented     tokens, sentences and quotations
 * @param cast          mentions, entities, speakers, hearers and identity proposals
 * @param times         time expressions
 * @param events        events
 * @param relationships relationships
 * @param statistics    counts computed from the analysed text only (name frequencies, quote style)
 */
public record Analysis(Book book, Segmenter.SegmentedBook segmented, Cast cast, List<TimeExpression> times,
                       List<Event> events, List<Relationship> relationships, Map<String, Object> statistics)
        implements JsonWritable {

    /** Schema of the JSON form. */
    public static final String SCHEMA = "literarynlp.analysis.v1";

    /** Defensive copies. */
    public Analysis {
        times = List.copyOf(times);
        events = List.copyOf(events);
        relationships = List.copyOf(relationships);
        statistics = Collections.unmodifiableMap(new LinkedHashMap<>(statistics));
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("schema", SCHEMA);
        m.put("documentId", book.documentId());
        m.put("bookRevision", book.revision());
        m.put("statistics", statistics);
        Map<String, Object> cast = castJson();
        m.put("cast", cast);
        List<Object> ts = new ArrayList<>();
        for (TimeExpression t : times) {
            ts.add(t.toJson());
        }
        m.put("times", ts);
        List<Object> evs = new ArrayList<>();
        for (Event e : events) {
            evs.add(e.toJson());
        }
        m.put("events", evs);
        List<Object> rs = new ArrayList<>();
        for (Relationship r : relationships) {
            rs.add(r.toJson());
        }
        m.put("relationships", rs);
        return m;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castJson() {
        return (Map<String, Object>) cast.toJson();
    }
}
