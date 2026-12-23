package org.dynamisengine.literarynlp.ontology;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.ontology.OntRecord.Channel;
import org.dynamisengine.literarynlp.ontology.OntRecord.Direction;
import org.dynamisengine.literarynlp.ontology.OntRecord.Discourse;
import org.dynamisengine.literarynlp.ontology.OntRecord.Leaf;
import org.dynamisengine.literarynlp.ontology.OntRecord.Modality;
import org.dynamisengine.literarynlp.ontology.OntRecord.Polarity;
import org.dynamisengine.literarynlp.ontology.OntRecord.Stage;
import org.dynamisengine.literarynlp.ontology.Reasoner.StageStatus;
import org.dynamisengine.literarynlp.ontology.OntologyExamplesTest.Rope;
import org.junit.jupiter.api.Test;

/**
 * F4 (LIT-002A): three independent judgments about Kel's "I saw it". Which event "it" names is a question
 * of reference; whether Kel actually saw it needs separate support; a suspected lie is an interpretation.
 * Hearing Orr, seeing the severed rope later and watching the cutting stay distinguishable, and an
 * explicitly narrated sighting is the positive control.
 */
class RopeJudgmentsTest {
    static final Rid ROPE = Rid.of(Rid.Kind.THING, "rope");

    /** The author's answer "Yes, Kel means the cutting of the rope": Kel's claim now names the cutting. */
    static Rid resolveTheReferent(Rope r) {
        r.b.at(4);
        Rid claim = r.b.prop("kel-saw-cutting", "saw", Map.of("perceiver", r.kel, "event", r.cutting), Polarity.POSITIVE,
                Modality.ACTUAL, r.cutting, Discourse.QUOTATION);
        r.b.utter("kel-says-resolved", Channel.SPEECH, List.of(r.kel), r.b.unit("kel-i-saw-the-cutting", null, claim));
        return claim;
    }

    static String canonical(Reasoner.Assessment a) {
        return CanonicalJson.writeString(a.toCanonical());
    }

    @Test
    void resolvingTheReferentNamesTheEventKelClaimsToHaveSeenAndVerifiesNoSighting() {
        Rope plain = new Rope(true, false, false);
        Rope resolved = new Rope(true, false, false);
        Rid claim = resolveTheReferent(resolved);
        Reasoner before = new Reasoner(plain.b.author(), false);
        Reasoner after = new Reasoner(resolved.b.author(), false);
        assertFalse(after.textEstablishes(claim), "Kel's sighting remains Kel's attributed claim");
        assertEquals(canonical(before.assess(plain.kel, plain.ropeCut, 6)), canonical(after.assess(resolved.kel,
                resolved.ropeCut, 6)), "Kel's own route to the cutting is unchanged: Kel heard Orr's report");
        assertEquals(before.origins(plain.ropeCut), after.origins(resolved.ropeCut),
                "naming the referent adds no independent origin for the cutting, so no second witness");
        assertEquals(1, after.origins(resolved.ropeCut).size());
        assertFalse(after.textEstablishes(resolved.ropeCut), "whether the rope was cut is still open");
    }

    @Test
    void hearingOrrSeeingTheSeveredRopeLaterAndWatchingTheCuttingStayDistinct() {
        Rope r = new Rope(true, false, false);
        Rid claim = resolveTheReferent(r);
        r.b.at(7);
        Rid severed = r.b.state("rope-severed", "the gate, later", ROPE, "condition", "severed",
                OntRecord.Interval.at(OntRecord.Axis.STORY, 3));
        Rid sawSevered = r.b.prop("kel-saw-severed-rope", "saw", Map.of("perceiver", r.kel, "state", severed),
                Polarity.POSITIVE, Modality.ACTUAL, null, Discourse.NARRATION);
        r.b.ground("narrated-later-sight", sawSevered, Stage.TRUTH, Direction.SUPPORTS, 11, Leaf.SPAN, null);
        Reasoner x = new Reasoner(r.b.author(), false);
        assertTrue(x.textEstablishes(sawSevered), "the narration shows Kel saw the severed rope later");
        assertFalse(x.textEstablishes(claim), "that is not a sighting of the cutting");
        assertFalse(x.textEstablishes(r.ropeCut), "a severed rope does not by itself settle who cut it, or when");
        Reasoner.Assessment heard = x.assess(r.kel, r.ropeCut, 7);
        assertEquals(Rid.of(Rid.Kind.UPTAKE, "kel-heard"), heard.best().uptake(), "Kel's route is still the report");

        Rope control = new Rope(true, false, false);
        Rid controlClaim = resolveTheReferent(control);
        control.b.at(0);
        Rid watched = control.b.prop("kel-watched-cutting", "saw", Map.of("perceiver", control.kel, "event",
                control.cutting), Polarity.POSITIVE, Modality.ACTUAL, control.cutting, Discourse.NARRATION);
        control.b.ground("narrated-sighting", watched, Stage.TRUTH, Direction.SUPPORTS, 11, Leaf.SPAN, null);
        Reasoner y = new Reasoner(control.b.author(), false);
        assertTrue(y.textEstablishes(watched), "positive control: an explicitly narrated sighting is established");
        assertFalse(y.textEstablishes(controlClaim), "Kel's own words still prove nothing by themselves");
    }

    @Test
    void aSuggestedLieIsAnInterpretationNotAFindingThatKelLied() {
        Rope r = new Rope(true, false, false);
        resolveTheReferent(r);
        Rid unit = Rid.of(Rid.Kind.UNIT, "kel-i-saw-the-cutting");
        Reasoner plain = new Reasoner(r.b.author(), false);
        assertEquals(StageStatus.UNKNOWN, plain.lie(r.kel, unit, 6).status());
        r.b.ground("reader-may-suspect-a-lie", unit, Stage.DECEPTION, Direction.SUPPORTS, 8, Leaf.ASSUMPTION, r.kel);
        Reasoner.Inference suspected = new Reasoner(r.b.author(), false).lie(r.kel, unit, 6);
        assertEquals(StageStatus.UNKNOWN, suspected.status(), "an intended suspicion is not proof of a lie (R8)");
        assertEquals(List.of("no evidence that the speaker believed otherwise"), suspected.missing());
    }
}
