package org.dynamisengine.literarynlp.journal;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K9 / REV-01 offline durable journal store (append-only, single writer, recoverable).
 *
 * <p><b>Ownership.</b> The store owns its directory: {@code STORE} (identity and schema),
 * {@code CURRENT} (active generation), {@code lock}, one directory per generation holding
 * {@code journal.lnj} (framed records, see {@link Frame}), {@code HEAD} (the committed boundary) and
 * rebuildable derivatives, plus {@code quarantine/} (private, unacknowledged tails) and {@code purge/}
 * (a content-free intent during purge). Nothing else may write there.
 *
 * <p><b>Writes.</b> Under an in-process lock and an OS file lock the writer first checks the retry key
 * and request identity: an identical committed retry returns its original receipt even after the head
 * moved; the same key with different content conflicts. Only a new operation checks the expected
 * generation (else {@code STALE}) and head (else {@code CONFLICT}), honours cancellation, appends the
 * record, forces it, atomically replaces {@code HEAD}, and only then acknowledges. A failed write has
 * an unknown outcome: recover (reopen) and look up the retry key before resubmitting. Durability is as
 * strong as the platform's {@code force}; universal power-loss survival is not claimed.
 *
 * <p><b>Recovery.</b> Records up to {@code HEAD} were acknowledged: damage there, missing records or an
 * unknown critical format make the store read-only. Complete chain-valid records after {@code HEAD}
 * (written but not acknowledged) are rolled forward; an incomplete or damaged tail after {@code HEAD}
 * is an independently identifiable unacknowledged tail and is moved to quarantine. Every action is
 * reported.
 */
public final class JournalStore implements Closeable {
    /** Store schema. */
    public static final String STORE_SCHEMA = "literarynlp.journal-store.v2";
    private static final Map<Path, Object> JVM_LOCKS = new ConcurrentHashMap<>();
    private static final byte[] ZERO = new byte[32];

    /**
     * Limits.
     *
     * @param maxPayloadBytes largest record payload
     */
    public record Limits(int maxPayloadBytes) {
        /** One mebibyte. */
        public static final Limits DEFAULT = new Limits(1024 * 1024);
    }

    private record Located(int index, String request, boolean marker) {
    }

    private final Path dir;
    private final Limits limits;
    private final Faults faults;
    private final boolean repair;
    private String storeId;
    private long generation;
    private Head head;
    private List<Entry> entries = new ArrayList<>();
    private Map<String, Located> byRetry = new HashMap<>();
    private Map<String, String> retryOfEntry = new HashMap<>();
    private String readOnly;
    private Status readOnlyStatus;
    private boolean needsRecovery;
    private RecoveryReport report;
    private String headBytesSeen = "";
    private long endOffset;

    private JournalStore(Path dir, Limits limits, Faults faults, boolean repair) {
        this.dir = dir;
        this.limits = limits;
        this.faults = faults;
        this.repair = repair;
    }

    /** Opens or creates a store with recovery. */
    public static Outcome<JournalStore> open(Path dir) throws IOException {
        return open(dir, Limits.DEFAULT, Faults.NONE, true);
    }

    /** Opens an existing store for inspection without modifying anything. */
    public static Outcome<JournalStore> inspect(Path dir) throws IOException {
        if (!Files.isRegularFile(dir.resolve("STORE"))) {
            return Outcome.refused(Status.NO_MATCH, "not a journal store");
        }
        return open(dir, Limits.DEFAULT, Faults.NONE, false);
    }

    static Outcome<JournalStore> open(Path dir, Limits limits, Faults faults, boolean repair) throws IOException {
        Path abs = dir.toAbsolutePath().normalize();
        JournalStore s = new JournalStore(abs, limits, faults, repair);
        Object jvm = JVM_LOCKS.computeIfAbsent(abs, k -> new Object());
        synchronized (jvm) {
            if (repair) {
                Files.createDirectories(abs);
                try (FileChannel lc = FileChannel.open(abs.resolve("lock"), StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE); FileLock l = lc.lock()) {
                    Outcome.Refused<JournalStore> r = s.load();
                    if (r != null) {
                        return r;
                    }
                }
            } else {
                Outcome.Refused<JournalStore> r = s.load();
                if (r != null) {
                    return r;
                }
            }
        }
        return Outcome.complete(s);
    }

    // ------------------------------------------------------------------------------- loading

