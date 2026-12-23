import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.eval.Anchor;
import org.dynamisengine.literarynlp.eval.SegmentationScorer;
import org.dynamisengine.literarynlp.eval.StoryEvaluator;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.CitationCheck;

/**
 * Scores the independent confirmation corpus with nothing but LiteraryNLP's public API, so the same
 * program can score the frozen release candidate jar and any later build.
 *
 * <p>Usage: {@code java -cp <literarynlp jar> scripts/IndependentQualification.java <fixtures dir> <out.json>}
 *
 * <p>Besides the standard story evaluation it measures citation fidelity (every citation in the
 * analysis, journals, retrospective, questions and decisions is re-verified against the source),
 * first-reading leakage (no journal cites a later chapter) and correction behaviour: an author who
 * answers every question the labels can answer, then checks the retrospective, the journals, replay,
 * staleness after an edit and revocation.
 */
public class IndependentQualification {

    public static void main(String[] args) throws Exception {
        Path fixtures = Path.of(args[0]);
        Path out = Path.of(args[1]);
        Map<String, Object> report = Json.obj();
        report.put("schema", "literarynlp.independent-qualification.v1");
        report.put("java", System.getProperty("java.version"));
        report.put("libraryJarSha256", sha(Path.of(Analyzer.class.getProtectionDomain().getCodeSource().getLocation().toURI())));
        Map<String, Object> hashes = new TreeMap<>();
        Path dir = fixtures.resolve("independent");
        Path seg = fixtures.resolve("segmentation/independent.json");
        hashes.put(fixtures.relativize(seg).toString(), sha(seg));
        report.put("segmentation", SegmentationScorer.score(Json.parseObject(BookJson.readStrictUtf8(seg))));
        Map<String, Object> stories = Json.obj();
        List<Path> books;
        try (var files = Files.list(dir)) {
            books = files.filter(p -> p.getFileName().toString().endsWith(".book.json")).sorted().toList();
        }
        for (Path bookPath : books) {
            String stem = bookPath.getFileName().toString().replace(".book.json", "");
            Path labelsPath = bookPath.resolveSibling(stem + ".labels.json");
            Path settingPath = bookPath.resolveSibling(stem + ".setting.json");
            for (Path p : List.of(bookPath, labelsPath, settingPath)) {
                hashes.put(fixtures.relativize(p).toString(), sha(p));
            }
            Book book = BookJson.read(bookPath);
            Map<String, Object> labels = Json.parseObject(BookJson.readStrictUtf8(labelsPath));
            Setting setting = Setting.read(settingPath);
            Map<String, Object> story = Json.obj();
            story.put("evaluation", StoryEvaluator.evaluate(book, labels, setting));
            story.putAll(behaviour(book, labels, setting));
            stories.put(stem, story);
        }
        report.put("fixtureHashes", hashes);
        report.put("stories", stories);
        Files.writeString(out, Json.writePretty(report) + "\n");
        System.out.println("wrote " + out);
    }

    // ------------------------------------------------------------------ behaviour beyond the story scores

    static Map<String, Object> behaviour(Book book, Map<String, Object> labels, Setting setting) {
        Map<String, Object> out = Json.obj();
        Analysis a = Analyzer.analyze(book);
        Cast cast = a.cast();
        List<Journal> journals = FirstReading.read(book);
        Interview.State base = Interview.state(a, journals, setting, DecisionLog.empty());
        List<Question> questions = Interview.questions(base, 0);

        // gold by span
        Map<String, String> goldMention = new HashMap<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            goldMention.put(Anchor.fromJson(m).key(book), Json.str(m, "entity"));
        }
        Map<String, String> goldSpeaker = new HashMap<>();
        Map<String, Boolean> goldSpeakerKnown = new HashMap<>();
        for (Map<String, Object> q : Json.objects(labels, "quotes")) {
            String key = Anchor.fromJson(q).key(book);
            goldSpeaker.put(key, Json.str(q, "speaker", null));
            goldSpeakerKnown.put(key, Json.str(q, "speaker", null) != null);
        }
        // system entity -> gold entity, by majority of its linked, labelled mentions
        Map<String, Map<String, Integer>> votes = new HashMap<>();
        for (Mention m : cast.mentions()) {
            MentionLink l = cast.links().get(m.id());
            String g = goldMention.get(m.paragraphId() + ":" + m.start() + "-" + m.end());
            if (g != null && l != null && l.status() == MentionLink.Status.LINKED) {
                votes.computeIfAbsent(l.entityId(), k -> new TreeMap<>()).merge(g, 1, Integer::sum);
            }
        }
        Map<String, String> toGold = new HashMap<>();
        votes.forEach((e, v) -> toGold.put(e, v.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey()));
        Map<String, String> fromGold = new TreeMap<>();
        toGold.forEach((e, g) -> fromGold.putIfAbsent(g, e));

