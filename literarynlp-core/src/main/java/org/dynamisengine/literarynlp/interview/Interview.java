package org.dynamisengine.literarynlp.interview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.reading.Reinterpretation;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * The author interview: ranked questions with the exact passages, competing explanations and the
 * effect of each answer; and the decisions that answer them. Nothing here changes the text or the
 * first-reading journals. An answer changes only the retrospective view, through the decision log.
 */
public final class Interview {
    private Interview() {
    }

    /**
     * The state an interview works from.
     *
     * @param analysis whole-text analysis
     * @param journals first-reading journals
     * @param setting  the author's setting
     * @param log      decisions so far
     * @param replay   the log replayed against the analysis
     * @param view     the retrospective view under those decisions
     */
    public record State(Analysis analysis, List<Journal> journals, Setting setting, DecisionLog log,
                        DecisionLog.Replay replay, Retrospective view) {
        /** Keeps its own copy of the journal list. */
        public State {
            journals = List.copyOf(journals);
        }
    }

    /** Builds the state for an analysis and a decision log. */
    public static State state(Analysis analysis, List<Journal> journals, Setting setting, DecisionLog log) {
        DecisionLog.Replay replay = log.replay(analysis, setting);
        return new State(analysis, journals, setting, log, replay, Retrospective.of(analysis, journals, replay.knowledge()));
    }

    // ------------------------------------------------------------------------------------ questions

