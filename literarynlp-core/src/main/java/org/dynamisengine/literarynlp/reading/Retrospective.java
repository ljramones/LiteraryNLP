package org.dynamisengine.literarynlp.reading;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.editorial.EditorialChecks;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * The retrospective reading: the whole text read with what the text says outright (narrator-asserted
 * identities), the author's setting and the author's decisions. It is computed afresh from those
 * inputs, so revoking a decision restores the earlier view. First-reading journals are inputs here,
 * never outputs: this class does not change them.
 *
 * @param analysis          analysis of the whole text, with no author knowledge
 * @param identity          identity view: narrator assertions, setting aliases and author decisions
 * @param speakers          quotation id to its retrospective speaker
 * @param mentions          mention id to its retrospective referent
 * @param findings          editorial findings in the retrospective view
 * @param reinterpretations differences from the first-reading journals
 */
public record Retrospective(Analysis analysis, IdentityView identity, Map<String, Speaker> speakers,
                            Map<String, Referent> mentions, List<Finding> findings,
                            List<Reinterpretation> reinterpretations) implements JsonWritable {

    /** Read-only copies in the original order. */
    public Retrospective {
        speakers = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(speakers));
        mentions = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(mentions));
        findings = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(findings));
        reinterpretations = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(reinterpretations));
    }

    /** Schema of the JSON form. */
    public static final String SCHEMA = "literarynlp.retrospective.v1";

    /**
     * A retrospective speaker.
     *
     * @param quoteId    quotation id
     * @param status     LINKED, AMBIGUOUS or UNRESOLVED
     * @param speaker    group representative, or null
     * @param label      display label of the group, or null
     * @param candidates distinct candidate groups when not linked
     * @param source     TEXT (the analysis), IDENTITY (an identity assertion collapsed the candidates) or AUTHOR
     * @param causeRef   decision id or assertion reason, when not TEXT
     */
    public record Speaker(String quoteId, MentionLink.Status status, String speaker, String label,
                          List<String> candidates, String source, String causeRef) {
        /** Read-only candidates. */
        public Speaker {
            candidates = candidates == null ? List.of() : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(candidates));
        }
    }

    /**
     * A retrospective mention referent.
     *
     * @param mentionId  mention id
     * @param status     LINKED, AMBIGUOUS or UNRESOLVED
     * @param entity     group representative, or null
     * @param candidates distinct candidate groups when not linked
     * @param source     TEXT, IDENTITY or AUTHOR
     * @param causeRef   decision id or assertion reason, when not TEXT
     */
    public record Referent(String mentionId, MentionLink.Status status, String entity, List<String> candidates,
                           String source, String causeRef) {
        /** Read-only candidates. */
        public Referent {
            candidates = candidates == null ? List.of() : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(candidates));
        }
    }

    /** Computes the retrospective view. */
    public static Retrospective of(Book book, List<Journal> journals, AuthorKnowledge knowledge) {
        return of(Analyzer.analyze(book), journals, knowledge);
    }

    /** Computes the retrospective view from an existing whole-text analysis. */
    public static Retrospective of(Analysis analysis, List<Journal> journals, AuthorKnowledge knowledge) {
        Cast cast = analysis.cast();
        Setting setting = knowledge.effectiveSetting();
        List<IdentityView.Assertion> assertions = new ArrayList<>(IdentityView.textAssertions(cast));
        assertions.addAll(settingAssertions(cast, setting));
        assertions.addAll(knowledge.identities());
        IdentityView view = IdentityView.of(cast, assertions);

        Map<String, Referent> mentions = new LinkedHashMap<>();
        for (Mention m : cast.mentions()) {
            MentionLink l = cast.links().get(m.id());
            String corrected = knowledge.mentionCorrections().get(m.id());
            if (corrected != null && cast.entity(corrected).isPresent()) {
                mentions.put(m.id(), new Referent(m.id(), MentionLink.Status.LINKED, view.canonical(corrected), List.of(),
                        "AUTHOR", "mention:" + m.id()));
                continue;
            }
            mentions.put(m.id(), referent(m.id(), l, view));
        }

        Map<String, Speaker> speakers = new LinkedHashMap<>();
        for (QuoteAttribution q : cast.quotes()) {
            String corrected = knowledge.speakerCorrections().get(q.id());
            if (corrected != null && cast.entity(corrected).isPresent()) {
                String c = view.canonical(corrected);
                speakers.put(q.id(), new Speaker(q.id(), MentionLink.Status.LINKED, c, view.label(c), List.of(),
                        "AUTHOR", "speaker:" + q.id()));
                continue;
            }
            if (q.speaker() != null) {
                String c = view.canonical(q.speaker());
                speakers.put(q.id(), new Speaker(q.id(), q.speakerStatus(), c, view.label(c), List.of(),
                        c.equals(q.speaker()) && view.group(c).size() == 1 ? "TEXT" : "IDENTITY",
                        c.equals(q.speaker()) && view.group(c).size() == 1 ? null : cause(view, c)));
                continue;
            }
            Set<String> groups = new LinkedHashSet<>();
            for (String cand : q.candidates()) {
                groups.add(view.canonical(cand));
            }
            if (groups.size() == 1 && q.candidates().size() > 1) {
                String c = groups.iterator().next();
                speakers.put(q.id(), new Speaker(q.id(), MentionLink.Status.LINKED, c, view.label(c), List.of(),
                        "IDENTITY", cause(view, c)));
            } else {
                speakers.put(q.id(), new Speaker(q.id(), q.speakerStatus(), null, null, List.copyOf(groups), "TEXT", null));
            }
        }

        List<Finding> findings = EditorialChecks.run(new EditorialChecks.Inputs(analysis.book(), analysis.segmented(), cast,
                analysis.times(), analysis.events(), setting, view));
        List<Finding> kept = new ArrayList<>();
        for (Finding f : findings) {
            if (!"DISMISS".equals(knowledge.resolutions().get(f.id()))) {
                kept.add(f);
            }
        }
        List<Reinterpretation> re = reinterpret(analysis, journals, view, speakers, mentions);
        return new Retrospective(analysis, view, speakers, mentions, kept, re);
    }

    private static Referent referent(String mentionId, MentionLink l, IdentityView view) {
        if (l.status() == MentionLink.Status.LINKED) {
            String c = view.canonical(l.entityId());
            boolean changed = view.group(c).size() > 1;
            return new Referent(mentionId, MentionLink.Status.LINKED, c, List.of(), changed ? "IDENTITY" : "TEXT",
                    changed ? cause(view, c) : null);
        }
        Set<String> groups = new LinkedHashSet<>();
        for (String cand : l.candidateIds()) {
            groups.add(view.canonical(cand));
        }
        if (groups.size() == 1 && l.candidateIds().size() > 1) {
            String c = groups.iterator().next();
            return new Referent(mentionId, MentionLink.Status.LINKED, c, List.of(), "IDENTITY", cause(view, c));
        }
        return new Referent(mentionId, l.status(), null, List.copyOf(groups), "TEXT", null);
    }

    /**
     * Assertions from the setting's approved aliases, matched to entities by name. An alias the setting gives to
     * more than one canonical name ("Tam" for both Tam Gully and Tamsin Rook) says the name is shared, not that
     * those people are one, so it asserts nothing.
     */
    public static List<IdentityView.Assertion> settingAssertions(Cast cast, Setting setting) {
        List<IdentityView.Assertion> out = new ArrayList<>();
        Map<String, Set<String>> canonicals = new LinkedHashMap<>();
        for (Setting.Alias alias : setting.approvedAliases()) {
            canonicals.computeIfAbsent(Setting.fold(alias.alias()), k -> new LinkedHashSet<>())
                    .add(Setting.fold(alias.canonical()));
        }
        for (Setting.Alias alias : setting.approvedAliases()) {
            if (canonicals.get(Setting.fold(alias.alias())).size() > 1) {
                continue;
            }
            List<String> withAlias = entitiesNamed(cast, alias.alias());
            List<String> withName = entitiesNamed(cast, alias.canonical());
            for (String a : withAlias) {
                for (String b : withName) {
                    if (!a.equals(b)) {
                        out.add(new IdentityView.Assertion(a, b, true, IdentityView.Source.SETTING,
                                "setting alias " + alias.alias() + " = " + alias.canonical()));
                    }
                }
            }
        }
        return out;
    }

    private static List<String> entitiesNamed(Cast cast, String name) {
        List<String> out = new ArrayList<>();
        String key = Setting.fold(name);
        for (CastEntity e : cast.entities()) {
            boolean hit = Setting.fold(e.label()).equals(key);
            for (String n : e.names()) {
                hit |= Setting.fold(n).equals(key);
            }
            if (hit) {
                out.add(e.id());
            }
        }
        return out;
    }

    private static String cause(IdentityView view, String canonical) {
        Set<String> g = view.group(canonical);
        IdentityView.Assertion best = null;
        for (IdentityView.Assertion a : view.applied()) {
            if (a.same() && g.contains(a.a()) && g.contains(a.b())
                    && (best == null || a.source().ordinal() < best.source().ordinal())) {
                best = a;
            }
        }
        return best == null ? null : best.source().name() + ":" + best.reason();
    }

    // ----------------------------------------------------------------------------- reinterpretations

    @SuppressWarnings("unchecked")
    private static List<Reinterpretation> reinterpret(Analysis analysis, List<Journal> journals, IdentityView view,
                                                      Map<String, Speaker> speakers, Map<String, Referent> mentions) {
        Cast cast = analysis.cast();
        Book book = analysis.book();
        Map<String, Reinterpretation> out = new LinkedHashMap<>();

        // Identity groups.
        for (Map.Entry<String, Set<String>> g : view.merges().entrySet()) {
            Set<String> group = g.getValue();
            List<Integer> chapters = new ArrayList<>();
            boolean subsetSeen = false;
            StringBuilder first = new StringBuilder();
            for (Journal j : journals) {
                Set<String> present = new TreeSet<>();
                Map<String, String> labels = new LinkedHashMap<>();
                for (Map<String, Object> e : (List<Map<String, Object>>) j.content().get("cast")) {
                    if (group.contains((String) e.get("id"))) {
                        present.add((String) e.get("id"));
                        labels.put((String) e.get("id"), (String) e.get("label"));
                    }
                }
                if (present.isEmpty()) {
                    continue;
                }
                chapters.add(j.chapters());
                subsetSeen |= present.size() < group.size();
                if (!first.isEmpty()) {
                    first.append("; ");
                }
                first.append("after ").append(j.chapterId()).append(": ");
                first.append(present.size() == 1 ? "only " + quoteAll(labels.values())
                        : quoteAll(labels.values()) + " as separate characters");
                for (Map<String, Object> q : (List<Map<String, Object>>) j.content().get("identityQuestions")) {
                    if (present.contains((String) q.get("a")) && present.contains((String) q.get("b"))) {
                        first.append(" (open question: ").append(q.get("polarity")).append(", ").append(q.get("basis"))
                                .append(")");
                    }
                }
            }
            if (chapters.isEmpty()) {
                continue;
            }
            String c = cause(view, g.getKey());
            String label = view.label(g.getKey());
            List<Evidence> ev = new ArrayList<>();
            for (String id : group) {
                CastEntity e = cast.entity(id).orElseThrow();
                ev.add(Evidence.supports("FIRST_MENTION", "'" + e.label() + "' first appears", e.firstMention()));
            }
            ev.addAll(causeEvidence(book, cast, c));
            Reinterpretation.Kind kind = subsetSeen ? Reinterpretation.Kind.IDENTITY_REVEALED
                    : Reinterpretation.Kind.IDENTITY_MERGED;
            String id = "re:identity:" + String.join("+", group);
            out.put(id, new Reinterpretation(id, kind, g.getKey(), chapters, first.toString(),
                    "one person: " + label + " (" + quoteAll(labelsOf(cast, group)) + ")", sourceOf(c), refOf(c), ev));
        }

        // Speakers and names, journal by journal.
        Map<String, List<Integer>> chaptersOf = new LinkedHashMap<>();
        Map<String, Object[]> details = new LinkedHashMap<>();
        for (Journal j : journals) {
            for (Map<String, Object> s : (List<Map<String, Object>>) j.content().get("speakers")) {
                String qid = (String) s.get("quote");
                Speaker r = speakers.get(qid);
                if (r == null) {
                    continue;
                }
                String status = (String) s.get("status");
                String was = (String) s.get("speaker");
                Reinterpretation.Kind kind = null;
                if (!"LINKED".equals(status) && r.status() == MentionLink.Status.LINKED) {
                    kind = Reinterpretation.Kind.SPEAKER_RESOLVED;
                } else if (was != null && r.speaker() != null && !view.same(was, r.speaker())) {
                    kind = Reinterpretation.Kind.SPEAKER_CORRECTED;
                } else if (was != null && r.speaker() != null && !was.equals(view.labelEntity(r.speaker()))) {
                    kind = Reinterpretation.Kind.SPEAKER_IDENTIFIED;
                }
                if (kind == null) {
                    continue;
                }
                String id = "re:speaker:" + qid;
                chaptersOf.computeIfAbsent(id, k -> new ArrayList<>()).add(j.chapters());
                String firstText = "LINKED".equals(status) ? "spoken by " + labelOfJournal(j, was)
                        : status.toLowerCase(java.util.Locale.ROOT) + " among " + labelsOfJournal(j,
                        (List<String>) s.getOrDefault("candidates", List.of()));
                details.putIfAbsent(id, new Object[] {kind, qid, firstText, "spoken by " + r.label(), r});
            }
            for (Map<String, Object> n : (List<Map<String, Object>>) j.content().get("names")) {
                String mid = (String) n.get("mention");
                Referent r = mentions.get(mid);
                if (r == null) {
                    continue;
                }
                String status = (String) n.get("status");
                String was = (String) n.get("entity");
                Reinterpretation.Kind kind = null;
                if (!"LINKED".equals(status) && r.status() == MentionLink.Status.LINKED) {
                    kind = Reinterpretation.Kind.MENTION_RESOLVED;
                } else if (was != null && r.entity() != null && !view.same(was, r.entity())) {
                    kind = Reinterpretation.Kind.MENTION_CORRECTED;
                }
                if (kind == null) {
                    continue;
                }
                String id = "re:mention:" + mid;
                chaptersOf.computeIfAbsent(id, k -> new ArrayList<>()).add(j.chapters());
                String firstText = "LINKED".equals(status) ? "'" + n.get("text") + "' is " + labelOfJournal(j, was)
                        : "'" + n.get("text") + "' is " + status.toLowerCase(java.util.Locale.ROOT) + " among "
                        + labelsOfJournal(j, (List<String>) n.getOrDefault("candidates", List.of()));
                details.putIfAbsent(id, new Object[] {kind, mid, firstText,
                        "'" + n.get("text") + "' is " + view.label(r.entity()), r});
            }
        }
        for (Map.Entry<String, Object[]> d : details.entrySet()) {
            Object[] v = d.getValue();
            Reinterpretation.Kind kind = (Reinterpretation.Kind) v[0];
            String subject = (String) v[1];
            String causeRef;
            Citation subjectCite;
            if (v[4] instanceof Speaker s) {
                causeRef = s.causeRef();
                QuoteAttribution q = cast.quotes().stream().filter(x -> x.id().equals(subject)).findFirst().orElseThrow();
                subjectCite = q.content();
            } else {
                Referent r = (Referent) v[4];
                causeRef = r.causeRef();
                Mention m = cast.mention(subject).orElseThrow();
                subjectCite = Citations.of(book, m.paragraphId(), m.start(), m.end());
            }
            List<Evidence> ev = new ArrayList<>();
            ev.add(Evidence.supports("SUBJECT", "the passage whose reading changed", subjectCite));
            ev.addAll(causeEvidence(book, cast, causeRef));
            out.put(d.getKey(), new Reinterpretation(d.getKey(), kind, subject, chaptersOf.get(d.getKey()), (String) v[2],
                    (String) v[3], sourceOf(causeRef), refOf(causeRef), ev));
        }
        return new ArrayList<>(out.values());
    }

    private static List<Evidence> causeEvidence(Book book, Cast cast, String cause) {
        if (cause == null || !cause.startsWith("TEXT:")) {
            return List.of();
        }
        String proposalId = cause.substring("TEXT:".length());
        for (var p : cast.proposals()) {
            if (p.id().equals(proposalId)) {
                List<Evidence> out = new ArrayList<>();
                for (Evidence e : p.evidence()) {
                    out.add(Evidence.supports("REVELATION", e.note(), e.citation()));
                }
                return out;
            }
        }
        return List.of();
    }

    private static String sourceOf(String cause) {
        if (cause == null) {
            return "TEXT";
        }
        int i = cause.indexOf(':');
        String s = i < 0 ? cause : cause.substring(0, i);
        return s.equals("speaker") || s.equals("mention") ? "AUTHOR" : s;
    }

    private static String refOf(String cause) {
        if (cause == null) {
            return null;
        }
        if (cause.startsWith("speaker:") || cause.startsWith("mention:")) {
            return cause;
        }
        int i = cause.indexOf(':');
        return i < 0 ? cause : cause.substring(i + 1);
    }

    private static List<String> labelsOf(Cast cast, Set<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            out.add(cast.label(id));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static String labelOfJournal(Journal j, String id) {
        for (Map<String, Object> e : (List<Map<String, Object>>) j.content().get("cast")) {
            if (e.get("id").equals(id)) {
                return (String) e.get("label");
            }
        }
        return id;
    }

    private static String labelsOfJournal(Journal j, List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            out.add(labelOfJournal(j, id));
        }
        return quoteAll(out);
    }

    private static String quoteAll(java.util.Collection<String> labels) {
        List<String> q = new ArrayList<>();
        for (String l : labels) {
            q.add("'" + l + "'");
        }
        return String.join(", ", q);
    }

    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("schema", SCHEMA);
        m.put("documentId", analysis.book().documentId());
        m.put("bookRevision", analysis.book().revision());
        List<Object> groups = new ArrayList<>();
        for (Map.Entry<String, Set<String>> g : identity.merges().entrySet()) {
            Map<String, Object> x = Json.obj();
            x.put("representative", g.getKey());
            x.put("label", identity.label(g.getKey()));
            x.put("members", new ArrayList<>(g.getValue()));
            x.put("cause", cause(identity, g.getKey()));
            groups.add(x);
        }
        m.put("identityGroups", groups);
        List<Object> conflicts = new ArrayList<>();
        for (IdentityView.Assertion a : identity.conflicts()) {
            Map<String, Object> x = Json.obj();
            x.put("a", a.a());
            x.put("b", a.b());
            x.put("source", a.source().name());
            x.put("reason", a.reason());
            conflicts.add(x);
        }
        m.put("overriddenAssertions", conflicts);
        List<Object> sp = new ArrayList<>();
        for (Speaker s : speakers.values()) {
            Map<String, Object> x = Json.obj();
            x.put("quote", s.quoteId());
            x.put("status", s.status().name());
            if (s.speaker() != null) {
                x.put("speaker", s.speaker());
                x.put("label", s.label());
            }
            if (!s.candidates().isEmpty()) {
                x.put("candidates", s.candidates());
            }
            x.put("source", s.source());
            if (s.causeRef() != null) {
                x.put("cause", s.causeRef());
            }
            sp.add(x);
        }
        m.put("speakers", sp);
        List<Object> fs = new ArrayList<>();
        for (Finding f : findings) {
            fs.add(f.toJson());
        }
        m.put("findings", fs);
        List<Object> rs = new ArrayList<>();
        for (Reinterpretation r : reinterpretations) {
            rs.add(r.toJson());
        }
        m.put("reinterpretations", rs);
        return m;
    }
}
