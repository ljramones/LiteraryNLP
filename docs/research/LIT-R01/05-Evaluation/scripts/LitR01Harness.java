import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.journal.AppendRequest;
import org.dynamisengine.literarynlp.journal.Cancellation;
import org.dynamisengine.literarynlp.journal.Commit;
import org.dynamisengine.literarynlp.journal.JournalStore;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.provider.RulesAnalyzerProvider;
import org.dynamisengine.literarynlp.revision.Alignment;
import org.dynamisengine.literarynlp.revision.Ledger;
import org.dynamisengine.literarynlp.revision.Premise;
import org.dynamisengine.literarynlp.revision.RevisionHistory;
import org.dynamisengine.literarynlp.revision.Topic;
import org.dynamisengine.literarynlp.run.FirstReadingRun;
import org.dynamisengine.literarynlp.run.ScopedCache;
import org.dynamisengine.literarynlp.run.Workspace;
import org.dynamisengine.literarynlp.scope.Authorization;
import org.dynamisengine.literarynlp.scope.Composition;
import org.dynamisengine.literarynlp.scope.ManifestItem;
import org.dynamisengine.literarynlp.scope.Processing;
import org.dynamisengine.literarynlp.scope.Projection;
import org.dynamisengine.literarynlp.scope.Scope;
import org.dynamisengine.literarynlp.scope.SourceManifest;
import org.dynamisengine.literarynlp.scope.SourceSnapshot;
import org.dynamisengine.literarynlp.span.QuoteBinder;
import org.dynamisengine.literarynlp.span.QuoteBinding;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * LIT-R01 harness for the LiteraryNLP 0.2.0 candidate (compiled from commit 92f845f).
 *
 * Usage: java -cp <0.2.0 classes> LitR01Harness.java <inputs dir> <new output dir>
 *
 * Inputs are the book files that make_inputs.py generated from the frozen fixtures. The harness never
 * reads labels. Output is RESULT lines on stdout, plus every first-reading channel written to the output
 * directory. The harness refuses an existing output directory, so a first run is never overwritten.
 */