    private Outcome.Refused<JournalStore> load() throws IOException {
        List<String> actions = new ArrayList<>();
        Path storeFile = dir.resolve("STORE");
        if (!Files.exists(storeFile)) {
            if (!repair) {
                return new Outcome.Refused<>(Status.NO_MATCH, "not a journal store");
            }
            try (Stream<Path> list = Files.list(dir)) {
                if (list.anyMatch(p -> !Set.of("lock", "g000001", "CURRENT", "CURRENT.tmp", "STORE.tmp")
                        .contains(p.getFileName().toString()))) {
                    return new Outcome.Refused<>(Status.INVALID_INPUT, "directory is not empty and is not a journal store");
                }
            }
            initialize();
            actions.add("created a new store");
        }
        Map<String, Object> store;
        try {
            store = CanonicalJson.parseCanonicalObject(Files.readAllBytes(storeFile));
        } catch (RuntimeException e) {
            return new Outcome.Refused<>(Status.INVALID_INPUT, "STORE file is damaged");
        }
        Object schema = store.get("schema");
        if (!STORE_SCHEMA.equals(schema)) {
            if (!(schema instanceof String sc) || !sc.startsWith("literarynlp.journal-store.v")) {
                return new Outcome.Refused<>(Status.UNSUPPORTED, "not a LiteraryNLP journal store");
            }
            readOnly = "unknown store schema " + sc + "; this version reads " + STORE_SCHEMA;
            readOnlyStatus = Status.UNSUPPORTED;
            entries = new ArrayList<>();
            head = Head.empty(1);
            storeId = (String) store.get("storeId");
            report = new RecoveryReport(0, 0, 0, true, readOnly, List.of("read-only: " + readOnly));
            return null;
        }
        storeId = (String) store.get("storeId");
        if (repair) {
            finishPurge(actions);
        }
        Map<String, Object> current;
        try {
            current = CanonicalJson.parseCanonicalObject(Files.readAllBytes(dir.resolve("CURRENT")));
        } catch (RuntimeException | IOException e) {
            return new Outcome.Refused<>(Status.INVALID_INPUT, "CURRENT pointer is missing or damaged");
        }
        generation = (Long) current.get("generation");
        readOnly = null;
        readOnlyStatus = null;
        scan(actions);
        needsRecovery = false;
        return null;
    }

    private void initialize() throws IOException {
        byte[] id = new byte[16];
        new SecureRandom().nextBytes(id);
        Path g = generationDir(1);
        Files.createDirectories(g);
        Files.write(g.resolve("journal.lnj"), new byte[0]);
        atomicWrite(g.resolve("HEAD"), CanonicalJson.write(Head.empty(1).toCanonical()), g);
        Map<String, Object> cur = new LinkedHashMap<>();
        cur.put("generation", 1L);
        atomicWrite(dir.resolve("CURRENT"), CanonicalJson.write(cur), dir);
        Map<String, Object> store = new LinkedHashMap<>();
        store.put("schema", STORE_SCHEMA);
        store.put("storeId", HexFormat.of().formatHex(id));
        atomicWrite(dir.resolve("STORE"), CanonicalJson.write(store), dir);
    }

    private Path generationDir(long g) {
        return dir.resolve(String.format(java.util.Locale.ROOT, "g%06d", g));
    }