        out.put("citationFidelity", citations(book, a, journals, base, questions));
        out.put("firstReadingLeakage", leakage(book, journals));

        // the simulated author
        Interview.State cur = base;
        Map<String, Integer> asked = new TreeMap<>();
        Map<String, Integer> answered = new TreeMap<>();
        List<String> unanswerable = new ArrayList<>();
        Map<String, String> expectMention = new LinkedHashMap<>();
        Map<String, String> expectSpeaker = new LinkedHashMap<>();
        for (Question q : questions) {
            asked.merge(q.kind().name(), 1, Integer::sum);
            Map<String, String> lead = q.explanations().getFirst().payload();
            Decision d = null;
            switch (q.kind()) {
                case MENTION -> {
                    Mention m = cast.mention(lead.get("mention")).orElseThrow();
                    String gold = goldMention.get(m.paragraphId() + ":" + m.start() + "-" + m.end());
                    if (gold == null) {
                        continue;
                    }
                    d = choose(cur, q, "entity", gold, toGold, fromGold, unanswerable);
                    if (d != null) {
                        expectMention.put(m.id(), gold);
                    }
                }
                case SPEAKER -> {
                    QuoteAttribution qa = cast.quotes().stream().filter(x -> x.id().equals(lead.get("quote"))).findFirst()
                            .orElseThrow();
                    String key = qa.content().paragraphId() + ":" + qa.content().start() + "-" + qa.content().end();
                    if (!goldSpeakerKnown.containsKey(key)) {
                        continue;
                    }
                    String gold = goldSpeaker.get(key);
                    if (gold == null) {
                        d = Interview.decide(cur, q, Decision.Type.DELIBERATELY_AMBIGUOUS, null, null, "labels: the text leaves it open");
                    } else {
                        d = choose(cur, q, "speaker", gold, toGold, fromGold, unanswerable);
                        if (d != null) {
                            expectSpeaker.put(qa.id(), gold);
                        }
                    }
                }
                case IDENTITY -> {
                    String ga = toGold.get(lead.get("a"));
                    String gb = toGold.get(lead.get("b"));
                    if (ga == null || gb == null) {
                        continue;
                    }
                    String same = String.valueOf(ga.equals(gb));
                    Question.Explanation e = q.explanations().stream()
                            .filter(x -> same.equals(x.payload().get("same"))).findFirst().orElse(null);
                    if (e == null) {
                        unanswerable.add(q.id() + " has no same=" + same + " explanation");
                        continue;
                    }
                    d = e == q.explanations().getFirst() ? Interview.decide(cur, q, Decision.Type.CONFIRM, null, null, "labels")
                            : Interview.decide(cur, q, Decision.Type.CORRECT, e.id(), null, "labels");
                }
                default -> {
                    continue;
                }
            }
            if (d == null) {
                continue;
            }
            answered.merge(q.kind().name(), 1, Integer::sum);
            cur = Interview.state(a, journals, setting, cur.log().with(d));
        }
        Interview.State fin = cur;
        Map<String, Object> c = Json.obj();
        c.put("questionsAsked", asked);
        c.put("answeredFromLabels", answered);
        c.put("unanswerable", unanswerable);
        Map<String, Integer> statuses = new TreeMap<>();
        fin.replay().status().values().forEach(s -> statuses.merge(s.name(), 1, Integer::sum));
        c.put("replayStatus", statuses);
        int mentionOk = 0;
        List<String> mentionBad = new ArrayList<>();
        for (var e : expectMention.entrySet()) {
            var r = fin.view().mentions().get(e.getKey());
            boolean ok = r != null && r.status() == MentionLink.Status.LINKED && fin.view().identity().group(r.entity()).stream()
                    .anyMatch(x -> e.getValue().equals(toGold.get(x)));
            if (ok) {
                mentionOk++;
            } else {
                mentionBad.add(e.getKey() + " expected " + e.getValue() + ", retrospective " + (r == null ? "none" : r.status() + " " + r.entity()));
            }
        }
        c.put("mentionAnswers", expectMention.size());
        c.put("mentionAnswersReflectedInRetrospective", mentionOk);
        int speakerOk = 0;
        for (var e : expectSpeaker.entrySet()) {
            var s = fin.view().speakers().get(e.getKey());
            if (s != null && s.status() == MentionLink.Status.LINKED && s.speaker() != null
                    && fin.view().identity().group(s.speaker()).stream().anyMatch(x -> e.getValue().equals(toGold.get(x)))) {
                speakerOk++;
            } else {
                mentionBad.add(e.getKey() + " expected speaker " + e.getValue() + ", retrospective " + (s == null ? "none" : s.status() + " " + s.speaker()));
            }
        }
        c.put("speakerAnswers", expectSpeaker.size());
        c.put("speakerAnswersReflectedInRetrospective", speakerOk);
        c.put("notReflected", mentionBad);
        Map<String, Integer> causes = new TreeMap<>();
        for (Reinterpretation r : fin.view().reinterpretations()) {
            causes.merge(r.cause(), 1, Integer::sum);
        }
        Map<String, Integer> baseCauses = new TreeMap<>();
        for (Reinterpretation r : base.view().reinterpretations()) {
            baseCauses.merge(r.cause(), 1, Integer::sum);
        }
        c.put("reinterpretationsBeforeAnswers", baseCauses);
        c.put("reinterpretationsAfterAnswers", causes);
        List<Journal> again = FirstReading.read(book);
        boolean intact = again.size() == journals.size();
        for (int i = 0; intact && i < again.size(); i++) {
            intact = again.get(i).digest().equals(journals.get(i).digest())
                    && fin.journals().get(i).digest().equals(journals.get(i).digest());
        }
        c.put("journalsByteIdenticalAfterAnswers", intact);
        // an edit to the first decision's cited paragraph makes that decision STALE
        Decision first = fin.log().decisions().stream().filter(d -> !d.citations().isEmpty()).findFirst().orElse(null);
        if (first != null) {
            String pid = first.citations().getFirst().paragraphId();
            Book edited = book.withParagraphText(pid, book.paragraph(pid).orElseThrow().text() + " Nothing else happened.");
            DecisionLog.Replay re = fin.log().replay(Analyzer.analyze(edited), setting);
            Map<String, Object> st = Json.obj();
            st.put("editedParagraph", pid);
            st.put("decision", first.id());
            st.put("statusAfterEdit", String.valueOf(re.status().get(first.id())));
            int otherStale = 0;
            int otherUnaffected = 0;
            for (Decision d : fin.log().decisions()) {
                if (d == first) {
                    continue;
                }
                boolean citesEdited = d.citations().stream().anyMatch(x -> x.paragraphId().equals(pid));
                if (!citesEdited) {
                    if (re.status().get(d.id()) == fin.replay().status().get(d.id())) {
                        otherUnaffected++;
                    } else {
                        otherStale++;
                    }
                }
            }
            st.put("decisionsNotCitingTheEditUnchanged", otherUnaffected);
            st.put("decisionsNotCitingTheEditChanged", otherStale);
            c.put("staleAfterEdit", st);
            Decision rev = Interview.revoke(fin, first.id(), "simulated revocation");
            Interview.State revoked = Interview.state(a, journals, setting, fin.log().with(rev));
            c.put("statusAfterRevoke", String.valueOf(revoked.replay().status().get(first.id())));
        }
        out.put("correction", c);
        return out;
    }

    static Decision choose(Interview.State cur, Question q, String key, String gold, Map<String, String> toGold,
                           Map<String, String> fromGold, List<String> unanswerable) {
        for (int i = 0; i < q.explanations().size(); i++) {
            Question.Explanation e = q.explanations().get(i);
            String id = e.payload().get(key);
            if (id != null && gold.equals(toGold.get(id))) {
                return i == 0 && e.type() == Decision.Type.CONFIRM
                        ? Interview.decide(cur, q, Decision.Type.CONFIRM, null, null, "labels")
                        : Interview.decide(cur, q, Decision.Type.CORRECT, e.id(), null, "labels");
            }
        }
        String e = fromGold.get(gold);
        if (e == null) {
            unanswerable.add(q.id() + ": no character in the cast for " + gold);
            return null;
        }
        return Interview.decide(cur, q, Decision.Type.CORRECT, null, Map.of(key, e), "labels (author's own answer)");
    }

    // ------------------------------------------------------------------ citation fidelity and leakage

    static Map<String, Object> citations(Book book, Analysis a, List<Journal> journals, Interview.State s, List<Question> qs) {
        int[] counts = new int[2];
        List<String> bad = new ArrayList<>();
        List<Object> roots = new ArrayList<>();
        roots.add(a.toJson());
        journals.forEach(j -> roots.add(j.toJson()));
        roots.add(s.view().toJson());
        qs.forEach(q -> roots.add(q.toJson()));
        for (Object root : roots) {
            // as a consumer would read it: serialised, then parsed back
            walk(Json.parse(Json.write(root)), m -> {
                counts[0]++;
                CitationCheck check = Citations.verify(book, Citation.fromJson(m));
                if (check.isValid()) {
                    counts[1]++;
                } else if (bad.size() < 20) {
                    bad.add(m.get("paragraphId") + " " + m.get("utf16") + ": " + check.reason());
                }
            });
        }
        Map<String, Object> out = Json.obj();
        out.put("citationsChecked", counts[0]);
        out.put("citationsValid", counts[1]);
        out.put("invalidExamples", bad);
        return out;
    }

    /** Journals refer to text by ids that embed the paragraph id (m:c2.p3:4-9, q:...); none may point past the journal. */
    static Map<String, Object> leakage(Book book, List<Journal> journals) {
        int checked = 0;
        List<String> leaks = new ArrayList<>();
        java.util.Set<String> paragraphIds = new java.util.HashSet<>();
        book.paragraphs().forEach(p -> paragraphIds.add(p.id()));
        for (Journal j : journals) {
            List<String> refs = new ArrayList<>();
            strings(Json.parse(Json.write(j)), v -> {
                for (String token : v.split("[:|\\s,]")) {
                    if (paragraphIds.contains(token)) {
                        refs.add(token);
                    }
                }
            });
            for (String pid : refs) {
                checked++;
                int ch = book.location(pid).orElseThrow().chapterIndex() + 1;
                if (ch > j.chapters() && leaks.size() < 20) {
                    leaks.add("journal " + j.chapters() + " refers to " + pid);
                }
            }
        }
        Map<String, Object> out = Json.obj();
        out.put("journals", journals.size());
        out.put("paragraphReferencesChecked", checked);
        out.put("referencesBeyondJournalChapter", leaks.size());
        out.put("examples", leaks);
        return out;
    }

    static void strings(Object o, java.util.function.Consumer<String> onString) {
        if (o instanceof Map<?, ?> m) {
            for (var e : m.entrySet()) {
                onString.accept(String.valueOf(e.getKey()));
                strings(e.getValue(), onString);
            }
        } else if (o instanceof List<?> l) {
            l.forEach(v -> strings(v, onString));
        } else if (o instanceof String str) {
            onString.accept(str);
        }
    }

    @SuppressWarnings("unchecked")
    static void walk(Object o, java.util.function.Consumer<Map<String, Object>> onCitation) {
        if (o instanceof Map<?, ?> m) {
            if (m.containsKey("paragraphDigest") && m.containsKey("utf16")) {
                onCitation.accept((Map<String, Object>) m);
                return;
            }
            for (Object v : m.values()) {
                walk(v, onCitation);
            }
        } else if (o instanceof List<?> l) {
            for (Object v : l) {
                walk(v, onCitation);
            }
        } else if (o instanceof org.dynamisengine.literarynlp.json.JsonWritable w) {
            walk(w.toJson(), onCitation);
        }
    }

    static String sha(Path p) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
    }
}
