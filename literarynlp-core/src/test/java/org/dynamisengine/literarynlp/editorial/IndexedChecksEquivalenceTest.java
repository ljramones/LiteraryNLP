package org.dynamisengine.literarynlp.editorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.bench.SyntheticNovel;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.BookJson;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.junit.jupiter.api.Test;

/**
 * LIT-002A P2/P3: the indexed editorial checks give exactly the findings of the unindexed reference
 * ({@link ReferenceEditorialChecks}), in the same order and with the same serialized bytes, on fixture
 * books, seeded synthetic books (recurring and varied casts, with and without a setting) and adversarial
 * inputs: events out of book order (the index falls back to a full scan), duplicated mentions, times and
 * events (duplicates are kept), and identity views that merge or keep people apart. A coverage control
 * proves every indexed scan produced findings, so equality is not the trivial equality of two empty lists.
 */
class IndexedChecksEquivalenceTest {

    private static final Map<String, Integer> COVERAGE = new TreeMap<>();

    private static void same(String label, EditorialChecks.Inputs in) {
        List<Finding> expected = ReferenceEditorialChecks.run(in);
        List<Finding> actual = EditorialChecks.run(in);
        for (int i = 0; i < Math.min(expected.size(), actual.size()); i++) {
            String e = Json.write(expected.get(i));
            String a = Json.write(actual.get(i));
            if (!e.equals(a)) {
                fail(label + ": finding " + i + " differs\nreference " + e + "\nindexed   " + a);
            }
        }
        assertEquals(expected.size(), actual.size(), label + ": finding count");
        assertEquals(expected, actual, label);
        for (Finding f : actual) {
            String status = f.kind() == Finding.Kind.PROMISE ? "/" + f.details().get("status") : "";
            COVERAGE.merge(f.kind() + "/" + f.severity() + status, 1, Integer::sum);
            if (f.kind() == Finding.Kind.SPELLING_CANDIDATE && !f.entities().isEmpty()) {
                COVERAGE.merge("SPELLING_CANDIDATE/with-entities", 1, Integer::sum);
            }
            if (f.kind() == Finding.Kind.PROMISE && f.evidence().stream().anyMatch(ev -> ev.toJson().toString().contains("WAITED"))) {
                COVERAGE.merge("PROMISE/waited-evidence", 1, Integer::sum);
            }
        }
    }

    private static EditorialChecks.Inputs inputs(Book book, Analysis a, Setting s, IdentityView view) {
        return new EditorialChecks.Inputs(book, a.segmented(), a.cast(), a.times(), a.events(), s, view);
    }