    private void scan(List<String> actions) throws IOException {
        Path g = generationDir(generation);
        if (repair && Files.deleteIfExists(g.resolve("HEAD.tmp"))) {
            actions.add("removed an unactivated head replacement");
        }
        Path journal = g.resolve("journal.lnj");
        Head committed;
        byte[] headBytes;
        try {
            headBytes = Files.readAllBytes(g.resolve("HEAD"));
            committed = Head.fromCanonical(CanonicalJson.parseCanonicalObject(headBytes));
        } catch (RuntimeException | IOException e) {
            committed = null;
            headBytes = new byte[0];
        }
        headBytesSeen = new String(headBytes, StandardCharsets.UTF_8);
        List<Entry> list = new ArrayList<>();
        List<Long> ends = new ArrayList<>();
        Map<String, Located> retry = new HashMap<>();
        Map<String, String> retryOf = new HashMap<>();
        long rolled = 0;
        long quarantined = 0;
        byte[] prev = ZERO.clone();
        long seq = 0;
        long offset = 0;
        if (committed == null) {
            setReadOnly(Status.CONFLICT, "HEAD is missing or damaged: the committed boundary is unknown");
        } else if (committed.generation() != generation) {
            setReadOnly(Status.CONFLICT, "HEAD names another generation");
        }
        long committedSeq = committed == null ? Long.MAX_VALUE : committed.sequence();
        if (!Files.isRegularFile(journal)) {
            setReadOnly(Status.CONFLICT, "the active generation's journal is missing");
            actions.add("read-only: " + readOnly);
            this.entries = new ArrayList<>();
            this.byRetry = new HashMap<>();
            this.retryOfEntry = new HashMap<>();
            this.head = committed == null ? Head.empty(generation) : committed;
            this.endOffset = 0;
            this.report = new RecoveryReport(0, 0, 0, true, readOnly, actions);
            return;
        }
        try (FileChannel ch = FileChannel.open(journal, repair && readOnly == null
                ? new StandardOpenOption[] {StandardOpenOption.READ, StandardOpenOption.WRITE}
                : new StandardOpenOption[] {StandardOpenOption.READ})) {
            long size = ch.size();
            while (offset < size) {
                Frame.Result r = Frame.read(ch, offset, size, limits.maxPayloadBytes());
                Entry decoded = r.read() == Frame.Read.OK ? decode(r.frame()) : null;
                boolean ok = decoded != null && r.frame().sequence() == seq + 1 && Arrays.equals(r.frame().prev(), prev);
                if (ok) {
                    list.add(decoded);
                    String rh = HexFormat.of().formatHex(r.frame().retry());
                    if (!rh.equals(Head.NONE)) {
                        retry.put(rh, new Located(list.size() - 1, HexFormat.of().formatHex(r.frame().request()),
                                decoded.marker()));
                        retryOf.put(decoded.entryId(), rh);
                    }
                    prev = r.frame().hash();
                    seq++;
                    offset += r.frame().length();
                    ends.add(offset);
                    continue;
                }
                String reason = r.reason() != null ? r.reason() : decoded == null && r.read() == Frame.Read.OK
                        ? "record payload is not a canonical entry" : "record out of sequence or chain";
                if (seq + 1 <= committedSeq) {
                    setReadOnly(r.read() == Frame.Read.UNKNOWN_CRITICAL ? Status.UNSUPPORTED : Status.CONFLICT,
                            (r.read() == Frame.Read.UNKNOWN_CRITICAL ? "unknown critical record format" : "damaged committed record")
                                    + " at sequence " + (seq + 1) + ": " + reason);
                    actions.add("read-only: " + readOnly);
                    break;
                }
                if (r.read() == Frame.Read.UNKNOWN_CRITICAL) {
                    setReadOnly(Status.UNSUPPORTED, "unknown critical record format after the committed head");
                    actions.add("read-only: " + readOnly);
                    break;
                }
                quarantined = size - offset;
                if (repair && readOnly == null) {
                    quarantine(ch, offset, size);
                    ch.truncate(offset);
                    ch.force(true);
                    actions.add("moved an unacknowledged " + (r.read() == Frame.Read.INCOMPLETE ? "incomplete" : "damaged")
                            + " tail of " + quarantined + " bytes at sequence " + (seq + 1) + " to quarantine");
                } else {
                    actions.add("found an unacknowledged tail of " + quarantined + " bytes (not repaired)");
                }
                break;
            }
        }
        if (committed != null && readOnly == null) {
            if (seq < committed.sequence()) {
                setReadOnly(Status.CONFLICT, "acknowledged records are missing: head " + committed.sequence()
                        + ", readable " + seq);
                actions.add("read-only: " + readOnly);
            } else if (committed.sequence() > 0
                    && !list.get((int) committed.sequence() - 1).record().equals(committed.record())) {
                setReadOnly(Status.CONFLICT, "HEAD does not match the committed record");
                actions.add("read-only: " + readOnly);
            } else if (seq > committed.sequence()) {
                rolled = seq - committed.sequence();
                if (repair) {
                    Head h = new Head(generation, seq, list.getLast().record());
                    atomicWrite(g.resolve("HEAD"), CanonicalJson.write(h.toCanonical()), g);
                    headBytesSeen = new String(CanonicalJson.write(h.toCanonical()), StandardCharsets.UTF_8);
                    actions.add("rolled forward " + rolled + " complete unacknowledged record(s)");
                } else {
                    actions.add("found " + rolled + " complete record(s) after HEAD (not rolled forward)");
                }
            }
        }
        int keep;
        if (committed == null) {
            keep = (int) seq;
        } else if (readOnly != null || !repair) {
            keep = (int) Math.min(seq, committed.sequence());
        } else {
            keep = (int) seq;
        }
        list = list.subList(0, keep);
        this.endOffset = keep == 0 ? 0 : ends.get(keep - 1);
        Map<String, Located> retryKept = new HashMap<>();
        for (Map.Entry<String, Located> e : retry.entrySet()) {
            if (e.getValue().index() < list.size()) {
                retryKept.put(e.getKey(), e.getValue());
            }
        }
        this.entries = new ArrayList<>(list);
        this.byRetry = retryKept;
        this.retryOfEntry = retryOf;
        this.head = list.isEmpty() ? Head.empty(generation) : new Head(generation, list.size(), list.getLast().record());
        this.report = new RecoveryReport(list.size(), rolled, quarantined, readOnly != null, readOnly, actions);
    }

