package org.dynamisengine.literarynlp.revision;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.span.ByteSpan;
import org.dynamisengine.literarynlp.span.ItemSpan;
import org.dynamisengine.literarynlp.span.TextItem;

/**
 * K5 alignment of an anchored occurrence from one revision to the next. Every result carries a kind,
 * candidates, lineage and a proof. Unchanged prefix and suffix give SAME and SHIFTED; a bounded,
 * grapheme-aligned token diff of the changed window gives SHIFTED, EDITED or SPLIT; relocation is
 * MOVED only when the quote and its own paragraph context both match exactly once. A text-only match is
 * AMBIGUOUS: search alone never transfers a decision.
 */
public final class Alignment {
    /** Largest edit distance (in tokens) the diff explores before giving up on the window. */
    public static final int MAX_EDIT = 2000;
    /** Context kept on each side of an anchor, in UTF-16 units, within its paragraph. */
    public static final int CONTEXT = 160;

    /** K5 kinds. */
    public enum Kind { SAME, SHIFTED, MOVED, EDITED, SPLIT, MERGED, DELETED, AMBIGUOUS }

    /**
     * An anchor: an exact occurrence with its quote and paragraph-bounded context.
     *
     * @param item     item key
     * @param revision item revision
     * @param span     byte span
     * @param quote    exact text
     * @param before   paragraph text before the span (at most {@link #CONTEXT} units)
     * @param after    paragraph text after the span (at most {@link #CONTEXT} units)
     */
    public record Anchor(String item, TypedDigest revision, ByteSpan span, String quote, String before, String after) {
        /** Captures an anchor from an item. */
        public static Anchor of(TextItem t, ByteSpan span) {
            int[] r = t.utf16Range(span);
            String text = t.text();
            return new Anchor(t.key(), t.revision(), span, text.substring(r[0], r[1]), Alignment.before(text, r[0]),
                    Alignment.after(text, r[1]));
        }

        /** The anchor as an item span. */
        public ItemSpan itemSpan() {
            return new ItemSpan(item, revision, span);
        }

        /** Canonical form. */
        public Map<String, Object> toCanonical() {
            Map<String, Object> m = new LinkedHashMap<>(itemSpan().toCanonical());
            m.put("quote", quote);
            m.put("before", before);
            m.put("after", after);
            return m;
        }
    }

    /**
     * A candidate location in the new revision.
     *
     * @param item     item key
     * @param revision item revision
     * @param span     byte span
     * @param text     its text
     */
    public record Candidate(String item, TypedDigest revision, ByteSpan span, String text) {
        /** As an item span. */
        public ItemSpan itemSpan() {
            return new ItemSpan(item, revision, span);
        }
    }

    /**
     * Why the kind was assigned.
     *
     * @param method        unchanged-revision, unchanged-prefix, unchanged-suffix, token-diff, quote-and-context,
     *                      text-only or none
     * @param beforeMatches paragraph context before matches
     * @param afterMatches  paragraph context after matches
     * @param retained      anchor tokens retained by the diff
     * @param total         anchor tokens
     * @param notes         further explanation
     */
    public record Proof(String method, boolean beforeMatches, boolean afterMatches, int retained, int total,
                        List<String> notes) {
        /** Copies. */
        public Proof {
            notes = List.copyOf(notes);
        }
    }

    /**
     * One lineage step.
     *
     * @param from old location
     * @param to   new location
     * @param kind kind
     */
    public record Step(ItemSpan from, ItemSpan to, Kind kind) {
    }

    /**
     * Alignment result.
     *
     * @param anchor     the anchor
     * @param kind       kind
     * @param candidates candidate locations
     * @param lineage    verified lineage (empty unless one target is proven)
     * @param proof      proof
     */
    public record Result(Anchor anchor, Kind kind, List<Candidate> candidates, List<Step> lineage, Proof proof) {
        /** Copies. */
        public Result {
            candidates = List.copyOf(candidates);
            lineage = List.copyOf(lineage);
        }

