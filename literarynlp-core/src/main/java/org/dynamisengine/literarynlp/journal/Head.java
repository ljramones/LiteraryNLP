package org.dynamisengine.literarynlp.journal;

import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * K9 committed head: the generation, the sequence of the last committed record and that record's
 * hash. Writers name the head they expect; a new operation commits only against the current head.
 *
 * @param generation active generation, 1 or more
 * @param sequence   last committed sequence, 0 for an empty generation
 * @param record     hex hash of the last committed record, 64 zeros for an empty generation
 */
public record Head(long generation, long sequence, String record) {
    /** Hash of "no record". */
    public static final String NONE = "0".repeat(64);
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

    /** Validates. */
    public Head {
        if (generation < 1 || sequence < 0 || record == null || !HEX.matcher(record).matches()) {
            throw new IllegalArgumentException("invalid head");
        }
    }

    /** Empty head of a generation. */
    public static Head empty(long generation) {
        return new Head(generation, 0, NONE);
    }

    /** Raw hash bytes. */
    public byte[] recordBytes() {
        return HexFormat.of().parseHex(record);
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("generation", generation);
        m.put("sequence", sequence);
        m.put("record", record);
        return m;
    }

    /** Reads the canonical form. */
    public static Head fromCanonical(Map<String, Object> m) {
        return new Head((Long) Objects.requireNonNull(m.get("generation")), (Long) Objects.requireNonNull(m.get("sequence")),
                (String) Objects.requireNonNull(m.get("record")));
    }
}
