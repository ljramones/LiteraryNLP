package org.dynamisengine.literarynlp.journal;

import static org.dynamisengine.literarynlp.journal.J.append;
import static org.dynamisengine.literarynlp.journal.J.ok;
import static org.dynamisengine.literarynlp.journal.J.open;
import static org.dynamisengine.literarynlp.journal.J.refused;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AD-06 / REV-05 / RET: marked purge, marker-free erasure, dependents, interruption and cleanup. */
class RetentionTest {
    static final String CANARY = "CANARY-PURGE-A1";

    @TempDir
    Path tmp;

    record Fixture(Path dir, JournalStore store, Commit purged, Commit dependent, Commit notice, Commit unrelated) {
    }

    private Fixture fixture(String name) throws IOException {
        Path dir = tmp.resolve(name);
        JournalStore s = open(dir);
        Commit d1 = ok(append(s, "retry-key-d1", "Ada is the cutter " + CANARY));
        Commit d2 = ok(s.append(new AppendRequest("retry-key-d2", s.head(), "decision",
                Map.of("text", "the rope scene follows from it", "refs", List.of(d1.receipt().entryId()))), Cancellation.NONE));
        Commit n1 = ok(s.append(new AppendRequest("retry-key-n1", s.head(), "notice.changed",
                Map.of("text", "notice about " + CANARY, "refs", List.of(d1.receipt().entryId()))), Cancellation.NONE));
        Commit d3 = ok(append(s, "retry-key-d3", "Wren is Ada's cousin"));
        return new Fixture(dir, s, d1, d2, n1, d3);
    }

