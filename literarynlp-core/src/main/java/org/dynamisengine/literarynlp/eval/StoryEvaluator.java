package org.dynamisengine.literarynlp.eval;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastAnalyzer;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.NearestNameBaseline;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.events.Relationship;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.interview.Decision;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Scores one labelled story end to end: cast and dialogue (cautious, BookNLP-faithful and the
 * nearest-name baseline), events, dates, editorial checks, relationships, the first reading against
 * the revelation, and deliberate ambiguities. Labels are read here and nowhere in the analysis code.
 * Every count is raw, with its denominator.
 */
public final class StoryEvaluator {
    private StoryEvaluator() {
    }

    /** Evaluates a story. */
    public static Map<String, Object> evaluate(Book book, Map<String, Object> labels, Setting setting) {
        Map<String, Object> out = Json.obj();
        out.put("documentId", book.documentId());
        out.put("bookRevision", book.revision());
        Analysis a = Analyzer.analyze(book);
        Cast cast = a.cast();
        Map<String, String> toGold = entityToGold(book, cast, labels);

        out.put("cast", CastScorer.score(book, cast, labels, NearestNameBaseline.attribute(cast, a.segmented())));
        Analysis faithful = Analyzer.analyze(book, CastAnalyzer.Mode.BOOKNLP_FAITHFUL, null);
        out.put("castBookNlpFaithful", CastScorer.score(book, faithful.cast(), labels, null));
        out.put("events", EventScorer.score(book, cast, a.events(), labels));
        out.put("dates", dates(book, a.times(), labels));

        List<Journal> journals = FirstReading.read(book);
        Interview.State base = Interview.state(a, journals, setting, DecisionLog.empty());
        out.put("editorial", editorial(base.view().findings(), labels, toGold, cast, base.view().identity()));
        Interview.State answered = answerSpelling(base, labels);
        Map<String, Object> after = editorial(answered.view().findings(), labels, toGold, cast, answered.view().identity());
        after.put("note", "after the author answers each labelled spelling question as a typo (simulated answers from the labels)");
        out.put("editorialAfterSpellingAnswers", after);
        out.put("relationships", relationships(a.relationships(), labels, toGold, cast));
        out.put("revelations", revelations(cast, journals, base.view(), labels, toGold, book));
        out.put("ambiguities", ambiguities(book, cast, base.view(), labels, toGold));
        Map<String, Object> props = Json.obj();
        long approved = cast.proposals().stream().filter(p -> !"PROPOSED".equals(p.status())).count();
        long authorAssertions = base.view().identity().applied().stream()
                .filter(x -> x.source() == IdentityView.Source.AUTHOR).count();
        props.put("identityProposals", cast.proposals().size());
        props.put("proposalsApprovedWithoutAuthor", approved);
        props.put("authorIdentityAssertionsWithoutDecisions", authorAssertions);
        props.put("entitiesMergedInAnalysis", 0);
        out.put("properties", props);
        return out;
    }