    /**
     * Open and deferred questions, highest score first.
     *
     * @param effectsFor compute effects for this many top questions (0 for none, a negative number for all)
     */
    public static List<Question> questions(State s, int effectsFor) {
        List<Question> qs = new ArrayList<>();
        Cast cast = s.analysis().cast();
        Retrospective r = s.view();
        IdentityView view = r.identity();
        Map<String, String> res = s.replay().knowledge().resolutions();

        for (QuoteAttribution q : cast.quotes()) {
            Retrospective.Speaker sp = r.speakers().get(q.id());
            if (sp.status() == MentionLink.Status.LINKED || sp.candidates().size() < 2) {
                continue;
            }
            String id = "Q:speaker:" + q.id();
            List<Question.Explanation> ex = new ArrayList<>();
            Map<String, String> anchors = new LinkedHashMap<>();
            int n = 0;
            for (String c : sp.candidates()) {
                anchors.put(c, cast.entity(c).orElseThrow().firstMention().text());
                ex.add(new Question.Explanation("x" + ++n, view.label(c) + " says it", n == 1 ? Decision.Type.CONFIRM
                        : Decision.Type.CORRECT, Map.of("quote", q.id(), "speaker", c),
                        supportFor(q.evidence(), c, cast), null));
            }
            ex.add(new Question.Explanation("open", "The speaker is meant to stay uncertain",
                    Decision.Type.DELIBERATELY_AMBIGUOUS, Map.of("quote", q.id()), List.of(), null));
            List<Evidence> ev = new ArrayList<>();
            ev.add(Evidence.supports("LINE", "the line", q.content()));
            ev.addAll(q.evidence());
            qs.add(new Question(id, Question.Kind.SPEAKER, 80, "Who says “" + q.content().text() + "” ("
                    + q.content().paragraphId() + ")? The text leaves " + labels(view, sp.candidates()) + " possible.",
                    "an unattributed line among " + sp.candidates().size() + " present speakers", ev, ex, "OPEN", anchors));
        }

        for (Mention m : cast.mentions()) {
            if (m.type() == Mention.Type.PRONOUN) {
                continue;
            }
            Retrospective.Referent ref = r.mentions().get(m.id());
            if (ref.status() == MentionLink.Status.LINKED || ref.candidates().size() < 2) {
                continue;
            }
            MentionLink link = cast.links().get(m.id());
            String id = "Q:mention:" + m.id();
            Citation at = Citations.of(s.analysis().book(), m.paragraphId(), m.start(), m.end());
            List<Question.Explanation> ex = new ArrayList<>();
            Map<String, String> anchors = new LinkedHashMap<>();
            List<Evidence> ev = new ArrayList<>();
            ev.add(Evidence.supports("NAME", "the name", at));
            int n = 0;
            for (String c : ref.candidates()) {
                CastEntity e = cast.entity(c).orElseThrow();
                anchors.put(c, e.firstMention().text());
                List<Evidence> support = new ArrayList<>();
                for (MentionLink.Candidate cand : link.candidates()) {
                    if (view.same(cand.entityId(), c)) {
                        support.addAll(cand.evidence());
                    }
                }
                support.add(Evidence.supports("FIRST_MENTION", view.label(c) + " first appears", e.firstMention()));
                ev.addAll(support);
                ex.add(new Question.Explanation("x" + ++n, "'" + m.text() + "' is " + view.label(c),
                        n == 1 ? Decision.Type.CONFIRM : Decision.Type.CORRECT, Map.of("mention", m.id(), "entity", c),
                        support, null));
            }
            ex.add(new Question.Explanation("open", "'" + m.text() + "' is meant to stay uncertain",
                    Decision.Type.DELIBERATELY_AMBIGUOUS, Map.of("mention", m.id()), List.of(), null));
            qs.add(new Question(id, Question.Kind.MENTION, 90, "Who is '" + m.text() + "' in " + m.paragraphId()
                    + "? It could be " + labels(view, ref.candidates()) + ".",
                    "a name that could belong to the wrong character", ev, ex, "OPEN", anchors));
        }

        Set<String> spellingPairs = new LinkedHashSet<>();
        for (Finding f : r.findings()) {
            if (f.kind() == Finding.Kind.SPELLING_CANDIDATE) {
                Question q = spellingQuestion(s, f, view);
                qs.add(q);
                if (q.anchors().size() == 2) {
                    spellingPairs.add(String.join("|", new java.util.TreeSet<>(q.anchors().keySet())));
                }
            } else if (f.severity() == Finding.Severity.WARNING || f.severity() == Finding.Severity.UNCERTAIN) {
                qs.add(findingQuestion(f));
            }
        }

        for (IdentityProposal p : cast.proposals()) {
            if (p.basis() == IdentityProposal.Basis.SPELLING_VARIANT
                    && spellingPairs.contains(String.join("|", new java.util.TreeSet<>(List.of(p.a(), p.b()))))) {
                continue;
            }
            boolean settled = s.replay().knowledge().identities().stream()
                    .anyMatch(a -> Set.of(a.a(), a.b()).equals(Set.of(p.a(), p.b())));
            if (settled && !res.containsKey("Q:identity:" + p.id())) {
                continue;
            }
            qs.add(identityQuestion(s, p, view));
        }

        List<Question> open = new ArrayList<>();
        for (Question q : qs) {
            String r0 = res.get(q.id());
            if (r0 == null) {
                open.add(q);
            } else if (r0.equals("DEFERRED")) {
                open.add(new Question(q.id(), q.kind(), q.score() * 0.4, q.prompt(), q.rationale() + "; deferred by the author",
                        q.evidence(), q.explanations(), "DEFERRED", q.anchors()));
            }
        }
        open.sort(Comparator.comparingDouble(Question::score).reversed().thenComparing(Question::id));
        int limit = effectsFor < 0 ? open.size() : Math.min(effectsFor, open.size());
        List<Question> out = new ArrayList<>();
        for (int i = 0; i < open.size(); i++) {
            out.add(i < limit ? withEffects(s, open.get(i)) : open.get(i));
        }
        if (limit > 0) {
            out.sort(Comparator.comparingDouble(Question::score).reversed().thenComparing(Question::id));
        }
        return out;
    }

