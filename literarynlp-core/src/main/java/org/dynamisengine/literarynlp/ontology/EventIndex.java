package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.ontology.OntRecord.Event;

/**
 * Event candidates (03 §2). A normalized predicate and named participants give a lookup key that only
 * groups candidates; unknown slots remain locally distinct. Two candidates are one event only through
 * a reviewed alignment whose time, roles and place are compatible.
 */
public final class EventIndex {
    private EventIndex() {
    }

    /** Lookup key: normalized predicate and sorted role fillers; an unknown filler keeps the event distinct. */
    public static String lookupKey(Event e) {
        StringBuilder b = new StringBuilder(e.predicate().strip().toLowerCase(Locale.ROOT));
        for (Map.Entry<String, Rid> r : new TreeMap<>(e.roles()).entrySet()) {
            b.append('|').append(r.getKey()).append('=').append(r.getValue().wire());
        }
        if (e.roles().isEmpty()) {
            b.append("|?").append(e.id().wire());
        }
        return b.toString();
    }

    /** Groups candidates by lookup key; grouping never merges them. */
    public static Map<String, List<Rid>> candidates(OntologyStore view) {
        Map<String, List<Rid>> out = new TreeMap<>();
        for (Event e : view.all(Event.class)) {
            out.computeIfAbsent(lookupKey(e), k -> new ArrayList<>()).add(e.id());
        }
        return out;
    }

    /** Validates a proposed same-event alignment: refused when time, roles or place are incompatible. */
    public static Outcome<OntRecord.Relation> align(OntologyStore view, OntRecord.Relation proposal) {
        if (proposal.kind() != OntRecord.RelationKind.SAME_EVENT || !proposal.reviewed()) {
            return Outcome.refused(Status.INVALID_INPUT, "only a reviewed same-event relation aligns events");
        }
        Event a = view.require(proposal.a(), Event.class);
        Event b = view.require(proposal.b(), Event.class);
        if (a.occurrence() == null || b.occurrence() == null) {
            return Outcome.refused(Status.INVALID_INPUT, "alignment needs both occurrences");
        }
        if (!a.interval().mayOverlap(b.interval())) {
            return Outcome.refused(Status.CONFLICT, "the events' times cannot coincide");
        }
        for (Map.Entry<String, Rid> r : a.roles().entrySet()) {
            Rid other = b.roles().get(r.getKey());
            if (other != null && !other.equals(r.getValue())) {
                return Outcome.refused(Status.CONFLICT, "role " + r.getKey() + " differs");
            }
        }
        if (a.place() != null && b.place() != null && !a.place().equals(b.place())) {
            return Outcome.refused(Status.CONFLICT, "the places differ");
        }
        if (proposal.grounds().isEmpty()) {
            return Outcome.refused(Status.INVALID_INPUT, "alignment needs time, role or location evidence");
        }
        return Outcome.complete(proposal);
    }
}
