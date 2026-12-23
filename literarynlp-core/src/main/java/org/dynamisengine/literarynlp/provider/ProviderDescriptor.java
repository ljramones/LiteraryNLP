package org.dynamisengine.literarynlp.provider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * K7 provider descriptor: what a provider is and what it may receive. Discovery can list descriptors;
 * only an explicit {@link ProviderPlan} selects a provider.
 *
 * @param id            namespaced identifier, e.g. {@code literarynlp.rules.analyzer}
 * @param version       exact version
 * @param capability    the narrow contract it implements ({@link Capability})
 * @param locality      where it runs
 * @param delay         expected delay class
 * @param authorization what enabling it requires
 * @param determinism   whether repeated runs give identical output
 * @param languages     BCP 47 language hints it supports
 * @param limits        hard limits it declares
 * @param inputOrigin   which kind of input it accepts
 * @param diagnostics   what its diagnostics may contain
 */
public record ProviderDescriptor(String id, String version, Capability capability, Locality locality, Delay delay,
                                 Authorization authorization, Determinism determinism, Set<String> languages,
                                 Limits limits, InputOrigin inputOrigin, String diagnostics) {

    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+");

    /** API-03 capabilities, each a narrow contract. */
    public enum Capability {
        /** Linguistic annotation over scoped text. */
        LINGUISTIC_ANNOTATION,
        /** Calendar rules. */
        CALENDAR,
        /** Evidence retrieval within a scope. */
        EVIDENCE_RETRIEVAL,
        /** Exact model-token counting over a complete serialized request. */
        TOKEN_COUNTING,
        /** Interpretation (a reader); never enabled by default. */
        INTERPRETATION,
        /** Durable storage. */
        DURABLE_STORAGE,
        /** Trusted import of externally generated annotations. */
        IMPORT
    }

    /** Where it runs. */
    public enum Locality {
        /** Inside this JVM, trusted code. */
        IN_PROCESS,
        /** A separate local process. */
        LOCAL_PROCESS,
        /** A remote service: never admitted without separate authorization. */
        REMOTE
    }

    /** Delay class. */
    public enum Delay {
        /** Interactive. */
        INTERACTIVE,
        /** Background batch work. */
        BATCH
    }

    /** What enabling it requires. */
    public enum Authorization {
        /** Part of the core; named in a plan like any other. */
        CORE,
        /** Requires an explicit opt-in in the plan. */
        OPT_IN,
        /** Requires separate authorization outside this library (for example hosted inference). */
        SEPARATE_AUTHORIZATION
    }

    /** Determinism. */
    public enum Determinism {
        /** Byte-identical output for identical input and configuration. */
        DETERMINISTIC,
        /** Deterministic given a recorded seed. */
        SEEDED,
        /** Not reproducible. */
        NONDETERMINISTIC
    }

    /** Input the provider accepts. */
    public enum InputOrigin {
        /** Only text from a physically scoped projection. */
        SCOPED_PROJECTION,
        /** A complete serialized request built from scoped input. */
        SERIALIZED_REQUEST,
        /** An external artifact with trusted generation provenance bound to the projection. */
        TRUSTED_IMPORT
    }

    /**
     * Declared limits; 0 means none declared.
     *
     * @param maxInputBytes largest input
     * @param maxCalls      calls per run
     * @param maxMillis     time per run
     */
    public record Limits(long maxInputBytes, long maxCalls, long maxMillis) {
        /** Non-negative. */
        public Limits {
            if (maxInputBytes < 0 || maxCalls < 0 || maxMillis < 0) {
                throw new IllegalArgumentException("limits must be non-negative");
            }
        }
    }

    /** Validates. */
    public ProviderDescriptor {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("provider id must be namespaced lowercase");
        }
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(locality, "locality");
        Objects.requireNonNull(delay, "delay");
        Objects.requireNonNull(authorization, "authorization");
        Objects.requireNonNull(determinism, "determinism");
        languages = java.util.Collections.unmodifiableSet(new TreeSet<>(languages));
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(inputOrigin, "inputOrigin");
        diagnostics = diagnostics == null ? "" : diagnostics;
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("version", version);
        m.put("capability", capability.name());
        m.put("locality", locality.name());
        m.put("delay", delay.name());
        m.put("authorization", authorization.name());
        m.put("determinism", determinism.name());
        m.put("languages", new ArrayList<Object>(languages));
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("maxInputBytes", limits.maxInputBytes());
        l.put("maxCalls", limits.maxCalls());
        l.put("maxMillis", limits.maxMillis());
        m.put("limits", l);
        m.put("inputOrigin", inputOrigin.name());
        m.put("diagnostics", diagnostics);
        return m;
    }

    /** {@code id@version}. */
    public String ref() {
        return id + "@" + version;
    }

}
