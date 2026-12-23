package org.dynamisengine.literarynlp.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** K12 / INT-01 / AD-04 / AD-05: seal, durable presentation, and the interview gate's refusals. */
class AssessmentTest {
    @TempDir
    Path tmp;

    private static String gateCode(Outcome<SealedAssessment> o) {
        assertInstanceOf(Outcome.Refused.class, o, "the gate must refuse");
        String reason = ((Outcome.Refused<SealedAssessment>) o).reason();
        return reason.substring(0, reason.indexOf(':'));
    }

    @Test
    void theSealBindsEveryInputAndIsStable() throws IOException {
        SourceSnapshot s = OrrKel.snapshot();
        Projection p = OrrKel.retrospective(s);
        RecordedReading r = OrrKel.reading();
        SealedAssessment a = Assessments.seal(p, r, s.manifest()).value();
        assertTrue(a.verify());
        assertEquals(a, Assessments.seal(p, r, s.manifest()).value(), "sealing is deterministic");
        assertTrue(a.complete());
        assertTrue(a.replay(), "a recording is marked as a replay");
        assertEquals(SealedAssessment.LITERARY, a.kind());
        assertEquals(SealedAssessment.fromCanonical(a.toCanonical()), a);
        Set<String> seals = new HashSet<>();
        seals.add(a.seal().wire());
        seals.add(Assessments.seal(p, r.withEntries(r.entries().subList(1, r.entries().size()), true), s.manifest())
                .value().seal().wire());
        seals.add(Assessments.seal(p, r.withEntries(r.entries(), false), s.manifest()).value().seal().wire());
        seals.add(Assessments.seal(p, new RecordedReading(new RecordedReading.Reader("another", "1", "RECORDED"),
                r.settings(), true, r.source(), r.entries()), s.manifest()).value().seal().wire());
        seals.add(Assessments.seal(p, new RecordedReading(r.reader(), Map.of("persona", "rereader"), true, r.source(),
                r.entries()), s.manifest()).value().seal().wire());
        seals.add(Assessments.seal(Projection.project(s, Scope.firstReading(s.manifest(), "v2/c1")).value(), r,
                s.manifest()).value().seal().wire());
        assertEquals(6, seals.size(), "content, coverage, reader, settings and kind each change the seal");
    }

    @Test
    void aReadingCannotCiteTextOutsideItsScopeOrBeReusedForAnotherManifest() throws IOException {
        SourceSnapshot s = OrrKel.snapshot();
        RecordedReading r = OrrKel.reading();
        Projection prefix = Projection.project(s, Scope.firstReading(s.manifest(), "v1/c2")).value();
        Outcome<SealedAssessment> o = Assessments.seal(prefix, r, s.manifest());
        assertEquals(Status.INVALID_INPUT, ((Outcome.Refused<SealedAssessment>) o).status(),
                "entry r4 quotes v2 text the prefix never showed");
        SourceSnapshot revised = s.withItemText("v1/c2", "At dawn Kel slept.\n".getBytes(StandardCharsets.UTF_8));
        Outcome<SealedAssessment> stale = Assessments.seal(OrrKel.retrospective(revised), r, revised.manifest());
        assertEquals(Status.STALE, ((Outcome.Refused<SealedAssessment>) stale).status());
    }

