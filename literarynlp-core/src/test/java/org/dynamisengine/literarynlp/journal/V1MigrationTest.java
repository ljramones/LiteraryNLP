package org.dynamisengine.literarynlp.journal;

import static org.dynamisengine.literarynlp.journal.J.open;
import static org.dynamisengine.literarynlp.journal.J.refused;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Question;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** K9 / API-01: v1 read access and reversible migration into a separate store with a receipt. */
class V1MigrationTest {

    @TempDir
    Path tmp;

    /** Writes a v1 log with the released 0.1.0 API. */
    private Path v1Log(String name) throws IOException {
        Path log = tmp.resolve(name);
        DecisionLog.append(log, new Decision("d1", 1, "Q:speaker:q:3:0-41", Question.Kind.SPEAKER, Decision.Type.CONFIRM,
                "Wren says it", Map.of("speaker", "e:wren"), "", List.of(), Map.of("e:wren", "Wren"), null));
        DecisionLog.append(log, new Decision("d2", 2, "Q:identity:e:ada|e:fenn", Question.Kind.IDENTITY,
                Decision.Type.CORRECT, "two people — Ada Fenn and the ferrywoman", Map.of(), "René\u0301e's note", List.of(),
                Map.of(), null));
        DecisionLog.append(log, new Decision("d3", 3, "Q:identity:e:ada|e:fenn", Question.Kind.IDENTITY,
                Decision.Type.REVOKE, "", Map.of(), "", List.of(), Map.of(), "d2"));
        return log;
    }

    @Test
    void migrationReadsTheV1LogOnlyAndReversesByteForByte() throws IOException {
        Path log = v1Log("decisions.jsonl");
        byte[] before = Files.readAllBytes(log);
        FileTime mtime = FileTime.fromMillis(1_700_000_000_000L);
        Files.setLastModifiedTime(log, mtime);
        log.toFile().setReadOnly();
        Outcome<V1Migration.Receipt> r = V1Migration.migrate(log, tmp.resolve("store"), V1Migration.TornTail.REFUSE);
        V1Migration.Receipt receipt = ((Outcome.Complete<V1Migration.Receipt>) r).result();
        assertArrayEquals(before, Files.readAllBytes(log), "the v1 log is never rewritten");
        assertEquals(mtime, Files.getLastModifiedTime(log));
        assertEquals(3, receipt.lines());
        assertEquals(TypedDigest.of(DigestDomain.MIGRATION_SOURCE, before).wire(), receipt.source());
        assertEquals(List.of("d1", "d2", "d3"), receipt.mapping().stream().map(m -> m.get("v1Id")).toList());
        JournalStore s = open(tmp.resolve("store"));
        assertEquals(List.of("decision.v1", "decision.v1", "decision.v1"), s.entries().stream().map(Entry::kind).toList());
        assertEquals("d2", s.entries().get(2).body().get("revokes"));
        Outcome<TypedDigest> back = V1Migration.reverse(tmp.resolve("store"), tmp.resolve("reversed.jsonl"));
        assertEquals(receipt.source(), ((Outcome.Complete<TypedDigest>) back).result().wire());
        assertArrayEquals(before, Files.readAllBytes(tmp.resolve("reversed.jsonl")));
        assertEquals(DecisionLog.read(log).decisions(), DecisionLog.read(tmp.resolve("reversed.jsonl")).decisions(),
                "v1 read access is preserved");
        assertTrue(Files.exists(tmp.resolve("store/g000001/MIGRATION-RECEIPT.json")));
        assertEquals(Status.UNKNOWN, refused(reverseInto(tmp.resolve("reversed.jsonl"))), "never overwrites");
    }

