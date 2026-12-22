package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.json.Json;
import java.nio.file.Path;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The learned passage finder on paraphrases of dev-story sentences.
 *
 * <p>The paraphrases were written for this test, before any result was seen, in the way an author
 * describes a scene from memory: different words, no quotation. Ranks are reported for every query,
 * misses included. The thresholds are regression guards set a little below the first run's
 * results (to absorb cross-platform float drift between close scores), not goals.
 */
class PassageFinderTest {
    /**
     * A paraphrase and where it points.
     *
     * @param query     the author's description
     * @param paragraph the paragraph meant
     * @param snippet   text inside the sentence meant, or {@code null} when any sentence of the
     *                  paragraph answers the description
     */
    record Probe(String query, String paragraph, String snippet) {
    }

    static final List<Probe> PROBES = List.of(
            new Probe("the ferryman warns her that a board is loose since the flood", "ch2.p3", null),
            new Probe("the innkeeper brings her a bowl of soup", "ch1.p2", "barley soup"),
            new Probe("Edith says her brother Tomas died in the river last winter", "ch1.p8", "Tomas drowned last winter"),
            new Probe("Arthur rescued her from a burning bridge when she was little", "ch2.p2", "Ashby bridge burned"),
            new Probe("the ferryman takes off his hood and turns out to be Tomas, who never drowned", "ch4.p2", null),
            new Probe("she writes to Zoë that she arrived safely", "ch1.p11", null),
            new Probe("the old man was born in 1801 and walks with a stick", "ch3.p7", null),
            new Probe("snow stayed on the mountain top all summer", "ch4.p1", "Snow still lay"),
            new Probe("Edith wants to meet at the mill in May and asks her to bring the letters", "ch2.p10", null),
            new Probe("the inn's sign had Japanese characters and a red lantern painted under it", "ch1.p1",
                    "The sign above the inn"),
            new Probe("the boy was grooming the horse in the stable yard", "ch2.p8", "brushing the grey mare"),
            new Probe("Edith accuses him of letting her grieve for him", "ch4.p5", null),
            new Probe("Kenji records the date in the ledger using the old Japanese era", "ch4.p8", null),
            new Probe("Zoë and Mara quarrel about which way to go until late at night", "ch3.p8",
                    "argued about the route"));

    /**
     * Harder paraphrases with almost no content word in common with their target, written after the
     * first set scored 14/14 (the first set shares names and nouns such as "ledger" or "1801").
     */
    static final List<Probe> LOW_OVERLAP_PROBES = List.of(
            new Probe("a warning about a damaged step on the boat", "ch2.p3", null),
            new Probe("the man who runs the lodging serves her a hot meal", "ch1.p2", "barley soup"),
            new Probe("someone thought dead turns out to be alive", "ch4.p2", null),
            new Probe("a childhood memory of being carried out of a fire", "ch2.p2", "Ashby bridge burned"),
            new Probe("an old man who is still vigorous at seventy", "ch3.p7", "At seventy"),
            new Probe("the boatman refuses to talk any further", "ch2.p7", "would say no more"),
            new Probe("she sends a note to her friend in another town", "ch1.p11", null),
            new Probe("the sister is too shocked to say anything", "ch4.p4", null),
            new Probe("the horse raises its head at the noise", "ch4.p6", null),
            new Probe("the roads were very muddy when she returned", "ch3.p5", null));

    private static MiniLmEmbedder embedder;
    private static Book book;

    @BeforeAll
    static void open() throws IOException {
        embedder = MiniLmEmbedder.open(TestModel.require());
        book = Fixtures.devBook();
    }

    @AfterAll
    static void close() {
        if (embedder != null) {
            embedder.close();
        }
    }

    @Test
    void paraphrasesFindTheirPassages() {
        int[] counts = evaluate("passage-finder.json", book, PROBES);
        assertTrue(counts[0] >= 13, "sentence top-1 fell to " + counts[0]);
        assertTrue(counts[2] >= 14, "sentence top-5 fell to " + counts[2]);
        assertTrue(counts[4] >= 12, "paragraph top-3 fell to " + counts[4]);
    }

    @Test
    void lowOverlapParaphrasesFindTheirPassages() {
        int[] counts = evaluate("passage-finder-low-overlap.json", book, LOW_OVERLAP_PROBES);
        assertTrue(counts[0] >= 8, "low-overlap sentence top-1 fell to " + counts[0]);
        assertTrue(counts[2] >= 9, "low-overlap sentence top-5 fell to " + counts[2]);
    }

    /**
     * The same probes with the confirmation story's text added as distractors (its labels are never
     * read). Its chapter and paragraph ids ({@code c1.p1}) do not collide with the dev story's.
     */
    @Test
    void probesStillRankWithAnotherStoryAsDistractors() throws IOException {
        Book other = BookJson.read(Path.of(System.getProperty("literarynlp.fixtures", "../fixtures"),
                "confirmation", "salt-clerk.book.json"));
        List<Chapter> chapters = new ArrayList<>(book.chapters());
        chapters.addAll(other.chapters());
        Book both = new Book("dev-plus-distractors", "", chapters);
        int[] counts = evaluate("passage-finder-distractors.json", both, PROBES);
        int[] low = evaluate("passage-finder-low-overlap-distractors.json", both, LOW_OVERLAP_PROBES);
        assertTrue(counts[2] >= 13, "sentence top-5 with distractors fell to " + counts[2]);
        assertTrue(low[2] >= 8, "low-overlap sentence top-5 with distractors fell to " + low[2]);
    }

