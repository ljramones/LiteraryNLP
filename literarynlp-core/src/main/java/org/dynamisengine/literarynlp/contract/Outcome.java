package org.dynamisengine.literarynlp.contract;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * K8 typed result: {@link Complete}, {@link Partial} or {@link Refused}. A partial result says what is
 * missing; a refusal carries a stable {@link Status} and a reason free of private prose. An unavailable
 * analyser never yields a complete result.
 *
 * @param <T> the value type
 */
public sealed interface Outcome<T> permits Outcome.Complete, Outcome.Partial, Outcome.Refused {

    /** Wire name: {@code COMPLETE}, {@code PARTIAL} or {@code REFUSED}. */
    String kind();

    /** True for {@link Complete}. */
    default boolean isComplete() {
        return this instanceof Complete<T>;
    }

    /** The value of a complete or partial result. */
    default T value() {
        return switch (this) {
            case Complete<T> c -> c.result();
            case Partial<T> p -> p.result();
            case Refused<T> r -> throw new IllegalStateException("refused: " + r.status() + " " + r.reason());
        };
    }

    /** Maps the value, keeping the kind. */
    default <U> Outcome<U> map(Function<T, U> f) {
        return switch (this) {
            case Complete<T> c -> new Complete<>(f.apply(c.result()));
            case Partial<T> p -> new Partial<>(f.apply(p.result()), p.status(), p.missing());
            case Refused<T> r -> new Refused<>(r.status(), r.reason());
        };
    }

    /** A complete result. */
    static <T> Outcome<T> complete(T value) {
        return new Complete<>(value);
    }

    /** A refusal. */
    static <T> Outcome<T> refused(Status status, String reason) {
        return new Refused<>(status, reason);
    }

    /**
     * Everything requested was done.
     *
     * @param result the value
     * @param <T>    the value type
     */
    record Complete<T>(T result) implements Outcome<T> {
        /** Non-null value. */
        public Complete {
            Objects.requireNonNull(result, "result");
        }

        @Override
        public String kind() {
            return "COMPLETE";
        }
    }

    /**
     * Some of the request was done; {@code missing} names what was not, without private content.
     *
     * @param result  the value covering what was done
     * @param status  why it is partial
     * @param missing safe descriptions of the missing parts
     * @param <T>     the value type
     */
    record Partial<T>(T result, Status status, List<String> missing) implements Outcome<T> {
        /** Validates and copies. */
        public Partial {
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(status, "status");
            missing = List.copyOf(missing);
            if (missing.isEmpty()) {
                throw new IllegalArgumentException("a partial result must say what is missing");
            }
        }

        @Override
        public String kind() {
            return "PARTIAL";
        }
    }

    /**
     * Nothing was done.
     *
     * @param status stable wire status
     * @param reason a reason free of private prose
     * @param <T>    the value type
     */
    record Refused<T>(Status status, String reason) implements Outcome<T> {
        /** Validates. */
        public Refused {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }

        @Override
        public String kind() {
            return "REFUSED";
        }

        /** The same refusal as a restricted audience may see it. */
        public Refused<T> restricted() {
            Status s = status.restricted();
            return s.equals(status) ? this : new Refused<>(s, "no match in the permitted scope");
        }

        /** Re-types a refusal. */
        public <U> Refused<U> as() {
            return new Refused<>(status, reason);
        }
    }
}
