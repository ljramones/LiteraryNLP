package org.dynamisengine.literarynlp.eval;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.EditorialChecks;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;

/**
 * Runs the minimal pairs: for each feature a positive and a negative control that differ in one fact.
 * A system that always abstains fails the positive controls.
 */
public final class PairRunner {
    private PairRunner() {
    }

    /**
     * The outcome of one side of a pair.
     *
     * @param pairId  pair id
     * @param side    "a" or "b"
     * @param feature feature tested
     * @param passed  whether the expectation held
     * @param detail  what was expected and found
     */
    public record Outcome(String pairId, String side, String feature, boolean passed, String detail) {
    }

    /** Runs every pair of a pairs document. */
    public static List<Outcome> run(Map<String, Object> pairs) {
        Setting setting = Setting.fromJson(Json.object(pairs, "setting"));
        List<Outcome> out = new ArrayList<>();
        for (Map<String, Object> pair : Json.objects(pairs, "pairs")) {
            for (String side : List.of("a", "b")) {
                Map<String, Object> s = Json.object(pair, side);
                out.add(check(Json.str(pair, "id"), side, Json.str(pair, "feature"), Json.str(s, "text"),
                        Json.object(s, "expect"), setting));
            }
        }
        return out;
    }

    /**
     * Runs every pair with a policy overlay ({@code literarynlp.pairs-policy.v1}) applied: for each override,
     * the named sides are checked against the policy-aware expectation (and feature, when given) instead of
     * the frozen one, and their detail starts with {@code [policy]}. The frozen document is not changed.
     */
    public static List<Outcome> run(Map<String, Object> pairs, Map<String, Object> policy) {
        if (!"literarynlp.pairs-policy.v1".equals(Json.str(policy, "schema", null))) {
            throw new IllegalArgumentException("not a literarynlp.pairs-policy.v1 document");
        }
        Map<String, Map<String, Object>> overrides = new java.util.LinkedHashMap<>();
        for (Map<String, Object> o : Json.objects(policy, "overrides")) {
            overrides.put(Json.str(o, "pair"), o);
        }
        Setting setting = Setting.fromJson(Json.object(pairs, "setting"));
        List<Outcome> out = new ArrayList<>();
        for (Map<String, Object> pair : Json.objects(pairs, "pairs")) {
            String id = Json.str(pair, "id");
            Map<String, Object> o = overrides.get(id);
            for (String side : List.of("a", "b")) {
                Map<String, Object> s = Json.object(pair, side);
                if (o != null && o.containsKey(side)) {
                    Outcome r = check(id, side, Json.str(o, "feature", Json.str(pair, "feature")), Json.str(s, "text"),
                            Json.object(Json.object(o, side), "expect"), setting);
                    out.add(new Outcome(r.pairId(), r.side(), r.feature(), r.passed(), "[policy] " + r.detail()));
                } else {
                    out.add(check(id, side, Json.str(pair, "feature"), Json.str(s, "text"), Json.object(s, "expect"), setting));
                }
            }
        }
        return out;
    }

    /** Builds a one-paragraph book for a pair text. */
    public static Book bookOf(String id, String text) {
        return new Book("pair-" + id.toLowerCase(java.util.Locale.ROOT), id,
                List.of(new Chapter("c1", "", List.of(new Paragraph("p1", text)))));
    }

