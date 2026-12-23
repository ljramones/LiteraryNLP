package org.dynamisengine.literarynlp.run;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;

/**
 * Everything an application may hold for an author: sources for several universes, private
 * decisions, interview answers and an author profile. Services receive the whole workspace, as a real
 * application would hand it over, and must use only what their scope permits. A first reading uses
 * only the snapshot of its own universe; decisions, answers and the profile are never inputs to it.
 *
 * @param sources   snapshot per universe
 * @param decisions private decision records (opaque here)
 * @param answers   interview answers (opaque here)
 * @param profile   author profile (AD-03; never an input to a reader)
 */
public record Workspace(Map<String, SourceSnapshot> sources, List<Map<String, Object>> decisions,
                        List<String> answers, Map<String, Object> profile) {

    /** Copies. */
    public Workspace {
        sources = Collections.unmodifiableMap(new TreeMap<>(sources));
        decisions = List.copyOf(decisions);
        answers = List.copyOf(answers);
        profile = Collections.unmodifiableMap(new TreeMap<>(profile));
    }

    /** A workspace with one source and nothing else. */
    public static Workspace of(SourceSnapshot snapshot) {
        return new Workspace(Map.of(snapshot.manifest().universe(), snapshot), List.of(), List.of(), Map.of());
    }
}
