package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.junit.jupiter.api.Test;

/**
 * Paired controls for the two name-extension rules added after the confirmation first run (see
 * docs/QUALIFICATION.md). Written after that run, with new invented text; they are not part of the frozen
 * fixtures. Each rule has a positive control (the rule fires) and a negative control (ordinary linking still
 * happens).
 */
class NameExtensionControlsTest {

    private static Cast cast(String text) {
        return Analyzer.analyze(PlainTextBook.parse(text, "control", "control")).cast();
    }

    private static MentionLink link(Cast c, String text, int occurrence) {
        List<Mention> ms = c.mentions().stream().filter(m -> m.text().equals(text)).toList();
        return c.links().get(ms.get(occurrence).id());
    }

    @Test
    void aFamilyTitleAndSurnameDoesNotAbsorbANewGivenName() {
        Cast c = cast("""
                # One

                Mr. Brack owned the mill on the hill.

                Ada Brack came in from the yard with a basket of eggs.
                """);
        MentionLink mr = link(c, "Mr. Brack", 0);
        MentionLink ada = link(c, "Ada Brack", 0);
        assertEquals(MentionLink.Status.LINKED, ada.status());
        assertNotEquals(mr.entityId(), ada.entityId(), "Ada Brack may be Mr. Brack's wife or daughter");
        assertTrue(c.proposals().stream().anyMatch(p -> p.basis() == IdentityProposal.Basis.SHARED_NAME
                && List.of(p.a(), p.b()).containsAll(List.of(mr.entityId(), ada.entityId()))
                && p.evidence().stream().anyMatch(e -> e.rule().equals("FAMILY_TITLE"))),
                "the shared surname is put to the author as a question");
    }

    @Test
    void aRankTitleStillTakesAGivenName() {
        Cast c = cast("""
                # One

                Captain Vey stood at the rail.

                Captain Oren Vey gave the order to sail.
                """);
        assertEquals(link(c, "Captain Vey", 0).entityId(), link(c, "Captain Oren Vey", 0).entityId());
    }

    @Test
    void pronounsOfOppositeGenderUndoANameExtension() {
        Cast c = cast("""
                # One

                Lio shook her head and went back to the kitchen.

                Lio Marsh, the warden, unlocked the gate.

                Lio Marsh was old. He walked the wall every morning.

                Lio set the table.
                """);
        MentionLink shortForm = link(c, "Lio", 0);
        MentionLink longForm = link(c, "Lio Marsh", 0);
        assertNotEquals(shortForm.entityId(), longForm.entityId(), "'her' and 'he' point at two people");
        assertEquals(longForm.entityId(), link(c, "Lio Marsh", 1).entityId());
        assertEquals(MentionLink.Status.AMBIGUOUS, link(c, "Lio", 1).status(), "a later bare 'Lio' abstains");
        assertTrue(c.proposals().stream().anyMatch(p -> p.evidence().stream()
                .anyMatch(e -> e.rule().equals("PRONOUN_GENDER"))), "the contradiction is cited");
    }

    @Test
    void pronounsOfTheSameGenderKeepTheNameExtension() {
        Cast c = cast("""
                # One

                Lio shook her head and went back to the kitchen.

                Lio Marsh, the warden, unlocked the gate.

                Lio Marsh was old. She walked the wall every morning.
                """);
        assertEquals(link(c, "Lio", 0).entityId(), link(c, "Lio Marsh", 0).entityId());
        assertEquals(link(c, "Lio", 0).entityId(), link(c, "Lio Marsh", 1).entityId());
    }
}
