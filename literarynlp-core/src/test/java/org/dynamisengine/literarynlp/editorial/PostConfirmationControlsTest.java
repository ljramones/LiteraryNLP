package org.dynamisengine.literarynlp.editorial;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/**
 * Paired controls for the segmentation, travel and relative-time changes made after the confirmation first run
 * (see docs/QUALIFICATION.md). New invented text, written after that run; not part of the frozen fixtures.
 */
class PostConfirmationControlsTest {

    private static final Setting SETTING = Setting.fromJson(Map.of(
            "schema", "literarynlp.setting.v1",
            "documentId", "t",
            "calendar", "GREGORIAN",
            "places", List.of(Map.of("name", "Dunmere", "hemisphere", "NORTH", "climate", "TEMPERATE"),
                    Map.of("name", "Kell", "hemisphere", "NORTH", "climate", "TEMPERATE")),
            "travel", List.of(Map.of("from", "Dunmere", "to", "Kell", "minimumDays", 4L, "mode", "road",
                    "bidirectional", true))));

    private static Book one(String text) {
        return new Book("t", "t", List.of(new Chapter("c1", "", List.of(new Paragraph("p1", text)))));
    }

    private static List<String> sentences(String text) {
        Analysis a = Analyzer.analyze(one(text));
        return a.segmented().paragraphs().getFirst().sentences().stream()
                .map(s -> text.substring(s.start(), s.end())).toList();
    }

    private static Finding.Severity travel(String text) {
        Book book = one(text);
        Analysis a = Analyzer.analyze(book);
        List<Finding> fs = EditorialChecks.run(new EditorialChecks.Inputs(book, a.segmented(), a.cast(), a.times(),
                a.events(), SETTING, IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()))));
        return fs.stream().filter(f -> f.kind() == Finding.Kind.TRAVEL).filter(f -> f.message().startsWith("Ida"))
                .map(Finding::severity).findFirst().orElseThrow();
    }

    @Test
    void initialsAfterATitleOrBeforeAnotherInitialStayInTheSentence() {
        assertEquals(2, sentences("Dr. A. J. Brook signed it. Then he left.").size());
        assertEquals(2, sentences("A. J. Brook signed it. Then he left.").size());
    }

    @Test
    void aCapitalLetterWordStillEndsASentence() {
        assertEquals(2, sentences("She gave the essay an A. Then she left.").size());
        assertEquals(2, sentences("Nobody went but I. Then the rain came.").size());
    }

    @Test
    void aSpanCountedFromAnotherCharactersLaterDateIsNotSettled() {
        // "A few days later" may count from Ida's own 3 May or from Ben's 9 May.
        assertEquals(Finding.Severity.UNCERTAIN, travel(
                "Ben left Dunmere on 1 May 1871 and reached Kell on 9 May. Ida left Dunmere on 3 May. "
                        + "A few days later she reached Kell."));
    }

    @Test
    void aSpanWhoseAnchorsAgreeIsStillChecked() {
        // The date just before "Some weeks later" is also the latest date: one reading, a decisive check.
        assertEquals(Finding.Severity.CONSISTENT, travel(
                "Ben left Dunmere on 1 May 1871 and reached Kell on 9 May. Ida left Dunmere on 10 May. "
                        + "Some weeks later she reached Kell."));
    }

    @Test
    void aFrontedDateAndAFromPlaceMakeAJourneyCheckable() {
        assertEquals(Finding.Severity.WARNING, travel(
                "On 1 May 1871, Ida sailed from Dunmere, and she landed at Kell on 2 May."));
    }

    @Test
    void theSameJourneyWithEnoughDaysIsConsistent() {
        assertEquals(Finding.Severity.CONSISTENT, travel(
                "On 1 May 1871, Ida sailed from Dunmere, and she landed at Kell on 9 May."));
    }
}
