package org.dynamisengine.literarynlp.journal;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.json.Json;

/**
 * Reversible migration of a released 0.1.0 JSONL decision log into a separate v2 store with a receipt.
 * The v1 file is only ever read. Each line becomes one {@code decision.v1} entry whose body keeps the
 * exact line text, so {@link #reverse} reproduces the original bytes. Retry keys are derived from the
 * source digest and line number, so an interrupted migration resumes without duplicates; the receipt
 * is written last and its presence marks completion.
 */
public final class V1Migration {
    /** Receipt schema. */
    public static final String RECEIPT_SCHEMA = "literarynlp.migration-receipt.v1";
    /** Entry kind of a migrated line. */
    public static final String KIND = "decision.v1";
    /** Receipt file name inside the active generation. */
    public static final String RECEIPT = "MIGRATION-RECEIPT.json";

    /** What to do with an incomplete last line. */
    public enum TornTail {
        /** Refuse the migration and report the offset. */
        REFUSE,
        /** Migrate complete lines; keep the torn bytes privately in the new store's quarantine. */
        QUARANTINE
    }

    /**
     * Migration receipt.
     *
     * @param source       typed digest of the v1 bytes
     * @param sourceBytes  their length
     * @param lines        number of decisions migrated
     * @param tornTailBytes bytes of an incomplete last line kept in quarantine (0 if none)
     * @param mapping      v1 decision ID and line to v2 entry ID
     */
    public record Receipt(String source, long sourceBytes, int lines, long tornTailBytes, List<Map<String, Object>> mapping) {
        /** Copies. */
        public Receipt {
            mapping = List.copyOf(mapping);
        }
    }

    private V1Migration() {
    }

    /** Migrates {@code v1Log} into a new or partially migrated store at {@code storeDir}. */
    public static Outcome<Receipt> migrate(Path v1Log, Path storeDir, TornTail torn) throws IOException {
        return migrate(v1Log, storeDir, torn, Faults.NONE);
    }