    /** Returns sentence top-1, top-3, top-5, paragraph top-1, paragraph top-3. */
    private static int[] evaluate(String reportName, Book book, List<Probe> probes) {
        PassageFinder finder = new PassageFinder(embedder);
        PassageFinder.Index sentences = finder.index(book, PassageFinder.Unit.SENTENCE);
        PassageFinder.Index paragraphs = finder.index(book, PassageFinder.Unit.PARAGRAPH);
        int top1 = 0;
        int top3 = 0;
        int top5 = 0;
        int paragraphTop1 = 0;
        int paragraphTop3 = 0;
        List<Object> rows = new ArrayList<>();
        System.out.printf("%s%n%-4s %-5s %-7s %-6s %s%n", reportName, "sent", "para", "target", "score",
                "query -> top candidate");
        for (Probe probe : probes) {
            List<PassageCandidate> ranked = sentences.find(probe.query(), sentences.passages().size());
            int rank = rankOf(ranked, probe);
            List<PassageCandidate> rankedParagraphs = paragraphs.find(probe.query(), paragraphs.passages().size());
            int paragraphRank = 0;
            for (PassageCandidate c : rankedParagraphs) {
                if (c.citation().paragraphId().equals(probe.paragraph())) {
                    paragraphRank = c.rank();
                    break;
                }
            }
            top1 += rank == 1 ? 1 : 0;
            top3 += rank <= 3 ? 1 : 0;
            top5 += rank <= 5 ? 1 : 0;
            paragraphTop1 += paragraphRank == 1 ? 1 : 0;
            paragraphTop3 += paragraphRank <= 3 ? 1 : 0;
            PassageCandidate best = ranked.getFirst();
            System.out.printf("%-4d %-5d %-7s %.3f  %s -> %s %.3f %s%n", rank, paragraphRank, probe.paragraph(),
                    ranked.get(rank - 1).score(), probe.query(), best.citation().locator(), best.score(),
                    abbreviate(best.citation().text()));
            Map<String, Object> row = Json.obj();
            row.put("query", probe.query());
            row.put("target", probe.paragraph() + (probe.snippet() == null ? "" : " / " + probe.snippet()));
            row.put("sentenceRank", rank);
            row.put("targetScore", ranked.get(rank - 1).score());
            row.put("topCandidate", best.citation().locator());
            row.put("topCandidateText", best.citation().text());
            row.put("topScore", best.score());
            row.put("paragraphRank", paragraphRank);
            rows.add(row);
        }
        Map<String, Object> report = Json.obj();
        report.put("model", embedder.modelId());
        report.put("sentencesIndexed", sentences.passages().size());
        report.put("paragraphsIndexed", paragraphs.passages().size());
        report.put("probes", probes.size());
        report.put("sentenceTop1", top1);
        report.put("sentenceTop3", top3);
        report.put("sentenceTop5", top5);
        report.put("paragraphTop1", paragraphTop1);
        report.put("paragraphTop3", paragraphTop3);
        report.put("results", rows);
        Fixtures.writeReport(reportName, report);
        System.out.printf("%s: sentences top-1 %d/%d, top-3 %d, top-5 %d; paragraphs top-1 %d, top-3 %d%n",
                reportName, top1, probes.size(), top3, top5, paragraphTop1, paragraphTop3);
        return new int[] {top1, top3, top5, paragraphTop1, paragraphTop3};
    }

    @Test
    void candidatesAreExactCitationsAwaitingConfirmation() {
        PassageFinder finder = new PassageFinder(embedder);
        for (Probe probe : PROBES) {
            List<PassageCandidate> found = finder.index(book, PassageFinder.Unit.SENTENCE).find(probe.query(), 5);
            assertEquals(5, found.size());
            double previous = Double.POSITIVE_INFINITY;
            for (PassageCandidate c : found) {
                assertTrue(c.requiresConfirmation());
                assertEquals(CitationCheck.Status.VALID, Citations.verify(book, c.citation()).status());
                assertTrue(c.score() <= previous);
                assertEquals(embedder.modelId(), c.model());
                previous = c.score();
            }
        }
    }

    @Test
    void repeatedWordingReturnsBothPlacesForTheAuthorToChoose() {
        List<PassageCandidate> found = new PassageFinder(embedder).find(book, "the river keeps what it takes", 2);
        assertEquals(Set.of("ch1.p8", "ch4.p3"), Set.copyOf(found.stream().map(c -> c.citation().paragraphId()).toList()));
        assertTrue(found.stream().allMatch(PassageCandidate::requiresConfirmation));
        System.out.printf("repeated wording: %s %.3f, %s %.3f%n", found.get(0).citation().locator(), found.get(0).score(),
                found.get(1).citation().locator(), found.get(1).score());
    }

    private static int rankOf(List<PassageCandidate> ranked, Probe probe) {
        for (PassageCandidate c : ranked) {
            if (c.citation().paragraphId().equals(probe.paragraph())
                    && (probe.snippet() == null || c.citation().text().contains(probe.snippet()))) {
                return c.rank();
            }
        }
        throw new AssertionError("target not indexed: " + probe);
    }

    private static String abbreviate(String text) {
        String flat = text.replace("\r\n", " ").replace('\n', ' ');
        return flat.length() <= 70 ? flat : flat.substring(0, 67) + "...";
    }
}
