package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.span.ByteSpan;

/**
 * The typed records of 03 §1. Every record has a typed ID, metadata and direct references. No record
 * carries a gender: pronoun evidence is kept per perspective ({@link Pronoun}) and never resolved into
 * an attribute of an agent (CLM-05).
 */
public sealed interface OntRecord {
    /** The record's ID. */
    Rid id();

    /** The record's metadata. */
    Meta meta();

    /** Every record this one references directly. */
    List<Rid> refs();

    /** Kinds of agent (03 §1). */
    enum AgentKind { BIOLOGICAL, ARTIFICIAL, COLLECTIVE, NONHUMAN, UNRESOLVED }

    /** Event completion (02 §3: an undertaking is not a completion). */
    enum Completion { COMPLETED, NOT_COMPLETED, UNDERTAKEN, ALLEGED, UNKNOWN }

    /** Polarity (CLM-02). */
    enum Polarity { POSITIVE, NEGATIVE }

    /** Modality (CLM-02). */
    enum Modality { ACTUAL, POSSIBLE, REQUIRED, CONDITIONAL, DESIRED, COUNTERFACTUAL }

    /** Discourse (CLM-02). */
    enum Discourse { NARRATION, QUOTATION, THOUGHT, RECOLLECTION, DREAM, EMBEDDED_FICTION }

    /** Channel of an utterance. */
    enum Channel { SPEECH, WRITING, SIGN, THOUGHT, DOCUMENT }

    /** Mode of uptake. */
    enum Mode { HEARD, READ, SAW, TOLD, OVERHEARD, PRESENT_ONLY }

    /** Reasoning stages (03 §3 step 4), plus conclusions grounds can support. */
    enum Stage { ACCESS, RECEPTION, COMPREHENSION, ACCEPTANCE, RECALL, AVAILABILITY, TRUTH, INFERENCE, DECEPTION, IDENTITY }

    /** Ground direction. */
    enum Direction { SUPPORTS, OPPOSES, QUALIFIES }

    /** What a leaf ground resolves to (03 §1). */
    enum Leaf { SPAN, WORLD_RULE, PRIVATE_DECISION, ASSUMPTION, DERIVED }

    /** Interval axes kept independent (03 §2). */
    enum Axis { WORLD_VALIDITY, DISCLOSURE, ACQUISITION, REVISION, STORY }

    /** Relations between records. */
    enum RelationKind {
        /** Reviewed same-agent equivalence: closes transitively inside a compatible domain. */
        SAME_AGENT,
        /** Explicit distinctness: blocks closure. */
        DISTINCT,
        /** Reviewed same-event alignment. */
        SAME_EVENT,
        /** Two places are one place. */
        SAME_PLACE,
        /** Non-transitive relations. */
        HEARSAY, TRUST, DISGUISE, RESPONSIBILITY, KNOWLEDGE
    }

    /** Identity-transition aspects (03 §2). */
    enum Aspect { MEMORY, PHYSICAL_STATE, ABILITIES, OBLIGATIONS, RECOGNITION, KNOWLEDGE, PERSONALITY }

    /** How an aspect carries across a transition. */
    enum Carry { PRESERVED, LOST, DISPUTED, UNKNOWN }

    /**
     * A bounded interval on one axis; null bounds are open.
     *
     * @param axis  axis
     * @param lower lower bound or null
     * @param upper upper bound or null
     */
    record Interval(Axis axis, Long lower, Long upper) {
        /** Validates. */
        public Interval {
            Objects.requireNonNull(axis, "axis");
            if (lower != null && upper != null && lower > upper) {
                throw new IllegalArgumentException("empty interval");
            }
        }

        /** Unknown on an axis. */
        public static Interval open(Axis axis) {
            return new Interval(axis, null, null);
        }

        /** A point. */
        public static Interval at(Axis axis, long t) {
            return new Interval(axis, t, t);
        }

        /** True when the intervals can share a point. */
        public boolean mayOverlap(Interval o) {
            return axis == o.axis && (upper == null || o.lower == null || upper >= o.lower)
                    && (o.upper == null || lower == null || o.upper >= lower);
        }

        /** True when this interval contains t. */
        public boolean contains(long t) {
            return (lower == null || lower <= t) && (upper == null || t <= upper);
        }
    }

    /**
     * Frame of a proposition or event: world, branch and discourse.
     *
     * @param world     world
     * @param branch    branch
     * @param discourse discourse
     */
    record Frame(String world, String branch, Discourse discourse) {
        /** Narration in a world and branch. */
        public static Frame narration(String world, String branch) {
            return new Frame(world, branch, Discourse.NARRATION);
        }

