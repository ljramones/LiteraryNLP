package org.dynamisengine.literarynlp.assessment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K12 sealed assessment. The seal binds kind, source revision (projection digest), visible scope,
 * reader identity and version, settings, coverage, content and replay provenance; the ID is derived
 * from the seal. Presentation is a separate durable event naming this exact assessment.
 *
 * @param id             assessment ID ({@code as} + 20 hex of the seal)
 * @param kind           {@code literary-assessment} or {@code prefix-report}
 * @param sourceRevision projection digest
 * @param visibleScope   public scope form
 * @param reader         reader identity
 * @param settings       reader settings
 * @param coverage       projection and reader coverage
 * @param entries        reader entries
 * @param replay         true when the reading was replayed from a recording
 * @param content        content digest
 * @param seal           seal digest
 */
public record SealedAssessment(String id, String kind, String sourceRevision, Map<String, Object> visibleScope,
                               RecordedReading.Reader reader, Map<String, Object> settings, Map<String, Object> coverage,
                               List<RecordedReading.Entry> entries, boolean replay, TypedDigest content, TypedDigest seal) {
    /** Schema. */
    public static final String SCHEMA = "literarynlp.assessment.v1";
    /** Full assessment. */
    public static final String LITERARY = "literary-assessment";
    /** Prefix report (first reading through a boundary): never interview-eligible. */
    public static final String PREFIX = "prefix-report";

    /** Copies. */
    public SealedAssessment {
        visibleScope = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(visibleScope))); // key order (F2)
        settings = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(settings)));
        coverage = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(Map.copyOf(coverage)));
        entries = List.copyOf(entries);
    }

    static TypedDigest contentOf(List<RecordedReading.Entry> entries) {
        List<Object> list = new ArrayList<>();
        entries.forEach(e -> list.add(e.toCanonical()));
        return TypedDigest.ofCanonical(DigestDomain.ASSESSMENT_CONTENT, Map.of("entries", list));
    }

    static Map<String, Object> sealed(String kind, String sourceRevision, Map<String, Object> scope,
                                      RecordedReading.Reader reader, Map<String, Object> settings,
                                      Map<String, Object> coverage, TypedDigest content, boolean replay) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", SCHEMA);
        m.put("kind", kind);
        m.put("sourceRevision", sourceRevision);
        m.put("visibleScope", scope);
        m.put("reader", reader.toCanonical());
        m.put("settings", settings);
        m.put("coverage", coverage);
        m.put("content", content.wire());
        m.put("replay", replay);
        return m;
    }

    /** True when the content and seal recompute to the stored values. */
    public boolean verify() {
        TypedDigest c = contentOf(entries);
        return c.equals(content) && TypedDigest.ofCanonical(DigestDomain.ASSESSMENT_SEAL,
                sealed(kind, sourceRevision, visibleScope, reader, settings, coverage, c, replay)).equals(seal)
                && id.equals("as" + seal.prefix(20));
    }

    /** True when both the projection and the reader covered every visible item. */
    public boolean complete() {
        return Boolean.TRUE.equals(coverage.get("projectionComplete")) && Boolean.TRUE.equals(coverage.get("readerComplete"));
    }

    /** Canonical form (stored in the journal at seal time). */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = sealed(kind, sourceRevision, visibleScope, reader, settings, coverage, content, replay);
        m.put("id", id);
        m.put("seal", seal.wire());
        List<Object> es = new ArrayList<>();
        entries.forEach(e -> es.add(e.toCanonical()));
        m.put("entries", es);
        return m;
    }

    /** Reads the canonical form. */
    @SuppressWarnings("unchecked")
    public static SealedAssessment fromCanonical(Map<String, Object> m) {
        Map<String, Object> r = (Map<String, Object>) m.get("reader");
        List<RecordedReading.Entry> es = new ArrayList<>();
        for (Object o : (List<Object>) m.get("entries")) {
            Map<String, Object> e = new LinkedHashMap<>((Map<String, Object>) o);
            String id = (String) e.remove("id");
            String kind = (String) e.remove("kind");
            String text = (String) e.remove("text");
            List<String> quotes = (List<String>) (List<?>) e.remove("quotes");
            es.add(new RecordedReading.Entry(id, kind, text, quotes, e));
        }
        return new SealedAssessment((String) m.get("id"), (String) m.get("kind"), (String) m.get("sourceRevision"),
                (Map<String, Object>) m.get("visibleScope"),
                new RecordedReading.Reader((String) r.get("id"), (String) r.get("version"), (String) r.get("kind")),
                (Map<String, Object>) m.get("settings"), (Map<String, Object>) m.get("coverage"), es,
                Boolean.TRUE.equals(m.get("replay")), TypedDigest.parse((String) m.get("content")),
                TypedDigest.parse((String) m.get("seal")));
    }
}
