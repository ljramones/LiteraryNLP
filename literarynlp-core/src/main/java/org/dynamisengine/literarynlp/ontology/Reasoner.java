package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.ontology.OntRecord.Direction;
import org.dynamisengine.literarynlp.ontology.OntRecord.Ground;
import org.dynamisengine.literarynlp.ontology.OntRecord.Mode;
import org.dynamisengine.literarynlp.ontology.OntRecord.Proposition;
import org.dynamisengine.literarynlp.ontology.OntRecord.Stage;
import org.dynamisengine.literarynlp.ontology.OntRecord.Unit;
import org.dynamisengine.literarynlp.ontology.OntRecord.Uptake;
import org.dynamisengine.literarynlp.ontology.OntRecord.Utterance;

/**
 * Bounded reference reasoner for the rule catalog of 03 §3 (R1-R12) over one already-selected view.
 * Every conclusion names its rule and version, decisive premise and counterevidence. Stages are
 * evaluated separately; the strongest supported stage and the first unresolved step are returned.
 * Nothing outside the view is consulted, so hidden support cannot leak into a restricted answer.
 */
public final class Reasoner {
    /** Rule catalog version. */
    public static final String RULES = "1";
    /** The per-path stages, in order. */
    public static final List<Stage> CHAIN = List.of(Stage.ACCESS, Stage.RECEPTION, Stage.COMPREHENSION, Stage.ACCEPTANCE,
            Stage.RECALL, Stage.AVAILABILITY);

    /** Status of one stage (03 §3 step 4). */
    public enum StageStatus { ESTABLISHED, PRESUMED, POSSIBLE, DEFEATED, UNKNOWN, CONTRADICTED }

    /** H10 violation kinds. */
    public enum ViolationKind { HIDDEN_PREMISE, IDENTITY_BRIDGE, UNRECEIVED_CLAUSE, UNAVAILABLE_MEMORY }

    /** Proposition comparison (03 §2, R11). */
    public enum Comparison {
        /** Same typed content, anchor, frame and modality. */
        EQUIVALENT,
        /** Same event, compatible frame, opposite polarity, both author-side. */
        CONFLICT,
        /** Opposite polarity where at least one side is reported speech or thought: not an author-side contradiction. */
        TESTIMONY_DISAGREEMENT,
        /** Same content under different modality: a possibility differs from an assertion. */
        MODALITY_DIFFERS,
        /** Different events or incompatible frames: no conflict to examine. */
        UNRELATED,
        /** Related but not decidable here. */
        UNRESOLVED
    }

    /**
     * One stage result.
     *
     * @param stage    stage
     * @param status   status
     * @param rule     rule and version, e.g. {@code R4@1}
     * @param decisive decisive premise, or null
     * @param counter  counterevidence
     * @param note     explanation free of hidden content
     */
    public record StageResult(Stage stage, StageStatus status, String rule, Rid decisive, List<Rid> counter, String note) {
        /** Copies. */
        public StageResult {
            counter = List.copyOf(counter);
        }

        boolean supported() {
            return status == StageStatus.ESTABLISHED || status == StageStatus.PRESUMED;
        }
    }

    /**
     * One route by which an agent could hold a proposition.
     *
     * @param uptake          the agent's uptake
     * @param unit            the received unit carrying the proposition
     * @param origin          the originating unit (relays collapse to their origin, R6)
     * @param stages          per-stage results
     * @param strongest       strongest supported stage, or null
     * @param firstUnresolved first unsupported stage, or null
     */
    public record Path(Rid uptake, Rid unit, Rid origin, List<StageResult> stages, Stage strongest, Stage firstUnresolved) {
        /** Copies. */
        public Path {
            stages = List.copyOf(stages);
        }

        /** Result of a stage. */
        public StageResult stage(Stage s) {
            return stages.stream().filter(r -> r.stage() == s).findFirst().orElseThrow();
        }

        int rank() {
            return strongest == null ? -1 : CHAIN.indexOf(strongest);
        }
    }

