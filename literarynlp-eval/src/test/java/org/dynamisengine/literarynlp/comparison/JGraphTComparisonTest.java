package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.events.Relationship;
import org.dynamisengine.literarynlp.events.Relationships;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.jgrapht.Graph;
import org.jgrapht.GraphPath;
import org.jgrapht.alg.shortestpath.BFSShortestPath;
import org.jgrapht.graph.Pseudograph;
import org.junit.jupiter.api.Test;

/**
 * Task 5: JGraphT breadth-first shortest paths against the core {@link Relationships#path} on the
 * relationship graph of each story (every ordered pair of vertices, with and without the retrospective
 * identity view folding entities together), and on a seeded synthetic graph of a few hundred edges.
 * Shortest paths are not unique, so the invariant compared is reachability and hop count; identical edge
 * sequences are counted as well.
 */
class JGraphTComparisonTest {

    /** An edge object with identity semantics, so parallel relationships stay distinct in a multigraph. */
    static final class RelEdge {
        private final Relationship relationship;

        RelEdge(Relationship relationship) {
            this.relationship = relationship;
        }

        Relationship relationship() {
            return relationship;
        }
    }

    private static Graph<String, RelEdge> graph(List<Relationship> rels, UnaryOperator<String> canonical) {
        Graph<String, RelEdge> g = new Pseudograph<>(RelEdge.class);
        for (Relationship r : rels) {
            String a = canonical.apply(r.a());
            String b = canonical.apply(r.b());
            g.addVertex(a);
            g.addVertex(b);
            g.addEdge(a, b, new RelEdge(r));
        }
        return g;
    }

