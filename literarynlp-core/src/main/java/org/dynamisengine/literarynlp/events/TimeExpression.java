package org.dynamisengine.literarynlp.events;

import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Citation;

/**
 * A date, time or duration as written. Values are only what the words state; a missing year stays
 * missing here and is inferred, with its own evidence, by the editorial checks.
 *
 * @param citation   the expression
 * @param kind       what kind of expression it is
 * @param year       stated year, or null
 * @param month      stated month 1 to 12, or null
 * @param day        stated day of month, or null
 * @param minDays    for a relative or duration expression, the shortest span it allows in days, or null
 * @param maxDays    the longest span, or null
 * @param direction  for a relative expression: +1 later, -1 earlier, 0 unknown
 * @param exact      whether the span is exact ("two days later") rather than vague ("some days later")
 * @param era        for an era date, the era name as written, else null
 * @param eraYear    for an era date, the year of the era as written, else null
 * @param season     a season word if stated ("winter"), else null
 * @param sentenceIndex sentence of the paragraph containing it
 */
public record TimeExpression(Citation citation, Kind kind, Integer year, Integer month, Integer day, Integer minDays,
                             Integer maxDays, int direction, boolean exact, String era, Integer eraYear, String season,
                             int sentenceIndex) implements JsonWritable {

    /** Kinds of expression. */
    public enum Kind {
        /** Day, month and year. */
        ABSOLUTE,
        /** Day and month without a year. */
        ABSOLUTE_NO_YEAR,
        /** A month, with or without a year. */
        MONTH,
        /** A year alone. */
        YEAR,
        /** Relative to another time: "some days later", "last winter". */
        RELATIVE,
        /** A span: "for three days". */
        DURATION,
        /** A date in a non-Gregorian era, preserved as written: "Meiji 4". */
        ERA
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("kind", kind.name());
        m.put("citation", citation.toJson());
        if (year != null) {
            m.put("year", year);
        }
        if (month != null) {
            m.put("month", month);
        }
        if (day != null) {
            m.put("day", day);
        }
        if (minDays != null) {
            m.put("minDays", minDays);
            m.put("maxDays", maxDays);
            m.put("direction", direction);
            m.put("exact", exact);
        }
        if (era != null) {
            m.put("era", era);
            m.put("eraYear", eraYear);
        }
        if (season != null) {
            m.put("season", season);
        }
        return m;
    }
}
