package org.dynamisengine.literarynlp.run;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * K11 pinned environment facts that can change results: library version, Java feature release,
 * Unicode version and locale policy. Nothing machine-specific appears here.
 */
public final class Environment {
    /** Library version written into run manifests. */
    public static final String LIBRARY_VERSION = "0.2.0";

    private Environment() {
    }

    /** Java feature release, e.g. {@code 25}. */
    public static String javaFeature() {
        return Integer.toString(Runtime.version().feature());
    }

    /**
     * Unicode version of the running JDK's character data, from the documented JDK release mapping,
     * confirmed by a probe character added in that version; {@code unknown} when the probe disagrees.
     */
    public static String unicodeVersion() {
        int f = Runtime.version().feature();
        if (f >= 24) {
            // U+1FAE9 FACE WITH BAGS UNDER EYES was added in Unicode 16.0.
            return Character.isDefined(0x1FAE9) ? "16.0" : "unknown";
        }
        if (f >= 22) {
            return "15.1";
        }
        if (f >= 20) {
            return "15.0";
        }
        return "unknown";
    }

    /** Canonical environment record. */
    public static Map<String, Object> canonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("library", LIBRARY_VERSION);
        m.put("java", javaFeature());
        m.put("unicode", unicodeVersion());
        m.put("locale", "ROOT");
        return m;
    }
}
