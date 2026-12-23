package org.dynamisengine.literarynlp.run;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.TypedDigest;
import org.dynamisengine.literarynlp.provider.ProviderPlan;
import org.dynamisengine.literarynlp.scope.Projection;

/**
 * K11 reproducible run manifest: visible input versions, scope, plan and configuration, pinned
 * environment, coverage, completion and output digests. Timings, paths and logs never appear here;
 * they belong to the protected {@link RunReceipt}.
 *
 * @param canonical the canonical manifest
 */
public record RunManifest(Map<String, Object> canonical) {
    /** Schema name. */
    public static final String SCHEMA = "literarynlp.run-manifest.v1";

    /** Builds a manifest. */
    public static RunManifest of(String operation, Projection projection, ProviderPlan plan,
                                 Map<String, Object> configuration, String completion, String status,
                                 Map<String, TypedDigest> outputs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", SCHEMA);
        m.put("operation", operation);
        m.put("projection", projection.digest().wire());
        m.put("scope", projection.scope().publicForm(projection.boundary()));
        List<Object> inputs = new ArrayList<>();
        for (Projection.Item i : projection.items()) {
            Map<String, Object> im = new LinkedHashMap<>();
            im.put("item", i.id());
            im.put("revision", i.text().revision().wire());
            inputs.add(im);
        }
        m.put("inputs", inputs);
        m.put("plan", plan.toCanonical());
        m.put("planDigest", plan.digest().wire());
        m.put("configuration", new TreeMap<>(configuration));
        m.put("environment", Environment.canonical());
        m.put("coverage", projection.canonical().get("coverage"));
        m.put("completion", completion);
        if (status != null) {
            m.put("status", status);
        }
        Map<String, Object> out = new TreeMap<>();
        outputs.forEach((k, v) -> out.put(k, v.wire()));
        m.put("outputs", out);
        return new RunManifest(org.dynamisengine.literarynlp.json.Json.frozen(m));
    }

    /** K2 digest. */
    public TypedDigest digest() {
        return TypedDigest.ofCanonical(DigestDomain.RUN_MANIFEST, canonical);
    }
}
