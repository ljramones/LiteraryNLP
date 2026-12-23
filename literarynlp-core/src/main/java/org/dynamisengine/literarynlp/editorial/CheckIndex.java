package org.dynamisengine.literarynlp.editorial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.events.TimeExpression;

/**
 * LIT-002A P2: an immutable lookup index over one set of {@link EditorialChecks.Inputs}. It is built once
 * per {@link EditorialChecks#run} call from that call's own (already scoped) inputs, so it never holds
 * anything outside the projection being checked, and it is dropped when the call returns: there is no
 * persistent or global cache.
 *
 * <p>Every list keeps the inputs' own order and keeps duplicates. A check that previously scanned the
 * whole mention, time or event list and filtered it by paragraph (or by predicate and subject) now
 * scans only the matching sublist, in the same order, with the same filter, so it sees exactly the
 * elements it saw before, in the same order. {@code ReferenceEditorialChecks} (tests) keeps the
 * unindexed implementation for differential comparison.
 */
final class CheckIndex {

    /** An event with its position in the input list and in the book. */
    record Placed(Event event, int order, int paragraph, int start) {
    }

    private final Map<String, List<Mention>> mentionsByParagraph;
    private final Map<String, List<TimeExpression>> timesByParagraph;
    private final EditorialChecks.Inputs in;
    /** predicate → canonical subject → events in input order. */
    private final Map<String, Map<String, List<Placed>>> events;
    /** Whether every event list is in book order, which allows a binary search for the first candidate. */
    private final boolean eventsInBookOrder;
    /** The first event paragraph the segmentation does not know, if any (see {@link #events}). */
    private final String unplaced;

    private CheckIndex(EditorialChecks.Inputs in) {
        this.in = in;
        Map<String, List<Mention>> ms = new HashMap<>();
        for (Mention m : in.cast().mentions()) {
            ms.computeIfAbsent(m.paragraphId(), k -> new ArrayList<>()).add(m);
        }
        Map<String, List<TimeExpression>> ts = new HashMap<>();
        for (TimeExpression t : in.times()) {
            ts.computeIfAbsent(t.citation().paragraphId(), k -> new ArrayList<>()).add(t);
        }
        ms.replaceAll((k, v) -> List.copyOf(v));
        ts.replaceAll((k, v) -> List.copyOf(v));
        this.mentionsByParagraph = Map.copyOf(ms);
        this.timesByParagraph = Map.copyOf(ts);

        Map<String, Map<String, List<Placed>>> ev = new HashMap<>();
        boolean ordered = true;
        String missing = null;
        int order = 0;
        for (Event e : in.events()) {
            int at = order++;
            int paragraph;
            try {
                paragraph = in.seg().paragraph(e.trigger().paragraphId()).globalIndex();
            } catch (IllegalArgumentException unknown) {
                missing = missing == null ? e.trigger().paragraphId() : missing;
                continue;
            }
            if (e.subject() == null || e.predicate() == null) {
                continue;
            }
            int start = e.trigger().start();
            List<Placed> l = ev.computeIfAbsent(e.predicate(), k -> new HashMap<>())
                    .computeIfAbsent(in.identity().canonical(e.subject()), k -> new ArrayList<>());
            if (!l.isEmpty()) {
                Placed prev = l.getLast();
                ordered &= prev.paragraph() < paragraph || prev.paragraph() == paragraph && prev.start() <= start;
            }
            l.add(new Placed(e, at, paragraph, start));
        }
        Map<String, Map<String, List<Placed>>> frozen = new HashMap<>();
        ev.forEach((predicate, bySubject) -> {
            Map<String, List<Placed>> f = new HashMap<>();
            bySubject.forEach((subject, list) -> f.put(subject, List.copyOf(list)));
            frozen.put(predicate, Map.copyOf(f));
        });
        this.events = Map.copyOf(frozen);
        this.eventsInBookOrder = ordered;
        this.unplaced = missing;
    }

    static CheckIndex of(EditorialChecks.Inputs in) {
        return new CheckIndex(in);
    }

    /** The cast's mentions in this paragraph, in cast order (duplicates kept). */
    List<Mention> mentionsIn(String paragraphId) {
        return mentionsByParagraph.getOrDefault(paragraphId, List.of());
    }

    /** The time expressions in this paragraph, in input order (duplicates kept). */
    List<TimeExpression> timesIn(String paragraphId) {
        return timesByParagraph.getOrDefault(paragraphId, List.of());
    }

    /**
     * Events with this predicate whose subject is, canonically, this entity, in input order. Events with
     * no subject or no predicate are never returned (every caller skips them).
     */
    List<Placed> events(String predicate, String canonicalSubject) {
        if (unplaced != null) {
            // The unindexed scan computed every event's paragraph before filtering, so an event in an
            // unknown paragraph failed the first promise scan. Fail the same way, with the same message.
            in.seg().paragraph(unplaced);
        }
        if (predicate == null || canonicalSubject == null) {
            return List.of();
        }
        return events.getOrDefault(predicate, Map.of()).getOrDefault(canonicalSubject, List.of());
    }

    /**
     * Index of the first element of {@code list} that is after paragraph {@code paragraph} or, when
     * {@code sameParagraphAfter} is not negative, in that paragraph and starting after it. The skip
     * test is still applied to every element scanned, so when the list is not in book order the
     * search starts at 0 and the result is unchanged.
     */
    int firstAfter(List<Placed> list, int paragraph, int sameParagraphAfter) {
        if (!eventsInBookOrder) {
            return 0;
        }
        int lo = 0;
        int hi = list.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            Placed p = list.get(mid);
            boolean after = p.paragraph() > paragraph
                    || sameParagraphAfter >= 0 && p.paragraph() == paragraph && p.start() > sameParagraphAfter;
            if (after) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return lo;
    }
}