    private static Question spellingQuestion(State s, Finding f, IdentityView view) {
        Cast cast = s.analysis().cast();
        String suspect = String.valueOf(f.details().get("suspect"));
        String other = String.valueOf(f.details().get("other"));
        String a = soleEntityWithForm(cast, view, suspect);
        String b = soleEntityWithForm(cast, view, other);
        Map<String, String> base = new LinkedHashMap<>();
        base.put("finding", f.id());
        base.put("suspect", suspect);
        base.put("other", other);
        Map<String, String> anchors = new LinkedHashMap<>();
        if (a != null && b != null && !view.same(a, b)) {
            base.put("a", a);
            base.put("b", b);
            anchors.put(a, cast.entity(a).orElseThrow().firstMention().text());
            anchors.put(b, cast.entity(b).orElseThrow().firstMention().text());
        }
        List<Question.Explanation> ex = new ArrayList<>();
        ex.add(new Question.Explanation("typo", "'" + suspect + "' is a typo for '" + other + "'; same person",
                Decision.Type.CONFIRM, with(base, "verdict", "TYPO"), f.evidence(), null));
        ex.add(new Question.Explanation("variant", "'" + suspect + "' is a deliberate variant of '" + other + "'; same person",
                Decision.Type.CORRECT, with(base, "verdict", "VARIANT"), List.of(), null));
        ex.add(new Question.Explanation("distinct", "'" + suspect + "' and '" + other + "' are different names",
                Decision.Type.CORRECT, with(base, "verdict", "DISTINCT"), List.of(), null));
        double score = f.severity() == Finding.Severity.WARNING ? 70 : 50;
        return new Question("Q:" + f.id(), Question.Kind.SPELLING, score, "Is '" + suspect + "' meant to be '" + other + "'? "
                + f.message() + ".", "a near-spelling of a name", f.evidence(), ex, "OPEN", anchors);
    }

    private static Question findingQuestion(Finding f) {
        List<Question.Explanation> ex = new ArrayList<>();
        boolean promise = f.kind() == Finding.Kind.PROMISE;
        if (f.severity() == Finding.Severity.WARNING) {
            ex.add(new Question.Explanation("error", "An error to fix in the text", Decision.Type.CONFIRM,
                    Map.of("finding", f.id(), "verdict", "ACKNOWLEDGED"), f.evidence(), null));
            ex.add(new Question.Explanation("intended", "Intended; the text is right as it stands", Decision.Type.CORRECT,
                    Map.of("finding", f.id(), "verdict", "DISMISS"), List.of(), null));
        } else {
            ex.add(new Question.Explanation("intended", promise ? "Left open on purpose, or settled off the page"
                    : "Fine as written", Decision.Type.CONFIRM, Map.of("finding", f.id(), "verdict", "DISMISS"),
                    List.of(), null));
            ex.add(new Question.Explanation("error", promise ? "An oversight; the text should settle it"
                    : "An error to fix in the text", Decision.Type.CORRECT,
                    Map.of("finding", f.id(), "verdict", "ACKNOWLEDGED"), f.evidence(), null));
        }
        double score = f.severity() == Finding.Severity.WARNING ? 75 : 45;
        return new Question("Q:" + f.id(), Question.Kind.FINDING, score, f.message() + ". Is this what you intend?",
                f.severity().name().toLowerCase(Locale.ROOT) + " " + f.kind().name().toLowerCase(Locale.ROOT).replace('_', ' '),
                f.evidence(), ex, "OPEN", Map.of());
    }

