package org.dynamisengine.literarynlp.bench;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.contract.CanonicalJson;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Entry;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.revision.Alignment;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Premise;
import org.dynamisengine.literarynlp.revision.RevisionHistory;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.ManifestItem;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceManifest;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * LIT-002 performance harness (06 step 6). The routine operation is a full scoped recomputation
 * against a cached immutable base: project the retrospective scope of the current source, analyse it
 * once, replay every journal record through the ledger (alignment through committed revisions), rank
 * evidence questions and serialize the results canonically. There is no fine-grained dependency index.
 *
 * <p>Modes, each writing one JSON report:
 * <ul>
 * <li>{@code cold words chapters seed out}: one observation in a fresh JVM (run it five times);</li>
 * <li>{@code warm words chapters seed observations out}: five unrecorded warm-ups, then observations that
 * alternate the base and a revision with one edit of each kind, each checked for canonical equality
 * per revision, plus
 * five warmed first-reading runs (every chapter boundary) reported separately;</li>
 * <li>{@code stress words chapters seed edits decisions out}: decisions appended one by one, then edits
 * committed one by one, recomputing after each.</li>
 * </ul>
 * Synthetic text only; the journal lives in a temporary directory that is deleted afterwards.
 */
public final class Lit002Benchmark {
    private static final String SCHEMA = "literarynlp.lit002-benchmark.v1";

    private Lit002Benchmark() {
    }

    /** Entry point; see the class comment. */
    public static void main(String[] args) throws IOException {
        String mode = args[0];
        int words = Integer.parseInt(args[1]);
        int chapters = Integer.parseInt(args[2]);
        long seed = Long.parseLong(args[3]);
        // LIT-002A options, given before the output path: --cast N (varied-cast control; 12 is the default
        // workload) and --no-first-reading (warm mode: skip the first reading at every boundary).
        List<String> rest = Arrays.asList(args).subList(4, args.length - 1);
        int castAt = rest.indexOf("--cast");
        cast = castAt < 0 ? 12 : Integer.parseInt(rest.get(castAt + 1));
        firstReading = !rest.contains("--no-first-reading");
        Map<String, Object> report = switch (mode) {
            case "cold" -> cold(words, chapters, seed);
            case "warm" -> warm(words, chapters, seed, Integer.parseInt(args[4]));
            case "stress" -> stress(words, chapters, seed, Integer.parseInt(args[4]), Integer.parseInt(args[5]));
            default -> throw new IllegalArgumentException("mode cold, warm or stress");
        };
        Path out = Path.of(args[args.length - 1]);
        Files.createDirectories(out.toAbsolutePath().getParent());
        Files.writeString(out, CanonicalJson.writeString(report) + "\n", StandardCharsets.UTF_8);
        System.out.println(CanonicalJson.writeString(summary(report)));
    }

    // ------------------------------------------------------------------------------------------ workload

