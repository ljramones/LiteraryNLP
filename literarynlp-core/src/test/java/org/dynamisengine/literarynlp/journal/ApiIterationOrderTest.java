package org.dynamisengine.literarynlp.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.assessment.AuthorInterview;
import org.dynamisengine.literarynlp.assessment.RecordedReading;
import org.dynamisengine.literarynlp.ontology.Meta;
import org.dynamisengine.literarynlp.ontology.OntRecord;
import org.dynamisengine.literarynlp.ontology.Rid;
import org.junit.jupiter.api.Test;

/**
 * F2 (LIT-002A): maps and sets the public API hands out iterate in a defined order, never in the per-launch
 * order of {@code Map.copyOf} or {@code Set.copyOf}, so a consumer that prints or lists them is stable.
 */
class ApiIterationOrderTest {
    @Test
    void bodiesExtrasVerdictsAndKindsIterateInADefinedOrder() {
        Map<String, Object> body = new HashMap<>(Map.of("zeta", 1L, "alpha", 2L, "mid", 3L, "beta", 4L));
        AppendRequest r = new AppendRequest("order-test-0001", Head.empty(1), "decision", body);
        assertEquals(List.of("alpha", "beta", "mid", "zeta"), List.copyOf(r.body().keySet()));
        Entry e = new Entry("j1", 1, "decision", body, false, "rec");
        assertEquals(List.of("alpha", "beta", "mid", "zeta"), List.copyOf(e.body().keySet()));
        RecordedReading.Entry x = new RecordedReading.Entry("r1", "observation", "t", List.of(), Map.of("why", "w",
                "alternatives", List.of(), "priority", 1L, "topic", Map.of()));
        assertEquals(List.of("alternatives", "priority", "topic", "why"), List.copyOf(x.extra().keySet()));
        Map<AuthorInterview.Feedback, Integer> v = Map.of(AuthorInterview.Feedback.MISSED_PROBLEM, 1,
                AuthorInterview.Feedback.USEFUL, 2, AuthorInterview.Feedback.NUISANCE, 3);
        AuthorInterview.Burden b = new AuthorInterview.Burden(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, v);
        assertEquals(List.of(AuthorInterview.Feedback.USEFUL, AuthorInterview.Feedback.NUISANCE,
                AuthorInterview.Feedback.MISSED_PROBLEM), List.copyOf(b.verdicts().keySet()));
        OntRecord.Agent a = new OntRecord.Agent(Rid.of(Rid.Kind.AGENT, "a"), Meta.scripted("w", "main", 0),
                Set.of(OntRecord.AgentKind.values()));
        assertEquals(List.of(OntRecord.AgentKind.values()), List.copyOf(a.kindCandidates()));
    }
}