    /** Compares every ordered vertex pair; returns pairs, reachable pairs, agreements and identical edge sequences. */
    private static Map<String, Object> compare(List<Relationship> rels, UnaryOperator<String> canonical, int maxPairs, long seed) {
        Graph<String, RelEdge> g = graph(rels, canonical);
        BFSShortestPath<String, RelEdge> bfs = new BFSShortestPath<>(g);
        List<String> vertices = new ArrayList<>(g.vertexSet());
        List<String[]> pairs = new ArrayList<>();
        for (String a : vertices) {
            for (String b : vertices) {
                pairs.add(new String[] {a, b});
            }
        }
        if (pairs.size() > maxPairs) {
            java.util.Collections.shuffle(pairs, new Random(seed));
            pairs = pairs.subList(0, maxPairs);
        }
        int reachable = 0;
        int agree = 0;
        int sameEdges = 0;
        List<String> disagreements = new ArrayList<>();
        long coreNanos = 0;
        long jgraphtNanos = 0;
        for (String[] p : pairs) {
            long t0 = System.nanoTime();
            Optional<List<Relationship>> core = Relationships.path(rels, p[0], p[1], canonical);
            long t1 = System.nanoTime();
            GraphPath<String, RelEdge> jp = bfs.getPath(p[0], p[1]);
            long t2 = System.nanoTime();
            coreNanos += t1 - t0;
            jgraphtNanos += t2 - t1;
            boolean ok = core.isPresent() == (jp != null) && (jp == null || core.get().size() == jp.getLength());
            if (ok && core.isPresent() && validChain(core.get(), p[0], p[1], canonical)) {
                List<Relationship> theirs = jp.getEdgeList().stream().map(RelEdge::relationship).toList();
                sameEdges += theirs.equals(core.get()) ? 1 : 0;
            } else if (ok && core.isPresent()) {
                ok = false;
            }
            reachable += jp != null ? 1 : 0;
            agree += ok ? 1 : 0;
            if (!ok) {
                disagreements.add(p[0] + " -> " + p[1] + ": core " + core.map(List::size).orElse(-1) + ", jgrapht "
                        + (jp == null ? -1 : jp.getLength()));
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("relationships", rels.size());
        m.put("vertices", vertices.size());
        m.put("orderedPairs", pairs.size());
        m.put("reachablePairs", reachable);
        m.put("pairsAgreeingOnReachabilityAndLength", agree);
        m.put("pairsWithIdenticalEdgeSequence", sameEdges);
        m.put("disagreements", disagreements);
        m.put("coreMs", Math.round(coreNanos / 1e4) / 100.0);
        m.put("jgraphtMs", Math.round(jgraphtNanos / 1e4) / 100.0);
        return m;
    }

    /** True when the relationships form a connected chain from {@code from} to {@code to}. */
    private static boolean validChain(List<Relationship> path, String from, String to, UnaryOperator<String> canonical) {
        String at = canonical.apply(from);
        for (Relationship r : path) {
            String a = canonical.apply(r.a());
            String b = canonical.apply(r.b());
            if (a.equals(at)) {
                at = b;
            } else if (b.equals(at)) {
                at = a;
            } else {
                return false;
            }
        }
        return at.equals(canonical.apply(to));
    }

    @Test
    void storyGraphsGiveTheSameShortestPaths() {
        Map<String, Object> report = Json.obj();
        for (String set : EvalSupport.SETS) {
            Book book = EvalSupport.book(set);
            Analysis a = Analyzer.analyze(book);
            List<Relationship> rels = a.relationships();
            Retrospective retro = Retrospective.of(a, FirstReading.read(book), AuthorKnowledge.of(EvalSupport.setting(set)));
            Map<String, Object> m = Json.obj();
            Map<String, Object> plain = compare(rels, UnaryOperator.identity(), Integer.MAX_VALUE, 0);
            Map<String, Object> folded = compare(rels, retro.identity()::canonical, Integer.MAX_VALUE, 0);
            List<String> edges = new ArrayList<>();
            for (Relationship r : rels) {
                edges.add(a.cast().label(r.a()) + " " + r.relation() + " " + a.cast().label(r.b()));
            }
            m.put("edges", edges);
            m.put("entityIds", plain);
            m.put("retrospectiveIdentity", folded);
            report.put(EvalSupport.storyPath(set), m);
            System.out.println("[jgrapht] " + set + ": " + rels.size() + " relationships; ids "
                    + plain.get("pairsAgreeingOnReachabilityAndLength") + "/" + plain.get("orderedPairs")
                    + " pairs agree; retrospective " + folded.get("pairsAgreeingOnReachabilityAndLength") + "/"
                    + folded.get("orderedPairs"));
            assertEquals(plain.get("orderedPairs"), plain.get("pairsAgreeingOnReachabilityAndLength"), set + " " + plain);
            assertEquals(folded.get("orderedPairs"), folded.get("pairsAgreeingOnReachabilityAndLength"), set + " " + folded);
            if (set.equals("dev")) {
                assertTrue(rels.size() >= 3, "the dev story states at least three relationships");
            }
        }
        EvalSupport.writeReport("jgrapht-stories", report);
    }

    @Test
    void seededSyntheticGraphGivesTheSameShortestPaths() {
        Random random = new Random(20261222L);
        List<Relationship> rels = new ArrayList<>();
        int entities = 300;
        for (int i = 0; i < 450; i++) {
            String a = "e" + random.nextInt(entities);
            String b = "e" + random.nextInt(entities);
            rels.add(new Relationship("r" + i + ":" + a + ":" + b, a, "RELATED", b, Event.Stance.NARRATED, "NARRATOR", List.of()));
        }
        // Fold every tenth entity into its neighbour, as an identity view would.
        UnaryOperator<String> canonical = id -> {
            int n = Integer.parseInt(id.substring(1));
            return n % 10 == 9 ? "e" + (n - 1) : id;
        };
        Map<String, Object> report = Json.obj();
        Map<String, Object> plain = compare(rels, UnaryOperator.identity(), 5000, 1L);
        Map<String, Object> folded = compare(rels, canonical, 5000, 2L);
        report.put("seed", 20261222L);
        report.put("entityIds", plain);
        report.put("foldedIdentity", folded);
        report.put("note", "coreMs is Relationships.path rebuilding its adjacency for every pair, as the API does; "
                + "jgraphtMs reuses one prebuilt graph");
        System.out.println("[jgrapht] synthetic: " + plain.get("pairsAgreeingOnReachabilityAndLength") + "/"
                + plain.get("orderedPairs") + " sampled pairs agree (" + plain.get("reachablePairs") + " reachable); folded "
                + folded.get("pairsAgreeingOnReachabilityAndLength") + "/" + folded.get("orderedPairs"));
        assertEquals(plain.get("orderedPairs"), plain.get("pairsAgreeingOnReachabilityAndLength"), plain.toString());
        assertEquals(folded.get("orderedPairs"), folded.get("pairsAgreeingOnReachabilityAndLength"), folded.toString());
        EvalSupport.writeReport("jgrapht-synthetic", report);
    }
}
