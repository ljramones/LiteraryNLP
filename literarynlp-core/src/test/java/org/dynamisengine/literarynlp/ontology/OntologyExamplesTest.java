package org.dynamisengine.literarynlp.ontology;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.ontology.OntRecord.AgentKind;
import org.dynamisengine.literarynlp.ontology.OntRecord.Channel;
import org.dynamisengine.literarynlp.ontology.OntRecord.Direction;
import org.dynamisengine.literarynlp.ontology.OntRecord.Discourse;
import org.dynamisengine.literarynlp.ontology.OntRecord.Leaf;
import org.dynamisengine.literarynlp.ontology.OntRecord.Modality;
import org.dynamisengine.literarynlp.ontology.OntRecord.Mode;
import org.dynamisengine.literarynlp.ontology.OntRecord.Polarity;
import org.dynamisengine.literarynlp.ontology.OntRecord.RelationKind;
import org.dynamisengine.literarynlp.ontology.OntRecord.Stage;
import org.dynamisengine.literarynlp.ontology.Reasoner.StageStatus;
import org.dynamisengine.literarynlp.ontology.Reasoner.ViolationKind;
import org.junit.jupiter.api.Test;

/** 03 §4 worked records and regression pairs, executed as scripted semantic fixtures (CLM, EPI, H10). */
class OntologyExamplesTest {

    // ------------------------------------------------------------------ Letter (shared body, omitted clause, relay)

    static final class Letter {
        final B b = new B();
        Rid iri;
        Rid sen;
        Rid vale;
        Rid cancel;
        Rid hide;
        Rid unHide;
        Rid unCancel;
        Rid forged;
        Rid letter;

        Letter(boolean control, boolean statedComprehension) {
            iri = b.agent("iri");
            sen = b.agent("sen");
            vale = b.agent("vale");
            Rid writer = b.agent("unknown-writer", AgentKind.UNRESOLVED);
            Rid body = b.id(Rid.Kind.FORM, "body-1");
            b.out.add(new OntRecord.Form(body, b.m(), "one body", "body", List.of()));
            Rid persona = b.id(Rid.Kind.FORM, "reed-persona");
            b.out.add(new OntRecord.Form(persona, b.m(), "as Reed", "persona", List.of("name Reed")));
            b.out.add(new OntRecord.Tenure(b.id(Rid.Kind.TENURE, "iri-body"), b.m(), iri, body,
                    OntRecord.Interval.open(OntRecord.Axis.STORY), List.of()));
            b.out.add(new OntRecord.Tenure(b.id(Rid.Kind.TENURE, "sen-body"), b.m(), sen, body,
                    OntRecord.Interval.open(OntRecord.Axis.STORY), List.of()));
            b.out.add(new OntRecord.Tenure(b.id(Rid.Kind.TENURE, "vale-as-reed"), b.m(), vale, persona,
                    OntRecord.Interval.open(OntRecord.Axis.STORY), List.of()));
            Rid council = b.thing("council-meeting");
            Rid key = b.thing("blue-key");
            letter = b.thing("letter");
            cancel = b.prop("council-cancelled", "cancelled", Map.of("subject", council));
            hide = b.prop("hide-blue-key", "hide", Map.of("object", key), Polarity.POSITIVE, Modality.REQUIRED, null,
                    Discourse.NARRATION);
            unCancel = b.unit("letter-cancel", null, cancel);
            unHide = b.unit("letter-hide", null, hide);
            Rid ut = b.utter("letter", Channel.DOCUMENT, List.of(writer), unCancel, unHide);
            b.uptake("iri-reads", iri, ut, List.of(unCancel, unHide), Mode.READ, 10);
            Rid aloudCancel = b.unit("aloud-cancel", unCancel, cancel);
            Rid aloud = b.utter("iri-aloud", Channel.SPEECH, List.of(iri), aloudCancel);
            Rid senHears = b.uptake("sen-hears", sen, aloud, List.of(aloudCancel), Mode.HEARD, 11);
            b.ground("sen-understands", senHears, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, sen);
            b.ground("sen-believes", senHears, Stage.ACCEPTANCE, Direction.SUPPORTS, 4, Leaf.SPAN, sen);
            Rid valeCancel = b.unit("vale-cancel", aloudCancel, cancel);
            b.utter("vale-report", Channel.SPEECH, List.of(vale), valeCancel);
            if (control) {
                Rid senReads = b.uptake("sen-reads", sen, ut, List.of(unCancel, unHide), Mode.READ, 12);
                if (statedComprehension) {
                    b.ground("sen-understands-hide", senReads, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, sen);
                }
            }
            b.at(50);
            forged = b.prop("letter-forged", "forged", Map.of("object", letter));
            Rid narr = b.unit("narration-forged", null, forged);
            b.ground("forgery-told", forged, Stage.TRUTH, Direction.SUPPORTS, 5, Leaf.SPAN, null);
            b.prop("council-met", "met", Map.of("subject", council));
            b.out.add(new OntRecord.Utterance(b.id(Rid.Kind.UTTERANCE, "narration"), b.m(), null, List.of(),
                    Channel.WRITING, List.of(narr)));
        }
    }

