package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/**
 * Paired controls for the two attribution rules changed after the blind run on the independent
 * corpus (see docs/QUALIFICATION.md). New invented text, written after that run; not part of the
 * frozen fixtures.
 */
class IndependentFollowUpControlsTest {

    private static Analysis analyse(String... paragraphs) {
        List<Paragraph> ps = new java.util.ArrayList<>();
        for (int i = 0; i < paragraphs.length; i++) {
            ps.add(new Paragraph("p" + (i + 1), paragraphs[i]));
        }
        return Analyzer.analyze(new Book("t", "t", List.of(new Chapter("c1", "", ps))));
    }

    private static String speakerOf(Analysis a, String quoteText) {
        QuoteAttribution q = a.cast().quotes().stream().filter(x -> x.content().text().equals(quoteText)).findFirst()
                .orElseThrow();
        return q.speakerStatus() == MentionLink.Status.LINKED ? a.cast().label(q.speaker()) : q.speakerStatus().name();
    }

    private static List<String> names(Analysis a) {
        return a.cast().entities().stream().map(CastEntity::label).toList();
    }

    private static List<String> sentences(String text) {
        Analysis a = analyse(text);
        return a.segmented().paragraphs().getFirst().sentences().stream()
                .map(s -> text.substring(s.start(), s.end())).toList();
    }

    // ---- number abbreviations

    @Test
    void aNumberAbbreviationBeforeItsNumeralDoesNotEndTheSentence() {
        assertEquals(2, sentences("The Mk. II winch jammed again. Nobody fixed it.").size());
        assertEquals(2, sentences("They met at No. 12 and talked. Then the rain came.").size());
        assertEquals(2, sentences("See Vol. 3 for the charts. The rest is lost.").size());
    }

    @Test
    void theSameWordsStillEndASentenceWithoutANumeral() {
        assertEquals(2, sentences("She only said No. I asked twice.").size());
        assertEquals(2, sentences("He would not budge, not for any vol. Then he left.").size());
        assertEquals(3, sentences("\"No.\" She turned away. \"Not today.\"").size());
    }

    // ---- the subject directly before the speech verb

    @Test
    void theNameDirectlyBeforeTheVerbSpeaksAfterAnEarlierClause() {
        Analysis a = analyse("Pell Arden and Mirren Holt sat in the boathouse.",
                "Pell, who had mended the net, pushed it aside, and Mirren said, \"Leave it for the morning.\"");
        assertEquals("Mirren Holt", speakerOf(a, "Leave it for the morning."));
    }

    @Test
    void anInterruptingParticipleStillLeavesTheFirstNameAsSpeaker() {
        Analysis a = analyse("Pell Arden and Mirren Holt sat in the boathouse.",
                "Pell, turning to Mirren, said, \"Leave it for the morning.\"");
        assertEquals("Pell Arden", speakerOf(a, "Leave it for the morning."));
    }

    @Test
    void aPronounBeforeTheVerbDoesNotHandTheLineToTheNameBeforeIt() {
        Analysis a = analyse("Pell Arden and Mirren Holt sat in the boathouse.",
                "Pell listened, and when Mirren had finished he said, \"Leave it for the morning.\"");
        assertNotEquals("Mirren Holt", speakerOf(a, "Leave it for the morning."));
    }

    // ---- setting aliases

    private static Setting aliases(List<java.util.Map<String, Object>> list) {
        return Setting.fromJson(java.util.Map.of("schema", "literarynlp.setting.v1", "documentId", "t",
                "calendar", "GREGORIAN", "approvedAliases", list));
    }

    private static final String[] TWO_WRENS = {
        "Old Wren Talley kept the ferry. Wren rowed it for forty years.",
        "Wren Ashby came to the river at nine."};

    @Test
    void anAliasTheSettingGivesToTwoPeopleMergesNeither() {
        Analysis a = analyse(TWO_WRENS);
        Setting s = aliases(List.of(java.util.Map.of("alias", "Wren", "canonical", "Wren Talley"),
                java.util.Map.of("alias", "Wren", "canonical", "Wren Ashby")));
        assertTrue(Retrospective.settingAssertions(a.cast(), s).isEmpty(),
                Retrospective.settingAssertions(a.cast(), s).toString());
    }