    static Outcome<Receipt> migrate(Path v1Log, Path storeDir, TornTail torn, Faults faults) throws IOException {
        byte[] bytes = Files.readAllBytes(v1Log);
        TypedDigest source = TypedDigest.of(DigestDomain.MIGRATION_SOURCE, bytes);
        List<int[]> lines = lines(bytes);
        long tornBytes = 0;
        if (!lines.isEmpty()) {
            int[] last = lines.getLast();
            boolean terminated = last[1] < bytes.length || bytes.length == 0;
            if (!terminated && !parses(bytes, last)) {
                if (torn == TornTail.REFUSE) {
                    return Outcome.refused(Status.INVALID_INPUT, "the v1 log ends with an incomplete line at byte "
                            + last[0] + "; migrate with QUARANTINE to keep it privately, or repair the log first");
                }
                tornBytes = bytes.length - last[0];
                lines = lines.subList(0, lines.size() - 1);
            }
        }
        List<Decision> decisions = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (int[] l : lines) {
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(java.nio.ByteBuffer.wrap(bytes, l[0], l[1] - l[0])).toString();
            } catch (CharacterCodingException e) {
                return Outcome.refused(Status.INVALID_INPUT, "malformed UTF-8 in the line at byte " + l[0]);
            }
            texts.add(text);
            String body = text.endsWith("\r\n") ? text.substring(0, text.length() - 2)
                    : text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
            if (body.isBlank()) {
                decisions.add(null);
                continue;
            }
            try {
                decisions.add(Decision.fromJson(Json.parseObject(body)));
            } catch (RuntimeException e) {
                return Outcome.refused(Status.INVALID_INPUT, "the line at byte " + l[0] + " is not a v1 decision");
            }
        }
        try {
            DecisionLog.of(decisions.stream().filter(d -> d != null).toList());
        } catch (IllegalArgumentException e) {
            return Outcome.refused(Status.INVALID_INPUT, "the v1 log is out of sequence: " + e.getMessage());
        }
        Outcome<JournalStore> opened = JournalStore.open(storeDir, JournalStore.Limits.DEFAULT, faults, true);
        if (!(opened instanceof Outcome.Complete<JournalStore> c)) {
            return Outcome.refused(Status.CONFLICT, "the target store cannot be opened for writing");
        }
        JournalStore store = c.result();
        Path receiptFile = store.directory().resolve(String.format(java.util.Locale.ROOT, "g%06d", store.head().generation())).resolve(RECEIPT);
        if (c.result().readOnly()) {
            return Outcome.refused(Status.CONFLICT, "the target store is read-only: " + c.result().recovery().readOnlyReason());
        }
        if (Files.exists(receiptFile)) {
            Receipt existing = readReceipt(receiptFile);
            if (existing.source().equals(source.wire())) {
                return Outcome.complete(existing);
            }
            return Outcome.refused(Status.CONFLICT, "the target store already holds a different migration");
        }
        for (Entry e : store.entries()) {
            if (!KIND.equals(e.kind()) && !e.marker()) {
                return Outcome.refused(Status.CONFLICT, "the target store already holds other entries; migrate into an empty store");
            }
        }
        List<Map<String, Object>> mapping = new ArrayList<>();
        Map<String, String> entryOfV1 = new LinkedHashMap<>();
        for (int i = 0; i < texts.size(); i++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("line", (long) (i + 1));
            body.put("text", texts.get(i));
            Decision d = decisions.get(i);
            if (d != null) {
                body.put("v1Id", d.id());
                body.put("seq", (long) d.seq());
                body.put("type", d.type().name());
                if (d.revokes() != null) {
                    body.put("revokes", d.revokes());
                    String target = entryOfV1.get(d.revokes());
                    if (target != null) {
                        // A revocation depends on what it revokes: purge previews and cascades see it.
                        body.put("refs", List.of(target));
                    }
                }
            }
            String key = "v1m:" + source.prefix(24) + ":" + (i + 1);
            Outcome<Commit> r = store.append(new AppendRequest(key, store.head(), KIND, body), Cancellation.NONE);
            if (!(r instanceof Outcome.Complete<Commit> done)) {
                return Outcome.refused(((Outcome.Refused<Commit>) r).status(), "migration interrupted at line " + (i + 1)
                        + ": " + ((Outcome.Refused<Commit>) r).reason() + "; run the migration again to resume");
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("line", (long) (i + 1));
            if (d != null) {
                m.put("v1Id", d.id());
                entryOfV1.put(d.id(), done.result().receipt().entryId());
            }
            m.put("entry", done.result().receipt().entryId());
            mapping.add(m);
        }
        if (tornBytes > 0) {
            Path q = store.directory().resolve("quarantine");
            Files.createDirectories(q);
            Path f = q.resolve("v1-torn-tail.bin");
            Files.deleteIfExists(f);
            Files.write(f, java.util.Arrays.copyOfRange(bytes, bytes.length - (int) tornBytes, bytes.length),
                    StandardOpenOption.CREATE_NEW);
            try {
                Files.setPosixFilePermissions(f, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException e) {
                // Non-POSIX file system.
            }
        }
        Receipt receipt = new Receipt(source.wire(), bytes.length, texts.size(), tornBytes, mapping);
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("schema", RECEIPT_SCHEMA);
        doc.put("source", receipt.source());
        doc.put("sourceBytes", receipt.sourceBytes());
        doc.put("lines", (long) receipt.lines());
        doc.put("tornTailBytes", receipt.tornTailBytes());
        doc.put("mapping", new ArrayList<Object>(mapping));
        doc.put("head", store.head().toCanonical());
        JournalStore.atomicWrite(receiptFile, CanonicalJson.write(doc), receiptFile.getParent());
        return Outcome.complete(receipt);
    }

    @SuppressWarnings("unchecked")
    static Receipt readReceipt(Path file) throws IOException {
        Map<String, Object> m = CanonicalJson.parseCanonicalObject(Files.readAllBytes(file));
        if (!RECEIPT_SCHEMA.equals(m.get("schema"))) {
            throw new IOException("unsupported migration receipt");
        }
        return new Receipt((String) m.getOrDefault("source", ""), (Long) m.getOrDefault("sourceBytes", 0L),
                ((Long) m.get("lines")).intValue(), (Long) m.getOrDefault("tornTailBytes", 0L),
                (List<Map<String, Object>>) (List<?>) m.get("mapping"));
    }

    /**
     * Writes the store's {@code decision.v1} entries back as a v1 JSONL log at a new path (never
     * overwriting). Partial when the store holds entries v1 cannot express, or purge markers.
     */
    public static Outcome<TypedDigest> reverse(Path storeDir, Path v1Out) throws IOException {
        Outcome<JournalStore> opened = JournalStore.inspect(storeDir);
        if (!(opened instanceof Outcome.Complete<JournalStore> c)) {
            return Outcome.refused(Status.NO_MATCH, "not a readable journal store");
        }
        StringBuilder out = new StringBuilder();
        List<String> missing = new ArrayList<>();
        for (Entry e : c.result().entries()) {
            if (e.marker()) {
                missing.add("entry " + e.entryId() + " was purged");
            } else if (KIND.equals(e.kind())) {
                out.append((String) e.body().get("text"));
            } else {
                missing.add("entry " + e.entryId() + " (" + e.kind() + ") has no v1 form");
            }
        }
        byte[] bytes = out.toString().getBytes(StandardCharsets.UTF_8);
        try {
            List<Decision> ds = new ArrayList<>();
            for (int[] l : lines(bytes)) {
                String t = new String(bytes, l[0], l[1] - l[0], StandardCharsets.UTF_8);
                if (!t.isBlank()) {
                    ds.add(Decision.fromJson(Json.parseObject(t.strip())));
                }
            }
            DecisionLog.of(ds);
        } catch (RuntimeException e) {
            missing.add("the retained decisions are not a valid v1 log (" + e.getMessage() + "); v1 readers will refuse it");
        }
        Files.write(v1Out, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        TypedDigest d = TypedDigest.of(DigestDomain.MIGRATION_SOURCE, bytes);
        return missing.isEmpty() ? Outcome.complete(d) : new Outcome.Partial<>(d, Status.UNKNOWN, missing);
    }

    /** Line ranges [start, end) including their terminators. */
    static List<int[]> lines(byte[] b) {
        List<int[]> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < b.length; i++) {
            if (b[i] == '\n') {
                out.add(new int[] {start, i + 1});
                start = i + 1;
            }
        }
        if (start < b.length) {
            out.add(new int[] {start, b.length});
        }
        return out;
    }

    private static boolean parses(byte[] b, int[] l) {
        try {
            String text = new String(b, l[0], l[1] - l[0], StandardCharsets.UTF_8);
            if (text.isBlank()) {
                return true;
            }
            Decision.fromJson(Json.parseObject(text));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