    private void setReadOnly(Status status, String reason) {
        if (readOnly == null) {
            readOnly = reason;
            readOnlyStatus = status;
        }
    }

    private Entry decode(Frame.Decoded f) {
        try {
            Map<String, Object> m = CanonicalJson.parseCanonicalObject(f.payload());
            String id = (String) m.get("entry");
            String kind = (String) m.get("kind");
            if (id == null || kind == null) {
                return null;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> body = m.containsKey("body") ? (Map<String, Object>) m.get("body") : Map.of();
            boolean marker = f.kind() == Frame.KIND_MARKER;
            if (marker && !body.isEmpty()) {
                return null;
            }
            return new Entry(id, f.sequence(), kind, body, marker, HexFormat.of().formatHex(f.hash()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void quarantine(FileChannel ch, long from, long to) throws IOException {
        Path q = dir.resolve("quarantine");
        Files.createDirectories(q);
        restrict(q, true);
        int n = 1;
        Path file;
        do {
            file = q.resolve(String.format(java.util.Locale.ROOT, "g%06d-tail-%04d.bin", generation, n++));
        } while (Files.exists(file));
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            restrict(file, false);
            long pos = from;
            while (pos < to) {
                pos += ch.transferTo(pos, to - pos, out);
            }
            out.force(true);
        }
    }

    private static void restrict(Path p, boolean directory) {
        try {
            Files.setPosixFilePermissions(p, java.nio.file.attribute.PosixFilePermissions.fromString(
                    directory ? "rwx------" : "rw-------"));
        } catch (UnsupportedOperationException | IOException e) {
            // Non-POSIX file systems: the store directory's own protection applies.
        }
    }

    // ------------------------------------------------------------------------------- reading

    /** The recovery report from opening or the last refresh. */
    public RecoveryReport recovery() {
        return report;
    }

    /** True when writes are refused. */
    public boolean readOnly() {
        return readOnly != null;
    }

    /** The committed head. */
    public synchronized Head head() {
        return head;
    }

    /** Committed entries in order. */
    public synchronized List<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /** The store directory. */
    public Path directory() {
        return dir;
    }

    /** Re-reads the store if another writer changed it (or after an unknown outcome). */
    public void refresh() throws IOException {
        Object jvm = JVM_LOCKS.computeIfAbsent(dir, k -> new Object());
        synchronized (jvm) {
            synchronized (this) {
                if (repair) {
                    try (FileChannel lc = FileChannel.open(dir.resolve("lock"), StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE); FileLock l = lc.lock()) {
                        refreshLocked();
                    }
                } else {
                    refreshLocked();
                }
            }
        }
    }

    private void refreshLocked() throws IOException {
        if (needsRecovery || changedOnDisk()) {
            load();
        }
    }

    private boolean changedOnDisk() throws IOException {
        try {
            if (readOnly == null && Files.size(generationDir(generation).resolve("journal.lnj")) != endOffset) {
                return true;
            }
            Map<String, Object> cur = CanonicalJson.parseCanonicalObject(Files.readAllBytes(dir.resolve("CURRENT")));
            if ((Long) cur.get("generation") != generation) {
                return true;
            }
            String h = Files.readString(generationDir(generation).resolve("HEAD"), StandardCharsets.UTF_8);
            return !h.equals(headBytesSeen);
        } catch (RuntimeException | IOException e) {
            return true;
        }
    }

    /** Looks up a retry key after an unknown outcome: the receipt if that request was committed. */
    public Optional<Receipt> lookup(String retryKey) throws IOException {
        refresh();
        synchronized (this) {
            Located l = byRetry.get(retryDigest(retryKey));
            return l == null ? Optional.empty() : Optional.of(receipt(entries.get(l.index())));
        }
    }

    private Receipt receipt(Entry e) {
        return new Receipt(e.entryId(), generation, e.sequence(), e.record(), e.marker());
    }

    private String retryDigest(String retryKey) {
        return TypedDigest.of(DigestDomain.RETRY_KEY, (storeId + "\u0000" + retryKey).getBytes(StandardCharsets.UTF_8)).hex();
    }

    private String entryIdFor(String retryHex) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", "journal-entry");
        m.put("store", storeId);
        m.put("retry", retryHex);
        return "j" + TypedDigest.ofCanonical(DigestDomain.LOCAL_ID, m).prefix(20);
    }

    // ------------------------------------------------------------------------------- writing

    /** Appends one entry under the retry-first protocol. */
    public Outcome<Commit> append(AppendRequest request, Cancellation cancel) throws IOException {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("kind", request.kind());
        envelope.put("body", request.body());
        envelope.put("entry", "j00000000000000000000");
        int size;
        try {
            size = CanonicalJson.write(envelope).length;
        } catch (CanonicalJson.CanonicalJsonException e) {
            return Outcome.refused(Status.INVALID_INPUT, "entry body is not canonical JSON: " + e.getMessage());
        }
        if (size > limits.maxPayloadBytes()) {
            return Outcome.refused(Status.INVALID_INPUT, "entry exceeds the " + limits.maxPayloadBytes() + "-byte limit");
        }
        if (cancel.cancelled()) {
            return Outcome.refused(Status.CANCELLED, "cancelled before the write");
        }
        Object jvm = JVM_LOCKS.computeIfAbsent(dir, k -> new Object());
        synchronized (jvm) {
            synchronized (this) {
                try (FileChannel lc = FileChannel.open(dir.resolve("lock"), StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE); FileLock l = lc.lock()) {
                    refreshLocked();
                    return appendLocked(request, cancel);
                }
            }
        }
    }

    private Outcome<Commit> appendLocked(AppendRequest request, Cancellation cancel) {
        if (!repair) {
            return Outcome.refused(Status.UNSUPPORTED, "opened for inspection only");
        }
        if (readOnly != null) {
            return Outcome.refused(readOnlyStatus, "store is read-only: " + readOnly);
        }
        String retryHex = retryDigest(request.retryKey());
        String identity = request.identity().hex();
        Located found = byRetry.get(retryHex);
        if (found != null) {
            Entry e = entries.get(found.index());
            if (found.marker() || found.request().equals(Head.NONE)) {
                return Outcome.complete(new Commit(receipt(e), true));
            }
            if (found.request().equals(identity)) {
                return Outcome.complete(new Commit(receipt(e), true));
            }
            return Outcome.refused(Status.CONFLICT, "the retry key was already used for different content");
        }
        if (request.expected().generation() != generation) {
            return Outcome.refused(Status.STALE, "written against generation " + request.expected().generation()
                    + "; current is " + generation);
        }
        if (!request.expected().equals(head)) {
            return Outcome.refused(Status.CONFLICT, "the journal head moved; preview again against the current head");
        }
        if (cancel.cancelled()) {
            return Outcome.refused(Status.CANCELLED, "cancelled before the write");
        }
        String entryId = entryIdFor(retryHex);
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("kind", request.kind());
        envelope.put("body", request.body());
        envelope.put("entry", entryId);
        long seq = head.sequence() + 1;
        byte[] frame = Frame.encode(Frame.KIND_ENTRY, 0, seq, head.recordBytes(), HexFormat.of().parseHex(retryHex),
                HexFormat.of().parseHex(identity), CanonicalJson.write(envelope));
        String recordHex = HexFormat.of().formatHex(Arrays.copyOfRange(frame, frame.length - Frame.HASH, frame.length));
        Head next = new Head(generation, seq, recordHex);
        try {
            writeRecord(frame, seq);
            Path g = generationDir(generation);
            byte[] hb = CanonicalJson.write(next.toCanonical());
            Path tmp = g.resolve("HEAD.tmp");
            Files.write(tmp, hb, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            force(tmp);
            faults.at(Faults.Point.AFTER_HEAD_TEMP, seq);
            move(tmp, g.resolve("HEAD"));
            forceDir(g);
            headBytesSeen = new String(hb, StandardCharsets.UTF_8);
            faults.at(Faults.Point.BEFORE_ACK, seq);
        } catch (IOException | RuntimeException e) {
            needsRecovery = true;
            return Outcome.refused(Status.UNKNOWN, "write outcome unknown; reopen or refresh, then look up the retry key "
                    + "before resubmitting");
        }
        Entry entry = new Entry(entryId, seq, request.kind(), request.body(), false, recordHex);
        entries.add(entry);
        byRetry.put(retryHex, new Located(entries.size() - 1, identity, false));
        retryOfEntry.put(entryId, retryHex);
        head = next;
        return Outcome.complete(new Commit(receipt(entry), false));
    }

    private void writeRecord(byte[] frame, long seq) throws IOException {
        Path journal = generationDir(generation).resolve("journal.lnj");
        faults.at(Faults.Point.BEFORE_RECORD, seq);
        try (FileChannel ch = FileChannel.open(journal, StandardOpenOption.WRITE)) {
            long at = ch.size();
            int torn = faults.tornWriteAfter(seq, frame.length);
            ByteBuffer b = ByteBuffer.wrap(frame, 0, torn >= 0 ? Math.min(torn, frame.length) : frame.length);
            while (b.hasRemaining()) {
                at += ch.write(b, at);
            }
            if (torn >= 0) {
                ch.force(true);
                throw new IOException("simulated torn write");
            }
            faults.beforeForce(seq);
            ch.force(true);
        }
        faults.at(Faults.Point.AFTER_RECORD, seq);
    }

    private static void force(Path file) throws IOException {
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.force(true);
        }
    }

    static void forceDir(Path d) {
        try (FileChannel ch = FileChannel.open(d, StandardOpenOption.READ)) {
            ch.force(true);
        } catch (IOException e) {
            // Some platforms cannot open a directory for force; rename atomicity still holds.
        }
    }

    static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            throw new IOException("atomic rename is not supported here", e);
        }
    }

    static void atomicWrite(Path target, byte[] bytes, Path parent) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        force(tmp);
        move(tmp, target);
        forceDir(parent);
    }