    private static String managedBytes(Path dir) throws IOException {
        StringBuilder all = new StringBuilder();
        try (var walk = Files.walk(dir)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                all.append(p.getFileName()).append('\n');
                byte[] b = Files.readAllBytes(p);
                all.append(new String(b, StandardCharsets.ISO_8859_1)).append('\n');
                all.append(java.util.HexFormat.of().formatHex(b)).append('\n');
            }
        }
        return all.toString();
    }

    @Test
    void aPreviewListsTargetsDerivedNoticesAndDependentsAndRefusesWithoutAChoice() throws IOException {
        Fixture f = fixture("p");
        String d1 = f.purged().receipt().entryId();
        JournalStore.PurgePreview p = f.store().previewPurge(Set.of(d1), JournalStore.PurgeMode.MARKED,
                JournalStore.DependentPolicy.REFUSE);
        assertEquals(List.of(d1, f.notice().receipt().entryId()), p.targets(), "derived notices are always removed");
        assertEquals(List.of(f.dependent().receipt().entryId()), p.suspended());
        assertTrue(p.refusal().contains("CASCADE or SUSPEND"), p.refusal());
        Head before = f.store().head();
        assertEquals(Status.CONFLICT, refused(f.store().purge(Set.of(d1), JournalStore.PurgeMode.MARKED,
                JournalStore.DependentPolicy.REFUSE, before)));
        assertEquals(before, open(f.dir()).head(), "a refused purge changes nothing");
        assertEquals(Status.CONFLICT, refused(f.store().purge(Set.of(d1), JournalStore.PurgeMode.MARKED,
                JournalStore.DependentPolicy.SUSPEND, Head.empty(1))), "purge needs the current head");
    }

    @Test
    void aMarkedPurgeKeepsAContentFreeMarkerAndUnaffectedDecisionsSurvive() throws IOException {
        Fixture f = fixture("m");
        String d1 = f.purged().receipt().entryId();
        Outcome<JournalStore.PurgeResult> r = f.store().purge(Set.of(d1), JournalStore.PurgeMode.MARKED,
                JournalStore.DependentPolicy.SUSPEND, f.store().head());
        JournalStore.PurgeResult done = ((Outcome.Complete<JournalStore.PurgeResult>) r).result();
        assertTrue(done.cleanupComplete());
        assertEquals(2, done.removed());
        assertEquals(1, done.suspended());
        JournalStore re = open(f.dir());
        assertEquals(2, re.head().generation());
        List<Entry> es = re.entries();
        assertEquals(4, es.size(), "a marker keeps the entry's place");
        assertTrue(es.get(0).marker());
        assertEquals("purged", es.get(0).kind());
        assertEquals(Map.of(), es.get(0).body());
        assertEquals(d1, es.get(0).entryId());
        assertEquals("dependency-removed", es.get(1).body().get("suspended"));
        assertTrue(es.get(2).marker(), "the derived notice is purged");
        assertEquals("Wren is Ada's cousin", es.get(3).body().get("text"));
        assertEquals(f.unrelated().receipt().entryId(), es.get(3).entryId());
        assertEquals(4, es.get(3).sequence());
        assertFalse(managedBytes(f.dir()).contains(CANARY));
        assertFalse(Files.exists(f.dir().resolve("g000001")), "the superseded generation is cleaned");
        Receipt retried = ok(append(re, "retry-key-d1", "Ada is the cutter " + CANARY)).receipt();
        assertTrue(retried.purged(), "a retry of the purged request answers with the marker and writes nothing");
        assertFalse(managedBytes(f.dir()).contains(CANARY));
        assertEquals(Status.STALE, refused(f.store().append(new AppendRequest("retry-key-zz", Head.empty(1), "decision",
                Map.of("text", CANARY)), Cancellation.NONE)), "old-generation requests cannot reintroduce content");
        assertEquals(f.dependent().receipt().entryId(), re.lookup("retry-key-d2").orElseThrow().entryId());
    }

    @Test
    void markerFreeErasureLeavesNoEntrySpecificTrace() throws IOException {
        Fixture f = fixture("e");
        JournalStore s = f.store();
        Files.write(J.journal(f.dir(), 1), "unacknowledged tail".getBytes(StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.APPEND);
        JournalStore withTail = open(f.dir());
        assertTrue(Files.exists(f.dir().resolve("quarantine")));
        String d1 = f.purged().receipt().entryId();
        Outcome<JournalStore.PurgeResult> r = withTail.purge(Set.of(d1), JournalStore.PurgeMode.ERASE,
                JournalStore.DependentPolicy.CASCADE, withTail.head());
        assertInstanceOf(Outcome.Complete.class, r);
        JournalStore re = open(f.dir());
        assertEquals(1, re.entries().size(), "the dependent and the notice cascade");
        assertEquals(f.unrelated().receipt().entryId(), re.entries().get(0).entryId(), "IDs are stable");
        assertEquals(1, re.entries().get(0).sequence());
        String bytes = managedBytes(f.dir());
        for (String trace : List.of(CANARY, d1, f.purged().receipt().record(), f.dependent().receipt().entryId(),
                f.dependent().receipt().record(), f.notice().receipt().entryId(), "purged", "unacknowledged tail")) {
            assertFalse(bytes.contains(trace), "trace remains: " + trace);
        }
        assertFalse(Files.exists(f.dir().resolve("quarantine")));
        assertFalse(Files.exists(f.dir().resolve("purge/intent.json")));
        assertTrue(re.lookup("retry-key-d1").isEmpty(), "no entry-specific retry mapping remains");
        assertEquals(Status.STALE, refused(s.append(new AppendRequest("retry-key-d1", Head.empty(1), "decision",
                Map.of("text", "Ada is the cutter " + CANARY)), Cancellation.NONE)), "an old request cannot reintroduce it");
        assertTrue(re.lookup("retry-key-d3").isPresent(), "unaffected retry answers survive");
    }

    @Test
    void erasureWithSuspensionRewritesReferencesAndKeepsTheDependentsRetryAnswer() throws IOException {
        Fixture f = fixture("s");
        String d1 = f.purged().receipt().entryId();
        f.store().purge(Set.of(d1), JournalStore.PurgeMode.ERASE, JournalStore.DependentPolicy.SUSPEND, f.store().head());
        JournalStore re = open(f.dir());
        assertEquals(2, re.entries().size());
        Entry dep = re.entries().get(0);
        assertEquals(List.of(), dep.body().get("refs"));
        assertEquals("dependency-removed", dep.body().get("suspended"));
        assertFalse(managedBytes(f.dir()).contains(d1));
        Commit retry = ok(re.append(new AppendRequest("retry-key-d2", re.head(), "decision",
                Map.of("text", "the rope scene follows from it", "refs", List.of(d1))), Cancellation.NONE));
        assertTrue(retry.replayed(), "the suspended dependent's retry still answers without a duplicate");
        assertEquals(2, open(f.dir()).entries().size());
    }

    /** Crashes a purge once at a boundary (purge boundaries use sequence -1). */
    private static Faults purgeCrash(Faults.Point point) {
        return new Faults() {
            @Override
            public void at(Point p, long sequence) throws IOException {
                if (p == point && sequence == -1) {
                    throw new IOException("injected purge crash at " + p);
                }
            }
        };
    }

    @Test
    void anInterruptedPurgeRecoversOnRestartToEitherTheOldOrTheVerifiedNewGeneration() throws IOException {
        Map<Faults.Point, Boolean> activated = Map.of(Faults.Point.BEFORE_RECORD, false, Faults.Point.AFTER_RECORD, false,
                Faults.Point.AFTER_HEAD_TEMP, true);
        for (Map.Entry<Faults.Point, Boolean> c : activated.entrySet()) {
            Fixture f = fixture("i-" + c.getKey());
            JournalStore crashing = J.open(f.dir(), purgeCrash(c.getKey()));
            String d1 = f.purged().receipt().entryId();
            assertThrows(IOException.class, () -> crashing.purge(Set.of(d1), JournalStore.PurgeMode.ERASE,
                    JournalStore.DependentPolicy.CASCADE, crashing.head()));
            JournalStore re = open(f.dir());
            assertFalse(re.readOnly(), c.getKey().name());
            List<String> actions = re.recovery().actions();
            if (c.getValue()) {
                assertEquals(2, re.head().generation());
                assertEquals(1, re.entries().size());
                assertFalse(managedBytes(f.dir()).contains(CANARY), c.getKey().name());
                assertTrue(actions.contains("completed the cleanup of an interrupted purge"), actions.toString());
            } else {
                assertEquals(1, re.head().generation());
                assertEquals(4, re.entries().size(), "nothing was purged before activation");
                assertTrue(actions.stream().anyMatch(a -> a.startsWith("abandoned an interrupted purge")), actions.toString());
                assertFalse(Files.exists(f.dir().resolve("g000002")));
                assertFalse(Files.exists(f.dir().resolve("g000002.tmp")));
            }
            assertFalse(Files.exists(f.dir().resolve("purge/intent.json")));
        }
    }

    @Test
    void completionIsRefusedWhileCleanupRemainsAndARestartFinishesIt() throws IOException {
        Fixture f = fixture("c");
        Path old = f.dir().resolve("g000001");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.getFileStore(old).supportsFileAttributeView("posix"));
        Files.setPosixFilePermissions(old, PosixFilePermissions.fromString("r-x------"));
        Outcome<JournalStore.PurgeResult> r;
        try {
            r = f.store().purge(Set.of(f.purged().receipt().entryId()), JournalStore.PurgeMode.ERASE,
                    JournalStore.DependentPolicy.CASCADE, f.store().head());
        } finally {
            Files.setPosixFilePermissions(old, PosixFilePermissions.fromString("rwx------"));
        }
        Outcome.Partial<JournalStore.PurgeResult> partial = assertInstanceOf(Outcome.Partial.class, r);
        assertFalse(partial.result().cleanupComplete());
        assertTrue(partial.missing().get(0).contains("cleanup"));
        JournalStore re = open(f.dir());
        assertTrue(re.recovery().actions().contains("completed the cleanup of an interrupted purge"),
                re.recovery().actions().toString());
        assertFalse(managedBytes(f.dir()).contains(CANARY));
    }

    @Test
    void retentionStatesAreRecordedSeparatelyFromDeletion() throws IOException {
        Fixture f = fixture("a");
        List<String> kinds = new ArrayList<>();
        f.store().entries().forEach(e -> kinds.add(e.kind()));
        assertEquals(List.of("decision", "decision", "notice.changed", "decision"), kinds);
        JournalStore.PurgePreview p = f.store().previewPurge(Set.of("j00000000000000000000"), JournalStore.PurgeMode.MARKED,
                JournalStore.DependentPolicy.CASCADE);
        assertTrue(p.refusal().startsWith("no committed entry"));
    }
}