    @Test
    void letterSenHeardOnlyTheFirstUnitAndBelievesItWithoutKnowledge() {
        Letter l = new Letter(false, false);
        Reasoner r = new Reasoner(l.b.author(), false);
        Reasoner.Assessment a = r.assess(l.sen, l.cancel, 20);
        assertEquals(Stage.AVAILABILITY, a.strongest());
        assertEquals(StageStatus.ESTABLISHED, a.best().stage(Stage.ACCEPTANCE).status());
        assertFalse(a.knows(), "a forged letter: belief, not knowledge (R5)");
        assertTrue(a.qualifications().get(0).contains("knowledge is not claimed"));
        Reasoner.Assessment hide = r.assess(l.sen, l.hide, 20);
        assertNull(hide.strongest(), "Sen lacks the instruction: a partial relay cannot carry the omitted clause");
        assertEquals(Stage.ACCESS, hide.firstUnresolved());
        assertEquals(List.of(new Reasoner.Violation(ViolationKind.UNRECEIVED_CLAUSE, l.unHide,
                "the agent did not receive this unit")), r.perspective(l.sen, List.of(l.unHide), 20),
                "a shared body does not imply shared reading (H10)");
        assertEquals(Stage.RECEPTION, r.assess(l.iri, l.hide, 20).strongest(), "Iri read it; comprehension not stated");
    }

    @Test
    void letterTheCancellationHasOneDocumentaryOriginDespiteTheRelays() {
        Letter l = new Letter(false, false);
        Reasoner r = new Reasoner(l.b.author(), false);
        assertEquals(List.of(l.unCancel), r.origins(l.cancel), "Vale's report as Reed and the read-aloud are relays (R6)");
    }

    @Test
    void letterCharactersAcquireNothingFromReaderOnlyNarration() {
        Letter l = new Letter(false, false);
        OntologyStore reader = l.b.store().view(OntologyStore.View.reader(B.WORLD, B.BRANCH, 60));
        Reasoner r = new Reasoner(reader, false);
        for (Rid agent : List.of(l.iri, l.sen, l.vale)) {
            assertNull(r.assess(agent, l.forged, 60).strongest());
        }
        assertTrue(r.textEstablishes(l.forged), "the reader learns of the forgery");
        assertFalse(r.textEstablishes(Rid.of(Rid.Kind.PROPOSITION, "council-met")),
                "but not whether the council actually met");
        OntologyStore early = l.b.store().view(OntologyStore.View.reader(B.WORLD, B.BRANCH, 40));
        assertFalse(early.has(l.forged), "not yet disclosed at position 40");
    }

    @Test
    void letterControlReadingBothLinesPermitsComprehensionOnlyIfStatedNeverCompliance() {
        Reasoner unstated = new Reasoner(new Letter(true, false).b.author(), false);
        Letter l = new Letter(true, false);
        Reasoner.Assessment a = unstated.assess(l.sen, l.hide, 20);
        assertEquals(Stage.RECEPTION, a.strongest());
        assertEquals(StageStatus.POSSIBLE, a.best().stage(Stage.COMPREHENSION).status());
        Letter s = new Letter(true, true);
        Reasoner.Assessment b = new Reasoner(s.b.author(), false).assess(s.sen, s.hide, 20);
        assertEquals(Stage.COMPREHENSION, b.strongest());
        assertEquals(Stage.ACCEPTANCE, b.firstUnresolved(), "no automatic possession or compliance");
    }

    // ------------------------------------------------------------------ Map (private identity bridge)

    static final class MapCase {
        final B b = new B();
        Rid sen;
        Rid inOrchard;
        Rid floods;
        Rid endangered;
        Rid bridge;

        MapCase(boolean readsMap, boolean drewIt) {
            sen = b.agent("sen");
            Rid orchard = b.place("orchard");
            Rid garden = b.place("garden");
            Rid key = b.thing("key");
            inOrchard = b.prop("key-in-orchard", "located", Map.of("object", key, "place", orchard));
            floods = b.prop("garden-floods", "will-flood", Map.of("place", garden));
            endangered = b.prop("key-endangered", "endangered", Map.of("object", key));
            Rid u1 = b.unit("told-key", null, inOrchard);
            Rid u2 = b.unit("told-flood", null, floods);
            Rid ut = b.utter("briefing", Channel.SPEECH, List.of(b.agent("steward")), u1, u2);
            Rid up = b.uptake("sen-briefed", sen, ut, List.of(u1, u2), Mode.HEARD, 1);
            b.ground("sen-follows", up, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, sen);
            b.ground("sen-accepts", up, Stage.ACCEPTANCE, Direction.SUPPORTS, 4, Leaf.SPAN, sen);
            b.priv(true);
            Rid decision = b.ground("author-says-same-place", orchard, Stage.IDENTITY, Direction.SUPPORTS, 9,
                    Leaf.PRIVATE_DECISION, null);
            bridge = b.relation("orchard-is-garden", RelationKind.SAME_PLACE, orchard, garden, true, decision);
            b.priv(false);
            if (readsMap) {
                Rid same = b.prop("map-same-place", "same-place", Map.of("a", orchard, "b", garden));
                Rid mu = b.unit("map-legend", null, same);
                Rid map = b.utter("map", Channel.DOCUMENT, List.of(b.agent("cartographer")), mu);
                Rid ru = b.uptake("sen-reads-map", sen, map, List.of(mu), Mode.READ, 2);
                b.ground("sen-understands-map", ru, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, sen);
                if (drewIt) {
                    b.ground("sen-draws-it", endangered, Stage.INFERENCE, Direction.SUPPORTS, 10, Leaf.SPAN, sen);
                }
            }
        }
    }

