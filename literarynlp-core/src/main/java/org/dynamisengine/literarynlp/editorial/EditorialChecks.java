package org.dynamisengine.literarynlp.editorial;

import java.text.Normalizer;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.events.TemporalExpressions;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.events.Verbs;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.Sentence;
import org.dynamisengine.literarynlp.text.Token;

/**
 * Editorial checks: near-spellings, travel times, ages, seasons, era dates, inferred years and
 * promises. Each check produces cited findings with a positive outcome too ({@code CONSISTENT}), so
 * controls are visible. Checks that need knowledge the text and setting do not supply say
 * {@code UNCERTAIN} rather than guessing.
 */
public final class EditorialChecks {
    private static final Set<String> COLD = Set.of("snow", "snowed", "snowing", "snows", "frost", "frosts", "frosted",
            "frozen", "ice", "iced", "sleet", "blizzard", "hoarfrost", "snowdrift", "snowdrifts");
    private static final Set<String> ELEVATION = Set.of("summit", "summits", "peak", "peaks", "heights", "mountaintop",
            "glacier", "glaciers");
    private static final Set<String> ARTIFICIAL_COLD = Set.of("ice-house", "icehouse", "cellar", "cold-store");
    private static final Set<String> PROMISE_VERBS = Set.of("meet", "take", "come", "bring", "return", "write", "send",
            "wait", "show", "help", "carry", "fetch", "find", "pay", "marry", "visit", "keep", "go");
    private static final Set<String> SYMMETRIC = Set.of("meet", "marry");
    private static final Set<String> WAS_WERE = Set.of("was", "were");
    private static final Set<String> IN_AT = Set.of("in", "at");
    private static final Set<String> NOT_AN_AGE = Set.of("o'clock", "dawn", "noon", "night", "days", "hours");

    private EditorialChecks() {
    }

    /** Inputs shared by the checks. */
    public record Inputs(Book book, Segmenter.SegmentedBook seg, Cast cast, List<TimeExpression> times,
                         List<Event> events, Setting setting, IdentityView identity) {
    }

    /** Runs every check. */
    public static List<Finding> run(Inputs in) {
        Timeline timeline = Timeline.of(in.times(), in.seg());
        // Built once for this call's (already scoped) inputs and dropped with it (LIT-002A P2).
        CheckIndex ix = CheckIndex.of(in);
        List<Finding> out = new ArrayList<>();
        out.addAll(spelling(in, ix));
        out.addAll(timeline.yearInferences());
        out.addAll(travel(in, timeline, ix));
        out.addAll(age(in, timeline, ix));
        out.addAll(season(in, timeline, ix));
        out.addAll(era(in));
        out.addAll(promises(in, ix));
        return out;
    }

    // ------------------------------------------------------------------------------------ spelling