    static Outcome check(String id, String side, String feature, String text, Map<String, Object> expect, Setting setting) {
        Book book = bookOf(id + "-" + side, text);
        Analysis a = Analyzer.analyze(book);
        Cast cast = a.cast();
        IdentityView view = IdentityView.of(cast, IdentityView.textAssertions(cast));
        List<Finding> findings = EditorialChecks.run(new EditorialChecks.Inputs(book, a.segmented(), cast, a.times(),
                a.events(), setting, view));
        String detail;
        boolean ok;
        switch (feature) {
            case "events.stance", "events.polarity", "events.modality" -> {
                Map<String, Object> want = Json.object(expect, "event");
                Event e = null;
                for (Event x : a.events()) {
                    if (x.trigger().text().equals(Json.str(want, "trigger"))) {
                        e = x;
                        break;
                    }
                }
                String attr = feature.substring("events.".length());
                String got = e == null ? "no event" : switch (attr) {
                    case "stance" -> e.stance().name();
                    case "polarity" -> e.polarity().name();
                    default -> e.modality().name();
                };
                ok = got.equals(Json.str(want, attr));
                detail = attr + " expected " + Json.str(want, attr) + ", got " + got;
            }
            case "speaker" -> {
                QuoteAttribution q = cast.quotes().getFirst();
                String want = Json.str(expect, "speaker", null);
                if (want == null) {
                    Set<String> wantC = new HashSet<>(Json.strings(expect, "candidates"));
                    Set<String> gotC = new HashSet<>();
                    for (String c : q.candidates()) {
                        gotC.add(firstName(cast, c));
                    }
                    ok = q.speakerStatus() != MentionLink.Status.LINKED && gotC.equals(wantC);
                    detail = "expected abstention among " + wantC + ", got " + q.speakerStatus() + " " + gotC;
                } else {
                    String got = q.speaker() == null ? q.speakerStatus().name() : firstName(cast, q.speaker());
                    ok = want.equals(got);
                    detail = "expected " + want + ", got " + got;
                }
            }
            case "identity" -> {
                if (expect.containsKey("speakerResolvesTo")) {
                    QuoteAttribution q = cast.quotes().getFirst();
                    String got = q.speaker() == null ? q.speakerStatus().name() : cast.label(q.speaker());
                    ok = Json.str(expect, "speakerResolvesTo").equals(got);
                    detail = "expected " + Json.str(expect, "speakerResolvesTo") + ", got " + got;
                } else {
                    List<String> names = Json.strings(expect, "identityProposal");
                    String pol = Json.str(expect, "polarity");
                    String found = "none";
                    ok = false;
                    for (IdentityProposal p : cast.proposals()) {
                        Set<String> labels = Set.of(cast.label(p.a()), cast.label(p.b()));
                        if (labels.equals(new HashSet<>(names))) {
                            found = p.polarity().name() + " " + p.basis().name();
                            ok = p.polarity().name().equals(pol);
                        }
                    }
                    detail = "expected " + pol + " proposal " + names + ", got " + found;
                }
            }
            case "hearers" -> {
                QuoteAttribution q = cast.quotes().getFirst();
                String wantAddr = Json.str(expect, "addressee", null);
                List<String> gotAddr = new ArrayList<>();
                for (String e : q.addressees()) {
                    gotAddr.add(firstName(cast, e));
                }
                List<String> gotNot = new ArrayList<>();
                for (String e : q.notHearers()) {
                    gotNot.add(firstName(cast, e));
                }
                ok = wantAddr == null ? gotAddr.isEmpty() : gotAddr.equals(List.of(wantAddr));
                String wantNot = Json.str(expect, "notHearer", null);
                if (wantNot != null) {
                    ok &= gotNot.contains(wantNot);
                }
                detail = "expected addressee " + wantAddr + (wantNot != null ? " and not-hearer " + wantNot : "")
                        + ", got addressees " + gotAddr + " not-hearers " + gotNot;
            }
            case "editorial.spelling" -> {
                long n = findings.stream().filter(f -> f.kind() == Finding.Kind.SPELLING_CANDIDATE).count();
                ok = n == Json.integer(expect, "spellingCandidates");
                detail = "expected " + Json.integer(expect, "spellingCandidates") + " candidates, got " + n;
            }
            case "editorial.travel", "editorial.age", "editorial.season" -> {
                Finding.Kind kind = switch (feature) {
                    case "editorial.travel" -> Finding.Kind.TRAVEL;
                    case "editorial.age" -> Finding.Kind.AGE;
                    default -> Finding.Kind.SEASON;
                };
                List<String> warnings = new ArrayList<>();
                List<String> all = new ArrayList<>();
                for (Finding f : findings) {
                    if (f.kind() == kind) {
                        all.add(f.severity().name());
                        if (f.severity() == Finding.Severity.WARNING) {
                            warnings.add(f.message());
                        }
                    }
                }
                String want = Json.str(expect, "warning", null);
                ok = want == null ? warnings.isEmpty() && !all.isEmpty() : warnings.size() == 1;
                detail = "expected " + (want == null ? "a checked, warning-free result" : want) + ", got " + all;
            }
            case "promises" -> {
                String status = "none";
                for (Finding f : findings) {
                    if (f.kind() == Finding.Kind.PROMISE) {
                        status = String.valueOf(f.details().get("status"));
                    }
                }
                ok = status.equals(Json.str(expect, "promise"));
                detail = "expected " + Json.str(expect, "promise") + ", got " + status;
            }
            default -> {
                ok = false;
                detail = "unknown feature " + feature;
            }
        }
        return new Outcome(id, side, feature, ok, detail);
    }

    private static String firstName(Cast cast, String entityId) {
        CastEntity e = cast.entity(entityId).orElse(null);
        if (e == null) {
            return entityId;
        }
        return e.label().split(" ")[0];
    }

    /** A summary map for reports. */
    public static Map<String, Object> summary(List<Outcome> outcomes) {
        Map<String, Object> m = new LinkedHashMap<>();
        int passed = 0;
        List<Object> rows = new ArrayList<>();
        for (Outcome o : outcomes) {
            passed += o.passed() ? 1 : 0;
            Map<String, Object> r = Json.obj();
            r.put("pair", o.pairId());
            r.put("side", o.side());
            r.put("feature", o.feature());
            r.put("passed", o.passed());
            r.put("detail", o.detail());
            rows.add(r);
        }
        m.put("passed", passed);
        m.put("total", outcomes.size());
        m.put("outcomes", rows);
        return m;
    }
}