    @Test
    void mapWithoutAnAgentVisibleBridgeTheDangerCannotBeAttributedToSen() {
        MapCase c = new MapCase(false, false);
        Reasoner r = new Reasoner(c.b.author(), false);
        Reasoner.Inference i = r.infer(c.sen, List.of(c.inOrchard, c.floods), List.of(c.bridge), c.endangered, 5);
        assertEquals(StageStatus.UNKNOWN, i.status());
        assertTrue(i.missing().get(0).contains("no agent-visible bridge"));
        assertEquals(List.of(ViolationKind.IDENTITY_BRIDGE), r.perspective(c.sen,
                List.of(c.inOrchard, c.floods, c.bridge), 5).stream().map(Reasoner.Violation::kind).toList(),
                "a correct conclusion through the author's bridge fails H10");
    }

    @Test
    void mapReadingAndUnderstandingTheMapMakesTheInferenceAvailableAndAGroundMakesItActual() {
        MapCase c = new MapCase(true, false);
        Reasoner r = new Reasoner(c.b.author(), false);
        assertEquals(StageStatus.POSSIBLE, r.infer(c.sen, List.of(c.inOrchard, c.floods), List.of(c.bridge),
                c.endangered, 5).status());
        assertEquals(List.of(), r.perspective(c.sen, List.of(c.inOrchard, c.floods, c.bridge), 5));
        MapCase d = new MapCase(true, true);
        assertEquals(StageStatus.ESTABLISHED, new Reasoner(d.b.author(), false).infer(d.sen,
                List.of(d.inOrchard, d.floods), List.of(d.bridge), d.endangered, 5).status());
    }

    @Test
    void mapARestrictedViewOmitsEvenTheExistenceOfThePrivateBridge() {
        MapCase c = new MapCase(false, false);
        OntologyStore reader = c.b.store().view(OntologyStore.View.reader(B.WORLD, B.BRANCH, 10));
        assertFalse(reader.has(c.bridge));
        B without = new B();
        without.out.addAll(c.b.out.stream().filter(x -> x.meta().visibility() == Meta.Visibility.TEXT).toList());
        OntologyStore plain = without.store().view(OntologyStore.View.reader(B.WORLD, B.BRANCH, 10));
        assertEquals(plain.records().stream().map(OntRecord::id).toList(), reader.records().stream().map(OntRecord::id).toList());
        assertEquals(CanonicalJson.writeString(new Reasoner(plain, false).assess(c.sen, c.endangered, 5).toCanonical()),
                CanonicalJson.writeString(new Reasoner(reader, false).assess(c.sen, c.endangered, 5).toCanonical()));
    }

    // ------------------------------------------------------------------ Rope (02 §3)

    static final class Rope {
        final B b = new B();
        Rid orr;
        Rid kel;
        Rid ferryman;
        Rid cutting;
        Rid ropeCut;
        Rid orrSaw;
        Rid orrSawUnit;
        Rid mare;
        Rid ring;