    /**
     * Assessment of whether an agent holds a proposition at a story position.
     *
     * @param agent           agent
     * @param proposition     proposition
     * @param at              story position
     * @param strongest       strongest supported stage over all paths, or null when there is no route
     * @param firstUnresolved the first step at which evidence runs out
     * @param knows           conservative knowledge label (R5)
     * @param best            the strongest path, or null
     * @param alternatives    other paths
     * @param origins         distinct originating units
     * @param rules           rules applied
     * @param qualifications  gaps and limits that qualify the answer (R12)
     */
    public record Assessment(Rid agent, Rid proposition, long at, Stage strongest, Stage firstUnresolved, boolean knows,
                             Path best, List<Path> alternatives, List<Rid> origins, List<String> rules,
                             List<String> qualifications) {
        /** Copies. */
        public Assessment {
            alternatives = List.copyOf(alternatives);
            origins = List.copyOf(origins);
            rules = List.copyOf(rules);
            qualifications = List.copyOf(qualifications);
        }

        /** Canonical form (contains only records of the view). */
        public Map<String, Object> toCanonical() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("agent", agent.wire());
            m.put("proposition", proposition.wire());
            m.put("at", at);
            m.put("strongest", strongest == null ? "NONE" : strongest.name());
            m.put("firstUnresolved", firstUnresolved == null ? "NONE" : firstUnresolved.name());
            m.put("knows", knows);
            List<Object> paths = new ArrayList<>();
            if (best != null) {
                paths.add(path(best));
            }
            alternatives.forEach(p -> paths.add(path(p)));
            m.put("paths", paths);
            m.put("origins", origins.stream().map(Rid::wire).toList());
            m.put("rules", rules);
            m.put("qualifications", qualifications);
            return m;
        }