        /** The single proven target, when there is one. */
        public Optional<Candidate> target() {
            return switch (kind) {
                case SAME, SHIFTED, MOVED, EDITED, MERGED -> Optional.of(candidates.getFirst());
                default -> Optional.empty();
            };
        }
    }

    private Alignment() {
    }

    static String before(String text, int at) {
        int start = Math.max(0, at - CONTEXT);
        int nl = Math.max(text.lastIndexOf('\n', at - 1), text.lastIndexOf('\u2029', at - 1));
        if (nl >= start) {
            start = nl + 1;
        }
        if (start > 0 && start < text.length() && Character.isLowSurrogate(text.charAt(start))) {
            start++;
        }
        return text.substring(Math.min(start, at), at);
    }

    static String after(String text, int at) {
        int end = Math.min(text.length(), at + CONTEXT);
        for (int i = at; i < end; i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\u2029') {
                end = i;
                break;
            }
        }
        if (end < text.length() && end > at && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(at, end);
    }

    /** Aligns several anchors and marks anchors that now share one edited region as MERGED. */
    public static List<Result> alignAll(List<Anchor> anchors, Map<String, TextItem> before, Map<String, TextItem> after) {
        List<Result> out = new ArrayList<>();
        for (Anchor a : anchors) {
            out.add(align(a, before, after));
        }
        for (int i = 0; i < out.size(); i++) {
            for (int j = i + 1; j < out.size(); j++) {
                Result x = out.get(i);
                Result y = out.get(j);
                if (x.target().isEmpty() || y.target().isEmpty()) {
                    continue;
                }
                Candidate cx = x.target().get();
                Candidate cy = y.target().get();
                TextItem ox = before.get(x.anchor().item());
                TextItem oy = before.get(y.anchor().item());
                int px = paragraph(ox.text(), ox.utf16Range(x.anchor().span())[0]);
                int py = paragraph(oy.text(), oy.utf16Range(y.anchor().span())[0]);
                boolean separate = !x.anchor().item().equals(y.anchor().item()) || px != py;
                TextItem t = after.get(cx.item());
                boolean together = cx.item().equals(cy.item()) && paragraph(t.text(), t.utf16Range(cx.span())[0])
                        == paragraph(t.text(), t.utf16Range(cy.span())[0]);
                if (separate && together) {
                    out.set(i, merged(x, cx));
                    out.set(j, merged(y, cy));
                }
            }
        }
        return out;
    }

    private static Result merged(Result r, Candidate c) {
        List<String> notes = new ArrayList<>(r.proof().notes());
        notes.add("the anchor's paragraph was merged with another anchored paragraph");
        return new Result(r.anchor(), Kind.MERGED, List.of(c), List.of(new Step(r.anchor().itemSpan(), c.itemSpan(),
                Kind.MERGED)), new Proof(r.proof().method(), r.proof().beforeMatches(), r.proof().afterMatches(),
                r.proof().retained(), r.proof().total(), notes));
    }

    /**
     * Relocates an anchor whose old revision is unavailable: SAME when the item still has that revision,
     * otherwise by quote and paragraph context only (MOVED, AMBIGUOUS or DELETED; never EDITED).
     */
    public static Result relocate(Anchor a, Map<String, TextItem> after) {
        TextItem now = after.get(a.item());
        if (now != null && now.revision().equals(a.revision())) {
            Candidate c = new Candidate(now.key(), now.revision(), a.span(), a.quote());
            return single(a, Kind.SAME, c, new Proof("unchanged-revision", true, true, 0, 0, List.of()));
        }
        List<String> notes = new ArrayList<>();
        notes.add("the anchored revision is unavailable; relocated by quote and context only");
        return search(a, after, notes);
    }