        Rope(boolean v2, boolean eyewitness, boolean relay) {
            orr = b.agent("orr");
            kel = b.agent("kel");
            ferryman = b.agent("ferryman");
            mare = b.agent("mare", AgentKind.NONHUMAN);
            Rid rope = b.thing("rope");
            ring = b.thing("copper-ring");
            Rid oc1 = b.occ("v1-c1-p1", "v1.c1.p1");
            cutting = b.event("cutting", oc1, "cut", Map.of("agent", ferryman, "patient", rope), 0,
                    OntRecord.Completion.ALLEGED);
            ropeCut = b.prop("rope-cut", "cut", Map.of("agent", ferryman, "patient", rope), Polarity.POSITIVE,
                    Modality.ACTUAL, cutting, Discourse.NARRATION);
            orrSaw = b.prop("orr-saw-cutting", "saw", Map.of("perceiver", orr, "event", cutting), Polarity.POSITIVE,
                    Modality.ACTUAL, cutting, Discourse.QUOTATION);
            orrSawUnit = b.unit("orr-i-saw", null, orrSaw, ropeCut);
            Rid claim = b.utter("orr-claim", Channel.SPEECH, List.of(orr), orrSawUnit);
            Rid heard = b.uptake("kel-heard", kel, claim, List.of(orrSawUnit), Mode.OVERHEARD, 1);
            b.ground("behind-shutter", heard, Stage.ACCESS, Direction.OPPOSES, 1, Leaf.SPAN, kel);
            b.ground("heard-every-word", heard, Stage.RECEPTION, Direction.SUPPORTS, 2, Leaf.SPAN, kel);
            b.ground("kel-echoes", heard, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, kel);
            b.state("ring-worn", "v1.c1.p2", ferryman, "wears", ring.wire(), OntRecord.Interval.at(OntRecord.Axis.STORY, 1));
            b.event("promise", b.occ("v1-c1-p2", "v1.c1.p2"), "promise-return", Map.of("agent", kel, "object", ring), 1,
                    OntRecord.Completion.UNDERTAKEN);
            b.at(3);
            b.event("storm", b.occ("v1-c2-p1-storm", "v1.c2.p1"), "storm", Map.of(), -5, OntRecord.Completion.COMPLETED);
            b.state("mare-mane", "dawn at the gate", mare, "mane", "white", OntRecord.Interval.at(OntRecord.Axis.STORY, 3));
            b.at(4);
            Rid somethingSeen = b.prop("kel-saw-something", "saw", Map.of("perceiver", kel), Polarity.POSITIVE,
                    Modality.ACTUAL, null, Discourse.QUOTATION);
            Rid kelUnit = b.unit("kel-i-saw-it", null, somethingSeen);
            b.utter("kel-says", Channel.SPEECH, List.of(kel), kelUnit);
            b.out.add(new OntRecord.Issue(b.id(Rid.Kind.ISSUE, "kel-it"), b.m(), "referent", List.of(kelUnit),
                    "which event Kel's 'it' names", 4, List.of()));
            if (eyewitness) {
                Rid tam = b.agent("tam");
                Rid tamSaw = b.prop("tam-saw-cutting", "saw", Map.of("perceiver", tam, "event", cutting),
                        Polarity.POSITIVE, Modality.ACTUAL, cutting, Discourse.QUOTATION);
                b.utter("tam-claim", Channel.SPEECH, List.of(tam), b.unit("tam-i-saw", null, tamSaw, ropeCut));
            }
            if (relay) {
                Rid pell = b.agent("pell");
                b.utter("pell-repeats", Channel.SPEECH, List.of(pell), b.unit("pell-relay", orrSawUnit, orrSaw, ropeCut));
            }
            if (v2) {
                b.at(5);
                Rid ash1 = b.agent("ferryman-ash-1");
                Rid ash2 = b.agent("ferryman-ash-2");
                b.relation("same-signature", RelationKind.SAME_AGENT, ash1, ash2, false);
                b.at(6);
                Rid invented = b.prop("orr-invented", "invented", Map.of("agent", orr, "claim", orrSaw));
                b.utter("orr-admits", Channel.SPEECH, List.of(orr), b.unit("orr-admission", null, invented));
                b.ground("admission-challenges", orrSaw, Stage.TRUTH, Direction.OPPOSES, 11, Leaf.SPAN, null);
            }
        }
    }

    @Test
    void ropeKelHeardAReportWithNoEvidenceOfAcceptanceAndNoPassageShowsKelSawTheCutting() {
        Rope r = new Rope(false, false, false);
        Reasoner x = new Reasoner(r.b.author(), false);
        Reasoner.Assessment a = x.assess(r.kel, r.ropeCut, 4);
        assertEquals(Stage.COMPREHENSION, a.strongest());
        assertEquals(Stage.ACCEPTANCE, a.firstUnresolved());
        assertEquals("no evidence of acceptance", a.best().stage(Stage.ACCEPTANCE).note());
        Reasoner.StageResult access = a.best().stage(Stage.ACCESS);
        assertEquals(StageStatus.ESTABLISHED, access.status(), "explicit hearing overcomes the shutter (R1)");
        assertEquals(List.of(Rid.of(Rid.Kind.GROUND, "behind-shutter")), access.counter());
        assertTrue(r.b.author().all(OntRecord.Proposition.class).stream().noneMatch(p -> p.predicate().equals("saw")
                && kelSawCutting(p, r)), "no record says Kel saw the cutting");
        OntRecord.Issue it = r.b.author().require(Rid.of(Rid.Kind.ISSUE, "kel-it"), OntRecord.Issue.class);
        assertEquals("referent", it.questionKind(), "Kel's 'it' stays open");
        assertTrue(r.b.author().all(OntRecord.Event.class).stream().noneMatch(e -> e.predicate().equals("return")
                && e.completion() == OntRecord.Completion.COMPLETED), "the promise is an undertaking, not a return");
        OntRecord.State mane = r.b.author().require(Rid.of(Rid.Kind.STATE, "mare-mane"), OntRecord.State.class);
        assertEquals("dawn at the gate", mane.episode(), "a memory cue does not move the mare into the storm");
    }

    private static boolean kelSawCutting(OntRecord.Proposition p, Rope r) {
        return r.kel.equals(p.args().get("perceiver")) && r.cutting.equals(p.args().get("event"));
    }

    @Test
    void ropeTheAdmissionChallengesTheReportWithoutSettlingTheCuttingAndVolumeOneIsUnchanged() {
        Rope v1 = new Rope(false, false, false);
        Rope v2 = new Rope(true, false, false);
        Reasoner both = new Reasoner(v2.b.author(), false);
        assertFalse(both.textEstablishes(v2.orrSaw), "the admission opposes Orr's report");
        assertFalse(both.textEstablishes(v2.ropeCut), "it does not establish whether the rope was cut");
        OntologyStore.View firstReading = OntologyStore.View.reader(B.WORLD, B.BRANCH, 4);
        assertEquals(CanonicalJson.writeString(new Reasoner(v1.b.store().view(firstReading), false)
                        .assess(v1.kel, v1.ropeCut, 4).toCanonical()),
                CanonicalJson.writeString(new Reasoner(v2.b.store().view(firstReading), false)
                        .assess(v2.kel, v2.ropeCut, 4).toCanonical()), "the original volume-one report is unchanged");
        IdentityGraph g = ((Outcome.Complete<IdentityGraph>) IdentityGraph.of(v2.b.author())).result();
        assertFalse(g.sameAgent(Rid.of(Rid.Kind.AGENT, "ferryman-ash-1"), Rid.of(Rid.Kind.AGENT, "ferryman-ash-2"),
                B.WORLD, B.BRANCH), "signing the same name does not establish one identity");
    }

