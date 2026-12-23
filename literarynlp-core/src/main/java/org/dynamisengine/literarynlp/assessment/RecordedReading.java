package org.dynamisengine.literarynlp.assessment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;

/**
 * A recorded literary reading (schema {@code literarynlp.recorded-reading.v1}): reader identity and
 * version, settings, declared coverage and ordered entries. In LIT-002 the only reader is a recorded,
 * invented fixture: replaying it proves the workflow, never reading quality (AD-05).
 *
 * @param reader   reader identity
 * @param settings reader settings
 * @param complete true when the reader declares it read every visible item
 * @param source   what was read: the source manifest digest and view
 * @param entries  ordered entries
 */
public record RecordedReading(Reader reader, Map<String, Object> settings, boolean complete, Map<String, Object> source,
                              List<Entry> entries) {
    /** Schema. */
    public static final String SCHEMA = "literarynlp.recorded-reading.v1";

    /**
     * Reader identity.
     *
     * @param id      reader ID
     * @param version reader version
     * @param kind    RECORDED (replayed fixture) or LIVE (LIT-003 and later)
     */
    public record Reader(String id, String version, String kind) {
        /** Canonical form. */
        public Map<String, Object> toCanonical() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("version", version);
            m.put("kind", kind);
            return m;
        }
    }

    /**
     * One reader entry.
     *
     * @param id     entry ID
     * @param kind   observation, expectation, interpretation or question
     * @param text   the reader's words
     * @param quotes exact quotations the entry rests on
     * @param extra  question fields (topic, alternatives, why, priority, dependsOn)
     */
    public record Entry(String id, String kind, String text, List<String> quotes, Map<String, Object> extra) {
        /** Copies. */
        public Entry {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(kind, "kind");
            quotes = List.copyOf(quotes);
            extra = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(extra))); // key order (F2)
        }

        /** Canonical form. */
        public Map<String, Object> toCanonical() {
            Map<String, Object> m = new LinkedHashMap<>(extra);
            m.put("id", id);
            m.put("kind", kind);
            m.put("text", text);
            m.put("quotes", new ArrayList<Object>(quotes));
            return m;
        }
    }

    /** Copies. */
    public RecordedReading {
        settings = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(settings))); // key order (F2)
        source = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(source)));
        entries = List.copyOf(entries);
    }

    /** Parses a recorded reading from canonical JSON bytes. */
    @SuppressWarnings("unchecked")
    public static Outcome<RecordedReading> parse(byte[] bytes) {
        Map<String, Object> m;
        try {
            m = CanonicalJson.parseCanonicalObject(bytes);
        } catch (RuntimeException e) {
            return Outcome.refused(Status.INVALID_INPUT, "not canonical JSON: " + e.getMessage());
        }
        if (!SCHEMA.equals(m.get("schema"))) {
            return Outcome.refused(Status.UNSUPPORTED, "unsupported reading schema " + m.get("schema"));
        }
        try {
            Map<String, Object> r = (Map<String, Object>) m.get("reader");
            Reader reader = new Reader((String) r.get("id"), (String) r.get("version"), (String) r.get("kind"));
            List<Entry> entries = new ArrayList<>();
            for (Object o : (List<Object>) m.get("entries")) {
                Map<String, Object> e = new LinkedHashMap<>((Map<String, Object>) o);
                String id = (String) e.remove("id");
                String kind = (String) e.remove("kind");
                String text = (String) e.remove("text");
                List<String> quotes = (List<String>) (List<?>) e.remove("quotes");
                entries.add(new Entry(id, kind, text, quotes == null ? List.of() : quotes, e));
            }
            return Outcome.complete(new RecordedReading(reader, (Map<String, Object>) m.getOrDefault("settings", Map.of()),
                    Boolean.TRUE.equals(m.get("complete")), (Map<String, Object>) m.getOrDefault("source", Map.of()),
                    entries));
        } catch (RuntimeException e) {
            return Outcome.refused(Status.INVALID_INPUT, "malformed recorded reading: " + e);
        }
    }

    /** The same recording with other entries (for derived test cases and prefix reports). */
    public RecordedReading withEntries(List<Entry> es, boolean isComplete) {
        return new RecordedReading(reader, settings, isComplete, source, es);
    }

    /** Entries of the question kind. */
    public List<Entry> questions() {
        return entries.stream().filter(e -> "question".equals(e.kind())).toList();
    }
}
