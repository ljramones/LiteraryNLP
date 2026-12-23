package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.ontology.OntRecord.Relation;
import org.dynamisengine.literarynlp.ontology.OntRecord.RelationKind;

/**
 * Identity constraints (03 §2). Only reviewed same-agent equivalence closes transitively, and only
 * inside a compatible domain (one world and branch). Explicit distinctness blocks closure, and the
 * blocking path is displayed. Hearsay, trust, disguise, responsibility and knowledge never close.
 */
public final class IdentityGraph {
    private final List<Relation> same;
    private final List<Relation> distinct;
    private final List<Relation> other;

    private IdentityGraph(List<Relation> same, List<Relation> distinct, List<Relation> other) {
        this.same = List.copyOf(same);
        this.distinct = List.copyOf(distinct);
        this.other = List.copyOf(other);
    }

    /** Builds the graph from a view, refusing a closure that would merge a distinct pair. */
    public static Outcome<IdentityGraph> of(OntologyStore view) {
        IdentityGraph g = new IdentityGraph(List.of(), List.of(), List.of());
        for (Relation r : view.all(Relation.class)) {
            Outcome<IdentityGraph> next = g.with(r);
            if (!(next instanceof Outcome.Complete<IdentityGraph> c)) {
                return next;
            }
            g = c.result();
        }
        return Outcome.complete(g);
    }

    /** Adds a relation; a reviewed same-agent link that contradicts distinctness is refused with its path. */
    public Outcome<IdentityGraph> with(Relation r) {
        List<Relation> s = new ArrayList<>(same);
        List<Relation> d = new ArrayList<>(distinct);
        List<Relation> o = new ArrayList<>(other);
        switch (r.kind()) {
            case SAME_AGENT -> {
                if (!r.reviewed()) {
                    o.add(r);
                } else {
                    s.add(r);
                }
            }
            case DISTINCT -> d.add(r);
            default -> o.add(r);
        }
        IdentityGraph g = new IdentityGraph(s, d, o);
        for (Relation x : d) {
            List<Relation> path = g.samePath(x.a(), x.b(), domain(x));
            if (path != null) {
                List<String> shown = new ArrayList<>();
                path.forEach(p -> shown.add(p.a().wire() + " = " + p.b().wire() + " (" + p.id().wire() + ")"));
                return Outcome.refused(Status.CONFLICT, "reviewed equivalence " + String.join(", ", shown)
                        + " contradicts distinctness " + x.a().wire() + " != " + x.b().wire() + " (" + x.id().wire() + ")");
            }
        }
        return Outcome.complete(g);
    }

    private static String domain(Relation r) {
        return r.meta().world() + "/" + r.meta().branch();
    }

    /** True when a and b are the same agent by reviewed closure within the domain. */
    public boolean sameAgent(Rid a, Rid b, String world, String branch) {
        return a.equals(b) || samePath(a, b, world + "/" + branch) != null;
    }

    /** The reviewed equivalence class of an agent within a domain, sorted. */
    public Set<Rid> sameAs(Rid a, String world, String branch) {
        Set<Rid> out = new TreeSet<>();
        Deque<Rid> q = new ArrayDeque<>(List.of(a));
        String dom = world + "/" + branch;
        while (!q.isEmpty()) {
            Rid x = q.pop();
            if (!out.add(x)) {
                continue;
            }
            for (Relation r : same) {
                if (domain(r).equals(dom)) {
                    if (r.a().equals(x)) {
                        q.push(r.b());
                    } else if (r.b().equals(x)) {
                        q.push(r.a());
                    }
                }
            }
        }
        return out;
    }

    /** Direct, non-transitive relations of a kind from a record. */
    public List<Rid> direct(RelationKind kind, Rid from) {
        List<Rid> out = new ArrayList<>();
        for (Relation r : other) {
            if (r.kind() == kind && r.a().equals(from)) {
                out.add(r.b());
            }
        }
        return out;
    }

    private List<Relation> samePath(Rid a, Rid b, String dom) {
        Map<Rid, Relation> via = new HashMap<>();
        Map<Rid, Rid> prev = new LinkedHashMap<>();
        Deque<Rid> q = new ArrayDeque<>(List.of(a));
        prev.put(a, a);
        while (!q.isEmpty()) {
            Rid x = q.removeFirst();
            if (x.equals(b)) {
                List<Relation> path = new ArrayList<>();
                for (Rid c = b; !c.equals(a); c = prev.get(c)) {
                    path.addFirst(via.get(c));
                }
                return path;
            }
            for (Relation r : same) {
                if (!domain(r).equals(dom)) {
                    continue;
                }
                Rid y = r.a().equals(x) ? r.b() : r.b().equals(x) ? r.a() : null;
                if (y != null && !prev.containsKey(y)) {
                    prev.put(y, x);
                    via.put(y, r);
                    q.addLast(y);
                }
            }
        }
        return null;
    }
}