    private static void allViews(String label, Book book, Analysis a, Setting s) {
        same(label + " text-assertions", inputs(book, a, s, IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()))));
        same(label + " no-identity", inputs(book, a, s, IdentityView.none(a.cast())));
    }

    private static Setting setting(String relative) {
        try {
            return Setting.read(Fixtures.root().resolve(relative));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Book book(String relative) {
        try {
            return BookJson.read(Fixtures.root().resolve(relative));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Invented promise stories: kept, broken (three wordings), symmetric and waited-for. */
    static final List<String> PROMISES = List.of(
            "# One\n\nWren Hollis stood at the gate with Ada Marsh.\n\n\"I will meet you at the mill tomorrow,\" Wren said to "
                    + "Ada.\n\n# Two\n\nThe next day Wren did not meet Ada at the mill. Ada waited by the wheel until dark.\n",
            "# One\n\n\"I will bring the rope,\" said Wren Hollis to Ada Marsh.\n\n# Two\n\nWren never brought the rope.\n",
            "# One\n\n\"I'll write to you,\" Wren Hollis told Ada Marsh.\n\n# Two\n\nWren did not write to Ada.\n",
            "# One\n\n\"I will meet you at the mill,\" Wren Hollis said to Ada Marsh.\n\n# Two\n\nAda met Wren at the mill.\n",
            "# One\n\n\"I will meet you at the mill,\" Wren Hollis said to Ada Marsh.\n\n# Two\n\nAda waited. Wren waited too."
                    + "\n\nLater Wren met Ada by the wheel.\n");

    @Test
    void promiseStoriesGiveTheReferenceFindings() {
        for (int i = 0; i < PROMISES.size(); i++) {
            Book b = PlainTextBook.parse(PROMISES.get(i), "promise-" + i, "promise-" + i);
            allViews("promise story " + i, b, Analyzer.analyze(b), Setting.EMPTY);
        }
    }

    @Test
    void fixtureBooksGiveTheReferenceFindings() {
        for (String name : List.of("dev/lantern-ferry", "confirmation/salt-clerk", "independent/tidewell-log",
                "independent/bread-before-kings", "independent/heron-at-saltmarrow")) {
            Book b = book(name + ".book.json");
            Analysis a = Analyzer.analyze(b);
            allViews(name + " own setting", b, a, setting(name + ".setting.json"));
            allViews(name + " empty setting", b, a, Setting.EMPTY);
            allViews(name + " synthetic setting", b, a, SettingSensitivityTest.synthetic());
        }
    }

    @Test
    void seededSyntheticBooksGiveTheReferenceFindings() {
        for (long seed : new long[] {1, 2, 3, 42}) {
            for (int cast : new int[] {12, 40}) {
                for (int words : new int[] {4_000, 20_000}) {
                    Book b = SyntheticNovel.generate(seed, words, 6, cast);
                    Analysis a = Analyzer.analyze(b);
                    String label = "seed " + seed + " cast " + cast + " words " + words;
                    same(label + " empty", inputs(b, a, Setting.EMPTY, IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()))));
                    allViews(label + " synthetic setting", b, a, SettingSensitivityTest.synthetic());
                }
            }
        }
    }

    @Test
    void adversarialInputsGiveTheReferenceFindings() {
        List<Book> books = List.of(Fixtures.devBook(), SyntheticNovel.generate(7, 12_000, 5),
                PlainTextBook.parse(PROMISES.getFirst(), "promise-0", "promise-0"),
                PlainTextBook.parse(PROMISES.getLast(), "promise-4", "promise-4"));
        List<Setting> settings = List.of(Fixtures.devSetting(), SettingSensitivityTest.synthetic(), Setting.EMPTY, Setting.EMPTY);
        for (int k = 0; k < books.size(); k++) {
            Book b = books.get(k);
            Analysis a = Analyzer.analyze(b);
            Setting s = settings.get(k);
            IdentityView view = IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()));
            Map<String, UnaryOperator<List<?>>> shapes = new TreeMap<>();
            shapes.put("reversed", l -> {
                List<Object> r = new ArrayList<>(l);
                Collections.reverse(r);
                return r;
            });
            shapes.put("shuffled", l -> {
                List<Object> r = new ArrayList<>(l);
                Collections.shuffle(r, new Random(17));
                return r;
            });
            shapes.put("each-twice", l -> {
                List<Object> r = new ArrayList<>();
                for (Object o : l) {
                    r.add(o);
                    r.add(o);
                }
                return r;
            });
            shapes.put("appended-twice", l -> {
                List<Object> r = new ArrayList<>(l);
                r.addAll(l);
                return r;
            });
            for (Map.Entry<String, UnaryOperator<List<?>>> e : shapes.entrySet()) {
                String label = "book " + k + " " + e.getKey();
                @SuppressWarnings("unchecked")
                List<org.dynamisengine.literarynlp.events.Event> events =
                        (List<org.dynamisengine.literarynlp.events.Event>) e.getValue().apply(a.events());
                same(label + " events", new EditorialChecks.Inputs(b, a.segmented(), a.cast(), a.times(), events, s, view));
                @SuppressWarnings("unchecked")
                List<org.dynamisengine.literarynlp.events.TimeExpression> times =
                        (List<org.dynamisengine.literarynlp.events.TimeExpression>) e.getValue().apply(a.times());
                same(label + " times", new EditorialChecks.Inputs(b, a.segmented(), a.cast(), times, a.events(), s, view));
                Cast c = a.cast();
                @SuppressWarnings("unchecked")
                Cast mentions = new Cast(c.mode(), (List<org.dynamisengine.literarynlp.cast.Mention>) e.getValue().apply(c.mentions()),
                        c.entities(), c.links(), c.quotes(), c.proposals());
                same(label + " mentions", new EditorialChecks.Inputs(b, a.segmented(), mentions, a.times(), a.events(), s, view));
            }
        }
    }

    @Test
    void everyIndexedScanIsExercised() {
        fixtureBooksGiveTheReferenceFindings();
        promiseStoriesGiveTheReferenceFindings();
        adversarialInputsGiveTheReferenceFindings();
        Book b = SyntheticNovel.generate(3, 20_000, 8, 40);
        Analysis a = Analyzer.analyze(b);
        allViews("coverage", b, a, SettingSensitivityTest.synthetic());
        for (String k : List.of("TRAVEL/WARNING", "TRAVEL/CONSISTENT", "TRAVEL/UNCERTAIN", "AGE/WARNING", "AGE/CONSISTENT",
                "SEASON/WARNING", "SEASON/CONSISTENT", "PROMISE/CONSISTENT/FULFILLED", "PROMISE/WARNING/BROKEN",
                "PROMISE/UNCERTAIN/OUTSTANDING", "PROMISE/waited-evidence", "SPELLING_CANDIDATE/with-entities")) {
            assertTrue(COVERAGE.getOrDefault(k, 0) > 0, k + " never produced, so its scan was not compared: " + COVERAGE);
        }
    }
}