    /** The source: one prose item per chapter, one paragraph per line. */
    public static Map<String, String> texts(Book book) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Chapter c : book.chapters()) {
            StringBuilder sb = new StringBuilder();
            for (Paragraph p : c.paragraphs()) {
                sb.append(p.text()).append('\n');
            }
            out.put(c.id(), sb.toString());
        }
        return out;
    }

    /** A source snapshot of one prose item per entry, in order. */
    public static SourceSnapshot snapshot(Map<String, String> texts) {
        List<ManifestItem> items = new ArrayList<>();
        Map<String, byte[]> bytes = new LinkedHashMap<>();
        long ordinal = 0;
        for (Map.Entry<String, String> e : texts.entrySet()) {
            byte[] b = e.getValue().getBytes(StandardCharsets.UTF_8);
            bytes.put(e.getKey(), b);
            items.add(ManifestItem.prose(e.getKey(), ++ordinal, TypedDigest.of(DigestDomain.ITEM_CONTENT, b)));
        }
        SourceManifest m = new SourceManifest("bench", "synthetic", "novel", "draft", "main", items);
        return SourceSnapshot.ofTexts(m, bytes);
    }

    /** Edit {@code i}: insertion, punctuation, deletion, move or negation, in a chapter chosen by {@code i}. */
    static Map<String, String> edit(Map<String, String> texts, int i) {
        Map<String, String> out = new LinkedHashMap<>(texts);
        List<String> keys = new ArrayList<>(texts.keySet());
        String key = keys.get((i * 7 + 3) % keys.size());
        String t = out.get(key);
        switch (i % 5) {
            case 0 -> out.put(key, "A gull cried over the water " + i + ".\n" + t);
            case 1 -> {
                int c = t.indexOf(',');
                out.put(key, c < 0 ? t + "Rain.\n" : t.substring(0, c) + ";" + t.substring(c + 1));
            }
            case 2 -> {
                int nl = t.indexOf('\n');
                out.put(key, nl < 0 || nl + 1 >= t.length() ? t : t.substring(nl + 1));
            }
            case 3 -> {
                int nl = t.indexOf('\n');
                String para = t.substring(0, nl + 1);
                String other = keys.get((keys.indexOf(key) + 1) % keys.size());
                out.put(key, t.substring(nl + 1));
                out.put(other, out.get(other) + para);
            }
            default -> {
                int w = t.indexOf(" was ");
                out.put(key, w < 0 ? t.replaceFirst("\\.", " not.") : t.substring(0, w) + " was not " + t.substring(w + 5));
            }
        }
        return out;
    }

    /** Appends {@code n} decisions anchored to dialogue openings spread across the work. */
    static void decide(JournalStore store, Map<String, TextItem> items, int n) throws IOException {
        List<String> keys = new ArrayList<>(items.keySet());
        int made = 0;
        for (int k = 0; made < n && k < n * 4; k++) {
            TextItem t = items.get(keys.get((k * 5) % keys.size()));
            String text = t.text();
            int at = text.indexOf('\u201C', (k * 997) % Math.max(1, text.length() - 1));
            if (at < 0) {
                at = text.indexOf('\u201C');
            }
            int end = at < 0 ? -1 : text.indexOf('\u201D', at);
            if (at < 0 || end < 0) {
                continue;
            }
            Alignment.Anchor a = Alignment.Anchor.of(t, t.spanOfUtf16(at, end + 1));
            Topic topic = new Topic("synthetic", "speaker", List.of("q-" + t.key() + "-" + at), "who speaks the line");
            Map<String, Object> body = Ledger.decision(topic, "CONFIRM", "speaker confirmed " + made, null,
                    List.of(new Premise(a, "the line is attributed as written", made % 4 == 3)), null, Map.of());
            store.append(new AppendRequest("bench-decision-" + made, store.head(), Ledger.DECISION, body), Cancellation.NONE);
            if (made % 3 == 0) {
                store.append(new AppendRequest("bench-close-" + made, store.head(), Ledger.CLOSE,
                        Ledger.topic(topic, Ledger.AUTHOR, "settled")), Cancellation.NONE);
            }
            made++;
        }
    }

    static Map<String, TextItem> items(Projection p) {
        Map<String, TextItem> m = new LinkedHashMap<>();
        for (Projection.Item i : p.items()) {
            m.put(i.text().key(), i.text());
        }
        return m;
    }

    // --------------------------------------------------------------------------------- routine operation

    /**
     * One routine recomputation. Returns timings (ms), counters and the canonical result digest.
     */
    static Map<String, Object> recompute(SourceSnapshot source, List<Entry> journal, RevisionHistory history) {
        long[] before = Alignment.counters();
        long alloc0 = allocated();
        double load = ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
        long t0 = System.nanoTime();
        Projection p = Projection.project(source, Scope.retrospective(source.manifest())).value();
        long t1 = System.nanoTime();
        Analysis a = new RulesAnalyzerProvider().analyze(p, 0).value();
        long t2 = System.nanoTime();
        Ledger.View view = Ledger.fold(journal, items(p), history, s -> true);
        long t3 = System.nanoTime();
        Interview.State st = Interview.state(a, List.of(Journal.of(p.items().size(), a)), Setting.EMPTY, DecisionLog.empty());
        List<Question> qs = Interview.questions(st, 0);
        long t4 = System.nanoTime();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("projection", p.digest().wire());
        result.put("analysis", FirstReadingRun.canonicalize(a.toJson()));
        // Entry IDs are store-specific (each store has a random identity); the journal sequence is
        // what equal histories share, so results compare across launches and stores.
        Map<String, Long> sequenceOf = new java.util.HashMap<>();
        for (Entry e : journal) {
            sequenceOf.put(e.entryId(), e.sequence());
        }
        List<Object> ds = new ArrayList<>();
        for (Ledger.DecisionState d : view.decisions()) {
            ds.add(List.of(sequenceOf.getOrDefault(d.entryId(), -1L), d.evidence().name(), d.authority().name(),
                    d.applicability().name(), d.discussion().name()));
        }
        result.put("decisions", ds);
        result.put("notices", (long) view.notices().size());
        result.put("questions", qs.stream().map(q -> (Object) q.id()).toList());
        byte[] bytes = CanonicalJson.write(result, CanonicalJson.Limits.OUTPUT);
        TypedDigest digest = TypedDigest.of(DigestDomain.RUN_RESULT, bytes);
        long t5 = System.nanoTime();
        long alloc1 = allocated();
        long[] after = Alignment.counters();
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("totalMs", ms(t5 - t0));
        o.put("projectMs", ms(t1 - t0));
        o.put("analysisMs", ms(t2 - t1));
        o.put("ledgerReplayMs", ms(t3 - t2));
        o.put("questionsMs", ms(t4 - t3));
        o.put("serializeMs", ms(t5 - t4));
        o.put("analysisCalls", 1L);
        o.put("recordsReplayed", (long) journal.size());
        o.put("decisions", (long) view.decisions().size());
        o.put("alignments", after[0] - before[0]);
        o.put("diffTokens", after[1] - before[1]);
        o.put("serializedBytes", (long) bytes.length);
        o.put("allocatedMiB", alloc0 < 0 ? -1L : (alloc1 - alloc0) >> 20);
        o.put("heapUsedMiB", (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
        o.put("loadAverageX100", Math.round(load * 100));
        o.put("questions", (long) qs.size());
        o.put("notices", (long) view.notices().size());
        o.put("result", digest.wire());
        return o;
    }

    // ------------------------------------------------------------------------------------------- modes

    private record Setup(Map<String, String> texts, SourceSnapshot source, JournalStore store, Path dir,
                         RevisionHistory history, long words) {
    }

    /** Cast size of the synthetic novel (12: the LIT-002 workload). */
    static int cast = 12;
    /** Whether warm mode also measures the first reading at every boundary. */
    static boolean firstReading = true;

    private static Setup setup(int words, int chapters, long seed, int decisions) throws IOException {
        Book book = SyntheticNovel.generate(seed, words, chapters, cast);
        Map<String, String> texts = texts(book);
        SourceSnapshot source = snapshot(texts);
        Path dir = Files.createTempDirectory("literarynlp-bench-");
        // Removed on normal completion by cleanup(); the hook also removes it when a run fails.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                cleanup(dir);
            } catch (IOException | java.io.UncheckedIOException ignored) {
                // already removed
            }
        }));
        JournalStore store = JournalStore.open(dir.resolve("journal")).value();
        RevisionHistory history = new RevisionHistory();
        Projection p = Projection.project(source, Scope.retrospective(source.manifest())).value();
        history.commit(items(p));
        decide(store, items(p), decisions);
        return new Setup(texts, source, store, dir, history, SyntheticNovel.wordCount(book));
    }

    private static void cleanup(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        }
    }

    private static Map<String, Object> header(String mode, long words, int chapters, long seed) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", SCHEMA);
        r.put("mode", mode);
        r.put("words", words);
        r.put("chapters", (long) chapters);
        r.put("seed", seed);
        r.put("cast", (long) cast);
        r.put("environment", environment());
        return r;
    }

    static Map<String, Object> cold(int words, int chapters, long seed) throws IOException {
        Setup s = setup(words, chapters, seed, 20);
        resetPeaks();
        Map<String, Object> r = header("cold", s.words(), chapters, seed);
        r.put("observation", recompute(s.source(), s.store().entries(), s.history()));
        r.put("peakHeapMiB", peakHeapMiB());
        cleanup(s.dir());
        return r;
    }

    static Map<String, Object> warm(int words, int chapters, long seed, int observations) throws IOException {
        Setup s = setup(words, chapters, seed, 20);
        Map<String, String> edited = s.texts();
        for (int i = 0; i < 5; i++) {
            edited = edit(edited, i); // one edit of each kind; edit 1 touches an anchored chapter
        }
        SourceSnapshot editedSource = snapshot(edited);
        RevisionHistory history = s.history();
        history.commit(items(Projection.project(editedSource, Scope.retrospective(editedSource.manifest())).value()));
        List<Entry> journal = s.store().entries();
        for (int i = 0; i < 5; i++) {
            recompute(i % 2 == 0 ? s.source() : editedSource, journal, history);
        }
        resetPeaks();
        List<Object> obs = new ArrayList<>();
        Map<String, String> digests = new LinkedHashMap<>();
        boolean equal = true;
        for (int i = 0; i < observations; i++) {
            String which = i % 2 == 0 ? "base" : "edited";
            Map<String, Object> o = recompute(i % 2 == 0 ? s.source() : editedSource, journal, history);
            o.put("revision", which);
            String prior = digests.putIfAbsent(which, (String) o.get("result"));
            equal &= prior == null || prior.equals(o.get("result"));
            obs.add(o);
        }
        Map<String, Object> r = header("warm", s.words(), chapters, seed);
        r.put("observations", obs);
        r.put("totalMs", stats(obs, "totalMs"));
        r.put("editedTotalMs", stats(obs.stream().filter(o -> "edited".equals(((Map<?, ?>) o).get("revision"))).toList(),
                "totalMs"));
        r.put("questionsMs", stats(obs, "questionsMs"));
        r.put("analysisMs", stats(obs, "analysisMs"));
        r.put("ledgerReplayMs", stats(obs, "ledgerReplayMs"));
        r.put("serializeMs", stats(obs, "serializeMs"));
        r.put("canonicalResultsEqual", equal);
        r.put("distinctResults", (long) digests.size());
        r.put("peakHeapMiB", peakHeapMiB());

        List<Object> fr = new ArrayList<>();
        Workspace w = Workspace.of(s.source());
        for (int i = 0; i < (firstReading ? 6 : 0); i++) {
            long t0 = System.nanoTime();
            FirstReadingRun.Result res = FirstReadingRun.run(w, Scope.firstReading(s.source().manifest(),
                    s.source().manifest().items().getLast().key()), ProviderPlan.core(),
                    List.of(new RulesAnalyzerProvider()), 1, new ScopedCache()).value();
            long t1 = System.nanoTime();
            if (i > 0) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("totalMs", ms(t1 - t0));
                o.put("analysisCalls", (long) res.journals().size());
                fr.add(o);
            }
        }
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("observations", fr);
        first.put("totalMs", stats(fr, "totalMs"));
        r.put("firstReadingEveryBoundary", first);
        cleanup(s.dir());
        return r;
    }

    static Map<String, Object> stress(int words, int chapters, long seed, int edits, int decisions) throws IOException {
        Setup s = setup(words, chapters, seed, 0);
        Projection p0 = Projection.project(s.source(), Scope.retrospective(s.source().manifest())).value();
        List<Object> decisionObs = new ArrayList<>();
        Map<String, Object> first = recompute(s.source(), s.store().entries(), s.history());
        resetPeaks();
        for (int d = 0; d < decisions; d++) {
            long t0 = System.nanoTime();
            List<Entry> before = s.store().entries();
            JournalStore store = s.store();
            decideOne(store, items(p0), d, before.size());
            long t1 = System.nanoTime();
            Map<String, Object> o = recompute(s.source(), store.entries(), s.history());
            o.put("appendMs", ms(t1 - t0));
            decisionObs.add(o);
        }
        List<Object> editObs = new ArrayList<>();
        Map<String, String> texts = s.texts();
        for (int e = 0; e < edits; e++) {
            texts = edit(texts, e);
            SourceSnapshot src = snapshot(texts);
            s.history().commit(items(Projection.project(src, Scope.retrospective(src.manifest())).value()));
            Map<String, Object> o = recompute(src, s.store().entries(), s.history());
            o.put("edit", (long) e);
            o.put("editKind", List.of("insertion", "punctuation", "deletion", "move", "negation").get(e % 5));
            editObs.add(o);
        }
        Map<String, Object> r = header("stress", s.words(), chapters, seed);
        r.put("firstObservation", first);
        r.put("decisionScenarios", decisionObs);
        r.put("decisionTotalMs", stats(decisionObs, "totalMs"));
        r.put("edits", editObs);
        r.put("editTotalMs", stats(editObs, "totalMs"));
        r.put("editQuestionsMs", stats(editObs, "questionsMs"));
        r.put("decisionQuestionsMs", stats(decisionObs, "questionsMs"));
        r.put("editLedgerReplayMs", stats(editObs, "ledgerReplayMs"));
        r.put("peakHeapMiB", peakHeapMiB());
        cleanup(s.dir());
        return r;
    }

    private static void decideOne(JournalStore store, Map<String, TextItem> items, int d, int seen) throws IOException {
        int before = store.entries().size();
        decideFrom(store, items, d);
        if (store.entries().size() == before) {
            throw new IllegalStateException("no dialogue found for decision " + d + " after " + seen + " records");
        }
    }

    private static void decideFrom(JournalStore store, Map<String, TextItem> items, int d) throws IOException {
        List<String> keys = new ArrayList<>(items.keySet());
        TextItem t = items.get(keys.get((d * 5) % keys.size()));
        String text = t.text();
        int at = text.indexOf('\u201C', (d * 997) % Math.max(1, text.length() - 1));
        if (at < 0) {
            at = text.indexOf('\u201C');
        }
        int end = text.indexOf('\u201D', at);
        Alignment.Anchor a = Alignment.Anchor.of(t, t.spanOfUtf16(at, end + 1));
        Topic topic = new Topic("synthetic", "speaker", List.of("q-" + t.key() + "-" + at), "who speaks the line");
        store.append(new AppendRequest("bench-decision-" + d, store.head(), Ledger.DECISION, Ledger.decision(topic, "CONFIRM",
                "speaker confirmed " + d, null, List.of(new Premise(a, "attributed as written", d % 4 == 3)), null, Map.of())),
                Cancellation.NONE);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private static long ms(long nanos) {
        return Math.round(nanos / 1e6);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> stats(List<Object> obs, String field) {
        long[] v = obs.stream().mapToLong(o -> (Long) ((Map<String, Object>) o).get(field)).sorted().toArray();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("n", (long) v.length);
        if (v.length == 0) {
            return m;
        }
        m.put("min", v[0]);
        m.put("median", v.length % 2 == 1 ? v[v.length / 2] : (v[v.length / 2 - 1] + v[v.length / 2]) / 2);
        m.put("p95", v[Math.min(v.length - 1, (int) Math.ceil(0.95 * v.length) - 1)]);
        m.put("max", v[v.length - 1]);
        return m;
    }

    private static long allocated() {
        try {
            Class<?> c = Class.forName("com.sun.management.ThreadMXBean");
            Object bean = ManagementFactory.getThreadMXBean();
            if (!c.isInstance(bean)) {
                return -1;
            }
            Method m = c.getMethod("getCurrentThreadAllocatedBytes");
            return (Long) m.invoke(bean);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    private static void resetPeaks() {
        ManagementFactory.getMemoryPoolMXBeans().forEach(MemoryPoolMXBean::resetPeakUsage);
    }

    private static long peakHeapMiB() {
        long sum = 0;
        for (MemoryPoolMXBean b : ManagementFactory.getMemoryPoolMXBeans()) {
            if (b.getType() == MemoryType.HEAP && b.getPeakUsage() != null) {
                sum += b.getPeakUsage().getUsed();
            }
        }
        return sum >> 20;
    }

    private static Map<String, Object> environment() {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("java", System.getProperty("java.runtime.version"));
        e.put("vm", System.getProperty("java.vm.name"));
        e.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        e.put("processors", (long) Runtime.getRuntime().availableProcessors());
        e.put("maxHeapMiB", Runtime.getRuntime().maxMemory() >> 20);
        e.put("gc", String.join(",", ManagementFactory.getGarbageCollectorMXBeans().stream().map(b -> b.getName()).toList()));
        e.put("inputArguments", String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(a -> a.startsWith("-X") && !a.contains("/")).toList()));
        return e;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> summary(Map<String, Object> r) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("mode", r.get("mode"));
        s.put("words", r.get("words"));
        for (String k : List.of("observation", "totalMs", "editedTotalMs", "questionsMs", "analysisMs", "ledgerReplayMs",
                "canonicalResultsEqual",
                "decisionTotalMs", "editTotalMs", "editLedgerReplayMs", "peakHeapMiB", "firstReadingEveryBoundary")) {
            if (r.containsKey(k)) {
                Object v = r.get(k);
                if (v instanceof Map<?, ?> m && m.containsKey("observations")) {
                    v = ((Map<String, Object>) m).get("totalMs");
                }
                if (v instanceof Map<?, ?> m && m.containsKey("result")) {
                    Map<String, Object> o = new LinkedHashMap<>((Map<String, Object>) m);
                    o.keySet().retainAll(Arrays.asList("totalMs", "analysisMs", "ledgerReplayMs", "allocatedMiB", "result"));
                    v = o;
                }
                s.put(k, v);
            }
        }
        return s;
    }
}