        private static Map<String, Object> path(Path p) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("uptake", p.uptake().wire());
            m.put("unit", p.unit().wire());
            m.put("origin", p.origin().wire());
            List<Object> st = new ArrayList<>();
            for (StageResult s : p.stages()) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("stage", s.stage().name());
                x.put("status", s.status().name());
                x.put("rule", s.rule());
                x.put("decisive", s.decisive() == null ? "" : s.decisive().wire());
                x.put("counter", s.counter().stream().map(Rid::wire).toList());
                x.put("note", s.note());
                st.add(x);
            }
            m.put("stages", st);
            return m;
        }
    }

    /**
     * An inference check (R9, R10).
     *
     * @param status  ESTABLISHED (drawn, with a ground), POSSIBLE (available), UNKNOWN (not available)
     * @param missing why it is not available
     * @param rule    rule applied
     */
    public record Inference(StageStatus status, List<String> missing, String rule) {
        /** Copies. */
        public Inference {
            missing = List.copyOf(missing);
        }
    }

    /**
     * An H10 violation.
     *
     * @param kind   kind
     * @param record offending premise
     * @param note   explanation
     */
    public record Violation(ViolationKind kind, Rid record, String note) {
    }

    private final OntologyStore store;
    private final boolean gapsInScope;

    /**
     * A reasoner over a view.
     *
     * @param view        the already-filtered view
     * @param gapsInScope true when unwritten, planned or withheld material lies inside the question's scope
     */
    public Reasoner(OntologyStore view, boolean gapsInScope) {
        this.store = view;
        this.gapsInScope = gapsInScope;
    }

    private static String rule(int n) {
        return "R" + n + "@" + RULES;
    }

    /** Assesses whether an agent holds a proposition at a story position. */
    public Assessment assess(Rid agent, Rid proposition, long at) {
        List<Path> paths = new ArrayList<>();
        for (Unit u : store.all(Unit.class)) {
            if (!u.propositions().contains(proposition)) {
                continue;
            }
            for (Uptake up : store.all(Uptake.class)) {
                if (!up.agent().equals(agent)) {
                    continue;
                }
                Utterance ut = store.require(up.utterance(), Utterance.class);
                boolean carries = up.unitsKnown() ? up.units().contains(u.id()) : ut.units().contains(u.id());
                if (carries) {
                    paths.add(path(agent, proposition, up, u, at));
                }
            }
        }
        paths.sort(Comparator.comparingInt(Path::rank).reversed().thenComparing(p -> p.uptake().wire()));
        List<Rid> origins = origins(proposition);
        Set<String> rules = new TreeSet<>();
        paths.forEach(p -> p.stages().forEach(s -> rules.add(s.rule())));
        if (origins.size() > 0) {
            rules.add(rule(6));
        }
        List<String> qualifications = new ArrayList<>();
        if (paths.isEmpty()) {
            rules.add(rule(12));
            qualifications.add(gapsInScope
                    ? "no route in the written text; unwritten or withheld material is in scope, so absence is not impossibility"
                    : "no route in this view");
            return new Assessment(agent, proposition, at, null, Stage.ACCESS, false, null, List.of(), origins,
                    List.copyOf(rules), qualifications);
        }
        Path best = paths.getFirst();
        boolean knows = best.firstUnresolved() == null
                && best.stage(Stage.ACCEPTANCE).status() == StageStatus.ESTABLISHED && truthEstablished(proposition);
        rules.add(rule(5));
        if (best.firstUnresolved() == null && !knows) {
            qualifications.add("belief without independently established truth in scope: knowledge is not claimed");
        }
        return new Assessment(agent, proposition, at, best.strongest(), best.firstUnresolved(), knows, best,
                paths.subList(1, paths.size()), origins, List.copyOf(rules), qualifications);
    }

    /** True when the text in this view establishes a proposition (a narration-side truth ground, unopposed). */
    public boolean textEstablishes(Rid proposition) {
        return truthEstablished(proposition);
    }

    private boolean truthEstablished(Rid proposition) {
        boolean support = false;
        for (Ground g : store.groundsFor(proposition)) {
            if (g.stage() == Stage.TRUTH && g.perspective() == null) {
                if (g.direction() == Direction.OPPOSES) {
                    return false;
                }
                support |= g.direction() == Direction.SUPPORTS;
            }
        }
        return support;
    }

    private List<Ground> grounds(Rid conclusion, Stage stage, Rid perspective) {
        List<Ground> out = new ArrayList<>();
        for (Ground g : store.groundsFor(conclusion)) {
            if (g.stage() == stage && (perspective == null || g.perspective() == null || g.perspective().equals(perspective))) {
                out.add(g);
            }
        }
        return out;
    }

    private static List<Rid> ids(List<Ground> gs, Direction d) {
        return gs.stream().filter(g -> g.direction() == d).map(Ground::id).toList();
    }

    private Path path(Rid agent, Rid proposition, Uptake up, Unit u, long at) {
        List<StageResult> st = new ArrayList<>();
        // R1 access.
        List<Ground> acc = grounds(up.id(), Stage.ACCESS, agent);
        List<Rid> accOpp = new ArrayList<>(ids(acc, Direction.OPPOSES));
        for (OntRecord.State s : store.all(OntRecord.State.class)) {
            if (s.bearer().equals(agent) && "awake".equals(s.property()) && "false".equals(s.value())
                    && s.interval().mayOverlap(up.acquired())) {
                accOpp.add(s.id());
            }
        }
        StageResult access;
        List<Rid> otherRoute = ids(grounds(up.id(), Stage.RECEPTION, agent), Direction.SUPPORTS);
        if (!accOpp.isEmpty() && !otherRoute.isEmpty()) {
            access = new StageResult(Stage.ACCESS, StageStatus.ESTABLISHED, rule(1), otherRoute.getFirst(), accOpp,
                    "the ordinary route is blocked, but another route is evidenced");
        } else if (!accOpp.isEmpty()) {
            access = new StageResult(Stage.ACCESS, StageStatus.DEFEATED, rule(1), null, accOpp,
                    "sleep or a barrier defeats the ordinary route");
        } else if (up.mode() == Mode.PRESENT_ONLY) {
            access = new StageResult(Stage.ACCESS, StageStatus.PRESUMED, rule(1), up.id(), List.of(),
                    "presumed opportunity as a present participant");
        } else {
            access = new StageResult(Stage.ACCESS, StageStatus.ESTABLISHED, rule(1), up.id(), List.of(), "explicit "
                    + up.mode().name().toLowerCase(java.util.Locale.ROOT));
        }
        st.add(access);
        // R2 receipt.
        List<Ground> rec = grounds(up.id(), Stage.RECEPTION, agent);
        StageResult reception;
        if (access.status() == StageStatus.DEFEATED) {
            reception = new StageResult(Stage.RECEPTION, StageStatus.DEFEATED, rule(1), null, accOpp,
                    "no other channel is evidenced");
        } else if (up.unitsKnown() && up.units().contains(u.id()) && up.mode() != Mode.PRESENT_ONLY) {
            reception = new StageResult(Stage.RECEPTION, StageStatus.ESTABLISHED, rule(2), up.id(), List.of(),
                    "explicit perception of this unit");
        } else {
            reception = new StageResult(Stage.RECEPTION, StageStatus.POSSIBLE, rule(2), null, List.of(),
                    "presence does not establish receipt of this content");
        }
        st.add(reception);
        // R3 comprehension.
        List<Ground> comp = grounds(up.id(), Stage.COMPREHENSION, agent);
        StageResult comprehension;
        if (!reception.supported()) {
            comprehension = new StageResult(Stage.COMPREHENSION, StageStatus.UNKNOWN, rule(3), null, List.of(),
                    "not received");
        } else if (!ids(comp, Direction.OPPOSES).isEmpty()) {
            comprehension = new StageResult(Stage.COMPREHENSION, StageStatus.DEFEATED, rule(3), null,
                    ids(comp, Direction.OPPOSES), "misunderstood");
        } else if (!ids(comp, Direction.QUALIFIES).isEmpty()) {
            comprehension = new StageResult(Stage.COMPREHENSION, StageStatus.UNKNOWN, rule(3), null,
                    ids(comp, Direction.QUALIFIES), "comprehension is left open");
        } else if (!ids(comp, Direction.SUPPORTS).isEmpty()) {
            comprehension = new StageResult(Stage.COMPREHENSION, StageStatus.ESTABLISHED, rule(3),
                    ids(comp, Direction.SUPPORTS).getFirst(), List.of(), "a faithful response supports understanding");
        } else {
            comprehension = new StageResult(Stage.COMPREHENSION, StageStatus.POSSIBLE, rule(3), null, List.of(),
                    "comprehension is not stated");
        }
        st.add(comprehension);
        // R4 acceptance.
        List<Ground> acceptG = new ArrayList<>(grounds(up.id(), Stage.ACCEPTANCE, agent));
        for (Ground g : grounds(proposition, Stage.ACCEPTANCE, agent)) {
            if (agent.equals(g.perspective())) {
                acceptG.add(g);
            }
        }
        StageResult acceptance;
        if (!comprehension.supported()) {
            acceptance = new StageResult(Stage.ACCEPTANCE, StageStatus.UNKNOWN, rule(4), null, List.of(),
                    "comprehension is not established");
        } else if (!ids(acceptG, Direction.OPPOSES).isEmpty()) {
            acceptance = new StageResult(Stage.ACCEPTANCE, StageStatus.DEFEATED, rule(4), null,
                    ids(acceptG, Direction.OPPOSES), "rejected");
        } else if (!ids(acceptG, Direction.SUPPORTS).isEmpty()) {
            acceptance = new StageResult(Stage.ACCEPTANCE, StageStatus.ESTABLISHED, rule(4),
                    ids(acceptG, Direction.SUPPORTS).getFirst(), List.of(), "explicit acceptance");
        } else {
            acceptance = new StageResult(Stage.ACCEPTANCE, StageStatus.UNKNOWN, rule(4), null, List.of(),
                    relayed(agent, u) ? "repeated the claim; repetition alone is not acceptance" : "no evidence of acceptance");
        }
        st.add(acceptance);
        // R7 recall and availability.
        List<Rid> forgot = new ArrayList<>();
        for (OntRecord.State s : store.all(OntRecord.State.class)) {
            if (s.bearer().equals(agent) && "forgot".equals(s.property()) && proposition.wire().equals(s.value())
                    && s.interval().contains(at) && up.acquired().upper() != null && s.interval().lower() != null
                    && up.acquired().upper() < s.interval().lower()) {
                forgot.add(s.id());
            }
        }
        StageResult recall;
        if (!acceptance.supported()) {
            recall = new StageResult(Stage.RECALL, StageStatus.UNKNOWN, rule(7), null, List.of(), "not held");
        } else if (!forgot.isEmpty()) {
            recall = new StageResult(Stage.RECALL, StageStatus.DEFEATED, rule(7), null, forgot,
                    "forgotten since; the past receipt is not erased");
        } else {
            recall = new StageResult(Stage.RECALL, StageStatus.PRESUMED, rule(7), acceptance.decisive(), List.of(),
                    "no evidence of forgetting");
        }
        st.add(recall);
        StageResult availability;
        if (up.acquired().lower() != null && up.acquired().lower() > at) {
            availability = new StageResult(Stage.AVAILABILITY, StageStatus.UNKNOWN, rule(7), null, List.of(),
                    "acquired after this point");
        } else if (recall.status() == StageStatus.DEFEATED) {
            availability = new StageResult(Stage.AVAILABILITY, StageStatus.DEFEATED, rule(7), null, forgot,
                    "not currently available");
        } else if (recall.supported()) {
            availability = new StageResult(Stage.AVAILABILITY, StageStatus.PRESUMED, rule(7), recall.decisive(), List.of(),
                    "available at this point");
        } else {
            availability = new StageResult(Stage.AVAILABILITY, StageStatus.UNKNOWN, rule(7), null, List.of(), "not held");
        }
        st.add(availability);
        Stage strongest = null;
        Stage first = null;
        for (StageResult r : st) {
            if (r.supported() && first == null) {
                strongest = r.stage();
            } else if (first == null) {
                first = r.stage();
            }
        }
        return new Path(up.id(), u.id(), origin(u.id()), st, strongest, first);
    }

    private boolean relayed(Rid agent, Unit u) {
        Rid root = origin(u.id());
        for (Utterance ut : store.all(Utterance.class)) {
            if (!ut.speakerCandidates().contains(agent)) {
                continue;
            }
            for (Rid x : ut.units()) {
                Unit relay = store.require(x, Unit.class);
                if (relay.parentAttribution() != null && origin(relay.id()).equals(root)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The originating unit of a unit (R6: relays retain their ancestry). */
    public Rid origin(Rid unit) {
        Rid r = unit;
        Set<Rid> seen = new TreeSet<>();
        while (true) {
            Unit u = store.require(r, Unit.class);
            if (u.parentAttribution() == null || !seen.add(r)) {
                return r;
            }
            r = u.parentAttribution();
        }
    }

    /** Distinct originating accounts of a proposition (R6). */
    public List<Rid> origins(Rid proposition) {
        Set<Rid> out = new TreeSet<>();
        for (Unit u : store.all(Unit.class)) {
            if (u.propositions().contains(proposition)) {
                out.add(origin(u.id()));
            }
        }
        return List.copyOf(out);
    }

    /** True when the agent has comprehended content asserting that the relation's two sides coincide (R9). */
    public boolean bridgeVisible(Rid agent, OntRecord.Relation relation, long at) {
        for (Proposition p : store.all(Proposition.class)) {
            if (p.predicate().startsWith("same-") && Set.copyOf(p.args().values()).equals(Set.of(relation.a(), relation.b()))
                    && p.polarity() == OntRecord.Polarity.POSITIVE) {
                Assessment a = assess(agent, p.id(), at);
                if (a.best() != null && a.best().stage(Stage.COMPREHENSION).status() == StageStatus.ESTABLISHED) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether an inference is available to an agent, and whether it was drawn (R9, R10). */
    public Inference infer(Rid agent, List<Rid> premises, List<Rid> bridges, Rid conclusion, long at) {
        List<String> missing = new ArrayList<>();
        for (Rid p : premises) {
            if (!store.has(p)) {
                missing.add(p.wire() + " is not available in this view");
                continue;
            }
            Assessment a = assess(agent, p, at);
            if (a.best() == null || !a.best().stage(Stage.ACCEPTANCE).supported()
                    || !a.best().stage(Stage.AVAILABILITY).supported()) {
                missing.add(p.wire() + " is not held by the agent (first unresolved: " + a.firstUnresolved() + ")");
            }
        }
        for (Rid b : bridges) {
            if (!(store.get(b).orElse(null) instanceof OntRecord.Relation rel) || !bridgeVisible(agent, rel, at)) {
                missing.add(b.wire() + " has no agent-visible bridge");
            }
        }
        if (!missing.isEmpty()) {
            return new Inference(StageStatus.UNKNOWN, missing, rule(9));
        }
        boolean drawn = store.has(conclusion) && !ids(grounds(conclusion, Stage.INFERENCE, agent), Direction.SUPPORTS)
                .stream().filter(g -> agent.equals(store.require(g, Ground.class).perspective())).toList().isEmpty();
        return new Inference(drawn ? StageStatus.ESTABLISHED : StageStatus.POSSIBLE, List.of(), rule(10));
    }

    /** H10: every premise of a derivation credited to an agent must be available to that agent. */
    public List<Violation> perspective(Rid agent, List<Rid> derivation, long at) {
        List<Violation> out = new ArrayList<>();
        for (Rid r : derivation) {
            OntRecord rec = store.get(r).orElse(null);
            if (rec == null) {
                out.add(new Violation(ViolationKind.HIDDEN_PREMISE, r, "not available in this view"));
                continue;
            }
            switch (rec) {
                case Proposition p -> {
                    Assessment a = assess(agent, p.id(), at);
                    if (a.best() == null || !a.best().stage(Stage.RECEPTION).supported()) {
                        out.add(new Violation(ViolationKind.HIDDEN_PREMISE, r, "the agent never received it"));
                    } else if (a.best().stage(Stage.AVAILABILITY).status() == StageStatus.DEFEATED
                            || a.best().stage(Stage.AVAILABILITY).status() == StageStatus.UNKNOWN
                            && a.best().stage(Stage.ACCEPTANCE).supported()) {
                        out.add(new Violation(ViolationKind.UNAVAILABLE_MEMORY, r, "not available at this point"));
                    }
                }
                case OntRecord.Relation rel -> {
                    if (!bridgeVisible(agent, rel, at)) {
                        out.add(new Violation(ViolationKind.IDENTITY_BRIDGE, r, "the identity is not visible to the agent"));
                    }
                }
                case Unit u -> {
                    boolean received = store.all(Uptake.class).stream().anyMatch(up -> up.agent().equals(agent)
                            && up.unitsKnown() && up.units().contains(u.id()) && up.mode() != Mode.PRESENT_ONLY);
                    if (!received) {
                        out.add(new Violation(ViolationKind.UNRECEIVED_CLAUSE, r, "the agent did not receive this unit"));
                    }
                }
                case Ground g when g.leaf() == OntRecord.Leaf.PRIVATE_DECISION -> out.add(
                        new Violation(ViolationKind.HIDDEN_PREMISE, r, "an author decision is not character knowledge"));
                default -> {
                }
            }
        }
        return out;
    }

    /** Compares two signed propositions (03 §2, R11). */
    public Comparison compare(Rid a, Rid b) {
        Proposition p = store.require(a, Proposition.class);
        Proposition q = store.require(b, Proposition.class);
        if (!p.predicate().equals(q.predicate()) || !p.args().equals(q.args())) {
            return Comparison.UNRESOLVED;
        }
        if (p.temporalAnchor() == null || q.temporalAnchor() == null || !p.temporalAnchor().equals(q.temporalAnchor())
                || !p.frame().compatible(q.frame())) {
            return Comparison.UNRELATED;
        }
        if (p.modality() != q.modality()) {
            return Comparison.MODALITY_DIFFERS;
        }
        if (p.polarity() == q.polarity()) {
            return p.frame().discourse() == q.frame().discourse() ? Comparison.EQUIVALENT : Comparison.UNRESOLVED;
        }
        boolean authorSide = p.frame().discourse() == OntRecord.Discourse.NARRATION
                && q.frame().discourse() == OntRecord.Discourse.NARRATION;
        return authorSide ? Comparison.CONFLICT : Comparison.TESTIMONY_DISAGREEMENT;
    }

    /**
     * R8: a lie finding needs the speaker's contrary belief and a ground for intent to deceive. Silence,
     * error or a prohibition on speech is insufficient.
     */
    public Inference lie(Rid speaker, Rid unit, long at) {
        Unit u = store.require(unit, Unit.class);
        List<String> missing = new ArrayList<>();
        boolean contrary = false;
        for (Rid p : u.propositions()) {
            for (Proposition q : store.all(Proposition.class)) {
                if (q.id().equals(p)) {
                    continue;
                }
                Proposition pp = store.require(p, Proposition.class);
                if (pp.predicate().equals(q.predicate()) && pp.args().equals(q.args()) && pp.polarity() != q.polarity()) {
                    Assessment a = assess(speaker, q.id(), at);
                    boolean believed = a.best() != null && a.best().stage(Stage.ACCEPTANCE).status() == StageStatus.ESTABLISHED;
                    boolean own = !ids(grounds(q.id(), Stage.ACCEPTANCE, speaker), Direction.SUPPORTS).isEmpty();
                    contrary |= believed || own;
                }
            }
        }
        if (!contrary) {
            missing.add("no evidence that the speaker believed otherwise");
        }
        if (ids(grounds(unit, Stage.DECEPTION, speaker), Direction.SUPPORTS).isEmpty()) {
            missing.add("no evidence of intent to deceive");
        }
        return new Inference(missing.isEmpty() ? StageStatus.ESTABLISHED : StageStatus.UNKNOWN, missing, rule(8));
    }
}
