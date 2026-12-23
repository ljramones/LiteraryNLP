package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.scope.Scope;

/**
 * An immutable, validated set of ontology records. Validation: unique IDs, ID kind matching record type,
 * every reference resolving, and acyclic grounds within the run. A {@link View} is selected before any
 * index is built; records that depend on hidden records are hidden too, so a restricted response omits
 * even the existence of hidden support.
 */
public final class OntologyStore {
    private final Map<Rid, OntRecord> records;
    private final Map<Rid, List<OntRecord.Ground>> groundsFor;

    /**
     * A reasoning view: audience, world, branch and reading cutoff.
     *
     * @param audience audience
     * @param world    world
     * @param branch   branch
     * @param cutoff   last disclosure position included
     */
    public record View(Scope.Audience audience, String world, String branch, long cutoff) {
        /** The author's full view of a world and branch. */
        public static View author(String world, String branch) {
            return new View(Scope.Audience.AUTHOR, world, branch, Long.MAX_VALUE);
        }

        /** A reader's view up to a position. */
        public static View reader(String world, String branch, long cutoff) {
            return new View(Scope.Audience.READER, world, branch, cutoff);
        }
    }

    /**
     * A provenance trace.
     *
     * @param root   traced record
     * @param nodes  grounds visited, depth first, each once
     * @param leaves leaf grounds (spans, world rules, private decisions, labelled assumptions)
     */
    public record Trace(Rid root, List<Rid> nodes, List<Rid> leaves) {
    }

    private OntologyStore(Map<Rid, OntRecord> records) {
        this.records = Collections.unmodifiableMap(records);
        Map<Rid, List<OntRecord.Ground>> g = new HashMap<>();
        for (OntRecord r : records.values()) {
            if (r instanceof OntRecord.Ground gr) {
                g.computeIfAbsent(gr.conclusion(), k -> new ArrayList<>()).add(gr);
            }
        }
        this.groundsFor = g;
    }

