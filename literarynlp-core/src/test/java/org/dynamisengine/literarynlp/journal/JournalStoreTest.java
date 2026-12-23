package org.dynamisengine.literarynlp.journal;

import static org.dynamisengine.literarynlp.journal.J.append;
import static org.dynamisengine.literarynlp.journal.J.journal;
import static org.dynamisengine.literarynlp.journal.J.ok;
import static org.dynamisengine.literarynlp.journal.J.open;
import static org.dynamisengine.literarynlp.journal.J.refused;
import static org.dynamisengine.literarynlp.journal.J.req;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** K9 / REV-01 deterministic boundary cases. */
class JournalStoreTest {

    @TempDir
    Path tmp;

    @Test
    void committedEntriesSurviveReopenInOrderWithAChainedHead() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir);
        Commit a = ok(append(s, "key-alpha-1", "Ada keeps the lantern"));
        Commit b = ok(append(s, "key-alpha-2", "Wren is not the cutter"));
        assertEquals(1, a.receipt().sequence());
        assertEquals(2, b.receipt().sequence());
        JournalStore again = open(dir);
        assertEquals(s.head(), again.head());
        assertEquals(List.of("Ada keeps the lantern", "Wren is not the cutter"),
                again.entries().stream().map(e -> e.body().get("text")).toList());
        assertFalse(again.readOnly());
        assertEquals(List.of("STORE", "g000001/HEAD", "g000001/journal.lnj", "CURRENT", "lock").stream().sorted().toList(),
                again.managedFiles().stream().map(Path::toString).sorted().toList());
    }

    @Test
    void anIdenticalRetryReturnsTheOriginalReceiptEvenAfterTheHeadMoved() throws IOException {
        JournalStore s = open(tmp.resolve("s"));
        AppendRequest first = req(s, "retry-key-001", "Ada keeps the lantern");
        Commit c = ok(s.append(first, Cancellation.NONE));
        ok(append(s, "retry-key-002", "something else"));
        long size = Files.size(journal(tmp.resolve("s"), 1));
        Commit again = ok(s.append(first, Cancellation.NONE));
        assertTrue(again.replayed());
        assertEquals(c.receipt(), again.receipt());
        assertEquals(size, Files.size(journal(tmp.resolve("s"), 1)), "a retry writes nothing");
        assertEquals(c.receipt(), s.lookup("retry-key-001").orElseThrow());
    }

    @Test
    void theSameKeyWithDifferentContentConflictsAndAStaleHeadConflicts() throws IOException {
        JournalStore s = open(tmp.resolve("s"));
        Head before = s.head();
        ok(append(s, "retry-key-001", "Ada keeps the lantern"));
        assertEquals(Status.CONFLICT, refused(append(s, "retry-key-001", "Ada drops the lantern")));
        assertEquals(Status.CONFLICT, refused(s.append(new AppendRequest("retry-key-009", before, "decision",
                Map.of("text", "previewed against an old head")), Cancellation.NONE)));
        assertEquals(Status.STALE, refused(s.append(new AppendRequest("retry-key-010", Head.empty(7), "decision",
                Map.of("text", "written against another generation")), Cancellation.NONE)));
        assertEquals(1, s.entries().size());
    }

    @Test
    void cancellationBeforeTheWriteBoundaryWritesNothing() throws IOException {
        JournalStore s = open(tmp.resolve("s"));
        assertEquals(Status.CANCELLED, refused(s.append(req(s, "retry-key-001", "x"), () -> true)));
        AtomicBoolean late = new AtomicBoolean();
        Cancellation afterRetryCheck = () -> late.getAndSet(true);
        assertEquals(Status.CANCELLED, refused(s.append(req(s, "retry-key-002", "y"), afterRetryCheck)),
                "cancellation is honoured after the retry check but before the write");
        assertEquals(0, Files.size(journal(tmp.resolve("s"), 1)));
        assertTrue(s.lookup("retry-key-001").isEmpty());
    }

    @Test
    void oversizedOrNonCanonicalEntriesAreRefusedBeforeAnyWrite() throws IOException {
        JournalStore s = open(tmp.resolve("s"));
        assertEquals(Status.INVALID_INPUT, refused(append(s, "retry-key-001", "x".repeat(1024 * 1024))));
        assertEquals(Status.INVALID_INPUT, refused(s.append(new AppendRequest("retry-key-002", s.head(), "decision",
                Map.of("weight", 0.5)), Cancellation.NONE)));
        assertEquals(0, Files.size(journal(tmp.resolve("s"), 1)));
    }

    /** Fails once at a boundary. */
    private static Faults failAt(Faults.Point point, long atSequence) {
        return new Faults() {
            private boolean fired;

            @Override
            public void at(Point p, long sequence) throws IOException {
                if (p == point && !fired && sequence == atSequence) {
                    fired = true;
                    throw new IOException("injected crash at " + p);
                }
            }
        };
    }

    @Test
    void crashesBeforeAndAfterDurableAcknowledgmentRecoverAndTheRetryKeyAnswers() throws IOException {
        Map<Faults.Point, Integer> expectedEntries = Map.of(Faults.Point.BEFORE_RECORD, 1, Faults.Point.AFTER_RECORD, 2,
                Faults.Point.AFTER_HEAD_TEMP, 2, Faults.Point.BEFORE_ACK, 2);
        for (Faults.Point point : Faults.Point.values()) {
            Path dir = tmp.resolve(point.name());
            JournalStore s = open(dir, failAt(point, 2));
            ok(append(s, "retry-key-001", "first"));
            AppendRequest second = req(s, "retry-key-002", "second");
            assertEquals(Status.UNKNOWN, refused(s.append(second, Cancellation.NONE)), point + ": the outcome is unknown");
            JournalStore re = open(dir);
            assertFalse(re.readOnly(), point.name());
            assertEquals(expectedEntries.get(point), re.entries().size(), point.name());
            boolean committed = expectedEntries.get(point) == 2;
            assertEquals(committed, re.lookup("retry-key-002").isPresent(), point + ": look up before resubmitting");
            Commit retried = ok(re.append(new AppendRequest("retry-key-002", re.head(), "decision", Map.of("text", "second")),
                    Cancellation.NONE));
            assertEquals(committed, retried.replayed(), point.name());
            assertEquals(2, open(dir).entries().size(), point + ": exactly one copy after the retry");
            assertFalse(Files.exists(dir.resolve("g000001/HEAD.tmp")), point.name());
        }
    }

    @Test
    void aLostReplyIsAnsweredByTheRetryKeyWithoutADuplicate() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir, failAt(Faults.Point.BEFORE_ACK, 1));
        AppendRequest r = req(s, "retry-key-lost", "the reply is lost");
        assertEquals(Status.UNKNOWN, refused(s.append(r, Cancellation.NONE)));
        ok(append(open(dir), "retry-key-other", "another writer moved the head"));
        Commit c = ok(s.append(r, Cancellation.NONE));
        assertTrue(c.replayed());
        assertEquals(1, c.receipt().sequence());
        assertEquals(2, open(dir).entries().size());
    }

    @Test
    void aDiskErrorDuringForceHasAnUnknownOutcomeAndRecovers() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir, new Faults() {
            @Override
            public void beforeForce(long sequence) throws IOException {
                if (sequence == 2) {
                    throw new IOException("injected EIO");
                }
            }
        });
        ok(append(s, "retry-key-001", "first"));
        assertEquals(Status.UNKNOWN, refused(append(s, "retry-key-002", "second")));
        JournalStore re = open(dir);
        assertFalse(re.readOnly());
        assertTrue(re.entries().size() == 1 || re.entries().size() == 2);
        assertEquals(re.entries().size() == 2, re.lookup("retry-key-002").isPresent());
    }

    @Test
    void aTornTailIsQuarantinedPrivatelyAndReportedNeverSilentlyDropped() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir, new Faults() {
            @Override
            public int tornWriteAfter(long sequence, int frameLength) {
                return sequence == 3 ? frameLength / 2 : -1;
            }
        });
        ok(append(s, "retry-key-001", "first"));
        ok(append(s, "retry-key-002", "second"));
        assertEquals(Status.UNKNOWN, refused(append(s, "retry-key-003", "CANARY-TORN-7")));
        JournalStore re = open(dir);
        RecoveryReport r = re.recovery();
        assertFalse(r.readOnly());
        assertEquals(2, r.committed());
        assertTrue(r.quarantinedBytes() > 0);
        assertTrue(r.actions().stream().anyMatch(a -> a.contains("incomplete tail")), r.actions().toString());
        Path q = dir.resolve("quarantine/g000001-tail-0001.bin");
        assertEquals(r.quarantinedBytes(), Files.size(q));
        if (Files.getFileStore(q).supportsFileAttributeView("posix")) {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(q)));
        }
        assertFalse(String.join(" ", r.actions()).contains("CANARY"), "reports carry no entry content");
        ok(append(re, "retry-key-003", "third"));
        assertEquals(3, open(dir).entries().size());
    }

    private static void flipByte(Path file, long at) throws IOException {
        try (var ch = java.nio.channels.FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ByteBuffer b = ByteBuffer.allocate(1);
            ch.read(b, at);
            b.flip();
            byte v = b.get();
            ch.write(ByteBuffer.wrap(new byte[] {(byte) (v ^ 0x20)}), at);
        }
    }

    private static long[] offsets(Path dir) throws IOException {
        List<Long> out = new ArrayList<>();
        byte[] all = Files.readAllBytes(journal(dir, 1));
        long at = 0;
        while (at < all.length) {
            out.add(at);
            int len = ByteBuffer.wrap(all, (int) at + 116, 4).getInt();
            at += Frame.HEADER + len + Frame.HASH;
        }
        return out.stream().mapToLong(Long::longValue).toArray();
    }

    @Test
    void middleCorruptionOfAnAcknowledgedRecordMakesTheStoreReadOnly() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir);
        for (int i = 1; i <= 3; i++) {
            ok(append(s, "retry-key-00" + i, "entry " + i));
        }
        long[] at = offsets(dir);
        flipByte(journal(dir, 1), at[1] + Frame.HEADER + 3);
        long size = Files.size(journal(dir, 1));
        JournalStore re = open(dir);
        assertTrue(re.readOnly());
        assertTrue(re.recovery().readOnlyReason().contains("damaged committed record at sequence 2"),
                re.recovery().readOnlyReason());
        assertEquals(1, re.entries().size(), "only records before the damage are served");
        assertEquals(Status.CONFLICT, refused(append(re, "retry-key-004", "refused")));
        assertEquals(size, Files.size(journal(dir, 1)), "nothing is truncated");
        assertFalse(Files.exists(dir.resolve("quarantine")));
    }

    @Test
    void damageAfterTheHeadIsAnIdentifiableTailButDamageToTheLastAcknowledgedRecordIsNot() throws IOException {
        Path a = tmp.resolve("tail");
        JournalStore s = open(a);
        ok(append(s, "retry-key-001", "kept"));
        Files.write(journal(a, 1), "garbage after the head".getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        JournalStore re = open(a);
        assertFalse(re.readOnly());
        assertEquals(1, re.entries().size());
        assertTrue(re.recovery().quarantinedBytes() > 0);

        Path b = tmp.resolve("last");
        JournalStore t = open(b);
        ok(append(t, "retry-key-001", "first"));
        ok(append(t, "retry-key-002", "acknowledged"));
        long[] at = offsets(b);
        flipByte(journal(b, 1), at[1] + Frame.HEADER + 2);
        JournalStore rt = open(b);
        assertTrue(rt.readOnly(), "an acknowledged record is never treated as a tail");
        assertEquals(0, rt.recovery().quarantinedBytes());
    }

    @Test
    void unknownCriticalFormatsAreReadOnly() throws IOException {
        Path v = tmp.resolve("version");
        ok(append(open(v), "retry-key-001", "x"));
        try (var ch = java.nio.channels.FileChannel.open(journal(v, 1), StandardOpenOption.WRITE)) {
            ch.write(ByteBuffer.wrap(new byte[] {0, 2}), 4);
        }
        JournalStore rv = open(v);
        assertTrue(rv.readOnly());
        assertEquals(Status.UNSUPPORTED, refused(append(rv, "retry-key-002", "y")));

        Path f = tmp.resolve("flags");
        JournalStore fs = open(f);
        byte[] frame = Frame.encode(Frame.KIND_ENTRY, 0x8000, 1, new byte[32], new byte[32], new byte[32],
                CanonicalJson.write(Map.of("entry", "j00000000000000000001", "kind", "decision", "body", Map.of())));
        Files.write(journal(f, 1), frame);
        String hash = java.util.HexFormat.of().formatHex(java.util.Arrays.copyOfRange(frame, frame.length - 32, frame.length));
        Files.write(f.resolve("g000001/HEAD"), CanonicalJson.write(new Head(1, 1, hash).toCanonical()));
        JournalStore rf = open(f);
        assertTrue(rf.readOnly());
        assertTrue(rf.recovery().readOnlyReason().contains("unknown critical"), rf.recovery().readOnlyReason());
        assertEquals(1, fs.head().generation());

        Path m = tmp.resolve("major");
        open(m);
        Files.write(m.resolve("STORE"), CanonicalJson.write(Map.of("schema", "literarynlp.journal-store.v3", "storeId", "00")));
        JournalStore rm = open(m);
        assertTrue(rm.readOnly());
        assertEquals(Status.UNSUPPORTED, refused(append(rm, "retry-key-001", "z")));
        assertEquals(Status.INVALID_INPUT, refused(JournalStore.open(m.resolve("g000001"))),
                "a non-empty directory that is not a store is never initialized over");
    }

    @Test
    void framingIsValidatedBeforeAllocation() throws IOException {
        Path dir = tmp.resolve("s");
        JournalStore s = open(dir);
        ok(append(s, "retry-key-001", "x"));
        ok(append(s, "retry-key-002", "y"));
        long[] at = offsets(dir);
        try (var ch = java.nio.channels.FileChannel.open(journal(dir, 1), StandardOpenOption.WRITE)) {
            ch.write(ByteBuffer.allocate(4).putInt(0, 0x7FFFFFF0), at[1] + 116);
        }
        JournalStore re = open(dir);
        assertTrue(re.readOnly());
        assertTrue(re.recovery().readOnlyReason().contains("exceeds the limit"), re.recovery().readOnlyReason());
    }

    @Test
    void aMissingOrDamagedHeadIsAmbiguousAndReadOnly() throws IOException {
        Path dir = tmp.resolve("s");
        ok(append(open(dir), "retry-key-001", "x"));
        Files.write(dir.resolve("g000001/HEAD"), "{\"generation\":1".getBytes(StandardCharsets.UTF_8));
        JournalStore re = open(dir);
        assertTrue(re.readOnly());
        assertEquals(Status.CONFLICT, refused(append(re, "retry-key-002", "y")));
    }

    @Test
    void competingWritersInOneJvmLoseNothingAndDuplicateNothing() throws Exception {
        Path dir = tmp.resolve("s");
        JournalStore one = open(dir);
        JournalStore two = open(dir);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> fs = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            JournalStore s = t % 2 == 0 ? one : two;
            int thread = t;
            fs.add(pool.submit(() -> {
                for (int i = 0; i < 25; i++) {
                    String key = "writer-" + thread + "-" + i;
                    while (true) {
                        Outcome<Commit> r = s.append(new AppendRequest(key, s.head(), "decision",
                                Map.of("text", key)), Cancellation.NONE);
                        if (r instanceof Outcome.Complete<Commit>) {
                            break;
                        }
                        assertEquals(Status.CONFLICT, refused(r));
                        s.refresh();
                    }
                }
                return null;
            }));
        }
        for (Future<?> f : fs) {
            f.get();
        }
        pool.shutdown();
        JournalStore re = open(dir);
        assertEquals(200, re.entries().size());
        Set<Object> texts = new HashSet<>();
        re.entries().forEach(e -> texts.add(e.body().get("text")));
        assertEquals(200, texts.size());
        assertFalse(re.readOnly());
    }

    @Test
    void entryIdsAreStableAndReceiptsAreTyped() throws IOException {
        JournalStore s = open(tmp.resolve("s"));
        Commit c = ok(append(s, "retry-key-001", "x"));
        assertTrue(c.receipt().entryId().matches("j[0-9a-f]{20}"));
        assertNotEquals(c.receipt().entryId(), ok(append(open(tmp.resolve("t")), "retry-key-001", "x")).receipt().entryId(),
                "entry IDs are scoped to their store");
        assertEquals(Map.of("entryId", c.receipt().entryId(), "generation", 1L, "sequence", 1L, "record", c.receipt().record()),
                c.receipt().toCanonical());
    }
}