    @Test
    void anAliasForOnePersonStillAppliesNextToASharedOne() {
        Analysis a = analyse("Mrs. Edith Rook kept the shop. Everyone called her Edie.", "Edie Rook locked up at six.",
                TWO_WRENS[0], TWO_WRENS[1]);
        Setting s = aliases(List.of(java.util.Map.of("alias", "Wren", "canonical", "Wren Talley"),
                java.util.Map.of("alias", "Wren", "canonical", "Wren Ashby"),
                java.util.Map.of("alias", "Edie Rook", "canonical", "Edith Rook")));
        List<IdentityView.Assertion> got = Retrospective.settingAssertions(a.cast(), s);
        assertFalse(got.isEmpty());
        assertTrue(got.stream().allMatch(x -> x.reason().contains("Edie Rook")), got.toString());
    }

    // ---- characters kept in the scene by pronouns

    private static MentionLink link(Analysis a, String paragraph, String text) {
        Mention m = a.cast().mentions().stream().filter(x -> x.paragraphId().equals(paragraph) && x.text().equals(text))
                .findFirst().orElseThrow();
        return a.cast().links().get(m.id());
    }

    @Test
    void aCharacterCarriedOnlyByPronounsStaysACandidate() {
        Analysis a = analyse("Mrs. Varga kept the bakery on the corner.",
                "A courier stamped the snow off his boots at the door.",
                "Mrs. Varga gave him the answering sign and sat down across from him. "
                        + "Mr. Toller leaned in the doorway with his arms folded.",
                "\"What word from the committee?\" she asked.",
                "\"That the thaw is early.\" He smiled. \"Only that.\"");
        MentionLink he = link(a, "p5", "He");
        assertEquals(MentionLink.Status.AMBIGUOUS, he.status());
        // F3 (LIT-002A): "Mrs." no longer removes Varga from the candidates for "He"; the pronoun still abstains.
        assertEquals(java.util.Set.of("Toller", "a courier", "Varga"),
                he.candidateIds().stream().map(a.cast()::label).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void withNoOtherCharacterInTheSceneThePronounStillLinks() {
        Analysis a = analyse("Mrs. Varga kept the bakery on the corner.",
                "Mrs. Varga gave the cat its saucer and sat down by the stove.",
                "Mr. Toller leaned in the doorway with his arms folded.",
                "\"What word from the committee?\" she asked.",
                "\"That the thaw is early.\" He smiled. \"Only that.\"");
        MentionLink he = link(a, "p5", "He");
        assertEquals(MentionLink.Status.LINKED, he.status());
        assertEquals("Toller", a.cast().label(he.entityId()));
    }

    // ---- capitalised first words that are not people

    @Test
    void aCapitalisedFirstWordBeforeAPrepositionOrPronounIsNotAPerson() {
        Analysis a = analyse("Mirren Holt rowed out alone.",
                "Halfway over she shipped the oars and listened.",
                "\"Salt before supper,\" Mirren said.");
        assertFalse(names(a).contains("Halfway"), names(a).toString());
        assertFalse(names(a).contains("Salt"), names(a).toString());
        assertEquals("Mirren Holt", speakerOf(a, "Salt before supper,"));
    }

    @Test
    void numberWordsImperativesAndAdverbsAreNotPeople() {
        Analysis a = analyse("Mirren Holt kept the light on the point.",
                "Twenty-two boats went out that spring. Seventeen came back.",
                "\"Fetch the lamp, Mirren.\"",
                "Afterwards Mirren sat on the step. Signed by M. Holt, keeper.");
        List<String> names = names(a);
        for (String word : List.of("Twenty-two", "Seventeen", "Fetch", "Afterwards Mirren", "Afterwards", "Signed")) {
            assertFalse(names.contains(word), word + " in " + names);
        }
        assertTrue(names.contains("Mirren Holt"), names.toString());
    }

    @Test
    void namesBeforeADeterminerOrNumberLikeNamesSeenMidSentenceStay() {
        Analysis a = analyse("They sent for Seven and for Brannagh.",
                "Seven the clerk came first. Brannagh the smith came after.");
        List<String> names = names(a);
        assertTrue(names.contains("Seven"), names.toString());
        assertTrue(names.contains("Brannagh"), names.toString());
    }

    @Test
    void aNameSeenElsewhereStaysANameBeforeAPreposition() {
        Analysis a = analyse("The ferry was late and Corran knew it.",
                "Corran across the deck shouted at nobody.");
        assertTrue(names(a).contains("Corran"), names(a).toString());
    }

    @Test
    void aFirstWordFollowedByItsVerbIsStillAName() {
        Analysis a = analyse("Ysolde climbed the ladder.");
        assertTrue(names(a).contains("Ysolde"), names(a).toString());
    }
}