    private static Question identityQuestion(State s, IdentityProposal p, IdentityView view) {
        Cast cast = s.analysis().cast();
        CastEntity a = cast.entity(p.a()).orElseThrow();
        CastEntity b = cast.entity(p.b()).orElseThrow();
        Map<String, String> anchors = new LinkedHashMap<>();
        anchors.put(a.id(), a.firstMention().text());
        anchors.put(b.id(), b.firstMention().text());
        boolean same = p.polarity() == IdentityProposal.Polarity.SAME;
        List<Evidence> ev = new ArrayList<>();
        ev.add(Evidence.supports("FIRST_MENTION", "'" + a.label() + "' first appears", a.firstMention()));
        ev.add(Evidence.supports("FIRST_MENTION", "'" + b.label() + "' first appears", b.firstMention()));
        ev.addAll(p.evidence());
        Question.Explanation sameEx = new Question.Explanation("same", "'" + a.label() + "' and '" + b.label()
                + "' are one person", same ? Decision.Type.CONFIRM : Decision.Type.CORRECT,
                Map.of("a", a.id(), "b", b.id(), "same", "true"), same ? p.evidence() : List.of(), null);
        Question.Explanation diffEx = new Question.Explanation("different", "'" + a.label() + "' and '" + b.label()
                + "' are different people", same ? Decision.Type.CORRECT : Decision.Type.CONFIRM,
                Map.of("a", a.id(), "b", b.id(), "same", "false"), same ? List.of() : p.evidence(), null);
        Question.Explanation open = new Question.Explanation("open", "Meant to stay uncertain",
                Decision.Type.DELIBERATELY_AMBIGUOUS, Map.of("a", a.id(), "b", b.id()), List.of(), null);
        double score = switch (p.basis()) {
            case SPELLING_VARIANT -> 70;
            case SHARED_NAME -> 65;
            case CHARACTER_ASSERTED -> 60;
            case RELATIONAL -> 55;
            case TEXT_ASSERTED -> 40;
            case TEXT_DISTINGUISHED -> 30;
        };
        String why = switch (p.basis()) {
            case TEXT_ASSERTED -> "the narrator states it; the retrospective view already applies it";
            case TEXT_DISTINGUISHED -> "the narrator distinguishes them; the retrospective view already keeps them apart";
            case CHARACTER_ASSERTED -> "a character says it; characters can be wrong or lie";
            case SHARED_NAME -> "two characters share a name";
            case RELATIONAL -> "a kinship description may name a known character";
            case SPELLING_VARIANT -> "a near-spelling may be one person";
        };
        String prompt = "Are '" + a.label() + "' (" + a.firstMention().paragraphId() + ") and '" + b.label() + "' ("
                + b.firstMention().paragraphId() + ") " + (same ? "the same person" : "different people") + "?";
        return new Question("Q:identity:" + p.id(), Question.Kind.IDENTITY, score, prompt, why, ev,
                same ? List.of(sameEx, diffEx, open) : List.of(diffEx, sameEx, open), "OPEN", anchors);
    }

    private static String soleEntityWithForm(Cast cast, IdentityView view, String form) {
        Set<String> groups = new LinkedHashSet<>();
        String any = null;
        for (Mention m : cast.mentions()) {
            if (m.type() != Mention.Type.PROPER || !m.nameParts().contains(form) && !m.text().contains(form)) {
                continue;
            }
            boolean whole = false;
            for (String part : m.text().split("[\\s,]+")) {
                whole |= java.text.Normalizer.normalize(part, java.text.Normalizer.Form.NFC).equals(form);
            }
            if (!whole) {
                continue;
            }
            MentionLink l = cast.links().get(m.id());
            if (l.status() != MentionLink.Status.LINKED) {
                return null;
            }
            groups.add(view.canonical(l.entityId()));
            any = l.entityId();
        }
        return groups.size() == 1 ? any : null;
    }

    private static List<Evidence> supportFor(List<Evidence> evidence, String entity, Cast cast) {
        List<Evidence> out = new ArrayList<>();
        String label = cast.label(entity);
        for (Evidence e : evidence) {
            if (e.note() != null && e.note().contains(label)) {
                out.add(e);
            }
        }
        return out;
    }

    private static Map<String, String> with(Map<String, String> base, String k, String v) {
        Map<String, String> m = new LinkedHashMap<>(base);
        m.put(k, v);
        return m;
    }