    private Outcome<TypedDigest> reverseInto(Path existing) {
        try {
            return V1Migration.reverse(tmp.resolve("store"), existing);
        } catch (java.nio.file.FileAlreadyExistsException e) {
            return Outcome.refused(Status.UNKNOWN, "exists");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void migrationIsIdempotentAndRefusesASecondSource() throws IOException {
        Path log = v1Log("a.jsonl");
        Path store = tmp.resolve("store");
        V1Migration.Receipt first = ((Outcome.Complete<V1Migration.Receipt>) V1Migration.migrate(log, store,
                V1Migration.TornTail.REFUSE)).result();
        V1Migration.Receipt again = ((Outcome.Complete<V1Migration.Receipt>) V1Migration.migrate(log, store,
                V1Migration.TornTail.REFUSE)).result();
        assertEquals(first, again);
        assertEquals(3, open(store).entries().size());
        Path other = tmp.resolve("b.jsonl");
        Files.write(other, Files.readAllLines(log).subList(0, 1).stream().map(l -> l + "\n").reduce("", String::concat)
                .getBytes(StandardCharsets.UTF_8));
        assertEquals(Status.CONFLICT, refused(V1Migration.migrate(other, store, V1Migration.TornTail.REFUSE)));
    }

    @Test
    void anInterruptedMigrationResumesWithoutDuplicates() throws IOException {
        Path log = v1Log("decisions.jsonl");
        Path store = tmp.resolve("store");
        Faults crash = new Faults() {
            @Override
            public void at(Point p, long sequence) throws IOException {
                if (p == Point.BEFORE_ACK && sequence == 2) {
                    throw new IOException("injected crash after commit, before acknowledgment");
                }
            }
        };
        Outcome<V1Migration.Receipt> r = V1Migration.migrate(log, store, V1Migration.TornTail.REFUSE, crash);
        assertTrue(((Outcome.Refused<V1Migration.Receipt>) r).reason().contains("run the migration again"));
        assertFalse(Files.exists(store.resolve("g000001/MIGRATION-RECEIPT.json")), "no receipt until complete");
        assertInstanceOf(Outcome.Complete.class, V1Migration.migrate(log, store, V1Migration.TornTail.REFUSE));
        assertEquals(3, open(store).entries().size());
        V1Migration.reverse(store, tmp.resolve("back.jsonl"));
        assertArrayEquals(Files.readAllBytes(log), Files.readAllBytes(tmp.resolve("back.jsonl")));
    }

    @Test
    void aTornV1TailIsRefusedWithItsOffsetOrQuarantinedOnRequest() throws IOException {
        Path log = v1Log("torn.jsonl");
        long good = Files.size(log);
        Files.write(log, "{\"schema\":\"literarynlp.decision.v1\",\"id\":\"d4\",\"se".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);
        Outcome.Refused<V1Migration.Receipt> refused = assertInstanceOf(Outcome.Refused.class,
                V1Migration.migrate(log, tmp.resolve("s1"), V1Migration.TornTail.REFUSE));
        assertEquals(Status.INVALID_INPUT, refused.status());
        assertTrue(refused.reason().contains("byte " + good), refused.reason());
        V1Migration.Receipt q = ((Outcome.Complete<V1Migration.Receipt>) V1Migration.migrate(log, tmp.resolve("s2"),
                V1Migration.TornTail.QUARANTINE)).result();
        assertEquals(3, q.lines());
        assertEquals(Files.size(log) - good, q.tornTailBytes());
        assertEquals(q.tornTailBytes(), Files.size(tmp.resolve("s2/quarantine/v1-torn-tail.bin")));
    }

    @Test
    void erasureRewritesTheMigrationReceiptWithoutTheSourceDigest() throws IOException {
        Path log = v1Log("decisions.jsonl");
        Path store = tmp.resolve("store");
        V1Migration.migrate(log, store, V1Migration.TornTail.REFUSE);
        JournalStore s = open(store);
        String d2 = s.entries().get(1).entryId();
        String source = TypedDigest.of(DigestDomain.MIGRATION_SOURCE, Files.readAllBytes(log)).hex();
        s.purge(Set.of(d2), JournalStore.PurgeMode.ERASE, JournalStore.DependentPolicy.CASCADE, s.head());
        String receipt = Files.readString(store.resolve("g000002/MIGRATION-RECEIPT.json"));
        assertFalse(receipt.contains(source), "the source digest identifies the erased content");
        assertFalse(receipt.contains(d2));
        assertTrue(receipt.contains("\"sourceRewritten\":true"));
        Outcome<TypedDigest> back = V1Migration.reverse(store, tmp.resolve("after.jsonl"));
        assertInstanceOf(Outcome.Complete.class, back, "the revocation of d2 cascaded with it");
        assertEquals(List.of("d1"), DecisionLog.read(tmp.resolve("after.jsonl")).decisions().stream().map(Decision::id).toList());
    }

    @Test
    void aSuspendedRevocationAfterErasureIsReportedAsNotV1Expressible() throws IOException {
        Path log = v1Log("decisions.jsonl");
        Path store = tmp.resolve("store");
        V1Migration.migrate(log, store, V1Migration.TornTail.REFUSE);
        JournalStore s = open(store);
        assertEquals(List.of(s.entries().get(1).entryId()), s.entries().get(2).body().get("refs"));
        s.purge(Set.of(s.entries().get(1).entryId()), JournalStore.PurgeMode.ERASE, JournalStore.DependentPolicy.SUSPEND,
                s.head());
        Outcome.Partial<TypedDigest> back = assertInstanceOf(Outcome.Partial.class,
                V1Migration.reverse(store, tmp.resolve("after.jsonl")));
        assertTrue(back.missing().get(0).contains("not a valid v1 log"), back.missing().toString());
    }
}