    @Test
    void ropeARelayAddsNoEyewitnessButASeparateEyewitnessIsAnIndependentOrigin() {
        assertEquals(1, new Reasoner(new Rope(true, false, true).b.author(), false)
                .origins(Rid.of(Rid.Kind.PROPOSITION, "rope-cut")).size());
        assertEquals(2, new Reasoner(new Rope(true, true, false).b.author(), false)
                .origins(Rid.of(Rid.Kind.PROPOSITION, "rope-cut")).size());
    }

    @Test
    void ropeReassigningTheRingWearerChangesNothingElse() {
        Rope r = new Rope(true, false, false);
        List<OntRecord> changed = new ArrayList<>();
        Rid other = Rid.of(Rid.Kind.AGENT, "ferryman-ash-2");
        for (OntRecord x : r.b.out) {
            if (x instanceof OntRecord.State s && s.id().local().equals("ring-worn")) {
                changed.add(new OntRecord.State(s.id(), s.meta(), s.episode(), other, s.property(), s.value(), s.interval()));
            } else {
                changed.add(x);
            }
        }
        OntologyStore after = OntologyStore.require(changed);
        OntologyStore before = r.b.store();
        for (OntRecord x : before.records()) {
            if (!x.id().local().equals("ring-worn")) {
                assertEquals(x, after.get(x.id()).orElseThrow(), x.id().wire());
            }
        }
        assertEquals(r.ferryman, after.require(r.cutting, OntRecord.Event.class).roles().get("agent"),
                "the alleged cutter is not reassigned");
        assertTrue(after.all(OntRecord.Proposition.class).stream().noneMatch(p -> p.predicate().equals("owns")),
                "wearing never becomes ownership");
    }

    // ------------------------------------------------------------------ Two similar events

    @Test
    void twoSimilarEventsShareALookupKeyButStayDistinctUnlessAlignedCompatibly() {
        B b = new B();
        Rid rope = b.thing("rope");
        Rid night = b.event("cut-night", b.occ("c1", "v1.c1.p1"), "cut", Map.of("patient", rope), 0,
                OntRecord.Completion.COMPLETED);
        b.event("repair", b.occ("c2", "v1.c1.p3"), "repair", Map.of("patient", rope), 1, OntRecord.Completion.COMPLETED);
        Rid dawn = b.event("cut-dawn", b.occ("c3", "v1.c2.p1"), "Cut ", Map.of("patient", rope), 3,
                OntRecord.Completion.COMPLETED);
        Rid ev = b.ground("same-words", night, Stage.IDENTITY, Direction.SUPPORTS, 11, Leaf.SPAN, null);
        Rid proposal = b.relation("cut-is-cut", RelationKind.SAME_EVENT, night, dawn, true, ev);
        OntologyStore s = b.author();
        assertEquals(List.of(dawn, night), EventIndex.candidates(s).get("cut|patient=th:rope"));
        Outcome.Refused<?> refused = assertInstanceOf(Outcome.Refused.class,
                EventIndex.align(s, s.require(proposal, OntRecord.Relation.class)));
        assertEquals(Status.CONFLICT, refused.status(), "a repaired rope cut again at dawn is another event");
        B u = new B();
        Rid e1 = u.event("someone-left", u.occ("d1", "i1"), "leave", Map.of(), 0, OntRecord.Completion.COMPLETED);
        Rid e2 = u.event("someone-else-left", u.occ("d2", "i2"), "leave", Map.of(), 0, OntRecord.Completion.COMPLETED);
        Map<String, List<Rid>> c = EventIndex.candidates(u.author());
        assertEquals(2, c.size(), "unknown slots remain locally distinct");
        assertTrue(c.containsKey("leave|?" + e1.wire()) && c.containsKey("leave|?" + e2.wire()));
    }

    // ------------------------------------------------------------------ Rules R7, R8, R11, R12

    @Test
    void forgettingAffectsAvailabilityAndRelearningGivesANewPathWithoutErasingTheReceipt() {
        Letter l = new Letter(false, false);
        l.b.state("sen-forgot", "after the fever", l.sen, "forgot", l.cancel.wire(),
                new OntRecord.Interval(OntRecord.Axis.STORY, 20L, null));
        Reasoner r = new Reasoner(l.b.author(), false);
        Reasoner.Assessment at25 = r.assess(l.sen, l.cancel, 25);
        assertEquals(StageStatus.DEFEATED, at25.best().stage(Stage.AVAILABILITY).status());
        assertEquals(StageStatus.ESTABLISHED, at25.best().stage(Stage.RECEPTION).status(), "the past receipt remains");
        Rid again = l.b.uptake("sen-reads-again", l.sen, Rid.of(Rid.Kind.UTTERANCE, "letter"), List.of(l.unCancel),
                Mode.READ, 30);
        l.b.ground("sen-understands-again", again, Stage.COMPREHENSION, Direction.SUPPORTS, 3, Leaf.SPAN, l.sen);
        l.b.ground("sen-believes-again", again, Stage.ACCEPTANCE, Direction.SUPPORTS, 4, Leaf.SPAN, l.sen);
        Reasoner.Assessment at35 = new Reasoner(l.b.author(), false).assess(l.sen, l.cancel, 35);
        assertEquals(Stage.AVAILABILITY, at35.strongest());
        assertEquals(again, at35.best().uptake(), "relearning is a new path");
    }

