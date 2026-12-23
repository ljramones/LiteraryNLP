package org.dynamisengine.literarynlp.editorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.bench.SyntheticNovel;
import org.dynamisengine.literarynlp.cast.IdentityView;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.source.Book;
import org.junit.jupiter.api.Test;

/**
 * F5 (LIT-002A): a changed setting changes a result it is permitted to change, so a differential harness
 * that compares those results can detect a broken check. On the LIT-002 handoff the equivalence harness
 * ran the large synthetic books with no setting, which yields no travel findings at all: an optimisation
 * that broke the travel scan would have compared equal. The synthetic setting fixes that, and the first
 * reading, which never sees a setting, stays the same.
 */
class SettingSensitivityTest {
    static Setting synthetic() {
        return Setting.fromJson(Fixtures.json("lit002a/synthetic.setting.json"));
    }

    static Map<String, Integer> kinds(Book book, Analysis a, Setting s) {
        IdentityView view = IdentityView.of(a.cast(), IdentityView.textAssertions(a.cast()));
        Map<String, Integer> n = new TreeMap<>();
        for (Finding f : EditorialChecks.run(new EditorialChecks.Inputs(book, a.segmented(), a.cast(), a.times(), a.events(), s, view))) {
            n.merge(f.kind() + "/" + f.severity(), 1, Integer::sum);
        }
        return n;
    }

    @Test
    void theSyntheticSettingTurnsOnTravelAndSeasonFindingsThatAnEmptySettingHides() {
        Book book = SyntheticNovel.generate(3, 20_000, 8);
        Analysis a = Analyzer.analyze(book);
        Map<String, Integer> empty = kinds(book, a, Setting.EMPTY);
        Map<String, Integer> set = kinds(book, a, synthetic());
        assertTrue(empty.keySet().stream().noneMatch(k -> k.startsWith("TRAVEL/")), "no routes, no travel findings: " + empty);
        for (String sev : List.of("WARNING", "CONSISTENT", "UNCERTAIN")) {
            assertTrue(set.getOrDefault("TRAVEL/" + sev, 0) > 0, "travel " + sev + " with the setting: " + set);
        }
        assertTrue(set.getOrDefault("SEASON/WARNING", 0) > 0 && empty.getOrDefault("SEASON/WARNING", 0) == 0, set + " vs " + empty);
        // The scans that need no setting are exercised either way: ages (both outcomes) and promises.
        for (Map<String, Integer> m : List.of(empty, set)) {
            assertTrue(m.getOrDefault("AGE/WARNING", 0) > 0 && m.getOrDefault("AGE/CONSISTENT", 0) > 0, m.toString());
            assertTrue(m.getOrDefault("PROMISE/UNCERTAIN", 0) > 0, m.toString());
        }
        // The first reading never takes a setting: it is the same either way by construction.
        assertEquals(Json.write(FirstReading.read(book).stream().map(Journal::toJson).toList()),
                Json.write(FirstReading.read(book).stream().map(Journal::toJson).toList()));
    }

    @Test
    void anApprovedAliasChangesTheRetrospectiveButNotTheFirstReading() {
        Book book = Fixtures.devBook();
        Setting with = Fixtures.devSetting();
        Setting without = new Setting(with.calendar(), with.places(), with.travel(), with.approvedSpellings(), List.of(),
                with.approvedVariants());
        Interview.State a = Interview.state(Analyzer.analyze(book), FirstReading.read(book), with, DecisionLog.empty());
        Interview.State b = Interview.state(Analyzer.analyze(book), FirstReading.read(book), without, DecisionLog.empty());
        assertNotEquals(Json.write(a.view().toJson()), Json.write(b.view().toJson()),
                "the alias 'Old Crow' = Arthur Hale is a permitted input to the retrospective view");
        assertEquals(Json.write(a.journals().stream().map(Journal::toJson).toList()),
                Json.write(b.journals().stream().map(Journal::toJson).toList()), "and never to the first reading");
    }
}
