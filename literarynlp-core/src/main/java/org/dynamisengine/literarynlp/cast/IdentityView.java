package org.dynamisengine.literarynlp.cast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which entities are one individual in a given view. The first-reading view has no assertions at
 * all; the retrospective view applies narrator-asserted identities, the author's approved aliases
 * and the author's decisions, with this precedence:
 * author "different" &gt; author "same" &gt; setting alias &gt; narrator "different" &gt; narrator "same".
 * A "same" assertion that would join two individuals kept apart by a stronger "different" is not
 * applied and is reported as a conflict.
 */
public final class IdentityView {

    /** Where an assertion comes from, strongest first. */
    public enum Source {
        /** An author decision. */
        AUTHOR,
        /** An alias approved in the author's setting. */
        SETTING,
        /** Stated by the narrator. */
        TEXT
    }

    /**
     * One identity assertion.
     *
     * @param a      first entity
     * @param b      second entity
     * @param same   true for "same individual", false for "different individuals"
     * @param source where it comes from
     * @param reason short explanation or the id of the decision or proposal
     */
    public record Assertion(String a, String b, boolean same, Source source, String reason) {
    }

    private final Map<String, String> parent = new HashMap<>();
    private final List<Assertion> applied = new ArrayList<>();
    private final List<Assertion> conflicts = new ArrayList<>();
    private final Map<String, Integer> order = new HashMap<>();
    private final Cast cast;
    /**
     * Members of every group in order of introduction, keyed by representative. The view changes only
     * while it is constructed, so the groups are computed once afterwards (null until then).
     */
    private Map<String, List<String>> groups;

    private IdentityView(Cast cast, List<Assertion> assertions) {
        this.cast = cast;
        int i = 0;
        for (CastEntity e : cast.entities()) {
            parent.put(e.id(), e.id());
            order.put(e.id(), i++);
        }
        List<Assertion> sorted = new ArrayList<>(assertions);
        sorted.removeIf(a -> !parent.containsKey(a.a()) || !parent.containsKey(a.b()) || a.a().equals(a.b()));
        sorted.sort(Comparator.comparingInt((Assertion a) -> a.source().ordinal()));
        List<Assertion> different = new ArrayList<>();
        // Pass 1: "different" constraints, by precedence, then "same" merges that do not break a stronger constraint.
        List<Assertion> pending = new ArrayList<>();
        for (Assertion a : sorted) {
            if (!a.same()) {
                different.add(a);
                applied.add(a);
            } else {
                pending.add(a);
            }
        }
        for (Assertion a : pending) {
            if (violates(a, different)) {
                conflicts.add(a);
                continue;
            }
            union(a.a(), a.b());
            applied.add(a);
        }
        List<String> ids = new ArrayList<>(parent.keySet());
        ids.sort(Comparator.comparingInt(order::get));
        Map<String, List<String>> g = new HashMap<>();
        for (String id : ids) {
            g.computeIfAbsent(find(id), k -> new ArrayList<>()).add(id);
        }
        groups = g;
    }

    /** A view with no assertions: every entity stands alone. */
    public static IdentityView none(Cast cast) {
        return new IdentityView(cast, List.of());
    }

    /** A view applying the given assertions. */
    public static IdentityView of(Cast cast, List<Assertion> assertions) {
        return new IdentityView(cast, assertions);
    }

    /** Narrator-asserted identities from a cast's proposals, as assertions. */
    public static List<Assertion> textAssertions(Cast cast) {
        List<Assertion> out = new ArrayList<>();
        for (IdentityProposal p : cast.proposals()) {
            if (p.basis() == IdentityProposal.Basis.TEXT_ASSERTED || p.basis() == IdentityProposal.Basis.TEXT_DISTINGUISHED) {
                out.add(new Assertion(p.a(), p.b(), p.polarity() == IdentityProposal.Polarity.SAME, Source.TEXT, p.id()));
            }
        }
        return out;
    }

    private boolean violates(Assertion same, List<Assertion> different) {
        Set<String> ga = group(same.a());
        Set<String> gb = group(same.b());
        for (Assertion d : different) {
            // A "different" blocks a "same" from an equal or weaker source.
            if (d.source().ordinal() > same.source().ordinal()) {
                continue;
            }
            boolean crosses = ga.contains(d.a()) && gb.contains(d.b()) || ga.contains(d.b()) && gb.contains(d.a());
            if (crosses) {
                return true;
            }
        }
        return false;
    }

    private String find(String x) {
        String p = parent.get(x);
        if (p == null) {
            return x;
        }
        while (!p.equals(parent.get(p))) {
            p = parent.get(p);
        }
        return p;
    }

    private void union(String a, String b) {
        String ra = find(a);
        String rb = find(b);
        if (ra.equals(rb)) {
            return;
        }
        if (order.get(ra) <= order.get(rb)) {
            parent.put(rb, ra);
        } else {
            parent.put(ra, rb);
        }
    }

    /**
     * The member whose label names the group: the named member with the most mentions, else the
     * representative.
     */
    public String labelEntity(String entityId) {
        String best = canonical(entityId);
        int bestScore = -1;
        for (String id : group(entityId)) {
            CastEntity e = cast.entity(id).orElse(null);
            if (e == null) {
                continue;
            }
            int score = (e.origin() == CastEntity.Origin.NAMED ? 100000 : 0) + e.mentionIds().size();
            if (score > bestScore) {
                bestScore = score;
                best = id;
            }
        }
        return best;
    }

    /** The display label of an entity's group. */
    public String label(String entityId) {
        return cast.label(labelEntity(entityId));
    }

    /** The representative entity: the earliest introduced member of the group. */
    public String canonical(String entityId) {
        return find(entityId);
    }

    /** Whether two entities are one individual in this view. */
    public boolean same(String a, String b) {
        return find(a).equals(find(b));
    }

    /** All entities in the group of {@code entityId}, in order of introduction. */
    public Set<String> group(String entityId) {
        String root = find(entityId);
        if (groups != null) {
            List<String> frozen = groups.get(root);
            return frozen == null ? new LinkedHashSet<>() : new LinkedHashSet<>(frozen);
        }
        List<String> members = new ArrayList<>();
        for (String id : parent.keySet()) {
            if (find(id).equals(root)) {
                members.add(id);
            }
        }
        members.sort(Comparator.comparingInt(order::get));
        return new LinkedHashSet<>(members);
    }

    /** Groups with more than one member, keyed by representative. */
    public Map<String, Set<String>> merges() {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>(parent.keySet());
        ids.sort(Comparator.comparingInt(order::get));
        for (String id : ids) {
            Set<String> g = group(id);
            if (g.size() > 1) {
                out.putIfAbsent(find(id), g);
            }
        }
        return out;
    }

    /** Assertions applied, in precedence order. */
    public List<Assertion> applied() {
        return List.copyOf(applied);
    }

    /** "Same" assertions refused because a stronger "different" keeps the individuals apart. */
    public List<Assertion> conflicts() {
        return List.copyOf(conflicts);
    }
}