    /** Damerau-Levenshtein distance (optimal string alignment) over code points. */
    public static int distance(String a, String b) {
        int[] x = a.codePoints().toArray();
        int[] y = b.codePoints().toArray();
        int[][] d = new int[x.length + 1][y.length + 1];
        for (int i = 0; i <= x.length; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= y.length; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= x.length; i++) {
            for (int j = 1; j <= y.length; j++) {
                int cost = x[i - 1] == y[j - 1] ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && x[i - 1] == y[j - 2] && x[i - 2] == y[j - 1]) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + cost);
                }
            }
        }
        return d[x.length][y.length];
    }

    static List<Finding> spelling(Inputs in, CheckIndex ix) {
        Map<String, List<Citation>> forms = new TreeMap<>();
        for (Mention m : in.cast().mentions()) {
            if (m.type() != Mention.Type.PROPER) {
                continue;
            }
            SegmentedParagraph p = in.seg().paragraph(m.paragraphId());
            for (int t = m.tokenStart(); t < m.tokenEnd(); t++) {
                Token tok = p.tokens().get(t);
                if (m.honorific() != null && t == m.tokenStart()) {
                    continue;
                }
                String form = Normalizer.normalize(tok.text(), Normalizer.Form.NFC);
                forms.computeIfAbsent(form, k -> new ArrayList<>())
                        .add(Citations.of(in.book(), p.paragraphId(), tok.start(), tok.end()));
            }
        }
        List<String> keys = new ArrayList<>(forms.keySet());
        List<Finding> out = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            for (int j = i + 1; j < keys.size(); j++) {
                String a = keys.get(i);
                String b = keys.get(j);
                if (a.equals(b)) {
                    continue;
                }
                String la = a.toLowerCase(Locale.ROOT);
                String lb = b.toLowerCase(Locale.ROOT);
                int min = Math.min(la.codePointCount(0, la.length()), lb.codePointCount(0, lb.length()));
                int dist = distance(la, lb);
                boolean near = dist == 1 && min >= 4 || dist == 2 && min >= 8;
                if (!near || la.equals(lb)) {
                    continue;
                }
                boolean approvedA = in.setting().isApproved(a);
                boolean approvedB = in.setting().isApproved(b);
                if (approvedA && approvedB || in.setting().isApprovedVariant(a, b)) {
                    continue;
                }
                int ca = forms.get(a).size();
                int cb = forms.get(b).size();
                String suspect = approvedA && !approvedB ? b : approvedB && !approvedA ? a : ca <= cb ? a : b;
                String other = suspect.equals(a) ? b : a;
                List<Evidence> ev = new ArrayList<>();
                for (Citation c : forms.get(suspect)) {
                    ev.add(Evidence.supports("RARE_FORM", "'" + suspect + "' as written", c));
                }
                ev.add(Evidence.supports("COMMON_FORM", "'" + other + "' as written (first of "
                        + forms.get(other).size() + ")", forms.get(other).getFirst()));
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("suspect", suspect);
                d.put("suspectCount", forms.get(suspect).size());
                d.put("other", other);
                d.put("otherCount", forms.get(other).size());
                d.put("editDistance", dist);
                d.put("otherApproved", in.setting().isApproved(other));
                boolean probable = in.setting().isApproved(other) || forms.get(other).size() >= 2 * forms.get(suspect).size();
                out.add(new Finding("spelling:" + other + "|" + suspect, Finding.Kind.SPELLING_CANDIDATE,
                        probable ? Finding.Severity.WARNING : Finding.Severity.UNCERTAIN,
                        "'" + suspect + "' (" + forms.get(suspect).size() + "×) differs from '" + other + "' ("
                                + forms.get(other).size() + "×) by " + dist + " letter" + (dist == 1 ? "" : "s"),
                        entitiesOfForms(in, ix, forms.get(suspect), forms.get(other)), ev, d));
            }
        }
        return out;
    }

    private static List<String> entitiesOfForms(Inputs in, CheckIndex ix, List<Citation> a, List<Citation> b) {
        List<String> out = new ArrayList<>();
        for (List<Citation> cs : List.of(a, b)) {
            for (Citation c : cs) {
                for (Mention m : ix.mentionsIn(c.paragraphId())) {
                    if (m.paragraphId().equals(c.paragraphId()) && m.start() <= c.start() && m.end() >= c.end()
                            && m.type() == Mention.Type.PROPER) {
                        MentionLink l = in.cast().links().get(m.id());
                        if (l != null && l.entityId() != null && !out.contains(l.entityId())) {
                            out.add(l.entityId());
                        }
                    }
                }
            }
        }
        return out;
    }

    // -------------------------------------------------------------------------------------- travel

    private record Stop(String entity, String place, boolean departure, java.time.LocalDate earliest,
                        java.time.LocalDate latest, Citation citation, List<Evidence> evidence, int order) {
    }

    static List<Finding> travel(Inputs in, Timeline timeline, CheckIndex ix) {
        List<Stop> stops = new ArrayList<>();
        int order = 0;
        for (Event e : in.events()) {
            boolean dep = Verbs.DEPART.contains(e.predicate());
            boolean arr = Verbs.ARRIVE.contains(e.predicate());
            if (!dep && !arr || e.stance() == Event.Stance.ASSERTED_BY_CHARACTER || e.subject() == null
                    || e.objectText() == null || e.polarity() != Event.Polarity.POSITIVE) {
                continue;
            }
            String place = placeName(in, e.objectText());
            if (place == null) {
                continue;
            }
            Stop s = stopFor(in, timeline, e.subject(), place, dep, e.time(), e.sentence(), e.trigger(), order++);
            if (s != null) {
                stops.add(s);
            }
        }
        // "X was back in Y"
        for (SegmentedParagraph p : in.seg().paragraphs()) {
            List<Token> ts = p.tokens();
            for (int i = 0; i + 3 < ts.size(); i++) {
                if (p.inQuote(i) || !WAS_WERE.contains(ts.get(i).key()) || !ts.get(i + 1).key().equals("back")
                        || !IN_AT.contains(ts.get(i + 2).key())) {
                    continue;
                }
                Sentence s = p.sentenceOf(i);
                Mention subject = null;
                for (Mention m : ix.mentionsIn(p.paragraphId())) {
                    if (m.paragraphId().equals(p.paragraphId()) && m.sentence() == s.index() && m.tokenEnd() <= i
                            && !m.inQuote()) {
                        subject = m;
                    }
                }
                MentionLink l = subject == null ? null : in.cast().links().get(subject.id());
                if (l == null || l.status() != MentionLink.Status.LINKED) {
                    continue;
                }
                String rest = p.text().substring(ts.get(i + 3).start());
                String place = placeName(in, rest);
                if (place == null) {
                    continue;
                }
                TimeExpression rel = null;
                for (TimeExpression t : ix.timesIn(p.paragraphId())) {
                    if (t.citation().paragraphId().equals(p.paragraphId()) && t.sentenceIndex() == s.index()
                            && t.kind() == TimeExpression.Kind.RELATIVE) {
                        rel = t;
                    }
                }
                Citation trig = Citations.of(in.book(), p.paragraphId(), ts.get(i).start(), ts.get(i + 2).end());
                Stop st = stopFor(in, timeline, l.entityId(), place, false, rel,
                        Citations.of(in.book(), p.paragraphId(), s.start(), s.end()), trig, order++);
                if (st != null) {
                    stops.add(st);
                }
            }
        }
        stops.sort(java.util.Comparator.comparingInt(s -> in.seg().paragraph(s.citation().paragraphId()).globalIndex() * 100000
                + s.citation().start()));
        List<Finding> out = new ArrayList<>();
        Map<String, Stop> last = new LinkedHashMap<>();
        for (Stop s : stops) {
            String who = in.identity().canonical(s.entity());
            Stop prev = last.get(who);
            last.put(who, s);
            if (prev == null || s.departure() || Setting.fold(prev.place()).equals(Setting.fold(s.place()))) {
                continue;
            }
            var route = in.setting().route(prev.place(), s.place());
            if (route.isEmpty() || prev.earliest() == null || s.earliest() == null) {
                continue;
            }
            long minDays = ChronoUnit.DAYS.between(prev.latest(), s.earliest());
            long maxDays = ChronoUnit.DAYS.between(prev.earliest(), s.latest());
            int required = route.get().minimumDays();
            Finding.Severity sev;
            String msg;
            String who2 = in.identity().label(who);
            if (maxDays < required) {
                sev = Finding.Severity.WARNING;
                msg = who2 + " travels " + prev.place() + " to " + s.place() + " in " + (minDays == maxDays ? minDays
                        : minDays + "–" + maxDays) + " day(s); the setting needs at least " + required;
            } else if (minDays >= required) {
                sev = Finding.Severity.CONSISTENT;
                msg = who2 + " travels " + prev.place() + " to " + s.place() + " in " + (minDays == maxDays ? minDays
                        : minDays + "–" + maxDays) + " day(s); at least " + required + " needed: consistent";
            } else {
                sev = Finding.Severity.UNCERTAIN;
                msg = who2 + " travels " + prev.place() + " to " + s.place() + " in between " + minDays + " and " + maxDays
                        + " days; at least " + required + " needed: the text does not settle it";
            }
            List<Evidence> ev = new ArrayList<>(prev.evidence());
            ev.addAll(s.evidence());
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("from", prev.place());
            d.put("to", s.place());
            d.put("minDays", minDays);
            d.put("maxDays", maxDays);
            d.put("requiredDays", required);
            d.put("mode", route.get().mode());
            d.put("start", prev.earliest().toString());
            d.put("end", s.latest().toString());
            List<String> ents = new ArrayList<>(List.of(prev.entity()));
            if (!ents.contains(s.entity())) {
                ents.add(s.entity());
            }
            out.add(new Finding("travel:" + s.citation().locator(), Finding.Kind.TRAVEL, sev, msg, ents, ev, d));
        }
        return out;
    }

    private static Stop stopFor(Inputs in, Timeline timeline, String entity, String place, boolean departure,
                                TimeExpression time, Citation sentence, Citation trigger, int order) {
        List<Evidence> ev = new ArrayList<>();
        ev.add(Evidence.supports(departure ? "DEPARTURE" : "ARRIVAL", (departure ? "leaves " : "arrives at ") + place, sentence));
        java.time.LocalDate earliest = null;
        java.time.LocalDate latest = null;
        if (time != null) {
            Timeline.Resolved r = timeline.resolve(time);
            if (r != null) {
                earliest = r.date();
                latest = r.date();
                ev.add(Evidence.supports("DATE", "dated '" + time.citation().text() + "'", time.citation()));
                if (r.yearInferred()) {
                    ev.add(Evidence.supports("YEAR_SOURCE", "year taken from '" + r.yearSource().citation().text() + "'",
                            r.yearSource().citation()));
                }
            } else if (time.kind() == TimeExpression.Kind.RELATIVE && time.minDays() != null && time.direction() > 0) {
                int pi = in.seg().paragraph(time.citation().paragraphId()).globalIndex();
                Timeline.Resolved anchor = timeline.latestBefore(pi, time.citation().start(), in.seg());
                Timeline.Resolved nearest = timeline.nearestBefore(pi, time.citation().start());
                if (anchor != null) {
                    // The text does not say which date "later" counts from. When the date just before it and
                    // the latest date so far differ, the span covers both readings.
                    Timeline.Resolved from = nearest != null && nearest.date().isBefore(anchor.date()) ? nearest : anchor;
                    earliest = from.date().plusDays(time.minDays());
                    latest = anchor.date().plusDays(time.maxDays());
                    ev.add(Evidence.supports("RELATIVE_TIME", "'" + time.citation().text() + "' counts from '"
                            + from.expression().citation().text() + "'"
                            + (from == anchor ? "" : " or '" + anchor.expression().citation().text() + "'")
                            + " (" + time.minDays() + "–" + time.maxDays()
                            + " days" + (time.exact() ? "" : ", a vague span") + ")", time.citation()));
                    if (from != anchor) {
                        ev.add(Evidence.supports("ANCHOR_DATE", "the date just before it", from.expression().citation()));
                    }
                    ev.add(Evidence.supports("ANCHOR_DATE", "the latest date before it", anchor.expression().citation()));
                }
            }
        }
        return new Stop(entity, place, departure, earliest, latest, trigger, ev, order);
    }

    /** The setting place named at the start of {@code text}, or a capitalised word sequence there. */
    private static String placeName(Inputs in, String text) {
        String t = text.trim();
        for (Setting.Place p : in.setting().places()) {
            if (t.regionMatches(true, 0, p.name(), 0, p.name().length())) {
                return p.name();
            }
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\p{Lu}[\\p{L}\\p{M}'’-]+(?: \\p{Lu}[\\p{L}\\p{M}'’-]+)*)").matcher(t);
        return m.find() ? m.group(1) : null;
    }

    // ----------------------------------------------------------------------------------------- age

    static List<Finding> age(Inputs in, Timeline timeline, CheckIndex ix) {
        Map<String, Object[]> births = new LinkedHashMap<>();
        List<Finding> out = new ArrayList<>();
        for (SegmentedParagraph p : in.seg().paragraphs()) {
            List<Token> ts = p.tokens();
            for (int i = 0; i + 3 < ts.size(); i++) {
                if (!p.inQuote(i) && ts.get(i).key().equals("was") && ts.get(i + 1).key().equals("born")
                        && ts.get(i + 2).key().equals("in") && ts.get(i + 3).kind() == Token.Kind.NUMBER) {
                    String who = subjectBefore(in, ix, p, i);
                    Integer year = parse(ts.get(i + 3).text());
                    if (who != null && year != null) {
                        births.put(in.identity().canonical(who), new Object[] {year,
                                Citations.of(in.book(), p.paragraphId(), ts.get(i + 1).start(), ts.get(i + 3).end())});
                    }
                }
            }
        }
        for (SegmentedParagraph p : in.seg().paragraphs()) {
            List<Token> ts = p.tokens();
            for (int i = 0; i + 1 < ts.size(); i++) {
                if (p.inQuote(i)) {
                    continue;
                }
                Integer stated = null;
                int ageEnd = -1;
                if ((ts.get(i).key().equals("at") || ts.get(i).key().equals("aged"))) {
                    stated = TemporalExpressions.numberValue(ts.get(i + 1));
                    ageEnd = i + 2;
                    if (stated != null && ageEnd < ts.size() && NOT_AN_AGE.contains(ts.get(ageEnd).key())) {
                        stated = null;
                    }
                }
                if (stated == null || stated < 1 || stated > 120 || ts.get(i + 1).kind() == Token.Kind.NUMBER && ts.get(i + 1).text().length() == 4) {
                    continue;
                }
                Sentence s = p.sentenceOf(i);
                String who = sentenceSubject(in, ix, p, s, i);
                if (who == null) {
                    continue;
                }
                Object[] birth = births.get(in.identity().canonical(who));
                if (birth == null) {
                    continue;
                }
                Citation ageCite = Citations.of(in.book(), p.paragraphId(), ts.get(i).start(), ts.get(ageEnd - 1).end());
                Integer refYear = null;
                Citation refCite = null;
                for (TimeExpression t : ix.timesIn(p.paragraphId())) {
                    if (t.citation().paragraphId().equals(p.paragraphId()) && t.sentenceIndex() == s.index() && t.year() != null) {
                        refYear = t.year();
                        refCite = t.citation();
                    }
                }
                if (refYear == null) {
                    TimeExpression src = timeline.yearSourceBefore(p.globalIndex(), ts.get(i).start(), in.seg());
                    if (src != null) {
                        refYear = src.year();
                        refCite = src.citation();
                    }
                }
                List<Evidence> ev = new ArrayList<>();
                ev.add(Evidence.supports("BIRTH", "born in " + birth[0], (Citation) birth[1]));
                ev.add(Evidence.supports("STATED_AGE", "age " + stated, ageCite));
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("birthYear", birth[0]);
                d.put("statedAge", stated);
                String label = in.identity().label(in.identity().canonical(who));
                if (refYear == null) {
                    out.add(new Finding("age:" + ageCite.locator(), Finding.Kind.AGE, Finding.Severity.UNCERTAIN,
                            label + " is " + stated + " but no year is given to check against", List.of(who), ev, d));
                    continue;
                }
                ev.add(Evidence.supports("REFERENCE_YEAR", "the year in force is " + refYear, refCite));
                int expected = refYear - (Integer) birth[0];
                d.put("referenceYear", refYear);
                d.put("expectedAge", expected);
                boolean ok = Math.abs(expected - stated) <= 1;
                out.add(new Finding("age:" + ageCite.locator(), Finding.Kind.AGE,
                        ok ? Finding.Severity.CONSISTENT : Finding.Severity.WARNING,
                        label + " is " + stated + " in " + refYear + "; born " + birth[0] + " gives " + expected
                                + (ok ? ": consistent" : ""), List.of(who), ev, d));
            }
        }
        return out;
    }

    private static Integer parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String subjectBefore(Inputs in, CheckIndex ix, SegmentedParagraph p, int token) {
        String who = null;
        for (Mention m : ix.mentionsIn(p.paragraphId())) {
            if (m.paragraphId().equals(p.paragraphId()) && m.tokenEnd() <= token && !m.inQuote()
                    && m.sentence() == p.sentenceOf(token).index()) {
                MentionLink l = in.cast().links().get(m.id());
                who = l != null && l.status() == MentionLink.Status.LINKED ? l.entityId() : null;
            }
        }
        return who;
    }

    private static String sentenceSubject(Inputs in, CheckIndex ix, SegmentedParagraph p, Sentence s, int near) {
        String best = null;
        for (Mention m : ix.mentionsIn(p.paragraphId())) {
            if (!m.paragraphId().equals(p.paragraphId()) || m.sentence() != s.index() || m.inQuote()) {
                continue;
            }
            MentionLink l = in.cast().links().get(m.id());
            if (l != null && l.status() == MentionLink.Status.LINKED && m.kind() != Mention.Kind.ANIMAL) {
                if (best == null || m.tokenStart() < near) {
                    best = l.entityId();
                }
                if (m.tokenStart() > near) {
                    break;
                }
            }
        }
        return best;
    }

    // -------------------------------------------------------------------------------------- season

    static List<Finding> season(Inputs in, Timeline timeline, CheckIndex ix) {
        List<Finding> out = new ArrayList<>();
        for (SegmentedParagraph p : in.seg().paragraphs()) {
            List<Token> ts = p.tokens();
            for (Sentence s : p.sentences()) {
                int clue = -1;
                for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
                    if (!p.inQuote(i) && COLD.contains(ts.get(i).key())) {
                        clue = i;
                        break;
                    }
                }
                if (clue < 0) {
                    continue;
                }
                Citation sentence = Citations.of(in.book(), p.paragraphId(), s.start(), s.end());
                Citation clueCite = Citations.of(in.book(), p.paragraphId(), ts.get(clue).start(), ts.get(clue).end());
                TimeExpression month = null;
                for (TimeExpression t : ix.timesIn(p.paragraphId())) {
                    if (t.citation().paragraphId().equals(p.paragraphId()) && t.month() != null
                            && (t.sentenceIndex() == s.index() || t.sentenceIndex() == s.index() - 1)) {
                        month = t;
                    }
                }
                String placeName = null;
                Citation placeCite = null;
                for (Setting.Place pl : in.setting().places()) {
                    int at = p.text().indexOf(pl.name(), s.start());
                    if (at >= 0 && at < s.end()) {
                        if (placeName == null || pl.name().length() > placeName.length()) {
                            placeName = pl.name();
                            placeCite = Citations.of(in.book(), p.paragraphId(), at, at + pl.name().length());
                        }
                    }
                }
                List<Evidence> ev = new ArrayList<>();
                ev.add(Evidence.supports("COLD_CLUE", "'" + ts.get(clue).text() + "'", clueCite));
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("clue", ts.get(clue).text());
                String id = "season:" + clueCite.locator();
                if (month == null) {
                    continue;
                }
                ev.add(Evidence.supports("MONTH", "month '" + month.citation().text() + "'", month.citation()));
                d.put("month", month.month());
                if (in.setting().calendar() == null) {
                    out.add(new Finding(id, Finding.Kind.SEASON, Finding.Severity.UNCERTAIN,
                            "'" + ts.get(clue).text() + "' in " + month.citation().text()
                                    + ": the setting names no calendar, so the season cannot be checked", List.of(), ev, d));
                    continue;
                }
                if (placeName == null) {
                    out.add(new Finding(id, Finding.Kind.SEASON, Finding.Severity.UNCERTAIN,
                            "'" + ts.get(clue).text() + "' in " + month.citation().text()
                                    + ": no place from the setting is named, so the season cannot be checked", List.of(), ev, d));
                    continue;
                }
                Setting.Place place = in.setting().place(placeName).orElseThrow();
                ev.add(Evidence.supports("PLACE", placeName + " (" + place.hemisphere() + ", " + place.climate() + ")", placeCite));
                d.put("place", placeName);
                d.put("hemisphere", place.hemisphere());
                boolean south = "SOUTH".equalsIgnoreCase(place.hemisphere());
                int mo = month.month();
                boolean summer = south ? mo == 12 || mo <= 2 : mo >= 6 && mo <= 8;
                if (!summer) {
                    out.add(new Finding(id, Finding.Kind.SEASON, Finding.Severity.CONSISTENT,
                            "'" + ts.get(clue).text() + "' in " + month.citation().text() + " at " + placeName
                                    + " is in season", List.of(), ev, d));
                    continue;
                }
                boolean elevated = false;
                boolean artificial = false;
                for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
                    String k = ts.get(i).key();
                    elevated |= ELEVATION.contains(k) || k.equals("above") && i > s.tokenStart() && ts.get(i - 1).key().equals("far");
                    artificial |= ARTIFICIAL_COLD.contains(k) || k.equals("house") && i > 0 && ts.get(i - 1).key().equals("ice");
                }
                if (elevated || artificial || place.features().contains("PERENNIAL_SNOW_ON_SUMMIT") && elevated) {
                    out.add(new Finding(id, Finding.Kind.SEASON, Finding.Severity.CONSISTENT,
                            "'" + ts.get(clue).text() + "' in " + month.citation().text() + " at " + placeName + " is "
                                    + (artificial ? "kept cold artificially" : "at altitude") + ", not a seasonal error",
                            List.of(), ev, d));
                } else {
                    out.add(new Finding(id, Finding.Kind.SEASON, Finding.Severity.WARNING,
                            "'" + ts.get(clue).text() + "' in " + month.citation().text() + " at " + placeName
                                    + " falls in " + (south ? "southern" : "northern") + " summer", List.of(), ev, d));
                }
            }
        }
        return out;
    }

    // ----------------------------------------------------------------------------------------- era

    static List<Finding> era(Inputs in) {
        List<Finding> out = new ArrayList<>();
        for (TimeExpression t : in.times()) {
            if (t.kind() != TimeExpression.Kind.ERA) {
                continue;
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("era", t.era());
            d.put("eraYear", t.eraYear());
            d.put("written", t.citation().text());
            out.add(new Finding("era:" + t.citation().locator(), Finding.Kind.ERA_DATE, Finding.Severity.INFO,
                    "'" + t.citation().text() + "' is kept as written; it is not converted to the "
                            + (in.setting().calendar() != null ? in.setting().calendar().toLowerCase(Locale.ROOT) : "story's")
                            + " calendar", List.of(), List.of(Evidence.supports("ERA_DATE", "era date as written", t.citation())), d));
        }
        return out;
    }

    // ------------------------------------------------------------------------------------ promises

    static List<Finding> promises(Inputs in, CheckIndex ix) {
        List<Finding> out = new ArrayList<>();
        for (QuoteAttribution q : in.cast().quotes()) {
            if (q.depth() != 0) {
                continue;
            }
            SegmentedParagraph p = in.seg().paragraph(q.content().paragraphId());
            List<Token> ts = p.tokens();
            int from = p.tokenStartingAt(q.content().start());
            if (from < 0) {
                continue;
            }
            String action = null;
            int actionToken = -1;
            for (int i = from; i < ts.size() && ts.get(i).end() <= q.content().end(); i++) {
                String k = ts.get(i).key();
                boolean firstPersonFuture = k.equals("i'll") || k.equals("we'll")
                        || (k.equals("i") || k.equals("we")) && i + 1 < ts.size()
                        && Set.of("will", "shall", "promise").contains(ts.get(i + 1).key());
                if (!firstPersonFuture) {
                    continue;
                }
                int v = k.endsWith("'ll") ? i + 1 : i + 2;
                if (v < ts.size() && ts.get(v).key().equals("to")) {
                    v++;
                }
                if (v < ts.size()) {
                    String lemma = Verbs.lemma(ts.get(v).key());
                    if (lemma != null && PROMISE_VERBS.contains(lemma)) {
                        action = lemma;
                        actionToken = v;
                        break;
                    }
                }
            }
            if (action == null || q.speaker() == null) {
                continue;
            }
            String promiser = in.identity().canonical(q.speaker());
            String promisee = q.addressees().size() == 1 ? in.identity().canonical(q.addressees().getFirst()) : null;
            List<Evidence> ev = new ArrayList<>();
            ev.add(Evidence.supports("PROMISE", in.identity().label(promiser) + " promises to " + action, q.content()));
            Finding.Severity sev = Finding.Severity.UNCERTAIN;
            String status = "OUTSTANDING";
            int qIndex = p.globalIndex();
            // The first event, in input order, that shows the promise kept or broken. Only events with the
            // promised predicate whose subject is the promiser (or, for a symmetric action, the promisee)
            // can qualify, so only those two lists are scanned; the earlier of their first matches is the
            // first match overall.
            List<List<CheckIndex.Placed>> lists = new ArrayList<>();
            lists.add(ix.events(action, promiser));
            if (SYMMETRIC.contains(action) && promisee != null && !promisee.equals(promiser)) {
                lists.add(ix.events(action, promisee));
            }
            Event outcome = null;
            int outcomeOrder = Integer.MAX_VALUE;
            for (List<CheckIndex.Placed> list : lists) {
                for (int k = ix.firstAfter(list, qIndex, q.content().end()); k < list.size(); k++) {
                    CheckIndex.Placed placed = list.get(k);
                    if (placed.order() > outcomeOrder) {
                        break;
                    }
                    Event e = placed.event();
                    int ei = placed.paragraph();
                    if (ei < qIndex || ei == qIndex && e.trigger().start() <= q.content().end()) {
                        continue;
                    }
                    if (e.stance() == Event.Stance.ASSERTED_BY_CHARACTER || !action.equals(e.predicate())
                            || e.modality() != Event.Modality.ACTUAL || e.subject() == null) {
                        continue;
                    }
                    String subj = in.identity().canonical(e.subject());
                    String obj = e.object() != null ? in.identity().canonical(e.object()) : null;
                    boolean bySubject = subj.equals(promiser) && (promisee == null || promisee.equals(obj) || obj == null);
                    boolean symmetric = SYMMETRIC.contains(action) && promisee != null && subj.equals(promisee) && promiser.equals(obj);
                    if (!bySubject && !symmetric) {
                        continue;
                    }
                    outcome = e;
                    outcomeOrder = placed.order();
                    break;
                }
            }
            if (outcome != null) {
                Event e = outcome;
                if (e.polarity() == Event.Polarity.POSITIVE) {
                    status = "FULFILLED";
                    sev = Finding.Severity.CONSISTENT;
                    ev.add(Evidence.supports("KEPT", "the text shows it happen", e.sentence()));
                } else {
                    status = "BROKEN";
                    sev = Finding.Severity.WARNING;
                    ev.add(Evidence.supports("BROKEN", "the text says it did not happen", e.sentence()));
                }
            }
            if (status.equals("OUTSTANDING")) {
                // Every later "wait" by the promiser or the promisee, in input order.
                List<CheckIndex.Placed> waits = new ArrayList<>();
                for (String who : promisee == null || promisee.equals(promiser) ? List.of(promiser) : List.of(promiser, promisee)) {
                    List<CheckIndex.Placed> list = ix.events("wait", who);
                    waits.addAll(list.subList(ix.firstAfter(list, qIndex, -1), list.size()));
                }
                waits.sort(java.util.Comparator.comparingInt(CheckIndex.Placed::order));
                for (CheckIndex.Placed placed : waits) {
                    Event e = placed.event();
                    int ei = placed.paragraph();
                    if (ei <= qIndex || e.subject() == null || !"wait".equals(e.predicate())) {
                        continue;
                    }
                    String subj = in.identity().canonical(e.subject());
                    if (subj.equals(promisee) || subj.equals(promiser)) {
                        ev.add(Evidence.against("WAITED", in.identity().label(subj) + " waited; the meeting is not shown",
                                e.sentence()));
                    }
                }
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("status", status);
            d.put("promiser", promiser);
            if (promisee != null) {
                d.put("promisee", promisee);
            }
            d.put("action", action);
            d.put("actionWord", ts.get(actionToken).text());
            List<String> ents = new ArrayList<>(List.of(promiser));
            if (promisee != null) {
                ents.add(promisee);
            }
            out.add(new Finding("promise:" + q.content().locator(), Finding.Kind.PROMISE, sev,
                    in.identity().label(promiser) + " promised to " + action
                            + (promisee != null ? " " + in.identity().label(promisee) : "") + ": " + status.toLowerCase(Locale.ROOT),
                    ents, ev, d));
        }
        return out;
    }

}
