package org.dynamisengine.literarynlp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.cast.MentionLink;
import org.dynamisengine.literarynlp.events.Event;
import org.junit.jupiter.api.Test;

/**
 * LIT-002A: LIT-R01 findings carried into LIT-003 as named known limitations. Each test asserts the
 * 0.2.0 behaviour that R01 observed, on the frozen R01 inputs, so the limitation is reproducible and
 * counted (a disabled test would be a skip, and a skip is never a pass). When LIT-003 fixes one, its
 * test here fails by design and must be replaced by the corrected expectation. See
 * {@code docs/lit-002a/R01-FINDINGS.md}. The reworded-closed-discussion finding (R11-O6, INT-06) is in
 * {@code WithinItemMoveTest}.
 */
class R01FindingsForLit003Test {

    private static Book r01(String name) {
        try {
            return BookJson.read(Fixtures.root().resolve("lit002a/r01/" + name + ".book.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Mention mention(Cast c, String paragraph, String text) {
        return c.mentions().stream().filter(m -> m.paragraphId().equals(paragraph) && m.text().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("no '" + text + "' in " + paragraph));
    }

    @Test
    void knownLimitationSameNameStrangersAreMergedSilently() {
        // R01-O1, R01-O2, R01-O6: "a second Ines Varro, the harbourmaster's grandmother" is linked to the first
        // Ines Varro by name alone, and no identity question is raised. LIT-003 (with K4 occurrence-level
        // referents) must ask instead: never merge, never assert DIFFERENT.
        Cast b = Analyzer.analyze(r01("R01-B")).cast();
        MentionLink first = b.links().get(mention(b, "R01.c1.p1", "Ines Varro").id());
        MentionLink second = b.links().get(mention(b, "R01.c1.p2", "Ines Varro").id());
        assertEquals(MentionLink.Status.LINKED, second.status());
        assertEquals(first.entityId(), second.entityId(), "0.2.0 merges the two people");
        assertTrue(b.proposals().stream().noneMatch(p -> p.a().equals(first.entityId()) || p.b().equals(first.entityId())),
                "and raises no identity question about it");
        // The control: in R01-A the three mentions are the same person, and linking them is correct.
        Cast a = Analyzer.analyze(r01("R01-A")).cast();
        List<String> ids = a.mentions().stream().filter(m -> m.text().equals("Ines Varro"))
                .map(m -> a.links().get(m.id()).entityId()).distinct().toList();
        assertEquals(1, ids.size());
    }

    @Test
    void knownLimitationReportedSpeechIsReadAsNarration() {
        // R05-O2 (and R04-X1): the content of "announced ... that the northern bridge had fallen" is recorded as
        // narrated and positive, so the narration appears to assert a report the next paragraph refutes
        // ("The bridge stood."). LIT-003's reader (or a REPORTED stance for speech complements) must change it.
        Analysis r05 = Analyzer.analyze(r01("R05-A"));
        Event fallen = r05.events().stream().filter(e -> e.trigger().text().equals("fallen")).findFirst()
                .orElseThrow(() -> new AssertionError("no 'fallen' event"));
        assertEquals(Event.Stance.NARRATED, fallen.stance());
        assertEquals(Event.Polarity.POSITIVE, fallen.polarity());
    }
}