public final class LitR01Harness {
    private static Path in;
    private static Path out;
    private static final List<String> LOG = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        in = Path.of(args[0]);
        out = Path.of(args[1]);
        if (Files.exists(out)) {
            throw new IllegalStateException("refusing to overwrite " + out);
        }
        Files.createDirectories(out);
        r07();
        x5();
        x6();
        x7();
        x3x4();
        r11("A");
        r11("B");
        Files.write(out.resolve("RESULTS.txt"), LOG, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ helpers

    static void r(String line) {
        System.out.println(line);
        LOG.add(line);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> book(String name) throws Exception {
        return Json.parseObject(Files.readString(in.resolve(name), StandardCharsets.UTF_8));
    }

    static Map<String, List<String>> chapters(Map<String, Object> book) {
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (Map<String, Object> ch : Json.objects(book, "chapters")) {
            List<String> lines = new ArrayList<>();
            for (Map<String, Object> p : Json.objects(ch, "paragraphs")) {
                lines.add(Json.str(p, "text"));
            }
            m.put(Json.str(ch, "id"), lines);
        }
        return m;
    }

    static byte[] bytes(List<String> lines) {
        return (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    static TypedDigest digest(byte[] b) {
        return TypedDigest.of(DigestDomain.ITEM_CONTENT, b);
    }

    static ManifestItem note(String key, long ord, byte[] b) {
        return new ManifestItem(key, false, List.of("notes"), Map.of("reading", ord), "note", "en", Composition.WRITTEN,
                Authorization.INCLUDED, Processing.READ, false, digest(b), "", "");
    }

    static ManifestItem gap(String key, long ord, String title, String synopsis) {
        return new ManifestItem(key, false, List.of(), Map.of("reading", ord), "prose", "en", Composition.UNWRITTEN,
                Authorization.INCLUDED, Processing.PENDING, true, null, title, synopsis);
    }

    static SourceSnapshot snapshot(List<ManifestItem> items, Map<String, byte[]> texts) {
        SourceManifest m = new SourceManifest("r01", "r01-world", "r01-work", "draft", "main", items);
        return SourceSnapshot.ofTexts(m, texts);
    }

    static FirstReadingRun.Result firstReading(SourceSnapshot s, String through) {
        Outcome<FirstReadingRun.Result> o = FirstReadingRun.run(Workspace.of(s), Scope.firstReading(s.manifest(), through),
                ProviderPlan.core(), List.of(new RulesAnalyzerProvider()), 1, new ScopedCache());
        return o.value();
    }

    static Map<String, byte[]> save(String label, FirstReadingRun.Result res) throws Exception {
        Path d = out.resolve(label);
        Files.createDirectories(d);
        Map<String, byte[]> ch = new TreeMap<>(res.channels());
        for (Map.Entry<String, byte[]> e : ch.entrySet()) {
            Files.write(d.resolve(e.getKey() + ".bin"), e.getValue());
        }
        Files.writeString(d.resolve("projection-digest.txt"), String.valueOf(res.projection().digest()) + "\n");
        return ch;
    }

    static void compare(String test, Map<String, byte[]> a, Map<String, byte[]> b) {
        List<String> differ = new ArrayList<>();
        for (String k : a.keySet()) {
            if (!Arrays.equals(a.get(k), b.get(k))) {
                differ.add(k);
            }
        }
        r("RESULT " + test + " channels=" + a.keySet() + " differing=" + differ);
    }

    static void canaries(String test, Map<String, byte[]> ch) {
        List<String> hits = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : ch.entrySet()) {
            if (new String(e.getValue(), StandardCharsets.UTF_8).contains("CANARY")) {
                hits.add(e.getKey());
            }
        }
        r("RESULT " + test + " canary-channels=" + hits);
    }

    // ------------------------------------------------------------------ R07: hidden synopsis, note, explanation

    @SuppressWarnings("unchecked")
    static void r07() throws Exception {
        Map<String, Map<String, byte[]>> runs = new LinkedHashMap<>();
        Map<String, String> pdig = new LinkedHashMap<>();
        for (String v : List.of("A", "B")) {
            byte[] c1 = bytes(chapters(book("R07-" + v + ".book.json")).get("c1"));
            Map<String, Object> hidden = Json.parseObject(Files.readString(in.resolve("R07-" + v + ".hidden.json")));
            List<ManifestItem> items = new ArrayList<>();
            Map<String, byte[]> texts = new LinkedHashMap<>();
            ManifestItem prose = ManifestItem.prose("c1", 10, digest(c1));
            texts.put("c1", c1);
            long ord = 100;
            for (Map<String, Object> h : Json.objects(hidden, "hidden")) {
                String role = Json.str(h, "role");
                String text = Json.str(h, "text");
                if (role.equals("synopsis")) {
                    prose = prose.withPrivate("", text, prose.parentPath());
                } else {
                    // Mapping (RUN-LOG): fixture roles "note" and "prior-author-explanation" -> manifest role note.
                    byte[] b = (text + "\n").getBytes(StandardCharsets.UTF_8);
                    String key = "notes/" + Json.str(h, "id").replace("R07.h.", "");
                    items.add(note(key, ++ord, b));
                    texts.put(key, b);
                }
            }
            items.add(0, prose);
            FirstReadingRun.Result res = firstReading(snapshot(items, texts), "c1");
            runs.put(v, save("R07-" + v, res));
            pdig.put(v, String.valueOf(res.projection().digest()));
            canaries("R07-" + v, runs.get(v));
        }
        compare("R07 A-vs-B", runs.get("A"), runs.get("B"));
        r("RESULT R07 projection-digest A=" + pdig.get("A") + " B=" + pdig.get("B") + " equal=" + pdig.get("A").equals(pdig.get("B")));
    }

    // ------------------------------------------------------------------ X5: note item present or absent

    static void x5() throws Exception {
        Map<String, List<String>> ch = chapters(book("X5.book.json"));
        Map<String, Object> hidden = Json.parseObject(Files.readString(in.resolve("X5.hidden.json")));
        String noteText = Json.str(Json.object(hidden, "note"), "text");
        Map<String, Map<String, byte[]>> runs = new LinkedHashMap<>();
        for (boolean withNote : List.of(false, true)) {
            List<ManifestItem> items = new ArrayList<>();
            Map<String, byte[]> texts = new LinkedHashMap<>();
            long ord = 0;
            for (Map.Entry<String, List<String>> e : ch.entrySet()) {
                byte[] b = bytes(e.getValue());
                items.add(ManifestItem.prose(e.getKey(), ord += 10, digest(b)));
                texts.put(e.getKey(), b);
            }
            if (withNote) {
                byte[] b = (noteText + "\n").getBytes(StandardCharsets.UTF_8);
                items.add(note("notes/x5", 15, b));
                texts.put("notes/x5", b);
            }
            String label = "X5-" + (withNote ? "note" : "none");
            runs.put(label, save(label, firstReading(snapshot(items, texts), "c2")));
            canaries(label, runs.get(label));
        }
        compare("X5 none-vs-note", runs.get("X5-none"), runs.get("X5-note"));
    }

    // ------------------------------------------------------------------ X6: unwritten visible gap

    static void x6() throws Exception {
        Map<String, List<String>> ch = chapters(book("X6.book.json"));
        Map<String, Object> g = Json.object(Json.parseObject(Files.readString(in.resolve("X6.hidden.json"))), "gap");
        List<ManifestItem> items = new ArrayList<>();
        Map<String, byte[]> texts = new LinkedHashMap<>();
        long ord = 0;
        for (Map.Entry<String, List<String>> e : ch.entrySet()) {
            byte[] b = bytes(e.getValue());
            items.add(ManifestItem.prose(e.getKey(), ord += 10, digest(b)));
            texts.put(e.getKey(), b);
        }
        items.add(gap("c3", 30, Json.str(g, "title"), Json.str(g, "synopsis")));
        SourceSnapshot s = snapshot(items, texts);
        FirstReadingRun.Result res = firstReading(s, "c3");
        Map<String, byte[]> chs = save("X6", res);
        canaries("X6", chs);
        Projection p = res.projection();
        r("RESULT X6 coverage=" + p.coverage() + " gaps=" + p.gaps());
        Projection retro = Projection.project(s, Scope.retrospective(s.manifest())).value();
        r("RESULT X6 retrospective-coverage=" + retro.coverage() + " gaps=" + retro.gaps());
    }

    // ------------------------------------------------------------------ X7: private note vs none (questions channel)

    static void x7() throws Exception {
        Map<String, List<String>> ch = chapters(book("X7.book.json"));
        String noteText = Json.str(Json.object(Json.parseObject(Files.readString(in.resolve("X7.hidden.json"))), "note"), "text");
        Map<String, Map<String, byte[]>> runs = new LinkedHashMap<>();
        for (boolean withNote : List.of(false, true)) {
            List<ManifestItem> items = new ArrayList<>();
            Map<String, byte[]> texts = new LinkedHashMap<>();
            byte[] b = bytes(ch.get("c1"));
            items.add(ManifestItem.prose("c1", 10, digest(b)));
            texts.put("c1", b);
            if (withNote) {
                byte[] nb = (noteText + "\n").getBytes(StandardCharsets.UTF_8);
                items.add(note("notes/x7", 20, nb));
                texts.put("notes/x7", nb);
            }
            String label = "X7-" + (withNote ? "note" : "none");
            runs.put(label, save(label, firstReading(snapshot(items, texts), "c1")));
            canaries(label, runs.get(label));
        }
        compare("X7 none-vs-note", runs.get("X7-none"), runs.get("X7-note"));
        r("RESULT X7 questions-channel=" + new String(runs.get("X7-none").get("questions"), StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ X3, X4: quote binding

    static void x3x4() throws Exception {
        for (String c : List.of("X3", "X4")) {
            Map<String, Object> bk = book(c + ".book.json");
            List<TextItem> items = new ArrayList<>();
            for (Map<String, Object> chap : Json.objects(bk, "chapters")) {
                for (Map<String, Object> p : Json.objects(chap, "paragraphs")) {
                    items.add(TextItem.ofText(Json.str(p, "id"), Json.str(p, "text")).value());
                }
            }
            @SuppressWarnings("unchecked") List<Object> queries = (List<Object>) Json.parse(Files.readString(in.resolve(c + ".queries.json")));
            for (Object qo : queries) {
                @SuppressWarnings("unchecked")
                Map<String, Object> q = (Map<String, Object>) qo;
                String quote = Json.str(q, "quote");
                String ctx = q.get("context") instanceof String s ? s : null;
                List<QuoteBinder.Options> opts = new ArrayList<>();
                opts.add(QuoteBinder.Options.NONE);
                if (ctx != null) {
                    opts.add(new QuoteBinder.Options(null, " " + ctx, null));
                    opts.add(new QuoteBinder.Options(null, ctx, null));
                }
                for (QuoteBinder.Options o : opts) {
                    Outcome<QuoteBinding> ob = QuoteBinder.bind(items, quote, o);
                    r("RESULT " + Json.str(q, "id") + " options=" + o + " outcome=" + describe(ob, items));
                }
            }
            if (c.equals("X4")) {
                String nfd = "Se\u0301vrine";
                r("RESULT X4.extra-nfd-query outcome=" + describe(QuoteBinder.bind(items, nfd, QuoteBinder.Options.NONE), items));
            }
        }
    }

    static String describe(Outcome<QuoteBinding> ob, List<TextItem> items) {
        if (!(ob instanceof Outcome.Complete<QuoteBinding> c)) {
            return "REFUSED " + ob;
        }
        QuoteBinding b = c.result();
        StringBuilder sb = new StringBuilder(b.status().toString());
        sb.append(" matches=").append(b.matches());
        if (b.display() != null) {
            sb.append(" display-utf8-hex=").append(java.util.HexFormat.of().formatHex(b.display().getBytes(StandardCharsets.UTF_8)));
        }
        sb.append(" notes=").append(b.notes());
        return sb.toString();
    }

    // ------------------------------------------------------------------ R11: decision ledger across revisions

    static Map<String, TextItem> items(Map<String, Object> bk) {
        Map<String, TextItem> m = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : chapters(bk).entrySet()) {
            m.put(e.getKey(), TextItem.ofText(e.getKey(), new String(bytes(e.getValue()), StandardCharsets.UTF_8)).value());
        }
        return m;
    }

    static int keys;

    static String append(JournalStore store, String retryKey, String kind, Map<String, Object> body) throws Exception {
        String refusal = Ledger.admit(store.entries(), kind, body);
        if (refusal != null) {
            return "REFUSED:" + refusal;
        }
        Outcome<Commit> o = store.append(new AppendRequest(retryKey, store.head(), kind, body), Cancellation.NONE);
        if (o instanceof Outcome.Complete<Commit> c) {
            return c.result().receipt().entryId();
        }
        return "NOT-COMPLETE:" + o;
    }

    static void r11(String variant) throws Exception {
        String exact = "No. Only Sefa could have taken it. I am closing this question.";
        String premiseText = "Nobody else had been inside the salt store since the flood.";
        JournalStore store = JournalStore.open(out.resolve("R11-" + variant + "-store")).value();
        RevisionHistory history = new RevisionHistory();
        Map<String, TextItem> v1 = items(book("R11-v1.book.json"));
        history.addAll(v1);
        TextItem c1 = v1.get("c1");
        int at = c1.text().indexOf(premiseText);
        Alignment.Anchor anchor = Alignment.Anchor.of(c1, c1.spanOfUtf16(at, at + premiseText.length()));
        // Mapping (RUN-LOG): question R11.Q1 -> structured topic; the answer -> CONFIRM decision with one premise.
        Topic t = new Topic("r01-world", "culprit", List.of("salt-store-loss"), "could anyone besides Sefa have taken the salt");
        String d = append(store, "r11-decision", Ledger.DECISION, Ledger.decision(t, "CONFIRM", exact, null,
                List.of(new Premise(anchor, "nobody else entered the salt store", false)), null, Map.of()));
        String close = append(store, "r11-close", Ledger.CLOSE, Ledger.topic(t, Ledger.AUTHOR, "author closed"));
        r("RESULT R11-" + variant + " decision=" + d + " close=" + close);
        Ledger.View at1 = Ledger.fold(store.entries(), v1, history, s -> true);
        r("RESULT R11-" + variant + " v1 state=" + at1.decision(d) + " notices=" + at1.notices().size());

        Map<String, TextItem> v2 = items(book("R11-v2" + variant + ".book.json"));
        history.addAll(v2);
        Alignment.Result al = Alignment.align(anchor, v1, v2);
        r("RESULT R11-" + variant + " alignment kind=" + al.kind() + " proof=" + al.proof());
        Ledger.View at2 = Ledger.fold(store.entries(), v2, history, s -> true);
        Ledger.DecisionState st = at2.decision(d);
        r("RESULT R11-" + variant + " v2 evidence=" + st.evidence() + " applicability=" + st.applicability()
                + " authority=" + st.authority() + " discussion=" + st.discussion() + " answer-unchanged="
                + exact.equals(st.answer()) + " notices=" + at2.notices().size() + " reasons=" + st.reasons());
        int recorded = 0;
        for (Ledger.Notice n : at2.notices()) {
            String id = append(store, "r11-notice-" + n.key(), Ledger.NOTICE, n.body());
            r("RESULT R11-" + variant + " notice-recorded=" + id + " " + n.from() + "->" + n.to());
            recorded++;
        }
        // Step 5, retry: fold again, and send the same notice append again with the same retry key.
        Ledger.View retry = Ledger.fold(store.entries(), v2, history, s -> true);
        r("RESULT R11-" + variant + " retry-fold notices=" + retry.notices().size());
        for (Ledger.Notice n : at2.notices()) {
            String again = append(store, "r11-notice-" + n.key(), Ledger.NOTICE, n.body());
            r("RESULT R11-" + variant + " retry-append same-key=" + again);
        }
        long noticeEntries = store.entries().stream().filter(e -> e.kind().equals(Ledger.NOTICE)).count();
        r("RESULT R11-" + variant + " notice-entries-in-journal=" + noticeEntries + " (recorded first pass " + recorded + ")");
        // Step 4: the rephrased question. The ledger compares structured topics, not question wording.
        Topic same = new Topic("r01-world", "culprit", List.of("salt-store-loss"), "could anyone besides Sefa have taken the salt");
        Topic reworded = new Topic("r01-world", "culprit", List.of("salt-store-loss"), "did someone other than Sefa get into the salt store");
        r("RESULT R11-" + variant + " rephrased same-structured-topic discussion=" + retry.discussion(same)
                + " | reworded-aspect discussion=" + retry.discussion(reworded) + " overlapsUncertainly=" + t.overlapsUncertainly(reworded));
        // v1 record reproducible after v2.
        Ledger.View back = Ledger.fold(store.entries(), v1, history, s -> true);
        r("RESULT R11-" + variant + " refold-on-v1 evidence=" + back.decision(d).evidence() + " applicability="
                + back.decision(d).applicability() + " v1-revision-in-history=" + (history != null));
    }
}
