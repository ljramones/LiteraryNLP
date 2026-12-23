package org.dynamisengine.literarynlp.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Keeps the LIT-002 performance harness runnable (QA-01 stress set, REV-02 full scoped recomputation):
 * a small workload, results equal across observations and across two independent stores, counters present.
 */
class Lit002BenchmarkSmokeTest {
    @Test
    @SuppressWarnings("unchecked")
    void smallWorkloadsProduceEqualCanonicalResultsAcrossStoresAndObservations() throws IOException {
        Map<String, Object> a = Lit002Benchmark.cold(6000, 4, 7);
        Map<String, Object> b = Lit002Benchmark.cold(6000, 4, 7);
        Map<String, Object> oa = (Map<String, Object>) a.get("observation");
        Map<String, Object> ob = (Map<String, Object>) b.get("observation");
        assertEquals(oa.get("result"), ob.get("result"), "a fresh store gives the same canonical result");
        for (String k : List.of("analysisCalls", "recordsReplayed", "alignments", "diffTokens", "serializedBytes",
                "allocatedMiB", "questions", "decisions")) {
            assertTrue(oa.containsKey(k), k);
        }
        assertEquals(1L, oa.get("analysisCalls"), "one full scoped recomputation, no partial index");
        Map<String, Object> w = Lit002Benchmark.warm(6000, 4, 7, 3);
        assertEquals(Boolean.TRUE, w.get("canonicalResultsEqual"));
    }
}
