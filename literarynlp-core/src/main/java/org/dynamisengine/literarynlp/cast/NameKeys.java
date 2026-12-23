package org.dynamisengine.literarynlp.cast;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Normalised name forms used for matching. */
public final class NameKeys {
    private static final Map<String, String> HONORIFIC = Map.ofEntries(
            Map.entry("mr", "mr"), Map.entry("mr.", "mr"), Map.entry("mister", "mr"),
            Map.entry("mrs", "mrs"), Map.entry("mrs.", "mrs"), Map.entry("missus", "mrs"),
            Map.entry("miss", "miss"), Map.entry("ms", "ms"), Map.entry("ms.", "ms"), Map.entry("mx", "mx"), Map.entry("mx.", "mx"),
            Map.entry("dr", "doctor"), Map.entry("dr.", "doctor"), Map.entry("doctor", "doctor"),
            Map.entry("capt", "captain"), Map.entry("capt.", "captain"), Map.entry("captain", "captain"),
            Map.entry("prof", "professor"), Map.entry("prof.", "professor"), Map.entry("professor", "professor"));

    private NameKeys() {
    }

    /** NFC, lower case, typographic apostrophe folded. */
    public static String normalize(String word) {
        return Normalizer.normalize(word, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replace('\u2019', '\'');
    }

    /** Canonical honorific ("Mr." to "mr", "Capt." to "captain"), or the normalised word. */
    public static String honorific(String title) {
        String n = normalize(title);
        return HONORIFIC.getOrDefault(n, n.endsWith(".") ? n.substring(0, n.length() - 1) : n);
    }

    /** Normalised name parts of a mention, without honorific or modifier. */
    public static List<String> parts(Mention m) {
        List<String> out = new ArrayList<>();
        for (String p : m.nameParts()) {
            out.add(normalize(p));
        }
        return out;
    }

    /** Full key: honorific, epithet and name parts, space separated. */
    public static String key(Mention m, boolean withEpithet) {
        StringBuilder b = new StringBuilder();
        if (m.honorific() != null) {
            b.append(honorific(m.honorific())).append(' ');
        }
        if (withEpithet && m.modifier() != null) {
            b.append(m.modifier()).append(' ');
        }
        b.append(String.join(" ", parts(m)));
        return b.toString();
    }
}