    @Test
    void aLieFindingNeedsContraryBeliefAndIntentNotMerelyAFalseStatement() {
        Rope r = new Rope(true, false, false);
        Reasoner.Inference none = new Reasoner(r.b.author(), false).lie(r.orr, r.orrSawUnit, 6);
        assertEquals(StageStatus.UNKNOWN, none.status());
        assertEquals(2, none.missing().size());
        Rid didNot = r.b.prop("orr-did-not-see", "saw", Map.of("perceiver", r.orr, "event", r.cutting),
                Polarity.NEGATIVE, Modality.ACTUAL, r.cutting, Discourse.THOUGHT);
        r.b.ground("orr-knows-otherwise", didNot, Stage.ACCEPTANCE, Direction.SUPPORTS, 4, Leaf.SPAN, r.orr);
        Reasoner.Inference halfway = new Reasoner(r.b.author(), false).lie(r.orr, r.orrSawUnit, 6);
        assertEquals(List.of("no evidence of intent to deceive"), halfway.missing());
        r.b.ground("orr-wants-them-fooled", r.orrSawUnit, Stage.DECEPTION, Direction.SUPPORTS, 8, Leaf.SPAN, r.orr);
        assertEquals(StageStatus.ESTABLISHED, new Reasoner(r.b.author(), false).lie(r.orr, r.orrSawUnit, 6).status());
    }

    @Test
    void conflictRequiresTheSameEventAndFrameAndDialogueDenialsAreNotAuthorSideContradictions() {
        Rope r = new Rope(false, false, false);
        Map<String, Rid> args = Map.of("agent", r.ferryman, "patient", Rid.of(Rid.Kind.THING, "rope"));
        Rid notCut = r.b.prop("rope-not-cut", "cut", args, Polarity.NEGATIVE, Modality.ACTUAL, r.cutting, Discourse.NARRATION);
        Rid denial = r.b.prop("denied-in-dialogue", "cut", args, Polarity.NEGATIVE, Modality.ACTUAL, r.cutting,
                Discourse.QUOTATION);
        Rid maybe = r.b.prop("rope-maybe-cut", "cut", args, Polarity.POSITIVE, Modality.POSSIBLE, r.cutting,
                Discourse.NARRATION);
        Rid other = r.b.event("cut-later", r.b.occ("later", "v2.c1.p3"), "cut", args, 9, OntRecord.Completion.COMPLETED);
        Rid notCutLater = r.b.prop("not-cut-later", "cut", args, Polarity.NEGATIVE, Modality.ACTUAL, other,
                Discourse.NARRATION);
        Reasoner x = new Reasoner(r.b.author(), false);
        assertEquals(Reasoner.Comparison.CONFLICT, x.compare(r.ropeCut, notCut));
        assertEquals(Reasoner.Comparison.TESTIMONY_DISAGREEMENT, x.compare(r.ropeCut, denial));
        assertEquals(Reasoner.Comparison.MODALITY_DIFFERS, x.compare(r.ropeCut, maybe), "a possibility is not an assertion");
        assertEquals(Reasoner.Comparison.UNRELATED, x.compare(r.ropeCut, notCutLater));
    }

    @Test
    void absenceOfARouteIsQualifiedWhenUnwrittenMaterialIsInScope() {
        Rope r = new Rope(false, false, false);
        Reasoner.Assessment a = new Reasoner(r.b.author(), true).assess(r.orr, r.ropeCut, 4);
        assertNull(a.strongest());
        assertTrue(a.qualifications().get(0).contains("absence is not impossibility"));
        assertTrue(a.rules().contains("R12@1"));
    }

    // ------------------------------------------------------------------ Identity, transitions, time

