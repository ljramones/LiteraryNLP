package org.dynamisengine.literarynlp.revision;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K10 / INT-06 topic: the same aspect about anchored subjects within a defined scope. Subjects are
 * stable local identities (never spellings), so a topic survives renaming, restarts, model changes,
 * edits and paraphrases. "Did she lie?" and "Could she hear?" are different aspects.
 *
 * @param world    world (topics are per world: AD-03 keeps worlds separate)
 * @param kind     subject kind, e.g. identity, speaker, event
 * @param subjects stable subject identities, sorted
 * @param aspect   normalized aspect
 */
public record Topic(String world, String kind, List<String> subjects, String aspect) {
    /** Sorts and validates. */
    public Topic {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(aspect, "aspect");
        subjects = List.copyOf(new TreeSet<>(subjects));
        if (subjects.isEmpty()) {
            throw new IllegalArgumentException("a topic needs at least one subject");
        }
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("world", world);
        m.put("kind", kind);
        m.put("subjects", new ArrayList<Object>(subjects));
        m.put("aspect", aspect);
        return m;
    }

    /** Reads the canonical form. */
    @SuppressWarnings("unchecked")
    public static Topic fromCanonical(Map<String, Object> m) {
        return new Topic((String) m.get("world"), (String) m.get("kind"), (List<String>) (List<?>) m.get("subjects"),
                (String) m.get("aspect"));
    }

    /** The same topic with each subject replaced by its canonical identity (aliases, merged names). */
    public Topic canonical(java.util.function.UnaryOperator<String> alias) {
        return new Topic(world, kind, subjects.stream().map(alias).toList(), aspect);
    }

    /** Stable key. */
    public TypedDigest key() {
        return TypedDigest.ofCanonical(DigestDomain.TOPIC, toCanonical());
    }

    /** True when another topic shares the aspect and some, but not all, subjects: an uncertain overlap. */
    public boolean overlapsUncertainly(Topic o) {
        if (!world.equals(o.world) || !kind.equals(o.kind) || !aspect.equals(o.aspect) || subjects.equals(o.subjects)) {
            return false;
        }
        for (String s : subjects) {
            if (o.subjects.contains(s)) {
                return true;
            }
        }
        return false;
    }
}
