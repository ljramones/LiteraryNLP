package org.dynamisengine.literarynlp.scope;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K6 scope: what one reading may see. It binds world, work, edition, branch, the order (sequence),
 * the boundary, the view, the audience and the disclosure policy. Every component uses the projection
 * built from its own scope; nothing outside it is retrieved, indexed or counted.
 *
 * @param world    universe; must match the manifest
 * @param work     work key; must match the manifest
 * @param edition  edition; must match the manifest
 * @param branch   revision branch; must match the manifest
 * @param order    sequence name whose ordinals give reading order, e.g. {@code reading}
 * @param through  key of the last item in the boundary (inclusive), or null for the end of the order
 * @param view     reading view
 * @param audience who receives the results
 * @param policy   disclosure policy
 */
public record Scope(String world, String work, String edition, String branch, String order, String through, View view,
                    Audience audience, Policy policy) {

    /** EPI-04 views. */
    public enum View {
        /** Sees the selected prefix only. */
        FIRST_READING,
        /** Sees the authorized later text through the boundary. */
        RETROSPECTIVE,
        /** Text-level projection of a character view (warranted acquisition is applied above this layer). */
        CHARACTER,
        /** The author's own view: may include withheld items and notes. */
        AUTHOR
    }

    /** Recipients; every non-author audience is restricted. */
    public enum Audience {
        /** The author. */
        AUTHOR,
        /** A reader the author authorized. */
        READER,
        /** Anyone: no gaps, collapsed errors. */
        PUBLIC
    }

    /**
     * Disclosure policy.
     *
     * @param roles        content roles read as prose
     * @param plannedGaps  show content-free markers for unwritten or planned items that permit one
     * @param withheldGaps show content-free markers for withheld items that permit one
     */
    public record Policy(Set<String> roles, boolean plannedGaps, boolean withheldGaps) {
        /** Prose only; permitted planned gaps visible; withheld items invisible. */
        public static final Policy DEFAULT = new Policy(Set.of(ContentRole.PROSE), true, false);

        /** Validates and sorts. */
        public Policy {
            roles = java.util.Collections.unmodifiableSet(new TreeSet<>(roles));
            for (String r : roles) {
                if (!ContentRole.isValid(r)) {
                    throw new IllegalArgumentException("invalid role " + r);
                }
            }
        }
    }

    /** Validates presence. */
    public Scope {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(work, "work");
        Objects.requireNonNull(edition, "edition");
        Objects.requireNonNull(branch, "branch");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(audience, "audience");
        Objects.requireNonNull(policy, "policy");
    }

    /** A first-reading scope through an item, for the author, default policy, sequence {@code reading}. */
    public static Scope firstReading(SourceManifest m, String through) {
        return new Scope(m.universe(), m.work(), m.edition(), m.branch(), "reading", through, View.FIRST_READING,
                Audience.AUTHOR, Policy.DEFAULT);
    }

    /** A retrospective scope over the whole order. */
    public static Scope retrospective(SourceManifest m) {
        return new Scope(m.universe(), m.work(), m.edition(), m.branch(), "reading", null, View.RETROSPECTIVE,
                Audience.AUTHOR, Policy.DEFAULT);
    }

    /** Copy with another boundary. */
    public Scope through(String itemKey) {
        return new Scope(world, work, edition, branch, order, itemKey, view, audience, policy);
    }

    /** Copy with another audience. */
    public Scope forAudience(Audience a) {
        return new Scope(world, work, edition, branch, order, through, view, a, policy);
    }

    /** True for every audience except the author. */
    public boolean restricted() {
        return audience != Audience.AUTHOR;
    }

    /** Author-side canonical form (contains the boundary item key). */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("world", world);
        m.put("work", work);
        m.put("edition", edition);
        m.put("branch", branch);
        m.put("order", order);
        if (through != null) {
            m.put("through", through);
        }
        m.put("view", view.name());
        m.put("audience", audience.name());
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("roles", new ArrayList<Object>(policy.roles()));
        p.put("plannedGaps", policy.plannedGaps());
        p.put("withheldGaps", policy.withheldGaps());
        m.put("policy", p);
        return m;
    }

    /** K2 digest of the author-side scope. */
    public TypedDigest digest() {
        return TypedDigest.ofCanonical(DigestDomain.SCOPE, toCanonical());
    }

    /** Reader-visible description: no item keys, paths or totals. */
    public Map<String, Object> publicForm(String boundaryLocalId) {
        Map<String, Object> m = toCanonical();
        m.remove("through");
        m.put("boundary", boundaryLocalId == null ? "start" : boundaryLocalId);
        return m;
    }

}
