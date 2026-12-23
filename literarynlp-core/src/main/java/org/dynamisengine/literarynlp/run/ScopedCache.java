package org.dynamisengine.literarynlp.run;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * Separate caches per visibility domain (EPI-03). The domain key is the projection digest; an entry can
 * only be found by a caller that already holds that projection, so no reading can see another
 * domain's entries. Visible metadata is the domain key and the entry names, nothing else.
 */
public final class ScopedCache {
    private final Map<TypedDigest, Map<String, byte[]>> domains = new ConcurrentHashMap<>();

    /** Stores bytes under a name in a domain. */
    public void put(TypedDigest domain, String name, byte[] bytes) {
        domains.computeIfAbsent(domain, d -> new ConcurrentHashMap<>()).put(name, bytes.clone());
    }

    /** Bytes in a domain, or null. */
    public byte[] get(TypedDigest domain, String name) {
        Map<String, byte[]> m = domains.get(domain);
        byte[] b = m == null ? null : m.get(name);
        return b == null ? null : b.clone();
    }

    /** Visible metadata of one domain. */
    public Map<String, Object> metadata(TypedDigest domain) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("domain", domain.wire());
        Map<String, byte[]> entries = domains.getOrDefault(domain, Map.of());
        m.put("entries", new ArrayList<Object>(new TreeMap<>(entries).keySet()));
        return m;
    }

    /** Removes a domain (used by purge). */
    public void evict(TypedDigest domain) {
        domains.remove(domain);
    }

    /** Number of domains (operational; not a reader-visible channel). */
    public int domainCount() {
        return domains.size();
    }
}