    @Test
    void onlyReviewedSameAgentLinksCloseAndDistinctnessBlocksWithItsPath() {
        B b = new B();
        Rid a = b.agent("a");
        Rid x = b.agent("x");
        Rid c = b.agent("c");
        b.relation("a-x", RelationKind.SAME_AGENT, a, x, true);
        b.relation("x-c", RelationKind.SAME_AGENT, x, c, true);
        IdentityGraph g = ((Outcome.Complete<IdentityGraph>) IdentityGraph.of(b.author())).result();
        assertTrue(g.sameAgent(a, c, B.WORLD, B.BRANCH));
        assertFalse(g.sameAgent(a, c, "other-world", B.BRANCH), "closure stays inside a compatible domain");
        assertEquals(Set.of(a, x, c), g.sameAs(a, B.WORLD, B.BRANCH));
        b.relation("a-not-c", RelationKind.DISTINCT, a, c, true);
        Outcome.Refused<?> r = assertInstanceOf(Outcome.Refused.class, IdentityGraph.of(b.author()));
        assertEquals(Status.CONFLICT, r.status());
        assertTrue(r.reason().contains("re:a-x") && r.reason().contains("re:x-c") && r.reason().contains("re:a-not-c"),
                r.reason());
        B d = new B();
        Rid p = d.agent("p");
        Rid q = d.agent("q");
        Rid s = d.agent("s");
        d.relation("p-as-q", RelationKind.DISGUISE, p, q, true);
        d.relation("q-as-s", RelationKind.DISGUISE, q, s, true);
        IdentityGraph h = ((Outcome.Complete<IdentityGraph>) IdentityGraph.of(d.author())).result();
        assertEquals(List.of(q), h.direct(RelationKind.DISGUISE, p), "no transitivity for disguise");
        assertFalse(h.sameAgent(p, q, B.WORLD, B.BRANCH));
    }

    @Test
    void aTitlePassesToASuccessorWithoutIdentity() {
        B b = new B();
        Rid old = b.agent("old-warden");
        Rid heir = b.agent("new-warden");
        Rid title = b.id(Rid.Kind.ROLE, "ferry-warden");
        b.out.add(new OntRecord.Role(title, b.m(), "warden", "the ferry", "keeps the crossing"));
        b.out.add(new OntRecord.Tenure(b.id(Rid.Kind.TENURE, "old"), b.m(), old, title,
                new OntRecord.Interval(OntRecord.Axis.STORY, 0L, 5L), List.of()));
        b.out.add(new OntRecord.Tenure(b.id(Rid.Kind.TENURE, "new"), b.m(), heir, title,
                new OntRecord.Interval(OntRecord.Axis.STORY, 6L, null), List.of()));
        OntologyStore s = b.author();
        assertEquals(List.of(old), holders(s, title, 3));
        assertEquals(List.of(heir), holders(s, title, 7));
        assertFalse(((Outcome.Complete<IdentityGraph>) IdentityGraph.of(s)).result().sameAgent(old, heir, B.WORLD, B.BRANCH));
    }

    private static List<Rid> holders(OntologyStore s, Rid role, long t) {
        return s.all(OntRecord.Tenure.class).stream().filter(x -> x.roleOrForm().equals(role) && x.interval().contains(t))
                .map(OntRecord.Tenure::agent).toList();
    }

    @Test
    void aTransformationRecordsEachAspectSeparatelyAndNeverImpliesMemoryLoss() {
        B b = new B();
        Rid wren = b.agent("wren");
        Rid human = b.id(Rid.Kind.FORM, "human");
        Rid heron = b.id(Rid.Kind.FORM, "heron");
        b.out.add(new OntRecord.Form(human, b.m(), "before", "body", List.of()));
        b.out.add(new OntRecord.Form(heron, b.m(), "after", "body", List.of()));
        Rid g = b.ground("feathers", wren, Stage.TRUTH, Direction.SUPPORTS, 2, Leaf.SPAN, null);
        OntRecord.Transition t = new OntRecord.Transition(b.id(Rid.Kind.TRANSITION, "to-heron"), b.m(), wren, human, heron,
                Map.of(OntRecord.Aspect.PHYSICAL_STATE, OntRecord.Carry.LOST),
                Map.of(OntRecord.Aspect.PHYSICAL_STATE, List.of(g)));
        assertEquals(OntRecord.Carry.UNKNOWN, t.carries().get(OntRecord.Aspect.MEMORY));
        assertEquals(OntRecord.Carry.UNKNOWN, t.carries().get(OntRecord.Aspect.KNOWLEDGE));
        assertThrows(IllegalArgumentException.class, () -> new OntRecord.Transition(b.id(Rid.Kind.TRANSITION, "x"), b.m(),
                wren, human, heron, Map.of(OntRecord.Aspect.MEMORY, OntRecord.Carry.LOST), Map.of()),
                "evidence per property");
    }

    @Test
    void temporalConstraintsReportContradictionsWithSourcesAndStayIncompleteBeyondTheBound() {
        Rid s1 = Rid.of(Rid.Kind.OCCURRENCE, "p1");
        Rid s2 = Rid.of(Rid.Kind.OCCURRENCE, "p2");
        Rid s3 = Rid.of(Rid.Kind.OCCURRENCE, "p3");
        TemporalNetwork ok = new TemporalNetwork(8)
                .add(TemporalNetwork.Constraint.before("storm", "dawn", s1))
                .add(new TemporalNetwork.Constraint("dawn", "third-morning", 2L, 2L, s2));
        TemporalNetwork.Result r = ok.check();
        assertEquals(TemporalNetwork.Kind.CONSISTENT, r.kind());
        assertEquals(3L, r.bounds().get("storm->third-morning")[0]);
        TemporalNetwork bad = new TemporalNetwork(8)
                .add(TemporalNetwork.Constraint.before("a", "b", s1))
                .add(TemporalNetwork.Constraint.before("b", "c", s2))
                .add(TemporalNetwork.Constraint.before("c", "a", s3));
        TemporalNetwork.Result x = bad.check();
        assertEquals(TemporalNetwork.Kind.INCONSISTENT, x.kind());
        assertEquals(Set.of(s1, s2, s3), Set.copyOf(x.witness()));
        assertTrue(x.note().contains("not necessarily the smallest"));
        TemporalNetwork wide = new TemporalNetwork(4);
        for (int i = 0; i < 3; i++) {
            wide.addEither(List.of(TemporalNetwork.Constraint.before("x" + i, "y", s1),
                    TemporalNetwork.Constraint.before("y", "x" + i, s2)));
        }
        assertEquals(TemporalNetwork.Kind.INCOMPLETE, wide.check().kind());
        TemporalNetwork.StoryDate feast = new TemporalNetwork.StoryDate("riverlands-reckoning", "Lantern Feast", "day",
                null, null, "Ferry Town", List.of());
        assertTrue(feast.modernDate().isEmpty(), "a named feast day is kept without guessing its modern date");
    }

