package org.dynamisengine.literarynlp.ontology;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Simple temporal constraints {@code lower <= t(b) - t(a) <= upper} with source IDs (03 §2, NAR-03),
 * checked by shortest paths. An inconsistent network returns a cycle witness with its sources; the
 * witness is not claimed to be a globally smallest set. Disjunctive alternatives beyond a bound make
 * the result incomplete rather than guessed.
 */
public final class TemporalNetwork {
    /** Result kind. */
    public enum Kind {
        /** All constraints can hold together. */
        CONSISTENT,
        /** No assignment satisfies them; a witness cycle is given. */
        INCONSISTENT,
        /** Disjunctions exceeded the bound: not decided. */
        INCOMPLETE
    }

    /**
     * One constraint.
     *
     * @param a      from point
     * @param b      to point
     * @param lower  lower bound of t(b) - t(a), or null
     * @param upper  upper bound, or null
     * @param source source record
     */
    public record Constraint(String a, String b, Long lower, Long upper, Rid source) {
        /** Presence. */
        public Constraint {
            Objects.requireNonNull(a);
            Objects.requireNonNull(b);
            Objects.requireNonNull(source);
        }

        /** An explicit order edge a before b. */
        public static Constraint before(String a, String b, Rid source) {
            return new Constraint(a, b, 1L, null, source);
        }
    }

    /**
     * Result.
     *
     * @param kind    result kind
     * @param witness sources on a contradictory cycle (not necessarily minimal)
     * @param bounds  tightest derived bounds between each ordered pair of points, when consistent
     * @param note    explanation
     */
    public record Result(Kind kind, List<Rid> witness, Map<String, long[]> bounds, String note) {
    }

    private final List<Constraint> constraints = new ArrayList<>();
    private final List<List<Constraint>> disjunctions = new ArrayList<>();
    private final int maxAlternatives;

    /** A network that explores at most {@code maxAlternatives} disjunctive combinations. */
    public TemporalNetwork(int maxAlternatives) {
        this.maxAlternatives = maxAlternatives;
    }

    /** Adds a constraint. */
    public TemporalNetwork add(Constraint c) {
        constraints.add(c);
        return this;
    }

    /** Adds a disjunction: at least one alternative holds. */
    public TemporalNetwork addEither(List<Constraint> alternatives) {
        disjunctions.add(List.copyOf(alternatives));
        return this;
    }

    /** Checks the network. */
    public Result check() {
        long combos = 1;
        for (List<Constraint> d : disjunctions) {
            combos *= d.size();
            if (combos > maxAlternatives) {
                return new Result(Kind.INCOMPLETE, List.of(), Map.of(), "disjunctive alternatives exceed the bound of "
                        + maxAlternatives);
            }
        }
        Result last = null;
        for (long i = 0; i < combos; i++) {
            List<Constraint> all = new ArrayList<>(constraints);
            long k = i;
            for (List<Constraint> d : disjunctions) {
                all.add(d.get((int) (k % d.size())));
                k /= d.size();
            }
            Result r = solve(all);
            if (r.kind() == Kind.CONSISTENT) {
                return r;
            }
            last = r;
        }
        return last == null ? solve(constraints) : last;
    }

    private record Edge(String from, String to, long w, Rid source) {
    }

    private static Result solve(List<Constraint> cs) {
        List<Edge> edges = new ArrayList<>();
        Map<String, Integer> idx = new LinkedHashMap<>();
        for (Constraint c : cs) {
            idx.putIfAbsent(c.a(), idx.size());
            idx.putIfAbsent(c.b(), idx.size());
            if (c.upper() != null) {
                edges.add(new Edge(c.a(), c.b(), c.upper(), c.source()));
            }
            if (c.lower() != null) {
                edges.add(new Edge(c.b(), c.a(), -c.lower(), c.source()));
            }
        }
        List<String> pts = new ArrayList<>(idx.keySet());
        int n = pts.size();
        Map<String, Long> dist = new LinkedHashMap<>();
        Map<String, Edge> pred = new LinkedHashMap<>();
        pts.forEach(p -> dist.put(p, 0L));
        String changed = null;
        for (int i = 0; i < n; i++) {
            changed = null;
            for (Edge e : edges) {
                if (dist.get(e.from()) + e.w() < dist.get(e.to())) {
                    dist.put(e.to(), dist.get(e.from()) + e.w());
                    pred.put(e.to(), e);
                    changed = e.to();
                }
            }
            if (changed == null) {
                break;
            }
        }
        if (changed != null) {
            String x = changed;
            for (int i = 0; i < n; i++) {
                x = pred.get(x).from();
            }
            List<Rid> witness = new ArrayList<>();
            String y = x;
            do {
                Edge e = pred.get(y);
                if (!witness.contains(e.source())) {
                    witness.addFirst(e.source());
                }
                y = e.from();
            } while (!y.equals(x));
            return new Result(Kind.INCONSISTENT, witness, Map.of(),
                    "contradictory cycle; this witness is not necessarily the smallest set of passages");
        }
        Map<String, long[]> bounds = new TreeMap<>();
        long inf = Long.MAX_VALUE / 4;
        long[][] d = new long[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                d[i][j] = i == j ? 0 : inf;
            }
        }
        for (Edge e : edges) {
            int a = idx.get(e.from());
            int b = idx.get(e.to());
            d[a][b] = Math.min(d[a][b], e.w());
        }
        for (int k = 0; k < n; k++) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    if (d[i][k] < inf && d[k][j] < inf && d[i][k] + d[k][j] < d[i][j]) {
                        d[i][j] = d[i][k] + d[k][j];
                    }
                }
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i != j) {
                    long upper = d[i][j] >= inf ? Long.MAX_VALUE : d[i][j];
                    long lower = d[j][i] >= inf ? Long.MIN_VALUE : -d[j][i];
                    bounds.put(pts.get(i) + "->" + pts.get(j), new long[] {lower, upper});
                }
            }
        }
        return new Result(Kind.CONSISTENT, List.of(), bounds, "consistent with the known constraints");
    }

    /**
     * A story date kept as written: calendar, precision and bounds, never converted by guess.
     *
     * @param calendar    calendar name
     * @param label       the date as written (e.g. a feast day)
     * @param precision   precision
     * @param lower       lower bound in the calendar's day count, or null
     * @param upper       upper bound, or null
     * @param location    where the reckoning applies
     * @param assumptions labelled assumptions
     */
    public record StoryDate(String calendar, String label, String precision, Long lower, Long upper, String location,
                            List<String> assumptions) {
        /** Copies. */
        public StoryDate {
            assumptions = List.copyOf(assumptions);
        }

        /** A modern (proleptic Gregorian) day is known only when the calendar is Gregorian with day precision. */
        public java.util.Optional<java.time.LocalDate> modernDate() {
            if ("gregorian".equals(calendar) && "day".equals(precision) && lower != null && lower.equals(upper)) {
                return java.util.Optional.of(java.time.LocalDate.ofEpochDay(lower));
            }
            return java.util.Optional.empty();
        }
    }
}