        /** True when two frames can be compared for author-side conflict. */
        public boolean compatible(Frame o) {
            return world.equals(o.world) && branch.equals(o.branch);
        }
    }

    /** An exact occurrence within an item revision. */
    record Occurrence(Rid id, Meta meta, String item, String itemRevision, List<ByteSpan> spans, String layer, int ordinal)
            implements OntRecord {
        /** Copies. */
        public Occurrence {
            spans = List.copyOf(spans);
        }

        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }

    /** An agent with candidate kinds. Deliberately no gender. */
    record Agent(Rid id, Meta meta, Set<AgentKind> kindCandidates) implements OntRecord {
        /** Copies. */
        public Agent {
            kindCandidates = kindCandidates.isEmpty() ? Set.of() // declaration order (F2)
                    : java.util.Collections.unmodifiableSet(java.util.EnumSet.copyOf(Set.copyOf(kindCandidates)));
        }

        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }

    /** One embodiment or presentation episode. */
    record Form(Rid id, Meta meta, String episode, String medium, List<String> visibleFeatures) implements OntRecord {
        /** Copies. */
        public Form {
            visibleFeatures = List.copyOf(visibleFeatures);
        }

        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }

    /** A role slot in a context. */
    record Role(Rid id, Meta meta, String slot, String context, String function) implements OntRecord {
        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }

    /** An agent's tenure of a role or form. */
    record Tenure(Rid id, Meta meta, Rid agent, Rid roleOrForm, Interval interval, List<Rid> grounds) implements OntRecord {
        /** Copies. */
        public Tenure {
            grounds = List.copyOf(grounds);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(agent, roleOrForm));
            r.addAll(grounds);
            return r;
        }
    }

    /** An event candidate anchored to an occurrence (null when author-private). */
    record Event(Rid id, Meta meta, Rid occurrence, String predicate, Map<String, Rid> roles, Interval interval, Rid place,
                 Completion completion, Frame frame) implements OntRecord {
        /** Copies, sorted. */
        public Event {
            roles = new TreeMap<>(roles);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>();
            if (occurrence != null) {
                r.add(occurrence);
            }
            r.addAll(roles.values());
            if (place != null) {
                r.add(place);
            }
            return r;
        }
    }

    /** A state of a bearer during an interval. */
    record State(Rid id, Meta meta, String episode, Rid bearer, String property, String value, Interval interval)
            implements OntRecord {
        @Override
        public List<Rid> refs() {
            return List.of(bearer);
        }
    }

    /** A signed proposition: predicate, typed arguments, polarity, modality, anchor and frame. */
    record Proposition(Rid id, Meta meta, String predicate, Map<String, Rid> args, Polarity polarity, Modality modality,
                       Rid temporalAnchor, Frame frame) implements OntRecord {
        /** Copies, sorted. */
        public Proposition {
            args = new TreeMap<>(args);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(args.values());
            if (temporalAnchor != null) {
                r.add(temporalAnchor);
            }
            return r;
        }
    }

    /** One communicative act with its own ordered units. */
    record Utterance(Rid id, Meta meta, Rid event, List<Rid> speakerCandidates, Channel channel, List<Rid> units)
            implements OntRecord {
        /** Copies. */
        public Utterance {
            speakerCandidates = List.copyOf(speakerCandidates);
            units = List.copyOf(units);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>();
            if (event != null) {
                r.add(event);
            }
            r.addAll(speakerCandidates);
            r.addAll(units);
            return r;
        }
    }

    /** A content unit with its propositions and the unit it relays, if any. */
    record Unit(Rid id, Meta meta, Rid expression, List<Rid> propositions, Rid parentAttribution) implements OntRecord {
        /** Copies. */
        public Unit {
            propositions = List.copyOf(propositions);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(propositions);
            if (expression != null) {
                r.add(expression);
            }
            if (parentAttribution != null) {
                r.add(parentAttribution);
            }
            return r;
        }
    }

    /**
     * A recipient's uptake of an utterance: which units (or unknown), how, and when acquired.
     *
     * @param unitsKnown false when the received units are not established (presence only)
     */
    record Uptake(Rid id, Meta meta, Rid agent, Rid utterance, List<Rid> units, boolean unitsKnown, Mode mode,
                  Interval acquired, List<Rid> grounds) implements OntRecord {
        /** Copies. */
        public Uptake {
            units = List.copyOf(units);
            grounds = List.copyOf(grounds);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(agent, utterance));
            r.addAll(units);
            r.addAll(grounds);
            return r;
        }
    }

    /**
     * A ground: support, opposition or qualification of a conclusion at a stage, by a versioned rule,
     * from parents, under assumptions, optionally from one agent's perspective.
     */
    record Ground(Rid id, Meta meta, Rid conclusion, Stage stage, Direction direction, String rule, List<Rid> parents,
                  Leaf leaf, List<String> assumptions, Rid perspective, String note) implements OntRecord {
        /** Copies. */
        public Ground {
            parents = List.copyOf(parents);
            assumptions = List.copyOf(assumptions);
            if (leaf != Leaf.DERIVED && !parents.isEmpty() && leaf != Leaf.SPAN) {
                throw new IllegalArgumentException("only derived or span grounds have parents");
            }
            if (leaf == Leaf.DERIVED && parents.isEmpty()) {
                throw new IllegalArgumentException("a derived ground needs parents");
            }
            if (leaf == Leaf.ASSUMPTION && assumptions.isEmpty()) {
                throw new IllegalArgumentException("an assumption ground must label its assumption");
            }
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(conclusion));
            r.addAll(parents);
            if (perspective != null) {
                r.add(perspective);
            }
            return r;
        }
    }

    /** An issue: question kind, anchored subjects, aspect, cutoff and lineage. */
    record Issue(Rid id, Meta meta, String questionKind, List<Rid> subjects, String aspect, long cutoff, List<Rid> lineage)
            implements OntRecord {
        /** Copies. */
        public Issue {
            subjects = List.copyOf(subjects);
            lineage = List.copyOf(lineage);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(subjects);
            r.addAll(lineage);
            return r;
        }
    }

    /** One immutable decision action (a reversal creates a successor). */
    record Decision(Rid id, Meta meta, Rid issue, String actor, String action, String exactAnswer, String origin,
                    List<Rid> basis, Rid predecessor) implements OntRecord {
        /** Copies. */
        public Decision {
            basis = List.copyOf(basis);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(issue));
            r.addAll(basis);
            if (predecessor != null) {
                r.add(predecessor);
            }
            return r;
        }
    }

    /** A relation between two records, reviewed or not, with grounds. */
    record Relation(Rid id, Meta meta, RelationKind kind, Rid a, Rid b, boolean reviewed, List<Rid> grounds)
            implements OntRecord {
        /** Copies. */
        public Relation {
            grounds = List.copyOf(grounds);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(a, b));
            r.addAll(grounds);
            return r;
        }
    }

    /**
     * Pronoun evidence for a candidate referent from one perspective (a speaker, or null for the
     * narrator). Kept per perspective; never resolved into a gender attribute.
     */
    record Pronoun(Rid id, Meta meta, Rid occurrence, Rid candidate, String pronoun, Rid perspective) implements OntRecord {
        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(occurrence, candidate));
            if (perspective != null) {
                r.add(perspective);
            }
            return r;
        }
    }

    /** An identity transition: each aspect preserved, lost, disputed or unknown, with grounds per aspect. */
    record Transition(Rid id, Meta meta, Rid agent, Rid fromForm, Rid toForm, Map<Aspect, Carry> carries,
                      Map<Aspect, List<Rid>> grounds) implements OntRecord {
        /** Defaults every unstated aspect to UNKNOWN and requires grounds for every other value. */
        public Transition {
            EnumMap<Aspect, Carry> c = new EnumMap<>(Aspect.class);
            for (Aspect a : Aspect.values()) {
                c.put(a, carries.getOrDefault(a, Carry.UNKNOWN));
            }
            EnumMap<Aspect, List<Rid>> g = new EnumMap<>(Aspect.class);
            grounds.forEach((k, v) -> g.put(k, List.copyOf(v)));
            for (Map.Entry<Aspect, Carry> e : c.entrySet()) {
                if (e.getValue() != Carry.UNKNOWN && g.getOrDefault(e.getKey(), List.of()).isEmpty()) {
                    throw new IllegalArgumentException(e.getKey() + " is " + e.getValue() + " without evidence");
                }
            }
            carries = java.util.Collections.unmodifiableMap(c);
            grounds = java.util.Collections.unmodifiableMap(g);
        }

        @Override
        public List<Rid> refs() {
            List<Rid> r = new ArrayList<>(List.of(agent, fromForm, toForm));
            grounds.values().forEach(r::addAll);
            return r;
        }
    }

    /** A place. */
    record Place(Rid id, Meta meta, String label) implements OntRecord {
        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }

    /** A physical object. */
    record Thing(Rid id, Meta meta, String label) implements OntRecord {
        @Override
        public List<Rid> refs() {
            return List.of();
        }
    }
}