    // ------------------------------------------------------------------------------- AD-06 retention

    /** AD-06 purge modes. */
    public enum PurgeMode {
        /** Content removed; a content-free marker keeps the entry's place and retry answer. */
        MARKED,
        /** Content and every entry-specific trace removed from managed history. */
        ERASE
    }

    /** What to do with entries that depend on removed ones. */
    public enum DependentPolicy {
        /** Refuse while dependents exist. */
        REFUSE,
        /** Remove dependents too. */
        CASCADE,
        /** Keep dependents, rewrite their references and mark them suspended. */
        SUSPEND
    }

    /**
     * Purge preview.
     *
     * @param targets    entries that would be removed (including cascaded dependents and derived notices)
     * @param suspended  entries kept but suspended
     * @param derived    managed derivatives that will be rebuilt or cleaned
     * @param refusal    why the purge cannot proceed as asked, or empty
     */
    public record PurgePreview(List<String> targets, List<String> suspended, List<String> derived, String refusal) {
    }

    /**
     * Purge result.
     *
     * @param mode       mode
     * @param removed    entries removed
     * @param suspended  entries suspended
     * @param head       new head
     * @param cleanupComplete false while superseded generations or quarantine remain
     */
    public record PurgeResult(PurgeMode mode, int removed, int suspended, Head head, boolean cleanupComplete) {
    }

