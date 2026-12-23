package org.dynamisengine.literarynlp.ontology;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Typed immutable record ID: a kind prefix and a scope-local name, wire form {@code <prefix>:<local>}.
 *
 * @param kind  record kind
 * @param local scope-local name, 1-64 characters of {@code [a-z0-9._-]}
 */
public record Rid(Kind kind, String local) implements Comparable<Rid> {
    private static final Pattern LOCAL = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");

    /** Record kinds of 03 §1 and their prefixes. */
    public enum Kind {
        /** Occurrence. */
        OCCURRENCE("oc"),
        /** Agent. */
        AGENT("ag"),
        /** Form (embodiment or presentation episode). */
        FORM("fm"),
        /** Role. */
        ROLE("rl"),
        /** Tenure. */
        TENURE("tn"),
        /** Event. */
        EVENT("ev"),
        /** State. */
        STATE("st"),
        /** Proposition. */
        PROPOSITION("pr"),
        /** Utterance. */
        UTTERANCE("ut"),
        /** Content unit. */
        UNIT("un"),
        /** Recipient uptake. */
        UPTAKE("up"),
        /** Ground. */
        GROUND("gr"),
        /** Issue. */
        ISSUE("is"),
        /** Decision. */
        DECISION("dc"),
        /** Reviewed or asserted relation between records. */
        RELATION("re"),
        /** Pronoun evidence from one perspective. */
        PRONOUN("pn"),
        /** Identity transition. */
        TRANSITION("tr"),
        /** Place. */
        PLACE("pl"),
        /** Physical object. */
        THING("th");

        private final String prefix;

        Kind(String prefix) {
            this.prefix = prefix;
        }

        /** Wire prefix. */
        public String prefix() {
            return prefix;
        }
    }

    /** Validates. */
    public Rid {
        Objects.requireNonNull(kind, "kind");
        if (local == null || !LOCAL.matcher(local).matches()) {
            throw new IllegalArgumentException("invalid local id: " + local);
        }
    }

    /** Parses the wire form. */
    public static Rid parse(String wire) {
        int c = wire.indexOf(':');
        if (c < 0) {
            throw new IllegalArgumentException("not a record id: " + wire);
        }
        String p = wire.substring(0, c);
        for (Kind k : Kind.values()) {
            if (k.prefix.equals(p)) {
                return new Rid(k, wire.substring(c + 1));
            }
        }
        throw new IllegalArgumentException("unknown record kind: " + p);
    }

    /** Shorthand. */
    public static Rid of(Kind kind, String local) {
        return new Rid(kind, local);
    }

    /** Wire form. */
    public String wire() {
        return kind.prefix + ":" + local;
    }

    @Override
    public int compareTo(Rid o) {
        return wire().compareTo(o.wire());
    }

    @Override
    public String toString() {
        return wire();
    }
}
