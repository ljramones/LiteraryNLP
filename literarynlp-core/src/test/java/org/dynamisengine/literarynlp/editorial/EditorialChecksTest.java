package org.dynamisengine.literarynlp.editorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.eval.PairRunner;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.Test;

/** Editorial checks with a positive and a negative control per feature. */
class EditorialChecksTest {

    private static List<Finding> findings(Book book, Setting setting) {
        Analysis a = Analyzer.analyze(book);
        return EditorialChecks.run(new EditorialChecks.Inputs(book, a.segmented(), a.cast(), a.times(), a.events(), setting,
                IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()))));
    }

    private static Book one(String text) {
        return new Book("t", "t", List.of(new Chapter("c1", "", List.of(new Paragraph("p1", text)))));
    }

    @Test
    void devStoryFindings() {
        Book book = Fixtures.devBook();
        Retrospective r = Retrospective.of(book, FirstReading.read(book), AuthorKnowledge.of(Fixtures.devSetting()));
        Map<Finding.Kind, List<Finding>> by = r.findings().stream().collect(Collectors.groupingBy(Finding::kind));
        assertEquals(1, by.get(Finding.Kind.SPELLING_CANDIDATE).size());
        assertEquals("Marra", by.get(Finding.Kind.SPELLING_CANDIDATE).getFirst().details().get("suspect"));
        List<Finding> travel = by.get(Finding.Kind.TRAVEL);
        assertTrue(travel.stream().anyMatch(f -> f.severity() == Finding.Severity.WARNING
                && f.details().get("from").equals("Harrowgate")), "1 day where 3 are needed");
        assertTrue(travel.stream().anyMatch(f -> f.severity() == Finding.Severity.CONSISTENT
                && f.details().get("from").equals("Ostwick")), "4 days where 3 are needed");
        assertEquals(Finding.Severity.CONSISTENT, by.get(Finding.Kind.AGE).getFirst().severity());
        assertEquals(Finding.Severity.CONSISTENT, by.get(Finding.Kind.SEASON).getFirst().severity(), "summit snow in July");
        assertEquals("Meiji 4", by.get(Finding.Kind.ERA_DATE).getFirst().details().get("written"));
        List<String> promises = by.get(Finding.Kind.PROMISE).stream().map(f -> (String) f.details().get("status")).toList();
        assertEquals(List.of("FULFILLED", "OUTSTANDING"), promises);
        assertTrue(by.get(Finding.Kind.YEAR_INFERRED).size() >= 4, "years written without a year are flagged as inferred");
    }

    @Test
    void identicalAndCanonicallyEquivalentNamesAreNeverFlagged() {
        String text = "Zoë met Zoe\u0308 at the inn. Kenji spoke to Kenji. Hale and Hale left.";
        List<Finding> f = findings(one(text), Setting.EMPTY);
        assertTrue(f.stream().noneMatch(x -> x.kind() == Finding.Kind.SPELLING_CANDIDATE), f.toString());
    }

    @Test
    void approvedDictionaryAndVariantsSuppressCandidates() {
        String text = "Mara Quill rode north. Mara Quill slept. Marra Quill woke.";
        assertEquals(1, findings(one(text), Setting.EMPTY).stream()
                .filter(x -> x.kind() == Finding.Kind.SPELLING_CANDIDATE).count());
        Setting both = new Setting(null, List.of(), List.of(), List.of("Mara", "Marra"), List.of(), List.of());
        assertEquals(0, findings(one(text), both).stream().filter(x -> x.kind() == Finding.Kind.SPELLING_CANDIDATE).count());
        Setting variant = new Setting(null, List.of(), List.of(), List.of(), List.of(), List.of(List.of("Mara", "Marra")));
        assertEquals(0, findings(one(text), variant).stream().filter(x -> x.kind() == Finding.Kind.SPELLING_CANDIDATE).count());
    }

    @Test
    void damerauLevenshtein() {
        assertEquals(1, EditorialChecks.distance("mara", "marra"));
        assertEquals(1, EditorialChecks.distance("oskar", "oscar"));
        assertEquals(1, EditorialChecks.distance("hale", "hael"), "a transposition is one edit");
        assertEquals(0, EditorialChecks.distance("zoë", "zoë"));
    }

    @Test
    void seasonNeedsPlaceAndCalendar() {
        Setting setting = Fixtures.devSetting();
        List<Finding> noPlace = findings(one("It was July. Frost lay on the fields."), setting);
        assertTrue(noPlace.stream().anyMatch(f -> f.kind() == Finding.Kind.SEASON && f.severity() == Finding.Severity.UNCERTAIN));
        List<Finding> noCalendar = findings(one("In July, frost lay over Ostwick."), Setting.EMPTY);
        assertTrue(noCalendar.stream().anyMatch(f -> f.kind() == Finding.Kind.SEASON
                && f.severity() == Finding.Severity.UNCERTAIN));
        List<Finding> warn = findings(one("In July, frost lay over Ostwick."), setting);
        assertTrue(warn.stream().anyMatch(f -> f.kind() == Finding.Kind.SEASON && f.severity() == Finding.Severity.WARNING));
        List<Finding> winter = findings(one("In January, frost lay over Ostwick."), setting);
        assertTrue(winter.stream().anyMatch(f -> f.kind() == Finding.Kind.SEASON
                && f.severity() == Finding.Severity.CONSISTENT));
    }

    @Test
    void pairedControlsPassExceptTheDocumentedPronounCase() {
        // F3 (LIT-002A): against the frozen expectations, PAIR-HONORIFIC now fails by design, because its
        // expected answer reads gender from "Mr." and "Mrs."; the system abstains between the two Satos.
        List<String> historical = PairRunner.run(Fixtures.json("pairs/pairs.json")).stream().filter(o -> !o.passed())
                .map(o -> o.pairId() + " " + o.side()).toList();
        assertEquals(List.of("PAIR-HONORIFIC a", "PAIR-HONORIFIC b", "PAIR-PRONOUN a"), historical);
        List<PairRunner.Outcome> outcomes = PairRunner.run(Fixtures.json("pairs/pairs.json"),
                Fixtures.json("pairs/policy-0.2.0.json"));
        assertEquals(30, outcomes.size());
        assertEquals(2, outcomes.stream().filter(o -> o.detail().startsWith("[policy]") && o.passed()).count(),
                "the policy-aware expectation (abstention) holds on both sides");
        List<String> failed = outcomes.stream().filter(o -> !o.passed()).map(o -> o.pairId() + " " + o.side()).toList();
        // PAIR-PRONOUN a needs to know that "Ito" is male; the library has no name-gender lexicon and abstains.
        assertEquals(List.of("PAIR-PRONOUN a"), failed);
        for (String feature : outcomes.stream().map(PairRunner.Outcome::feature).distinct().toList()) {
            long passedSides = outcomes.stream().filter(o -> o.feature().equals(feature) && o.passed()).count();
            assertTrue(passedSides >= 1, feature + " has a passing control");
        }
    }

    @Test
    void anAlwaysAbstainingSystemFailsThePositiveControls() {
        List<PairRunner.Outcome> outcomes = PairRunner.run(Fixtures.json("pairs/pairs.json"));
        // An abstainer gives "no event / AMBIGUOUS / none / not checked" everywhere: count how many expectations demand
        // a definite answer. Each of these would fail for an abstainer, so the suite cannot be passed by abstaining.
        long definite = outcomes.stream().filter(o -> !o.detail().contains("expected abstention")
                && !o.detail().contains("expected addressee null")).count();
        assertTrue(definite >= 25, "positive controls requiring an answer: " + definite);
        assertFalse(outcomes.stream().allMatch(o -> o.detail().contains("abstention")));
    }
}