    @Test
    void theGateRefusesUntilAPresentedCompleteCurrentAssessmentExists() throws IOException {
        SourceSnapshot s = OrrKel.snapshot();
        Projection p = OrrKel.retrospective(s);
        RecordedReading r = OrrKel.reading();
        Path dir = tmp.resolve("store");
        JournalStore store = JournalStore.open(dir).value();
        assertEquals("NO_READER", gateCode(Assessments.gate(store.entries(), p)));

        SealedAssessment partial = Assessments.seal(p, r.withEntries(r.entries(), false), s.manifest()).value();
        Assessments.store(store, partial);
        Assessments.present(store, partial, "test-consumer");
        assertEquals("PARTIAL_COVERAGE", gateCode(Assessments.gate(store.entries(), p)));

        List<RecordedReading.Entry> early = r.entries().stream().filter(e -> e.quotes().stream()
                .noneMatch(q -> q.contains("admitted") || q.contains("white mane") || q.contains("I saw it,"))).toList();
        Projection prefixView = Projection.project(s, Scope.firstReading(s.manifest(), "v1/c1")).value();
        SealedAssessment prefix = Assessments.seal(prefixView, r.withEntries(early, true), s.manifest()).value();
        assertEquals(SealedAssessment.PREFIX, prefix.kind());
        Assessments.store(store, prefix);
        Assessments.present(store, prefix, "test-consumer");
        assertEquals("PREFIX_REPORT", gateCode(Assessments.gate(store.entries(), prefixView)));

        SealedAssessment full = Assessments.seal(p, r, s.manifest()).value();
        Assessments.store(store, full);
        assertEquals("NOT_PRESENTED", gateCode(Assessments.gate(store.entries(), p)),
                "sealing is never an acknowledgment");
        store = JournalStore.open(dir).value();
        assertEquals("NOT_PRESENTED", gateCode(Assessments.gate(store.entries(), p)), "and a restart does not change that");
        Assessments.present(store, full, "test-consumer");
        store = JournalStore.open(dir).value();
        assertEquals(full, Assessments.gate(store.entries(), p).value(), "the presentation receipt survives a restart");

        SourceSnapshot revised = s.withItemText("v1/c2", "At dawn Kel slept.\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("WRONG_REVISION", gateCode(Assessments.gate(store.entries(), OrrKel.retrospective(revised))));
    }

    @Test
    void presentingOneAssessmentNeverAcknowledgesAnother() throws IOException {
        SourceSnapshot s = OrrKel.snapshot();
        Projection p = OrrKel.retrospective(s);
        RecordedReading r = OrrKel.reading();
        JournalStore store = JournalStore.open(tmp.resolve("store")).value();
        SealedAssessment first = Assessments.seal(p, r, s.manifest()).value();
        Assessments.store(store, first);
        Assessments.present(store, first, "test-consumer");
        SealedAssessment second = Assessments.seal(p, new RecordedReading(r.reader(), Map.of("persona", "rereader"), true,
                r.source(), r.entries()), s.manifest()).value();
        Assessments.store(store, second);
        assertEquals("NOT_PRESENTED", gateCode(Assessments.gate(store.entries(), p)));
        assertEquals(Status.NO_MATCH, ((Outcome.Refused<?>) Assessments.present(store,
                Assessments.seal(p, r.withEntries(r.entries().subList(0, 2), true), s.manifest()).value(), "x")).status(),
                "an assessment that was never stored cannot be presented");
        int before = store.entries().size();
        assertInstanceOf(Outcome.Complete.class, Assessments.present(store, first, "test-consumer"));
        assertEquals(before, store.entries().size(), "presentation is idempotent");
    }

    @Test
    void aTamperedStoredAssessmentFailsItsSeal() throws IOException {
        SourceSnapshot s = OrrKel.snapshot();
        Projection p = OrrKel.retrospective(s);
        SealedAssessment a = OrrKel.sealed();
        JournalStore store = JournalStore.open(tmp.resolve("store")).value();
        Map<String, Object> forged = new LinkedHashMap<>(a.toCanonical());
        @SuppressWarnings("unchecked")
        List<Object> entries = new java.util.ArrayList<>((List<Object>) forged.get("entries"));
        @SuppressWarnings("unchecked")
        Map<String, Object> e0 = new LinkedHashMap<>((Map<String, Object>) entries.getFirst());
        e0.put("text", "Orr is plainly lying.");
        entries.set(0, e0);
        forged.put("entries", entries);
        store.append(new AppendRequest("forged-assessment", store.head(), Assessments.SEALED, Map.of("assessment", forged)),
                Cancellation.NONE);
        store.append(new AppendRequest("forged-presented", store.head(), Assessments.PRESENTED,
                Map.of("assessment", a.id(), "seal", a.seal().wire(), "consumer", "x", "refs", List.of())), Cancellation.NONE);
        assertEquals("SEAL_INVALID", gateCode(Assessments.gate(store.entries(), p)));
        assertFalse(SealedAssessment.fromCanonical(forged).verify());
    }
}