    /** Previews a purge without changing anything. */
    public synchronized PurgePreview previewPurge(Set<String> ids, PurgeMode mode, DependentPolicy policy) {
        Set<String> targets = new LinkedHashSet<>(ids);
        Set<String> suspended = new LinkedHashSet<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Entry e : entries) {
                if (targets.contains(e.entryId()) || e.marker()) {
                    continue;
                }
                if (references(e, targets)) {
                    boolean derived = e.kind().startsWith("notice");
                    if (derived || policy == DependentPolicy.CASCADE) {
                        grew |= targets.add(e.entryId());
                        suspended.remove(e.entryId());
                    } else {
                        suspended.add(e.entryId());
                    }
                }
            }
        }
        String refusal = "";
        for (String id : ids) {
            if (entries.stream().noneMatch(e -> e.entryId().equals(id) && !e.marker())) {
                refusal = "no committed entry " + id;
            }
        }
        if (refusal.isEmpty() && policy == DependentPolicy.REFUSE && !suspended.isEmpty()) {
            refusal = suspended.size() + " dependent entr" + (suspended.size() == 1 ? "y" : "ies")
                    + " rely on the purged content; choose CASCADE or SUSPEND";
        }
        List<String> derived = new ArrayList<>(List.of("journal records", "retry index", "head", "quarantine"));
        if (Files.exists(generationDir(generation).resolve("MIGRATION-RECEIPT.json"))) {
            derived.add("migration receipt");
        }
        derived.add("superseded generations (deleted)");
        return new PurgePreview(List.copyOf(targets), List.copyOf(suspended), derived, refusal);
    }

    @SuppressWarnings("unchecked")
    private static boolean references(Entry e, Set<String> ids) {
        Object refs = e.body().get("refs");
        if (refs instanceof List<?> list) {
            for (Object o : list) {
                if (ids.contains(o)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Purges entries into a new verified generation and activates it atomically, then cleans every
     * superseded generation and the quarantine. Requires the current head.
     */
    public Outcome<PurgeResult> purge(Set<String> ids, PurgeMode mode, DependentPolicy policy, Head expected)
            throws IOException {
        Object jvm = JVM_LOCKS.computeIfAbsent(dir, k -> new Object());
        synchronized (jvm) {
            synchronized (this) {
                try (FileChannel lc = FileChannel.open(dir.resolve("lock"), StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE); FileLock l = lc.lock()) {
                    refreshLocked();
                    return purgeLocked(ids, mode, policy, expected);
                }
            }
        }
    }

    private Outcome<PurgeResult> purgeLocked(Set<String> ids, PurgeMode mode, DependentPolicy policy, Head expected)
            throws IOException {
        if (readOnly != null) {
            return Outcome.refused(readOnlyStatus, "store is read-only: " + readOnly);
        }
        if (!expected.equals(head)) {
            return Outcome.refused(expected.generation() != generation ? Status.STALE : Status.CONFLICT,
                    "the journal head moved; preview the purge again");
        }
        PurgePreview p = previewPurge(ids, mode, policy);
        if (!p.refusal().isEmpty()) {
            return Outcome.refused(Status.CONFLICT, p.refusal());
        }
        Set<String> remove = new LinkedHashSet<>(p.targets());
        Set<String> suspend = new LinkedHashSet<>(p.suspended());
        long next = generation + 1;
        Path intentDir = dir.resolve("purge");
        Files.createDirectories(intentDir);
        Map<String, Object> intent = new LinkedHashMap<>();
        intent.put("from", generation);
        intent.put("to", next);
        atomicWrite(intentDir.resolve("intent.json"), CanonicalJson.write(intent), intentDir);
        faults.at(Faults.Point.BEFORE_RECORD, -1);

        Path tmp = dir.resolve(String.format(java.util.Locale.ROOT, "g%06d.tmp", next));
        deleteTree(tmp);
        Files.createDirectories(tmp);
        byte[] prev = ZERO.clone();
        long seq = 0;
        List<byte[]> frames = new ArrayList<>();
        for (Entry e : entries) {
            String retryHex = retryOfEntry.getOrDefault(e.entryId(), Head.NONE);
            byte[] retry = HexFormat.of().parseHex(retryHex);
            byte[] request = HexFormat.of().parseHex(requestOf(e));
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("entry", e.entryId());
            int kind = Frame.KIND_ENTRY;
            if (remove.contains(e.entryId()) && mode == PurgeMode.ERASE) {
                continue;
            }
            if (remove.contains(e.entryId()) || e.marker()) {
                envelope.put("kind", "purged");
                kind = Frame.KIND_MARKER;
                request = ZERO.clone();
            } else {
                envelope.put("kind", e.kind());
                Map<String, Object> body = e.body();
                if (suspend.contains(e.entryId())) {
                    Map<String, Object> b = new LinkedHashMap<>(body);
                    if (mode == PurgeMode.ERASE) {
                        Object refs = b.get("refs");
                        if (refs instanceof List<?> list) {
                            b.put("refs", list.stream().filter(o -> !remove.contains(o)).toList());
                        }
                        // The original request identity committed to the erased reference: withdraw it, keep the key.
                        request = ZERO.clone();
                    }
                    b.put("suspended", "dependency-removed");
                    body = b;
                }
                envelope.put("body", body);
            }
            seq = mode == PurgeMode.ERASE ? seq + 1 : e.sequence();
            byte[] f = Frame.encode(kind, 0, seq, prev, retry, request, CanonicalJson.write(envelope));
            prev = Arrays.copyOfRange(f, f.length - Frame.HASH, f.length);
            frames.add(f);
        }
        int total = frames.stream().mapToInt(f -> f.length).sum();
        ByteBuffer out = ByteBuffer.allocate(total);
        frames.forEach(out::put);
        Files.write(tmp.resolve("journal.lnj"), out.array());
        force(tmp.resolve("journal.lnj"));
        Head newHead = seq == 0 ? Head.empty(next) : new Head(next, seq, HexFormat.of().formatHex(prev));
        Files.write(tmp.resolve("HEAD"), CanonicalJson.write(newHead.toCanonical()));
        force(tmp.resolve("HEAD"));
        Path receipt = generationDir(generation).resolve("MIGRATION-RECEIPT.json");
        if (Files.exists(receipt)) {
            Files.write(tmp.resolve("MIGRATION-RECEIPT.json"), rewriteReceipt(Files.readAllBytes(receipt), remove, mode));
            force(tmp.resolve("MIGRATION-RECEIPT.json"));
        }
        forceDir(tmp);
        Path fresh = generationDir(next);
        move(tmp, fresh);
        forceDir(dir);
        // Verify the new generation before activation.
        JournalStore check = new JournalStore(dir, limits, Faults.NONE, false);
        check.storeId = storeId;
        check.generation = next;
        check.scan(new ArrayList<>());
        if (check.readOnly != null || check.entries.size() != (int) seq) {
            deleteTree(fresh);
            Files.deleteIfExists(intentDir.resolve("intent.json"));
            return Outcome.refused(Status.CONFLICT, "the rebuilt generation failed verification; nothing changed");
        }
        faults.at(Faults.Point.AFTER_RECORD, -1);
        Map<String, Object> cur = new LinkedHashMap<>();
        cur.put("generation", next);
        atomicWrite(dir.resolve("CURRENT"), CanonicalJson.write(cur), dir);
        faults.at(Faults.Point.AFTER_HEAD_TEMP, -1);
        boolean clean = cleanup(next);
        load();
        int removedCount = remove.size();
        return clean ? Outcome.complete(new PurgeResult(mode, removedCount, suspend.size(), head, true))
                : new Outcome.Partial<>(new PurgeResult(mode, removedCount, suspend.size(), head, false), Status.UNKNOWN,
                List.of("cleanup of superseded data is incomplete; reopen the store to finish it"));
    }

    private String requestOf(Entry e) {
        String retryHex = retryOfEntry.get(e.entryId());
        if (retryHex == null) {
            return Head.NONE;
        }
        Located l = byRetry.get(retryHex);
        return l == null || l.marker() ? Head.NONE : l.request();
    }

    @SuppressWarnings("unchecked")
    private static byte[] rewriteReceipt(byte[] bytes, Set<String> removed, PurgeMode mode) {
        Map<String, Object> m = new LinkedHashMap<>(CanonicalJson.parseCanonicalObject(bytes));
        List<Object> mapping = new ArrayList<>();
        for (Object o : (List<Object>) m.getOrDefault("mapping", List.of())) {
            Map<String, Object> e = (Map<String, Object>) o;
            if (!removed.contains(e.get("entry"))) {
                mapping.add(e);
            }
        }
        m.put("mapping", mapping);
        if (mode == PurgeMode.ERASE) {
            m.remove("source");
            m.put("sourceRewritten", true);
        } else {
            m.put("sourcePurgedEntries", true);
        }
        return CanonicalJson.write(m);
    }

    private boolean cleanup(long keep) {
        boolean ok = true;
        try (Stream<Path> list = Files.list(dir)) {
            for (Path p : list.toList()) {
                String n = p.getFileName().toString();
                if (n.matches("g\\d{6}(\\.tmp)?") && !n.equals(String.format(java.util.Locale.ROOT, "g%06d", keep))) {
                    ok &= deleteTree(p);
                }
            }
        } catch (IOException e) {
            ok = false;
        }
        ok &= deleteTree(dir.resolve("quarantine"));
        if (ok) {
            try {
                Files.deleteIfExists(dir.resolve("purge").resolve("intent.json"));
            } catch (IOException e) {
                ok = false;
            }
        }
        return ok;
    }

    private void finishPurge(List<String> actions) throws IOException {
        Path intent = dir.resolve("purge").resolve("intent.json");
        if (!Files.exists(intent)) {
            return;
        }
        Map<String, Object> m = CanonicalJson.parseCanonicalObject(Files.readAllBytes(intent));
        long to = (Long) m.get("to");
        Map<String, Object> cur = CanonicalJson.parseCanonicalObject(Files.readAllBytes(dir.resolve("CURRENT")));
        if ((Long) cur.get("generation") == to) {
            boolean ok = cleanup(to);
            actions.add(ok ? "completed the cleanup of an interrupted purge" : "cleanup of an interrupted purge is still incomplete");
        } else {
            deleteTree(dir.resolve(String.format(java.util.Locale.ROOT, "g%06d.tmp", to)));
            deleteTree(generationDir(to));
            Files.deleteIfExists(intent);
            actions.add("abandoned an interrupted purge before activation; nothing was purged; run it again");
        }
    }

    static boolean deleteTree(Path p) {
        if (!Files.exists(p)) {
            return true;
        }
        try (Stream<Path> walk = Files.walk(p)) {
            for (Path x : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(x);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Every file the store manages, relative to its directory, sorted (for audits). */
    public List<Path> managedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile).map(dir::relativize).sorted().toList();
        }
    }

    /** The store's random identity (not derived from content). */
    public String storeId() {
        return storeId;
    }

    @Override
    public void close() {
        // No resources are held between operations.
    }
}
