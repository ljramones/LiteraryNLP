package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.ontology.OntRecord.AgentKind;
import org.dynamisengine.literarynlp.ontology.OntRecord.Axis;
import org.dynamisengine.literarynlp.ontology.OntRecord.Channel;
import org.dynamisengine.literarynlp.ontology.OntRecord.Direction;
import org.dynamisengine.literarynlp.ontology.OntRecord.Discourse;
import org.dynamisengine.literarynlp.ontology.OntRecord.Frame;
import org.dynamisengine.literarynlp.ontology.OntRecord.Interval;
import org.dynamisengine.literarynlp.ontology.OntRecord.Leaf;
import org.dynamisengine.literarynlp.ontology.OntRecord.Modality;
import org.dynamisengine.literarynlp.ontology.OntRecord.Mode;
import org.dynamisengine.literarynlp.ontology.OntRecord.Polarity;
import org.dynamisengine.literarynlp.ontology.OntRecord.Stage;

/** Builder for scripted semantic fixtures (never counted as extraction). */
final class B {
    static final String WORLD = "riverlands";
    static final String BRANCH = "main";
    final List<OntRecord> out = new ArrayList<>();
    long at;
    boolean authorPrivate;

    B at(long t) {
        at = t;
        return this;
    }

    B priv(boolean p) {
        authorPrivate = p;
        return this;
    }

    Meta m() {
        Meta m = Meta.scripted(WORLD, BRANCH, at);
        return authorPrivate ? m.authorPrivate() : m;
    }

    static Rid id(Rid.Kind k, String n) {
        return Rid.of(k, n);
    }

    Rid agent(String n, AgentKind... kinds) {
        Rid r = id(Rid.Kind.AGENT, n);
        out.add(new OntRecord.Agent(r, m(), kinds.length == 0 ? Set.of(AgentKind.BIOLOGICAL) : Set.of(kinds)));
        return r;
    }

    Rid thing(String n) {
        Rid r = id(Rid.Kind.THING, n);
        out.add(new OntRecord.Thing(r, m(), n));
        return r;
    }

    Rid place(String n) {
        Rid r = id(Rid.Kind.PLACE, n);
        out.add(new OntRecord.Place(r, m(), n));
        return r;
    }

    Rid occ(String n, String item) {
        Rid r = id(Rid.Kind.OCCURRENCE, n);
        out.add(new OntRecord.Occurrence(r, m(), item, "sha256:item-content.v1:" + "0".repeat(64),
                List.of(new org.dynamisengine.literarynlp.span.ByteSpan(0, 1)), "text", 0));
        return r;
    }

    Rid prop(String n, String predicate, Map<String, Rid> args, Polarity pol, Modality mod, Rid anchor, Discourse d) {
        Rid r = id(Rid.Kind.PROPOSITION, n);
        out.add(new OntRecord.Proposition(r, m(), predicate, args, pol, mod, anchor, new Frame(WORLD, BRANCH, d)));
        return r;
    }

    Rid prop(String n, String predicate, Map<String, Rid> args) {
        return prop(n, predicate, args, Polarity.POSITIVE, Modality.ACTUAL, null, Discourse.NARRATION);
    }

    Rid unit(String n, Rid parent, Rid... props) {
        Rid r = id(Rid.Kind.UNIT, n);
        out.add(new OntRecord.Unit(r, m(), null, Arrays.asList(props), parent));
        return r;
    }

    Rid utter(String n, Channel ch, List<Rid> speakers, Rid... units) {
        Rid r = id(Rid.Kind.UTTERANCE, n);
        out.add(new OntRecord.Utterance(r, m(), null, speakers, ch, Arrays.asList(units)));
        return r;
    }

    Rid uptake(String n, Rid agent, Rid utt, List<Rid> units, Mode mode, long acquired) {
        Rid r = id(Rid.Kind.UPTAKE, n);
        out.add(new OntRecord.Uptake(r, m(), agent, utt, units == null ? List.of() : units, units != null, mode,
                Interval.at(Axis.STORY, acquired), List.of()));
        return r;
    }

    Rid ground(String n, Rid conclusion, Stage st, Direction d, int rule, Leaf leaf, Rid perspective, Rid... parents) {
        Rid r = id(Rid.Kind.GROUND, n);
        out.add(new OntRecord.Ground(r, m(), conclusion, st, d, "R" + rule + "@1", Arrays.asList(parents), leaf,
                leaf == Leaf.ASSUMPTION ? List.of("labelled assumption") : List.of(), perspective, ""));
        return r;
    }

    Rid event(String n, Rid occurrence, String predicate, Map<String, Rid> roles, long t, OntRecord.Completion c) {
        Rid r = id(Rid.Kind.EVENT, n);
        out.add(new OntRecord.Event(r, m(), occurrence, predicate, roles, Interval.at(Axis.STORY, t), null, c,
                Frame.narration(WORLD, BRANCH)));
        return r;
    }

    Rid state(String n, String episode, Rid bearer, String property, String value, Interval iv) {
        Rid r = id(Rid.Kind.STATE, n);
        out.add(new OntRecord.State(r, m(), episode, bearer, property, value, iv));
        return r;
    }

    Rid relation(String n, OntRecord.RelationKind kind, Rid a, Rid b, boolean reviewed, Rid... grounds) {
        Rid r = id(Rid.Kind.RELATION, n);
        out.add(new OntRecord.Relation(r, m(), kind, a, b, reviewed, Arrays.asList(grounds)));
        return r;
    }

    OntologyStore store() {
        return OntologyStore.require(out);
    }

    OntologyStore author() {
        return store().view(OntologyStore.View.author(WORLD, BRANCH));
    }
}
