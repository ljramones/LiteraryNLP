package org.dynamisengine.literarynlp.events;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastEntity;
import org.dynamisengine.literarynlp.cast.IdentityProposal;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.cast.QuoteAttribution;
import org.dynamisengine.literarynlp.source.Evidence;

/**
 * Relationships stated by kinship descriptions ("my brother", "her brother", "Father", "his wife Hana
 * Sato") and by naming ("calls him Old Crow"), with a breadth-first search for cited paths between
 * two entities. A plain breadth-first search over a few hundred edges needs no graph library.
 */
public final class Relationships {
    private static final Map<String, String> RELATION = relations();

    private Relationships() {
    }

    private static Map<String, String> relations() {
        Map<String, String> m = new HashMap<>();
        for (String s : new String[] {"brother", "sister", "twin"}) {
            m.put(s, "SIBLING");
        }
        for (String s : new String[] {"father", "mother", "stepfather", "stepmother"}) {
            m.put(s, "PARENT_OF");
        }
        for (String s : new String[] {"son", "daughter", "stepson", "stepdaughter"}) {
            m.put(s, "CHILD_OF");
        }
        for (String s : new String[] {"husband", "wife", "widow", "widower"}) {
            m.put(s, "SPOUSE");
        }
        for (String s : new String[] {"uncle", "aunt", "auntie"}) {
            m.put(s, "AUNT_UNCLE_OF");
        }
        m.put("cousin", "COUSIN");
        m.put("friend", "FRIEND");
        m.put("grandfather", "GRANDPARENT_OF");
        m.put("grandmother", "GRANDPARENT_OF");
        return Map.copyOf(m);
    }

    /** Extracts relationships from a cast. */
    public static List<Relationship> extract(org.dynamisengine.literarynlp.source.Book book, Cast cast) {
        Map<String, Relationship> out = new LinkedHashMap<>();
        Map<String, QuoteAttribution> quoteOf = new HashMap<>();
        for (QuoteAttribution q : cast.quotes()) {
            quoteOf.put(q.content().paragraphId() + ":" + q.content().start(), q);
        }
        for (CastEntity e : cast.entities()) {
            if (e.origin() != CastEntity.Origin.RELATIONAL || e.relatedTo() == null) {
                continue;
            }
            String rel = RELATION.getOrDefault(e.relation(), "RELATED");
            List<Evidence> ev = new ArrayList<>();
            boolean narrated = false;
            String source = null;
            for (String mid : e.mentionIds()) {
                Mention m = cast.mention(mid).orElseThrow();
                ev.add(Evidence.supports("KINSHIP_DESCRIPTION", "'" + m.text() + "'",
                        org.dynamisengine.literarynlp.source.Citations.of(book, m.paragraphId(), m.start(), m.end())));
                if (!m.inQuote()) {
                    narrated = true;
                } else if (source == null) {
                    source = speakerOf(cast, m);
                }
            }
            add(out, orient(rel, e.id(), e.relatedTo()), narrated ? Event.Stance.NARRATED : Event.Stance.ASSERTED_BY_CHARACTER,
                    narrated ? "NARRATOR" : source != null ? source : "UNKNOWN", ev);
        }
        for (Mention m : cast.mentions()) {
            if (m.type() != Mention.Type.NOMINAL || m.possessor() == null || !RELATION.containsKey(m.head())) {
                continue;
            }
            MentionLink l = cast.links().get(m.id());
            if (l == null || !"APPOSITION".equals(l.basis())) {
                continue;
            }
            String owner = possessorEntity(cast, m);
            if (owner == null || owner.equals(l.entityId())) {
                continue;
            }
            add(out, orient(RELATION.get(m.head()), l.entityId(), owner), m.inQuote() ? Event.Stance.ASSERTED_BY_CHARACTER
                    : Event.Stance.NARRATED, m.inQuote() ? speakerOf(cast, m) : "NARRATOR",
                    List.of(Evidence.supports("KINSHIP_APPOSITION", "'" + m.text() + "'",
                            org.dynamisengine.literarynlp.source.Citations.of(book, m.paragraphId(), m.start(), m.end()))));
        }
        for (IdentityProposal p : cast.proposals()) {
            if (p.basis() == IdentityProposal.Basis.CHARACTER_ASSERTED || p.basis() == IdentityProposal.Basis.TEXT_ASSERTED) {
                boolean naming = p.evidence().stream().anyMatch(ev -> ev.note().contains("call") || ev.note().contains("named"));
                if (naming) {
                    add(out, new String[] {p.a(), "ALIAS", p.b()}, p.basis() == IdentityProposal.Basis.TEXT_ASSERTED
                            ? Event.Stance.NARRATED : Event.Stance.ASSERTED_BY_CHARACTER, "UNKNOWN", p.evidence());
                }
            }
        }
        return new ArrayList<>(out.values());
    }


