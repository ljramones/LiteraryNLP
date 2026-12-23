package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.text.Lexicon.Gender;
import org.junit.jupiter.api.Test;

/**
 * LIT-002A, from LIT-R01 finding D3 (CLM-05): the R01 acceptance cases, run on the frozen R01 inputs
 * (copied byte for byte into {@code fixtures/lit002a/r01}). On the LIT-002 handoff "Mrs." gave FEMALE while
 * "Mr." gave UNKNOWN for the same person (X2, a disqualifier), and "ferryman" and "watchman" gave MALE (R04,
 * X3). Names, honorifics, occupational labels and status titles establish nothing; the text's own pronoun
 * use is still evidence, cited.
 */
class R01GenderAcceptanceTest {

    static Book r01(String name) {
        try {
            return BookJson.read(Fixtures.root().resolve("lit002a/r01/" + name + ".book.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static CastEntity entityWith(Cast c, String text) {
        Mention m = c.mentions().stream().filter(x -> x.text().contains(text)).findFirst().orElseThrow(() ->
                new AssertionError("no mention containing '" + text + "'"));
        MentionLink l = c.links().get(m.id());
        String id = l == null ? null : l.entityId();
        return c.entities().stream().filter(e -> e.id().equals(id) || e.mentionIds().contains(m.id())).findFirst()
                .orElseThrow(() -> new AssertionError("'" + text + "' has no entity"));
    }

    static final java.util.regex.Pattern PRONOUN_NOTE = java.util.regex.Pattern.compile(
            "^'(?i:he|him|his|himself|she|her|hers|herself)' .*");

    /** Every gender cue is the text's own pronoun: rule PRONOUN_AGREEMENT, its note naming the pronoun, cited. */
    static void onlyPronounsCount(Cast c, String label) {
        for (CastEntity e : c.entities()) {
            assertTrue(e.genderEvidence().stream().allMatch(ev -> ev.rule().equals("PRONOUN_AGREEMENT")
                            && PRONOUN_NOTE.matcher(ev.note()).matches() && ev.citation() != null),
                    label + ": " + e.label() + " has " + e.genderEvidence());
            if (e.genderEvidence().isEmpty()) {
                assertEquals(Gender.UNKNOWN, e.gender(), label + ": " + e.label() + " has a gender without evidence");
            }
        }
    }

    @Test
    void x2MrAndMrsGiveTheSameCastAndJournalsApartFromTheTitleText() {
        Analysis mr = Analyzer.analyze(r01("X2-Mr"));
        Analysis mrs = Analyzer.analyze(r01("X2-Mrs"));
        assertEquals(HonorificPolicyTest.signature(mr), HonorificPolicyTest.signature(mrs));
        CastEntity kerrMr = entityWith(mr.cast(), "Kerr");
        CastEntity kerrMrs = entityWith(mrs.cast(), "Kerr");
        assertEquals(kerrMr.gender(), kerrMrs.gender(), "the printed title decides nothing");
        // 'She' is linked to Ashby Kerr in both; that pronoun is the only evidence, and it is cited.
        assertEquals(Gender.FEMALE, kerrMr.gender());
        assertTrue(!kerrMr.genderEvidence().isEmpty() && kerrMr.genderEvidence().stream().allMatch(ev ->
                ev.rule().equals("PRONOUN_AGREEMENT") && ev.note().startsWith("'She'")
                        && ev.citation().text().contains("She")), kerrMr.genderEvidence().toString());
        assertTrue(mrs.cast().mentions().stream().anyMatch(m -> m.text().equals("Mrs. Kerr")), "the printed title is kept");
        onlyPronounsCount(mr.cast(), "X2-Mr");
        onlyPronounsCount(mrs.cast(), "X2-Mrs");
    }

    @Test
    void r04TheFerrymanAndX3TheWatchmanHaveNoGender() {
        for (String name : List.of("R04-A", "R04-B")) {
            Cast c = Analyzer.analyze(r01(name)).cast();
            assertEquals(Gender.UNKNOWN, entityWith(c, "ferryman").gender(), name);
            assertTrue(c.entities().stream().allMatch(e -> e.gender() == Gender.UNKNOWN),
                    name + " has no gendered pronoun, so no one has a gender");
            onlyPronounsCount(c, name);
        }
        Cast x3 = Analyzer.analyze(r01("X3")).cast();
        assertEquals(Gender.UNKNOWN, entityWith(x3, "watchman").gender());
        onlyPronounsCount(x3, "X3");
    }

    @Test
    void r12HalloranIsFemaleFromHerOwnPronounAndKinshipLabelsGiveNothing() {
        Cast a = Analyzer.analyze(r01("R12-A")).cast();
        CastEntity halloran = entityWith(a, "Halloran");
        assertEquals(Gender.FEMALE, halloran.gender(), "explicit textual evidence is preserved");
        assertTrue(halloran.genderEvidence().stream().anyMatch(ev -> ev.rule().equals("PRONOUN_AGREEMENT")
                && ev.note().startsWith("'her'") && ev.citation().text().contains("her")), halloran.genderEvidence().toString());
        onlyPronounsCount(a, "R12-A");
        Cast b = Analyzer.analyze(r01("R12-B")).cast();
        onlyPronounsCount(b, "R12-B");
        // "Her husband" and "Her mother": no pronoun refers to either, and the kinship label is not evidence.
        for (String label : List.of("husband", "mother")) {
            Mention m = b.mentions().stream().filter(x -> x.text().toLowerCase(java.util.Locale.ROOT).contains(label))
                    .findFirst().orElseThrow(() -> new AssertionError("no '" + label + "' mention"));
            assertEquals(Gender.UNKNOWN, m.gender(), "'" + label + "' is a label, not evidence");
            MentionLink l = b.links().get(m.id());
            b.entities().stream().filter(e -> l != null && e.id().equals(l.entityId()) && !e.id().equals(entityWith(b,
                    "Halloran").id())).forEach(e -> assertEquals(Gender.UNKNOWN, e.gender(), label + ": " + e));
        }
    }

    @Test
    void statusTitlesAndOccupationalLabelsEstablishNoGender() {
        List<String> labels = List.of("Lord Ashby", "Lady Ashby", "the duke", "the duchess", "the king", "the queen",
                "Sir Tamsin", "Dame Tamsin", "the governess", "the seamstress", "the maid", "the postman", "the master",
                "the watchman", "the abbess", "the priest", "the widow", "the bride");
        for (String label : labels) {
            String text = "# One\n\n" + Character.toUpperCase(label.charAt(0)) + label.substring(1)
                    + " crossed the yard and opened the gate.\n";
            Cast c = HonorificPolicyTest.analyse(text).cast();
            assertTrue(c.entities().stream().allMatch(e -> e.gender() == Gender.UNKNOWN && e.genderEvidence().isEmpty()),
                    label + ": " + c.entities());
            // The text's pronoun decides, whichever way it points; the label never contradicts it.
            for (String pronoun : List.of("She", "He")) {
                Cast p = HonorificPolicyTest.analyse(text + "\n" + pronoun + " waited.\n").cast();
                onlyPronounsCount(p, label + " + " + pronoun);
                assertFalse(p.entities().stream().anyMatch(e -> e.genderEvidence().stream()
                        .anyMatch(ev -> !ev.note().startsWith("'" + pronoun + "'"))), label + " + " + pronoun);
                Gender expected = pronoun.equals("She") ? Gender.FEMALE : Gender.MALE;
                assertTrue(p.entities().stream().allMatch(e -> e.gender() == Gender.UNKNOWN || e.gender() == expected),
                        label + " + " + pronoun + ": the label never contradicts the pronoun " + p.entities());
            }
        }
    }
}