    /** Validates and builds a store. */
    public static Outcome<OntologyStore> of(Collection<? extends OntRecord> input) {
        Map<Rid, OntRecord> m = new TreeMap<>();
        for (OntRecord r : input) {
            if (m.put(r.id(), r) != null) {
                return Outcome.refused(Status.INVALID_INPUT, "duplicate record " + r.id());
            }
            if (r.id().kind() != expectedKind(r)) {
                return Outcome.refused(Status.INVALID_INPUT, r.id() + " is not a " + expectedKind(r).name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        for (OntRecord r : m.values()) {
            for (Rid ref : r.refs()) {
                if (!m.containsKey(ref)) {
                    return Outcome.refused(Status.INVALID_INPUT, r.id() + " references missing " + ref);
                }
            }
        }
        String cycle = groundCycle(m);
        if (cycle != null) {
            return Outcome.refused(Status.INVALID_INPUT, "grounds must be acyclic within a run: " + cycle);
        }
        return Outcome.complete(new OntologyStore(m));
    }

    /** Builds a store or throws (for fixtures known to be valid). */
    public static OntologyStore require(Collection<? extends OntRecord> input) {
        Outcome<OntologyStore> o = of(input);
        if (o instanceof Outcome.Complete<OntologyStore> c) {
            return c.result();
        }
        throw new IllegalArgumentException(((Outcome.Refused<OntologyStore>) o).reason());
    }

    static Rid.Kind expectedKind(OntRecord r) {
        return switch (r) {
            case OntRecord.Occurrence x -> Rid.Kind.OCCURRENCE;
            case OntRecord.Agent x -> Rid.Kind.AGENT;
            case OntRecord.Form x -> Rid.Kind.FORM;
            case OntRecord.Role x -> Rid.Kind.ROLE;
            case OntRecord.Tenure x -> Rid.Kind.TENURE;
            case OntRecord.Event x -> Rid.Kind.EVENT;
            case OntRecord.State x -> Rid.Kind.STATE;
            case OntRecord.Proposition x -> Rid.Kind.PROPOSITION;
            case OntRecord.Utterance x -> Rid.Kind.UTTERANCE;
            case OntRecord.Unit x -> Rid.Kind.UNIT;
            case OntRecord.Uptake x -> Rid.Kind.UPTAKE;
            case OntRecord.Ground x -> Rid.Kind.GROUND;
            case OntRecord.Issue x -> Rid.Kind.ISSUE;
            case OntRecord.Decision x -> Rid.Kind.DECISION;
            case OntRecord.Relation x -> Rid.Kind.RELATION;
            case OntRecord.Pronoun x -> Rid.Kind.PRONOUN;
            case OntRecord.Transition x -> Rid.Kind.TRANSITION;
            case OntRecord.Place x -> Rid.Kind.PLACE;
            case OntRecord.Thing x -> Rid.Kind.THING;
        };
    }

    private static String groundCycle(Map<Rid, OntRecord> m) {
        Map<Rid, Integer> state = new HashMap<>();
        for (Rid r : m.keySet()) {
            String c = dfs(r, m, state, new ArrayList<>());
            if (c != null) {
                return c;
            }
        }
        return null;
    }

    private static String dfs(Rid r, Map<Rid, OntRecord> m, Map<Rid, Integer> state, List<Rid> path) {
        Integer s = state.get(r);
        if (s != null) {
            if (s == 1) {
                return path.subList(path.indexOf(r), path.size()) + " -> " + r;
            }
            return null;
        }
        state.put(r, 1);
        path.add(r);
        if (m.get(r) instanceof OntRecord.Ground g) {
            List<Rid> next = new ArrayList<>(g.parents());
            next.add(g.conclusion());
            for (Rid p : next) {
                if (m.get(p) instanceof OntRecord.Ground) {
                    String c = dfs(p, m, state, path);
                    if (c != null) {
                        return c;
                    }
                }
            }
        }
        path.removeLast();
        state.put(r, 2);
        return null;
    }

    /** The records visible in a view, with dependents of hidden records hidden too. */
    public OntologyStore view(View v) {
        Map<Rid, OntRecord> kept = new TreeMap<>();
        for (OntRecord r : records.values()) {
            Meta m = r.meta();
            boolean visible = m.world().equals(v.world()) && m.branch().equals(v.branch()) && m.disclosure() <= v.cutoff()
                    && (m.visibility() == Meta.Visibility.TEXT || v.audience() == Scope.Audience.AUTHOR);
            if (visible) {
                kept.put(r.id(), r);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (OntRecord r : new ArrayList<>(kept.values())) {
                for (Rid ref : r.refs()) {
                    if (!kept.containsKey(ref)) {
                        kept.remove(r.id());
                        changed = true;
                        break;
                    }
                }
            }
        }
        return new OntologyStore(kept);
    }

    /** A record by ID. */
    public Optional<OntRecord> get(Rid id) {
        return Optional.ofNullable(records.get(id));
    }

    /** A record of a type, or throws. */
    public <T extends OntRecord> T require(Rid id, Class<T> type) {
        OntRecord r = records.get(id);
        if (!type.isInstance(r)) {
            throw new IllegalArgumentException("no " + type.getSimpleName() + " " + id + " in this view");
        }
        return type.cast(r);
    }

    /** True when the record is visible here. */
    public boolean has(Rid id) {
        return records.containsKey(id);
    }

    /** All records of a type in ID order. */
    public <T extends OntRecord> List<T> all(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (OntRecord r : records.values()) {
            if (type.isInstance(r)) {
                out.add(type.cast(r));
            }
        }
        return out;
    }

    /** All records in ID order. */
    public Collection<OntRecord> records() {
        return records.values();
    }

    /** Grounds whose conclusion is a record. */
    public List<OntRecord.Ground> groundsFor(Rid conclusion) {
        return groundsFor.getOrDefault(conclusion, List.of());
    }

    /** Traces the grounds supporting or opposing a record down to their leaves. */
    public Trace trace(Rid root) {
        Set<Rid> seen = new LinkedHashSet<>();
        List<Rid> leaves = new ArrayList<>();
        walk(root, seen, leaves, new HashSet<>());
        return new Trace(root, List.copyOf(seen), List.copyOf(leaves));
    }

    private void walk(Rid r, Set<Rid> seen, List<Rid> leaves, Set<Rid> onPath) {
        List<OntRecord.Ground> gs = new ArrayList<>(groundsFor(r));
        if (records.get(r) instanceof OntRecord.Ground g) {
            for (Rid p : g.parents()) {
                if (records.get(p) instanceof OntRecord.Ground pg) {
                    gs.add(pg);
                }
            }
        }
        for (OntRecord.Ground g : gs) {
            if (!seen.add(g.id())) {
                continue;
            }
            if (g.leaf() != OntRecord.Leaf.DERIVED) {
                leaves.add(g.id());
            }
            for (Rid p : g.parents()) {
                walk(p, seen, leaves, onPath);
            }
            walk(g.id(), seen, leaves, onPath);
        }
    }

    /** Separately scored tallies: scripted fixtures never count as extraction (06 step 2). */
    public Map<Meta.Origin, Integer> tallyByOrigin() {
        Map<Meta.Origin, Integer> out = new TreeMap<>();
        for (Meta.Origin o : Meta.Origin.values()) {
            out.put(o, 0);
        }
        for (OntRecord r : records.values()) {
            out.merge(r.meta().origin(), 1, Integer::sum);
        }
        return out;
    }
}