    private static String labels(IdentityView view, List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            out.add(view.label(id));
        }
        if (out.size() <= 1) {
            return String.join("", out);
        }
        return String.join(", ", out.subList(0, out.size() - 1)) + " or " + out.getLast();
    }

    // -------------------------------------------------------------------------------------- effects

    /** Adds the effect of every explanation, and raises the score by the size of the largest effect. */
    public static Question withEffects(State s, Question q) {
        List<Question.Explanation> ex = new ArrayList<>();
        int largest = 0;
        for (Question.Explanation e : q.explanations()) {
            Decision d = decision(s, q, e, "");
            Question.Effect effect = effect(s, d);
            largest = Math.max(largest, effect.size());
            ex.add(e.withEffect(effect));
        }
        double bonus = Math.min(15, 1.5 * largest);
        return q.withExplanations(ex).withScore(q.score() + bonus, q.rationale() + "; an answer changes up to " + largest
                + " reading" + (largest == 1 ? "" : "s"));
    }

    /** The effect a decision would have on the retrospective view. */
    public static Question.Effect effect(State s, Decision d) {
        State next = state(s.analysis(), s.journals(), s.setting(), s.log().with(d));
        return diff(s.view(), next.view());
    }

    /** What changed in the retrospective view between two states (0.2.0: identity correction comparison). */
    public static Question.Effect compare(State before, State after) {
        return diff(before.view(), after.view());
    }

    static Question.Effect diff(Retrospective before, Retrospective after) {
        List<String> changes = new ArrayList<>();
        List<String> speakers = new ArrayList<>();
        for (Map.Entry<String, Retrospective.Speaker> e : before.speakers().entrySet()) {
            Retrospective.Speaker b = e.getValue();
            Retrospective.Speaker a = after.speakers().get(e.getKey());
            String bs = describe(b);
            String as = describe(a);
            if (!bs.equals(as)) {
                speakers.add(e.getKey());
                changes.add("line " + e.getKey() + ": " + bs + " → " + as);
            }
        }
        List<String> mentions = new ArrayList<>();
        for (Map.Entry<String, Retrospective.Referent> e : before.mentions().entrySet()) {
            String bs = describe(before.identity(), e.getValue());
            String as = describe(after.identity(), after.mentions().get(e.getKey()));
            if (!bs.equals(as)) {
                mentions.add(e.getKey());
                if (mentions.size() <= 6) {
                    changes.add("mention " + e.getKey() + ": " + bs + " → " + as);
                }
            }
        }
        if (mentions.size() > 6) {
            changes.add("… and " + (mentions.size() - 6) + " more mentions");
        }
        Map<String, Finding> fb = new LinkedHashMap<>();
        for (Finding f : before.findings()) {
            fb.put(f.id() + "#" + f.severity(), f);
        }
        Map<String, Finding> fa = new LinkedHashMap<>();
        for (Finding f : after.findings()) {
            fa.put(f.id() + "#" + f.severity(), f);
        }
        List<String> added = new ArrayList<>();
        for (Map.Entry<String, Finding> f : fa.entrySet()) {
            if (!fb.containsKey(f.getKey())) {
                added.add(f.getValue().id());
                changes.add("new finding (" + f.getValue().severity() + "): " + f.getValue().message());
            }
        }
        List<String> removed = new ArrayList<>();
        for (Map.Entry<String, Finding> f : fb.entrySet()) {
            if (!fa.containsKey(f.getKey())) {
                removed.add(f.getValue().id());
                changes.add("finding gone (" + f.getValue().severity() + "): " + f.getValue().message());
            }
        }
        Set<String> rb = new LinkedHashSet<>();
        for (Reinterpretation x : before.reinterpretations()) {
            rb.add(x.id() + "#" + x.retrospective());
        }
        Set<String> ra = new LinkedHashSet<>();
        for (Reinterpretation x : after.reinterpretations()) {
            ra.add(x.id() + "#" + x.retrospective());
        }
        List<String> rAdded = new ArrayList<>();
        for (Reinterpretation x : after.reinterpretations()) {
            if (!rb.contains(x.id() + "#" + x.retrospective())) {
                rAdded.add(x.id());
                changes.add("reinterpretation: " + x.firstReading() + " ⇒ " + x.retrospective());
            }
        }
        List<String> rRemoved = new ArrayList<>();
        for (Reinterpretation x : before.reinterpretations()) {
            if (!ra.contains(x.id() + "#" + x.retrospective())) {
                rRemoved.add(x.id());
            }
        }
        if (changes.isEmpty()) {
            changes.add("no change to the retrospective view; the question is closed");
        }
        return new Question.Effect(changes, speakers, mentions, added, removed, rAdded, rRemoved);
    }

    private static String describe(Retrospective.Speaker s) {
        return s.status() == MentionLink.Status.LINKED ? s.label() : s.status().name().toLowerCase(Locale.ROOT);
    }

    private static String describe(IdentityView view, Retrospective.Referent r) {
        return r.status() == MentionLink.Status.LINKED ? view.label(r.entity()) : r.status().name().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------------------------ decisions

    /** The decision recording an explanation as the answer, without appending it. */
    public static Decision decision(State s, Question q, Question.Explanation e, String note) {
        return new Decision(s.log().nextId(), s.log().nextSeq(), q.id(), q.kind(), e.type(), e.id(), e.payload(), note,
                citations(q), q.anchors(), null);
    }

    /**
     * Records an answer.
     *
     * @param type          CONFIRM takes the leading explanation; CORRECT takes another explanation or
     *                      {@code custom}; DEFER and DELIBERATELY_AMBIGUOUS take neither
     * @param explanationId the explanation chosen, or null
     * @param custom        for CORRECT, the author's own answer (for example {@code speaker} = an entity id)
     */
    public static Decision decide(State s, Question q, Decision.Type type, String explanationId, Map<String, String> custom,
                                  String note) {
        switch (type) {
            case CONFIRM -> {
                Question.Explanation lead = q.explanations().getFirst();
                if (explanationId != null && !explanationId.equals(lead.id())) {
                    throw new IllegalArgumentException("CONFIRM accepts the leading explanation " + lead.id()
                            + "; use CORRECT for " + explanationId);
                }
                return decision(s, q, lead, note);
            }
            case CORRECT -> {
                if (custom != null && !custom.isEmpty()) {
                    Map<String, String> payload = new LinkedHashMap<>(q.explanations().getFirst().payload());
                    payload.putAll(custom);
                    Map<String, String> anchors = new LinkedHashMap<>(q.anchors());
                    for (String key : List.of("speaker", "entity", "a", "b")) {
                        String id = custom.get(key);
                        if (id != null) {
                            CastEntity e = s.analysis().cast().entity(id)
                                    .orElseThrow(() -> new IllegalArgumentException("no character " + id));
                            anchors.put(id, e.firstMention().text());
                        }
                    }
                    return new Decision(s.log().nextId(), s.log().nextSeq(), q.id(), q.kind(), type, "custom", payload,
                            note, citations(q), anchors, null);
                }
                Question.Explanation e = q.explanation(explanationId);
                return new Decision(s.log().nextId(), s.log().nextSeq(), q.id(), q.kind(), type, e.id(), e.payload(), note,
                        citations(q), q.anchors(), null);
            }
            case DEFER, DELIBERATELY_AMBIGUOUS -> {
                return new Decision(s.log().nextId(), s.log().nextSeq(), q.id(), q.kind(), type, null, Map.of(), note,
                        citations(q), q.anchors(), null);
            }
            default -> throw new IllegalArgumentException("use revoke() to withdraw a decision");
        }
    }

    /** A decision withdrawing an earlier one. */
    public static Decision revoke(State s, String decisionId, String note) {
        Decision target = s.log().decisions().stream().filter(d -> d.id().equals(decisionId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no decision " + decisionId));
        return new Decision(s.log().nextId(), s.log().nextSeq(), target.questionId(), target.kind(), Decision.Type.REVOKE,
                null, Map.of(), note, List.of(), Map.of(), decisionId);
    }

    private static List<Citation> citations(Question q) {
        Set<String> seen = new LinkedHashSet<>();
        List<Citation> out = new ArrayList<>();
        for (Evidence e : q.evidence()) {
            if (seen.add(e.citation().paragraphId() + ":" + e.citation().start() + "-" + e.citation().end())) {
                out.add(e.citation());
            }
        }
        return out;
    }

    /** Finds an open question by id. */
    public static Question find(List<Question> questions, String id) {
        for (Question q : questions) {
            if (q.id().equals(id)) {
                return q;
            }
        }
        throw new IllegalArgumentException("no open question " + id);
    }
}
