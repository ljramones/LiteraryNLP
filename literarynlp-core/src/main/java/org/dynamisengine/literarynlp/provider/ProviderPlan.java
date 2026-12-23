package org.dynamisengine.literarynlp.provider;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * K7 explicit provider plan. Every capability a run uses is named with an exact {@code id@version};
 * fallbacks exist only when listed explicitly, in order. Remote providers and interpretation are
 * refused unless the plan opts in, and LIT-002 never opts in to either. Trusted import generators are
 * named here too.
 *
 * @param selections       capability to selection
 * @param maxInputBytes    budget on projected input bytes, 0 for none
 * @param trustedImports   generator references ({@code tool@version}) whose imports may be admitted
 * @param allowInference   whether an interpretation provider may run (false in the core)
 */
public record ProviderPlan(Map<ProviderDescriptor.Capability, Selection> selections, long maxInputBytes,
                           Set<String> trustedImports, boolean allowInference) {

    /** Built-in deterministic rules analyzer reference. */
    public static final String RULES_ANALYZER = "literarynlp.rules.analyzer";

    /**
     * One selection.
     *
     * @param id        exact provider id
     * @param version   exact version
     * @param fallbacks explicit {@code id@version} fallbacks, tried in order
     */
    public record Selection(String id, String version, List<String> fallbacks) {
        /** Copies. */
        public Selection {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(version, "version");
            fallbacks = List.copyOf(fallbacks);
        }

        /** {@code id@version}. */
        public String ref() {
            return id + "@" + version;
        }
    }

    /** Validates and copies. */
    public ProviderPlan {
        EnumMap<ProviderDescriptor.Capability, Selection> s = new EnumMap<>(ProviderDescriptor.Capability.class);
        s.putAll(selections);
        selections = java.util.Collections.unmodifiableMap(s);
        trustedImports = java.util.Collections.unmodifiableSet(new TreeSet<>(trustedImports));
        if (maxInputBytes < 0) {
            throw new IllegalArgumentException("budget must be non-negative");
        }
    }

    /** The core plan: the built-in rules analyzer only, no imports, no inference. */
    public static ProviderPlan core() {
        return new ProviderPlan(Map.of(ProviderDescriptor.Capability.LINGUISTIC_ANNOTATION,
                new Selection(RULES_ANALYZER, RulesAnalyzerProvider.VERSION, List.of())), 0, Set.of(), false);
    }

    /** Copy that also trusts an import generator. */
    public ProviderPlan trusting(String generatorRef) {
        Set<String> t = new TreeSet<>(trustedImports);
        t.add(generatorRef);
        return new ProviderPlan(selections, maxInputBytes, t, allowInference);
    }

    /** Copy with another selection. */
    public ProviderPlan with(ProviderDescriptor.Capability c, Selection s) {
        Map<ProviderDescriptor.Capability, Selection> m = new EnumMap<>(ProviderDescriptor.Capability.class);
        m.putAll(selections);
        m.put(c, s);
        return new ProviderPlan(m, maxInputBytes, trustedImports, allowInference);
    }

    /** Copy with an input budget. */
    public ProviderPlan withBudget(long bytes) {
        return new ProviderPlan(selections, bytes, trustedImports, allowInference);
    }

    /**
     * Resolves the plan against providers the caller supplies: exact matches only, explicit fallbacks
     * only, no remote providers, no interpretation without opt-in.
     */
    public Outcome<Map<ProviderDescriptor.Capability, Provider>> resolve(List<? extends Provider> available) {
        Map<ProviderDescriptor.Capability, Provider> out = new EnumMap<>(ProviderDescriptor.Capability.class);
        for (Map.Entry<ProviderDescriptor.Capability, Selection> e : selections.entrySet()) {
            Provider chosen = null;
            List<String> refs = new ArrayList<>();
            refs.add(e.getValue().ref());
            refs.addAll(e.getValue().fallbacks());
            for (String ref : refs) {
                for (Provider p : available) {
                    ProviderDescriptor d = p.descriptor();
                    if (d.ref().equals(ref) && d.capability() == e.getKey()) {
                        chosen = p;
                        break;
                    }
                }
                if (chosen != null) {
                    break;
                }
            }
            if (chosen == null) {
                return Outcome.refused(Status.PROVIDER_UNAVAILABLE, "no provider " + e.getValue().ref() + " for "
                        + e.getKey() + " and no explicit fallback available");
            }
            ProviderDescriptor d = chosen.descriptor();
            if (d.locality() == ProviderDescriptor.Locality.REMOTE
                    || d.authorization() == ProviderDescriptor.Authorization.SEPARATE_AUTHORIZATION) {
                return Outcome.refused(Status.UNSUPPORTED, d.ref() + " needs separate authorization");
            }
            if (e.getKey() == ProviderDescriptor.Capability.INTERPRETATION && !allowInference) {
                return Outcome.refused(Status.UNSUPPORTED, "interpretation is not enabled in this plan");
            }
            out.put(e.getKey(), chosen);
        }
        return Outcome.complete(java.util.Collections.unmodifiableMap(out));
    }

    /** Canonical form. */
    public Map<String, Object> toCanonical() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> sel = new LinkedHashMap<>();
        for (Map.Entry<ProviderDescriptor.Capability, Selection> e : selections.entrySet()) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("ref", e.getValue().ref());
            s.put("fallbacks", new ArrayList<Object>(e.getValue().fallbacks()));
            sel.put(e.getKey().name(), s);
        }
        m.put("selections", sel);
        m.put("maxInputBytes", maxInputBytes);
        m.put("trustedImports", new ArrayList<Object>(trustedImports));
        m.put("allowInference", allowInference);
        return m;
    }

    /** K2 digest of the plan. */
    public TypedDigest digest() {
        return TypedDigest.ofCanonical(DigestDomain.PROVIDER_PLAN, toCanonical());
    }
}