    // ------------------------------------------------------------------ Pronouns, provenance, validation, scoring

    @Test
    void pronounEvidenceIsKeptPerSpeakerAndNoRecordCarriesGender() {
        B b = new B();
        Rid orr = b.agent("orr");
        Rid ferry = b.agent("ferryman");
        Rid oc = b.occ("he-1", "v1.c1.p1");
        Rid oc2 = b.occ("she-1", "v1.c1.p2");
        b.out.add(new OntRecord.Pronoun(b.id(Rid.Kind.PRONOUN, "orr-he"), b.m(), oc, ferry, "he", orr));
        b.out.add(new OntRecord.Pronoun(b.id(Rid.Kind.PRONOUN, "narrator-she"), b.m(), oc2, ferry, "she", null));
        OntologyStore s = b.author();
        Map<String, List<String>> bySpeaker = new java.util.TreeMap<>();
        for (OntRecord.Pronoun p : s.all(OntRecord.Pronoun.class)) {
            bySpeaker.computeIfAbsent(p.perspective() == null ? "narrator" : p.perspective().wire(),
                    k -> new ArrayList<>()).add(p.pronoun());
        }
        assertEquals(Map.of("ag:orr", List.of("he"), "narrator", List.of("she")), bySpeaker);
        for (Class<?> c : OntRecord.class.getPermittedSubclasses()) {
            for (var comp : c.getRecordComponents()) {
                String n = comp.getName().toLowerCase(java.util.Locale.ROOT);
                assertFalse(n.contains("gender") || n.contains("sex"), c.getSimpleName() + "." + comp.getName());
            }
        }
    }

    @Test
    void provenanceTraversalReachesLeavesAndCyclicGroundsAreRefused() {
        B b = new B();
        Rid p = b.prop("p", "holds", Map.of("x", b.thing("x")));
        Rid l1 = b.ground("leaf-span", p, Stage.TRUTH, Direction.SUPPORTS, 2, Leaf.SPAN, null);
        Rid l2 = b.ground("leaf-rule", p, Stage.TRUTH, Direction.SUPPORTS, 2, Leaf.WORLD_RULE, null);
        Rid d = b.ground("derived", p, Stage.TRUTH, Direction.SUPPORTS, 10, Leaf.DERIVED, null, l1, l2);
        OntologyStore.Trace t = b.author().trace(p);
        assertEquals(Set.of(l1, l2, d), Set.copyOf(t.nodes()));
        assertEquals(Set.of(l1, l2), Set.copyOf(t.leaves()));
        B c = new B();
        Rid q = c.prop("q", "holds", Map.of("x", c.thing("x")));
        Rid g1 = Rid.of(Rid.Kind.GROUND, "g1");
        Rid g2 = Rid.of(Rid.Kind.GROUND, "g2");
        c.out.add(new OntRecord.Ground(g1, c.m(), q, Stage.TRUTH, Direction.SUPPORTS, "R10@1", List.of(g2), Leaf.DERIVED,
                List.of(), null, ""));
        c.out.add(new OntRecord.Ground(g2, c.m(), q, Stage.TRUTH, Direction.SUPPORTS, "R10@1", List.of(g1), Leaf.DERIVED,
                List.of(), null, ""));
        Outcome.Refused<?> r = assertInstanceOf(Outcome.Refused.class, OntologyStore.of(c.out));
        assertTrue(r.reason().contains("acyclic"));
        B e = new B();
        e.out.add(new OntRecord.Unit(Rid.of(Rid.Kind.UNIT, "dangling"), e.m(), null,
                List.of(Rid.of(Rid.Kind.PROPOSITION, "missing")), null));
        assertTrue(((Outcome.Refused<?>) OntologyStore.of(e.out)).reason().contains("references missing"));
        B k = new B();
        k.out.add(new OntRecord.Thing(Rid.of(Rid.Kind.AGENT, "mislabelled"), k.m(), "x"));
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<?>) OntologyStore.of(k.out)).status());
    }

    @Test
    void scriptedFixturesAreScoredSeparatelyAndNeverCountAsExtraction() {
        Map<Meta.Origin, Integer> tally = new Rope(true, true, true).b.store().tallyByOrigin();
        assertEquals(0, tally.get(Meta.Origin.SOURCE_EXTRACTION));
        assertTrue(tally.get(Meta.Origin.SCRIPTED_FIXTURE) > 30);
    }
}