    static Map<String, String> entityToGold(Book book, Cast cast, Map<String, Object> labels) {
        Map<String, String> goldMention = new LinkedHashMap<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            goldMention.put(Anchor.fromJson(m).key(book), Json.str(m, "entity"));
        }
        Map<String, Mention> systemMention = new HashMap<>();
        for (Mention m : cast.mentions()) {
            if (m.type() != Mention.Type.PRONOUN) {
                systemMention.put(m.paragraphId() + ":" + m.start() + "-" + m.end(), m);
            }
        }
        return CastScorer.mapEntities(cast, goldMention, systemMention);
    }

    private static Map<String, Object> dates(Book book, List<TimeExpression> times, Map<String, Object> labels) {
        int gold = 0;
        int found = 0;
        int kind = 0;
        List<String> misses = new ArrayList<>();
        Set<String> labelled = new HashSet<>();
        for (Map<String, Object> d : Json.objects(labels, "dates")) {
            gold++;
            String p = Json.str(d, "p");
            String text = Json.str(d, "text");
            labelled.add(p + "|" + text);
            TimeExpression hit = null;
            for (TimeExpression t : times) {
                if (t.citation().paragraphId().equals(p) && t.citation().text().equals(text)) {
                    hit = t;
                }
            }
            if (hit == null) {
                misses.add(p + " '" + text + "' not found");
                continue;
            }
            found++;
            if (hit.kind().name().equals(Json.str(d, "kind"))) {
                kind++;
            } else {
                misses.add(p + " '" + text + "' kind " + hit.kind() + ", expected " + Json.str(d, "kind"));
            }
        }
        int extra = 0;
        for (TimeExpression t : times) {
            if (!labelled.contains(t.citation().paragraphId() + "|" + t.citation().text())) {
                extra++;
                misses.add("unlabelled expression " + t.citation().locator() + " '" + t.citation().text() + "'");
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("labelled", gold);
        m.put("found", found);
        m.put("kindCorrect", kind);
        m.put("unlabelledFound", extra);
        m.put("notes", misses);
        return m;
    }

    private static Interview.State answerSpelling(Interview.State s, Map<String, Object> labels) {
        Map<String, Object> spelling = Json.object(labels, "spelling");
        List<Question> qs = Interview.questions(s, 0);
        Interview.State cur = s;
        for (Map<String, Object> c : Json.objects(spelling, "expectedCandidates")) {
            Set<String> forms = nfc(Json.strings(c, "forms"));
            for (Question q : qs) {
                if (q.kind() != Question.Kind.SPELLING) {
                    continue;
                }
                Map<String, String> p = q.explanations().getFirst().payload();
                if (forms.equals(Set.of(nfc(p.get("suspect")), nfc(p.get("other"))))) {
                    Decision d = Interview.decide(cur, q, Decision.Type.CONFIRM, "typo", null, "simulated answer");
                    cur = Interview.state(cur.analysis(), cur.journals(), cur.setting(), cur.log().with(d));
                }
            }
        }
        return cur;
    }

    private static Map<String, Object> editorial(List<Finding> findings, Map<String, Object> labels,
                                                 Map<String, String> toGold, Cast cast, IdentityView view) {
        Map<String, Object> m = Json.obj();
        List<Object> temporal = new ArrayList<>();
        int pass = 0;
        int total = 0;
        for (Map<String, Object> t : Json.objects(labels, "temporal")) {
            total++;
            String kindLabel = Json.str(t, "kind");
            List<String> evp = Json.strings(t, "evidence");
            String expected = Json.str(t, "expected");
            String got = "not checked";
            String detail = null;
            for (Finding f : findings) {
                boolean kindOk = switch (kindLabel) {
                    case "TRAVEL" -> f.kind() == Finding.Kind.TRAVEL
                            && Setting.fold(String.valueOf(f.details().get("from"))).equals(Setting.fold(Json.str(t, "from")))
                            && Setting.fold(String.valueOf(f.details().get("to"))).equals(Setting.fold(Json.str(t, "to")));
                    case "AGE" -> f.kind() == Finding.Kind.AGE;
                    case "SEASON" -> f.kind() == Finding.Kind.SEASON;
                    case "ERA_DATE" -> f.kind() == Finding.Kind.ERA_DATE
                            && Json.str(t, "text", "").equals(String.valueOf(f.details().get("written")));
                    default -> false;
                };
                if (!kindOk) {
                    continue;
                }
                Set<String> paras = new HashSet<>();
                for (Evidence e : f.evidence()) {
                    paras.add(e.citation().paragraphId());
                }
                if (!paras.contains(evp.getLast())) {
                    continue;
                }
                if (t.containsKey("entity") && !f.entities().isEmpty()) {
                    boolean entityOk = false;
                    for (String e : f.entities()) {
                        for (String member : view.group(e)) {
                            entityOk |= Json.str(t, "entity").equals(toGold.get(member));
                        }
                    }
                    if (!entityOk) {
                        continue;
                    }
                }
                got = f.kind() == Finding.Kind.ERA_DATE ? "PRESERVED_AS_WRITTEN" : f.severity().name();
                detail = f.message();
            }
            String want = switch (expected) {
                case "NO_WARNING" -> "CONSISTENT";
                default -> expected;
            };
            boolean ok = want.equals(got);
            pass += ok ? 1 : 0;
            Map<String, Object> r = Json.obj();
            r.put("id", Json.str(t, "id"));
            r.put("expected", expected);
            r.put("got", got);
            r.put("passed", ok);
            if (detail != null) {
                r.put("finding", detail);
            }
            temporal.add(r);
        }
        m.put("temporal", summary(pass, total, temporal));

        List<Object> promises = new ArrayList<>();
        int pp = 0;
        for (Map<String, Object> pr : Json.objects(labels, "promises")) {
            String got = "not found";
            boolean fulfilledAtOk = true;
            for (Finding f : findings) {
                if (f.kind() != Finding.Kind.PROMISE || !f.evidence().getFirst().citation().paragraphId().equals(Json.str(pr, "p"))) {
                    continue;
                }
                got = String.valueOf(f.details().get("status"));
                if (pr.containsKey("fulfilledAt")) {
                    fulfilledAtOk = f.evidence().stream().anyMatch(e -> e.rule().equals("KEPT")
                            && e.citation().paragraphId().equals(Json.str(pr, "fulfilledAt")));
                }
            }
            boolean ok = got.equals(Json.str(pr, "expected")) && fulfilledAtOk;
            pp += ok ? 1 : 0;
            Map<String, Object> r = Json.obj();
            r.put("id", Json.str(pr, "id"));
            r.put("expected", Json.str(pr, "expected"));
            r.put("got", got);
            r.put("fulfilledAtCited", fulfilledAtOk);
            r.put("passed", ok);
            promises.add(r);
        }
        m.put("promises", summary(pp, promises.size(), promises));

        Map<String, Object> spelling = Json.object(labels, "spelling");
        List<Set<String>> flagged = new ArrayList<>();
        for (Finding f : findings) {
            if (f.kind() == Finding.Kind.SPELLING_CANDIDATE) {
                flagged.add(Set.of(nfc(String.valueOf(f.details().get("suspect"))), nfc(String.valueOf(f.details().get("other")))));
            }
        }
        int expectedFound = 0;
        List<Map<String, Object>> exp = Json.objects(spelling, "expectedCandidates");
        for (Map<String, Object> c : exp) {
            if (flagged.contains(nfc(Json.strings(c, "forms")))) {
                expectedFound++;
            }
        }
        int violations = 0;
        for (Map<String, Object> c : Json.objects(spelling, "mustNotFlag")) {
            Set<String> forms = nfc(Json.strings(c, "forms"));
            for (Set<String> f : flagged) {
                if (f.containsAll(forms) || forms.size() == 1 && f.containsAll(forms)) {
                    violations++;
                }
            }
        }
        Map<String, Object> sp = Json.obj();
        sp.put("expected", exp.size());
        sp.put("expectedFound", expectedFound);
        sp.put("flagged", flagged.size());
        sp.put("mustNotFlag", Json.objects(spelling, "mustNotFlag").size());
        sp.put("mustNotFlagViolations", violations);
        m.put("spelling", sp);
        return m;
    }

    private static Map<String, Object> relationships(List<Relationship> rels, Map<String, Object> labels,
                                                     Map<String, String> toGold, Cast cast) {
        int found = 0;
        List<String> notes = new ArrayList<>();
        List<Map<String, Object>> gold = Json.objects(labels, "relationships");
        Set<String> matched = new HashSet<>();
        for (Map<String, Object> g : gold) {
            String ga = Json.str(g, "a");
            String rel = Json.str(g, "relation");
            String gb = Json.str(g, "b");
            boolean ok = false;
            for (Relationship r : rels) {
                String sa = toGold.get(r.a());
                String sb = toGold.getOrDefault(r.b(), cast.entity(r.b()).map(CastEntity::label).orElse(r.b()));
                if (!r.relation().equals(rel)) {
                    continue;
                }
                boolean hit;
                if (rel.equals("ALIAS")) {
                    String la = cast.entity(r.a()).map(CastEntity::label).orElse("");
                    String lb = cast.entity(r.b()).map(CastEntity::label).orElse("");
                    hit = (ga.equals(sa) || ga.equals(toGold.get(r.b()))) && (gb.equals(la) || gb.equals(lb));
                } else if (rel.equals("SIBLING") || rel.equals("SPOUSE")) {
                    hit = ga.equals(sa) && gb.equals(sb) || ga.equals(sb) && gb.equals(sa);
                } else {
                    hit = ga.equals(sa) && gb.equals(sb);
                }
                if (hit) {
                    ok = true;
                    matched.add(r.id());
                }
            }
            if (ok) {
                found++;
            } else {
                notes.add(Json.str(g, "id") + " " + ga + " " + rel + " " + gb + " not found");
            }
        }
        for (Relationship r : rels) {
            if (!matched.contains(r.id())) {
                notes.add("unlabelled: " + cast.label(r.a()) + " " + r.relation() + " " + cast.label(r.b()));
            }
        }
        Map<String, Object> m = Json.obj();
        m.put("labelled", gold.size());
        m.put("found", found);
        m.put("system", rels.size());
        m.put("notes", notes);
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> revelations(Cast cast, List<Journal> journals, Retrospective retro,
                                                   Map<String, Object> labels, Map<String, String> toGold, Book book) {
        List<Object> items = new ArrayList<>();
        int pass = 0;
        List<Map<String, Object>> gold = Json.objects(labels, "revelations");
        for (Map<String, Object> r : gold) {
            String surface = Json.str(r, "surface");
            String goldEntity = Json.str(r, "entity");
            String revealedAt = Json.str(r, "revealedAt");
            int revealChapter = book.location(revealedAt).orElseThrow().chapterIndex() + 1;
            String described = null;
            String named = null;
            for (CastEntity e : cast.entities()) {
                if (described == null && e.origin() != CastEntity.Origin.NAMED && e.label().equalsIgnoreCase(surface)) {
                    described = e.id();
                }
                if (named == null && e.origin() == CastEntity.Origin.NAMED && goldEntity.equals(toGold.get(e.id()))) {
                    named = e.id();
                }
            }
            boolean keptApartBefore = true;
            for (Journal j : journals) {
                if (j.chapters() >= revealChapter) {
                    continue;
                }
                for (Map<String, Object> q : (List<Map<String, Object>>) j.content().get("identityQuestions")) {
                    if (Set.of(String.valueOf(q.get("a")), String.valueOf(q.get("b"))).equals(new HashSet<>(
                            java.util.Arrays.asList(described, named)))) {
                        keptApartBefore = false;
                    }
                }
            }
            boolean proposedAtReveal = false;
            for (IdentityProposal p : cast.proposals()) {
                if (Set.of(p.a(), p.b()).equals(new HashSet<>(java.util.Arrays.asList(described, named)))
                        && p.polarity() == IdentityProposal.Polarity.SAME
                        && p.evidence().stream().anyMatch(e -> e.citation().paragraphId().equals(revealedAt))) {
                    proposedAtReveal = true;
                }
            }
            boolean reinterpreted = false;
            for (Reinterpretation x : retro.reinterpretations()) {
                if (x.subject().equals(retro.identity().canonical(described == null ? "" : described))
                        && x.cause().equals("TEXT")
                        && x.evidence().stream().anyMatch(e -> e.citation().paragraphId().equals(revealedAt))) {
                    reinterpreted = true;
                }
            }
            boolean ok = described != null && named != null && keptApartBefore && proposedAtReveal && reinterpreted;
            pass += ok ? 1 : 0;
            Map<String, Object> m = Json.obj();
            m.put("surface", surface);
            m.put("entity", goldEntity);
            m.put("revealedAt", revealedAt);
            m.put("describedEntityFound", described != null);
            m.put("namedEntityFound", named != null);
            m.put("noSuggestionBeforeReveal", keptApartBefore);
            m.put("proposedFromRevealingPassage", proposedAtReveal);
            m.put("retrospectiveReinterpretation", reinterpreted);
            m.put("passed", ok);
            items.add(m);
        }
        return summary(pass, gold.size(), items);
    }

    private static Map<String, Object> ambiguities(Book book, Cast cast, Retrospective retro, Map<String, Object> labels,
                                                   Map<String, String> toGold) {
        List<Object> items = new ArrayList<>();
        int pass = 0;
        List<Map<String, Object>> gold = Json.objects(labels, "ambiguities");
        for (Map<String, Object> g : gold) {
            String kind = Json.str(g, "kind");
            boolean ok = false;
            String got = "not found";
            switch (kind) {
                case "SPEAKER" -> {
                    for (QuoteAttribution q : cast.quotes()) {
                        if (q.content().paragraphId().equals(Json.str(g, "p")) && q.content().text().equals(Json.str(g, "text"))) {
                            Set<String> cands = new HashSet<>();
                            for (String c : q.candidates()) {
                                cands.add(toGold.getOrDefault(c, c));
                            }
                            got = q.speakerStatus() + " " + cands;
                            ok = q.speakerStatus() != MentionLink.Status.LINKED
                                    && cands.containsAll(Json.strings(g, "candidates"));
                        }
                    }
                }
                case "IDENTITY" -> {
                    Anchor a = new Anchor(Json.str(g, "p"), Json.str(g, "text"), 1);
                    String key = a.key(book);
                    for (Mention m : cast.mentions()) {
                        if (!key.equals(m.paragraphId() + ":" + m.start() + "-" + m.end())) {
                            continue;
                        }
                        MentionLink l = cast.links().get(m.id());
                        List<String> want = Json.strings(g, "candidates");
                        if (want.isEmpty()) {
                            String e = l.entityId();
                            boolean named = e != null && cast.entity(e).map(x -> x.origin() == CastEntity.Origin.NAMED).orElse(false);
                            boolean proposed = e != null && cast.proposals().stream()
                                    .anyMatch(p -> p.a().equals(e) || p.b().equals(e));
                            boolean merged = e != null && retro.identity().group(e).size() > 1;
                            got = l.status() + (named ? " named" : "") + (proposed ? " proposed" : "") + (merged ? " merged" : "");
                            ok = !named && !proposed && !merged;
                        } else {
                            Set<String> cands = new HashSet<>();
                            for (String c : l.candidateIds()) {
                                cands.add(toGold.getOrDefault(c, c));
                            }
                            got = l.status() + " " + (l.status() == MentionLink.Status.LINKED
                                    ? toGold.getOrDefault(l.entityId(), l.entityId()) : cands.toString());
                            ok = l.status() == MentionLink.Status.LINKED
                                    ? Json.str(g, "gold", "").equals(toGold.get(l.entityId()))
                                    : cands.containsAll(want);
                        }
                    }
                }
                case "SAME_NAME" -> {
                    Set<String> systemEntities = new HashSet<>();
                    for (Map.Entry<String, String> e : toGold.entrySet()) {
                        if (Json.strings(g, "entities").contains(e.getValue())) {
                            systemEntities.add(retro.identity().canonical(e.getKey()));
                        }
                    }
                    got = systemEntities.size() + " distinct characters in the retrospective view";
                    ok = systemEntities.size() == Json.strings(g, "entities").size();
                }
                default -> got = "unknown kind";
            }
            pass += ok ? 1 : 0;
            Map<String, Object> m = Json.obj();
            m.put("id", Json.str(g, "id"));
            m.put("kind", kind);
            m.put("got", got);
            m.put("passed", ok);
            items.add(m);
        }
        return summary(pass, gold.size(), items);
    }

    private static String nfc(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC);
    }

    private static Set<String> nfc(List<String> forms) {
        Set<String> out = new HashSet<>();
        for (String f : forms) {
            out.add(nfc(f));
        }
        return out;
    }

    /** Pretty JSON of an evaluation, with keys in insertion order. */
    public static String report(Map<String, Object> evaluation) {
        return Json.writePretty(new LinkedHashMap<>(evaluation));
    }

    /** A check summary in a fixed member order: passed, total, items (F2: never {@code Map.of}). */
    private static Map<String, Object> summary(int passed, int total, Object items) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("passed", passed);
        m.put("total", total);
        m.put("items", items);
        return m;
    }
}