    /** Aligns one anchor. */
    public static Result align(Anchor a, Map<String, TextItem> before, Map<String, TextItem> after) {
        ALIGNMENTS.increment();
        TextItem old = before.get(a.item());
        if (old == null || !old.revision().equals(a.revision())) {
            throw new IllegalArgumentException("the anchor does not belong to the old revision");
        }
        TextItem now = after.get(a.item());
        if (now != null && now.revision().equals(old.revision())) {
            Candidate c = new Candidate(now.key(), now.revision(), a.span(), a.quote());
            return single(a, Kind.SAME, c, new Proof("unchanged-revision", true, true, 0, 0, List.of()));
        }
        List<String> notes = new ArrayList<>();
        if (now != null) {
            Result r = inItem(a, old, now, before, after, notes);
            if (r != null) {
                return r;
            }
        } else {
            notes.add("the item is no longer present");
        }
        return search(a, after, notes);
    }

    private static boolean hasBreak(String t) {
        return t.indexOf('\n') >= 0 || t.indexOf('\u2029') >= 0;
    }

    /** True when another old occurrence of the same quote had exactly this context. */
    private static boolean explainedByAnother(Anchor a, Map<String, TextItem> before, String ctxBefore, String ctxAfter) {
        for (TextItem t : before.values()) {
            String text = t.text();
            int at = -1;
            while ((at = text.indexOf(a.quote(), at + 1)) >= 0) {
                boolean self = t.key().equals(a.item()) && t.byteAt(at) == a.span().start();
                if (!self && before(text, at).equals(ctxBefore) && after(text, at + a.quote().length()).equals(ctxAfter)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contextHolds(Anchor a, String n, int s, int e) {
        return s >= 0 && e <= n.length() && n.substring(s, e).equals(a.quote()) && before(n, s).equals(a.before())
                && after(n, e).equals(a.after());
    }

    private static int paragraph(String text, int at) {
        int k = 0;
        for (int i = 0; i < at && i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\u2029') {
                k++;
            }
        }
        return k;
    }

    /**
     * Aligns through successive committed revisions (the first must contain the anchor's revision). The
     * anchor is carried forward while each step is SAME, SHIFTED or MOVED; the first step that is not
     * confident decides the result, keeping the lineage so far. A confident chain reports MOVED if any
     * step moved, SHIFTED if any shifted, otherwise SAME.
     */
    public static Result alignThrough(Anchor a, List<Map<String, TextItem>> revisions) {
        if (revisions.size() < 2) {
            throw new IllegalArgumentException("alignment through history needs at least two revisions");
        }
        Anchor cur = a;
        List<Step> lineage = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        Kind overall = Kind.SAME;
        Candidate last = null;
        for (int i = 1; i < revisions.size(); i++) {
            Result r = align(cur, revisions.get(i - 1), revisions.get(i));
            lineage.addAll(r.lineage());
            if (r.kind() != Kind.SAME && r.kind() != Kind.SHIFTED && r.kind() != Kind.MOVED) {
                List<String> n = new ArrayList<>(notes);
                n.addAll(r.proof().notes());
                n.add("decided at revision step " + i + " of " + (revisions.size() - 1));
                return new Result(a, r.kind(), r.candidates(), lineage, new Proof(r.proof().method(), r.proof().beforeMatches(),
                        r.proof().afterMatches(), r.proof().retained(), r.proof().total(), n));
            }
            if (r.kind() == Kind.MOVED || overall == Kind.MOVED) {
                overall = Kind.MOVED;
            } else if (r.kind() == Kind.SHIFTED) {
                overall = Kind.SHIFTED;
            }
            last = r.candidates().getFirst();
            cur = Anchor.of(revisions.get(i).get(last.item()), last.span());
            notes.add("step " + i + ": " + r.kind().name().toLowerCase(java.util.Locale.ROOT) + " to " + last.item());
        }
        if (overall == Kind.SAME && !(last.item().equals(a.item()) && last.span().equals(a.span()))) {
            overall = Kind.SHIFTED;
        }
        return new Result(a, overall, List.of(last), lineage, new Proof("lineage", true, true, 0, 0, notes));
    }

    private static Result single(Anchor a, Kind k, Candidate c, Proof p) {
        return new Result(a, k, List.of(c), List.of(new Step(a.itemSpan(), c.itemSpan(), k)), p);
    }

    private static boolean boundary(TextItem t, int utf16) {
        return t.isGraphemeBoundary(t.byteAt(utf16));
    }

    private static Result inItem(Anchor a, TextItem old, TextItem now, Map<String, TextItem> before,
                                 Map<String, TextItem> after, List<String> notes) {
        String o = old.text();
        String n = now.text();
        int[] r = old.utf16Range(a.span());
        int s = r[0];
        int e = r[1];
        int p = 0;
        int lim = Math.min(o.length(), n.length());
        while (p < lim && o.charAt(p) == n.charAt(p)) {
            p++;
        }
        while (p > 0 && !(boundary(old, p) && boundary(now, p))) {
            p--;
        }
        int sfx = 0;
        int maxSfx = Math.min(o.length(), n.length()) - p;
        while (sfx < maxSfx && o.charAt(o.length() - 1 - sfx) == n.charAt(n.length() - 1 - sfx)) {
            sfx++;
        }
        while (sfx > 0 && !(boundary(old, o.length() - sfx) && boundary(now, n.length() - sfx))) {
            sfx--;
        }
        if (e <= p && contextHolds(a, n, s, e)) {
            Candidate c = new Candidate(now.key(), now.revision(), now.spanOfUtf16(s, e), a.quote());
            return single(a, Kind.SAME, c, new Proof("unchanged-prefix", true, true, 0, 0, List.of()));
        }
        int d = n.length() - o.length();
        if (s >= o.length() - sfx && contextHolds(a, n, s + d, e + d)) {
            Candidate c = new Candidate(now.key(), now.revision(), now.spanOfUtf16(s + d, e + d), a.quote());
            return single(a, c.span().equals(a.span()) ? Kind.SAME : Kind.SHIFTED, c,
                    new Proof("unchanged-suffix", true, true, 0, 0, List.of()));
        }
        int oStart = Math.min(p, s);
        int oEnd = Math.max(o.length() - sfx, e);
        int tail = o.length() - oEnd;
        int nStart = oStart;
        int nEnd = n.length() - tail;
        List<int[]> ot = tokens(old, oStart, oEnd, s, e);
        List<int[]> nt = tokens(now, nStart, nEnd, -1, -1);
        int[] match = diff(o, ot, n, nt);
        if (match == null) {
            notes.add("the changed region exceeds the diff budget");
            return null;
        }
        List<Integer> anchorTokens = new ArrayList<>();
        for (int i = 0; i < ot.size(); i++) {
            if (ot.get(i)[0] >= s && ot.get(i)[1] <= e) {
                anchorTokens.add(i);
            }
        }
        List<Integer> mapped = new ArrayList<>();
        for (int i : anchorTokens) {
            if (match[i] >= 0) {
                mapped.add(match[i]);
            }
        }
        int total = anchorTokens.size();
        if (mapped.isEmpty() || mapped.size() * 2 < total) {
            notes.add("the anchor's text did not survive in place (" + mapped.size() + " of " + total + " tokens)");
            return null;
        }
        boolean beforeOk = before(n, nt.get(mapped.getFirst())[0]).equals(a.before());
        boolean afterOk = after(n, nt.get(mapped.getLast())[1]).equals(a.after());
        {
            int ns = nt.get(mapped.getFirst())[0];
            int ne = nt.get(mapped.getLast())[1];
            String region = n.substring(ns, ne);
            if (hasBreak(region) && !hasBreak(a.quote())) {
                List<Candidate> parts = new ArrayList<>();
                int from = ns;
                for (int i = ns; i <= ne; i++) {
                    if (i == ne || n.charAt(i) == '\n' || n.charAt(i) == '\u2029') {
                        if (i > from) {
                            parts.add(new Candidate(now.key(), now.revision(), now.spanOfUtf16(from, i), n.substring(from, i)));
                        }
                        from = i + 1;
                    }
                }
                notes.add("a paragraph break now divides the anchor");
                return asMove(new Result(a, Kind.SPLIT, parts, List.of(), new Proof("token-diff", beforeOk, afterOk,
                        mapped.size(), total, notes)), a, now, before, after, ns, ne);
            }
            if (mapped.size() == total && runs(mapped).size() == 1) {
                Candidate c = new Candidate(now.key(), now.revision(), now.spanOfUtf16(ns, ne), region);
                if (beforeOk && afterOk) {
                    Kind k = c.span().equals(a.span()) ? Kind.SAME : Kind.SHIFTED;
                    return single(a, k, c, new Proof("token-diff", true, true, total, total, notes));
                }
                Result elsewhere = search(a, after, new ArrayList<>(notes));
                // LIT-002A: a twin that already had the anchor's quote and context in the old revision is not
                // where the anchor went; the decision must not jump to it.
                if ((elsewhere.kind() == Kind.MOVED || elsewhere.proof().method().equals("quote-and-context"))
                        && !explainedByAnother(a, before, a.before(), a.after())) {
                    return elsewhere;
                }
                if (explainedByAnother(a, before, before(n, ns), after(n, ne))) {
                    List<String> more = new ArrayList<>(elsewhere.proof().notes());
                    more.add("the text in place is another anchored occurrence, unchanged");
                    return new Result(a, Kind.AMBIGUOUS, elsewhere.candidates(), List.of(), new Proof("text-only", false,
                            false, total, total, more));
                }
                notes.add("the anchored text survives in place but its paragraph context changed");
                return single(a, Kind.EDITED, c, new Proof("token-diff", beforeOk, afterOk, total, total, notes));
            }
        }
        int ns = nt.get(mapped.getFirst())[0];
        int ne = nt.get(mapped.getLast())[1];
        if (mapped.size() < total) {
            List<Integer> lost = new ArrayList<>();
            for (int i : anchorTokens) {
                if (match[i] < 0) {
                    lost.add(i);
                }
            }
            int firstLost = anchorTokens.indexOf(lost.getFirst());
            boolean trailingLost = firstLost > 0
                    && anchorTokens.subList(firstLost, total).stream().allMatch(i -> match[i] < 0);
            if (trailingLost) {
                String rest = o.substring(ot.get(lost.getFirst())[0], e).stripLeading();
                for (TextItem other : new TreeMap<>(after).values()) {
                    if (!other.key().equals(now.key()) && !rest.isEmpty() && other.text().startsWith(rest)) {
                        Candidate head = new Candidate(now.key(), now.revision(), now.spanOfUtf16(ns, ne), n.substring(ns, ne));
                        Candidate tailPart = new Candidate(other.key(), other.revision(), other.spanOfUtf16(0, rest.length()),
                                rest);
                        notes.add("the anchor now continues at the start of " + other.key());
                        return asMove(new Result(a, Kind.SPLIT, List.of(head, tailPart), List.of(),
                                new Proof("token-diff", beforeOk, afterOk, mapped.size(), total, notes)), a, now, before, after,
                                ns, ne);
                    }
                }
            }
        }
        Candidate c = new Candidate(now.key(), now.revision(), now.spanOfUtf16(ns, ne), n.substring(ns, ne));
        notes.add("the anchored text changed");
        return asMove(single(a, Kind.EDITED, c, new Proof("token-diff", beforeOk, afterOk, mapped.size(), total, notes)), a,
                now, before, after, ns, ne);
    }

    /**
     * LIT-002A (LIT-R01 D2): reconsiders an in-place EDITED or SPLIT verdict as a move within the item. The
     * token diff at the old position cannot see a paragraph that moved intact inside its own item: the
     * common prefix and suffix trim part of it away, or its words match a neighbouring paragraph. The
     * anchor is MOVED only when all of these hold, and otherwise the in-place verdict stands:
     * <ul>
     * <li>the old revision held the anchor's quote with its paragraph context only at the anchor, so no
     *     pre-existing twin can be mistaken for it;</li>
     * <li>the new revision holds that quote with that context exactly once (more than once is AMBIGUOUS:
     *     no single target, nothing transfers);</li>
     * <li>what the diff matched at the old position ({@code [ns, ne)} in the new text) is that relocated
     *     text itself, so the old position no longer holds an edited version of the anchor.</li>
     * </ul>
     */
    private static Result asMove(Result inPlace, Anchor a, TextItem now, Map<String, TextItem> before,
                                 Map<String, TextItem> after, int ns, int ne) {
        if (a.quote().isEmpty() || explainedByAnother(a, before, a.before(), a.after())) {
            return inPlace;
        }
        List<String> notes = new ArrayList<>();
        notes.add("the diff at the old position gave " + inPlace.kind().name().toLowerCase(java.util.Locale.ROOT)
                + "; the anchor's quote and paragraph context were searched for");
        Result found = search(a, after, notes);
        if (!found.proof().method().equals("quote-and-context")) {
            return inPlace;
        }
        boolean isTheMatchedText = false;
        for (Candidate c : found.candidates()) {
            if (c.item().equals(now.key()) && c.revision().equals(now.revision())) {
                int[] r = now.utf16Range(c.span());
                isTheMatchedText |= r[0] < ne && ns < r[1];
            }
        }
        if (!isTheMatchedText) {
            return inPlace;
        }
        if (found.kind() == Kind.MOVED) {
            notes.add("moved within " + now.key() + ": the quote and its paragraph context occur once, and the old"
                    + " position no longer holds them");
            return single(a, Kind.MOVED, found.candidates().getFirst(), new Proof("quote-and-context", true, true, 0, 0,
                    notes));
        }
        return found.kind() == Kind.AMBIGUOUS ? found : inPlace;
    }

    private static List<List<Integer>> runs(List<Integer> mapped) {
        List<List<Integer>> out = new ArrayList<>();
        List<Integer> cur = new ArrayList<>();
        for (int m : mapped) {
            if (!cur.isEmpty() && m != cur.getLast() + 1) {
                out.add(cur);
                cur = new ArrayList<>();
            }
            cur.add(m);
        }
        out.add(cur);
        return out;
    }

    private static Result search(Anchor a, Map<String, TextItem> after, List<String> notes) {
        List<Candidate> strong = new ArrayList<>();
        List<Candidate> weak = new ArrayList<>();
        if (a.quote().isEmpty()) {
            return new Result(a, Kind.DELETED, List.of(), List.of(), new Proof("none", false, false, 0, 0, notes));
        }
        for (TextItem t : new TreeMap<>(after).values()) {
            String text = t.text();
            int from = 0;
            int at;
            while ((at = text.indexOf(a.quote(), from)) >= 0) {
                from = at + 1;
                int end = at + a.quote().length();
                if (!boundary(t, at) || !boundary(t, end)) {
                    continue;
                }
                Candidate c = new Candidate(t.key(), t.revision(), t.spanOfUtf16(at, end), a.quote());
                if (before(text, at).equals(a.before()) && after(text, end).equals(a.after())) {
                    strong.add(c);
                } else {
                    weak.add(c);
                }
            }
        }
        if (strong.size() == 1) {
            Candidate c = strong.getFirst();
            Kind k = c.item().equals(a.item()) && c.span().equals(a.span()) ? Kind.SAME : Kind.MOVED;
            return single(a, k, c, new Proof("quote-and-context", true, true, 0, 0, notes));
        }
        if (strong.size() > 1) {
            notes.add("repeated anchor: " + strong.size() + " places share the quote and its context");
            return new Result(a, Kind.AMBIGUOUS, strong, List.of(), new Proof("quote-and-context", true, true, 0, 0, notes));
        }
        if (!weak.isEmpty()) {
            notes.add("the text matches without its context; search alone never transfers a decision");
            return new Result(a, Kind.AMBIGUOUS, weak, List.of(), new Proof("text-only", false, false, 0, 0, notes));
        }
        return new Result(a, Kind.DELETED, List.of(), List.of(), new Proof("none", false, false, 0, 0, notes));
    }

    /** Grapheme-aligned tokens of [from, to): word runs, whitespace runs and single other clusters. */
    static List<int[]> tokens(TextItem t, int from, int to, int cutA, int cutB) {
        String text = t.text();
        List<int[]> out = new ArrayList<>();
        int[] gb = t.graphemeBoundaries();
        List<Integer> cuts = new ArrayList<>();
        for (int b : gb) {
            int u = t.utf16At(b);
            if (u >= from && u <= to) {
                cuts.add(u);
            }
        }
        if (cuts.isEmpty() || cuts.getFirst() != from) {
            cuts.addFirst(from);
        }
        if (cuts.getLast() != to) {
            cuts.add(to);
        }
        Collections.sort(cuts);
        int start = -1;
        int cls = -1;
        for (int i = 0; i + 1 < cuts.size(); i++) {
            int g = cuts.get(i);
            int c = cls(text.codePointAt(g));
            boolean forced = g == cutA || g == cutB;
            if (start < 0) {
                start = g;
                cls = c;
            } else if (c != cls || c == 2 || forced) {
                out.add(new int[] {start, g});
                start = g;
                cls = c;
            }
        }
        if (start >= 0 && start < to) {
            out.add(new int[] {start, to});
        }
        return out;
    }

    private static int cls(int cp) {
        if (Character.isLetterOrDigit(cp) || Character.getType(cp) == Character.NON_SPACING_MARK) {
            return 0;
        }
        return Character.isWhitespace(cp) ? 1 : 2;
    }

    /** Myers diff over tokens; returns, per old token, the matched new token index or -1. */
    private static final java.util.concurrent.atomic.LongAdder DIFF_TOKENS = new java.util.concurrent.atomic.LongAdder();
    private static final java.util.concurrent.atomic.LongAdder ALIGNMENTS = new java.util.concurrent.atomic.LongAdder();

    /** Burden counters (process-wide, monotonic): tokens entered into token diffs, and alignments run. */
    public static long[] counters() {
        return new long[] {ALIGNMENTS.sum(), DIFF_TOKENS.sum()};
    }

    static int[] diff(String o, List<int[]> ot, String n, List<int[]> nt) {
        DIFF_TOKENS.add(ot.size() + nt.size());
        int na = ot.size();
        int nb = nt.size();
        String[] a = new String[na];
        String[] b = new String[nb];
        for (int i = 0; i < na; i++) {
            a[i] = o.substring(ot.get(i)[0], ot.get(i)[1]);
        }
        for (int i = 0; i < nb; i++) {
            b[i] = n.substring(nt.get(i)[0], nt.get(i)[1]);
        }
        int max = Math.min(na + nb, MAX_EDIT);
        int off = max + 1;
        int[] v = new int[2 * max + 3];
        List<int[]> trace = new ArrayList<>();
        int found = -1;
        for (int d = 0; d <= max; d++) {
            trace.add(v.clone());
            for (int k = -d; k <= d; k += 2) {
                int x;
                if (k == -d || k != d && v[off + k - 1] < v[off + k + 1]) {
                    x = v[off + k + 1];
                } else {
                    x = v[off + k - 1] + 1;
                }
                int y = x - k;
                while (x < na && y < nb && a[x].equals(b[y])) {
                    x++;
                    y++;
                }
                v[off + k] = x;
                if (x >= na && y >= nb) {
                    found = d;
                    break;
                }
            }
            if (found >= 0) {
                break;
            }
        }
        if (found < 0) {
            return null;
        }
        int[] match = new int[na];
        java.util.Arrays.fill(match, -1);
        int x = na;
        int y = nb;
        for (int d = found; d >= 0; d--) {
            int[] pv = trace.get(d);
            int k = x - y;
            int prevK;
            if (d == 0) {
                prevK = 0;
            } else if (k == -d || k != d && pv[off + k - 1] < pv[off + k + 1]) {
                prevK = k + 1;
            } else {
                prevK = k - 1;
            }
            int prevX = d == 0 ? 0 : pv[off + prevK];
            int prevY = prevX - prevK;
            while (x > prevX && y > prevY) {
                x--;
                y--;
                match[x] = y;
            }
            if (d > 0) {
                x = prevX;
                y = prevY;
            }
        }
        return match;
    }
}