    private static String speakerOf(Cast cast, Mention m) {
        for (QuoteAttribution q : cast.quotes()) {
            if (q.content().paragraphId().equals(m.paragraphId()) && q.content().start() <= m.start()
                    && q.content().end() >= m.end() && q.speaker() != null) {
                return q.speaker();
            }
        }
        return null;
    }

    private static String possessorEntity(Cast cast, Mention nominal) {
        for (Mention o : cast.mentions()) {
            if (o.paragraphId().equals(nominal.paragraphId()) && o.start() == nominal.start() && o != nominal
                    && (o.type() == Mention.Type.PRONOUN || o.type() == Mention.Type.PROPER)) {
                MentionLink l = cast.links().get(o.id());
                return l != null && l.status() == MentionLink.Status.LINKED ? l.entityId() : null;
            }
        }
        return null;
    }

    /** {@code relative} is the {@code noun} of {@code owner}; returns {a, relation, b}. */
    private static String[] orient(String relation, String relative, String owner) {
        return switch (relation) {
            case "PARENT_OF", "GRANDPARENT_OF", "AUNT_UNCLE_OF" -> new String[] {relative, relation, owner};
            case "CHILD_OF" -> new String[] {owner, "PARENT_OF", relative};
            default -> new String[] {owner, relation, relative};
        };
    }

    private static void add(Map<String, Relationship> out, String[] arc, Event.Stance stance, String source, List<Evidence> ev) {
        String id = "rel:" + arc[0] + ":" + arc[1] + ":" + arc[2];
        Relationship existing = out.get(id);
        if (existing != null) {
            List<Evidence> all = new ArrayList<>(existing.evidence());
            all.addAll(ev);
            Event.Stance st = existing.stance() == Event.Stance.NARRATED || stance == Event.Stance.NARRATED
                    ? Event.Stance.NARRATED : stance;
            out.put(id, new Relationship(id, arc[0], arc[1], arc[2], st, st == Event.Stance.NARRATED ? "NARRATOR"
                    : existing.source(), all));
            return;
        }
        out.put(id, new Relationship(id, arc[0], arc[1], arc[2], stance, source, ev));
    }

    /**
     * The shortest chain of relationships from {@code from} to {@code to}, ignoring direction.
     *
     * @param canonical maps an entity id to the representative of its identity group
     */
    public static Optional<List<Relationship>> path(List<Relationship> relationships, String from, String to,
                                                    java.util.function.UnaryOperator<String> canonical) {
        Map<String, List<Relationship>> adj = new HashMap<>();
        for (Relationship r : relationships) {
            adj.computeIfAbsent(canonical.apply(r.a()), k -> new ArrayList<>()).add(r);
            adj.computeIfAbsent(canonical.apply(r.b()), k -> new ArrayList<>()).add(r);
        }
        String start = canonical.apply(from);
        String goal = canonical.apply(to);
        Map<String, Relationship> via = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        ArrayDeque<String> queue = new ArrayDeque<>();
        queue.add(start);
        prev.put(start, start);
        while (!queue.isEmpty()) {
            String n = queue.poll();
            if (n.equals(goal)) {
                List<Relationship> path = new ArrayList<>();
                String cur = goal;
                while (!cur.equals(start)) {
                    path.addFirst(via.get(cur));
                    cur = prev.get(cur);
                }
                return Optional.of(path);
            }
            for (Relationship r : adj.getOrDefault(n, List.of())) {
                String other = canonical.apply(r.a()).equals(n) ? canonical.apply(r.b()) : canonical.apply(r.a());
                if (!prev.containsKey(other)) {
                    prev.put(other, n);
                    via.put(other, r);
                    queue.add(other);
                }
            }
        }
        return Optional.empty();
    }
}
