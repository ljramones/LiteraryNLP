package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.bench.SyntheticNovel;
import org.junit.jupiter.api.Test;

/**
 * 0.2.0 computes identity groups once, after the view is built (LIT-002 step 6 profiling). The result
 * must equal the released brute-force definition: every entity the view calls the same, in order of
 * introduction. Checked with and without merges and on a synthetic book with recurring names.
 */
class IdentityViewGroupTest {
    private static void sameAsBruteForce(Cast cast, IdentityView view) {
        List<String> ids = cast.entities().stream().map(CastEntity::id).toList();
        for (String id : ids) {
            List<String> expected = new ArrayList<>();
            for (String other : ids) {
                if (view.same(id, other)) {
                    expected.add(other);
                }
            }
            assertEquals(expected, new ArrayList<>(view.group(id)), id);
        }
        assertTrue(view.group("no-such-entity").isEmpty());
    }

    @Test
    void frozenGroupsEqualTheBruteForceDefinition() {
        Analysis dev = Analyzer.analyze(Fixtures.devBook());
        Cast cast = dev.cast();
        sameAsBruteForce(cast, IdentityView.none(cast));
        IdentityView text = IdentityView.of(cast, IdentityView.textAssertions(cast));
        assertTrue(!text.merges().isEmpty(), "the development story has narrator-asserted identities");
        sameAsBruteForce(cast, text);
        List<CastEntity> es = cast.entities();
        List<IdentityView.Assertion> chain = new ArrayList<>(IdentityView.textAssertions(cast));
        for (int i = 0; i + 1 < Math.min(6, es.size()); i++) {
            chain.add(new IdentityView.Assertion(es.get(i).id(), es.get(i + 1).id(), true, IdentityView.Source.AUTHOR, "chain"));
        }
        sameAsBruteForce(cast, IdentityView.of(cast, chain));
        Cast syn = Analyzer.analyze(SyntheticNovel.generate(5, 8000, 4)).cast();
        sameAsBruteForce(syn, IdentityView.of(syn, IdentityView.textAssertions(syn)));
    }

    @Test
    void callersCannotChangeTheFrozenGroups() {
        Cast cast = Analyzer.analyze(Fixtures.devBook()).cast();
        IdentityView view = IdentityView.of(cast, IdentityView.textAssertions(cast));
        String id = cast.entities().getFirst().id();
        List<String> before = new ArrayList<>(view.group(id));
        view.group(id).clear();
        assertEquals(before, new ArrayList<>(view.group(id)));
    }
}
