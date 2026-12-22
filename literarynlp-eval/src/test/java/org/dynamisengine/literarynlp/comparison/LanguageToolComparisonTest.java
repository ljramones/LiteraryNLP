package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.editorial.Finding;
import org.dynamisengine.literarynlp.eval.Anchor;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.reading.AuthorKnowledge;
import org.dynamisengine.literarynlp.reading.FirstReading;
import org.dynamisengine.literarynlp.reading.Retrospective;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.languagetool.JLanguageTool;
import org.languagetool.Languages;
import org.languagetool.LtBuildInfo;
import org.languagetool.rules.Rule;
import org.languagetool.rules.RuleMatch;
import org.languagetool.rules.spelling.SpellingCheckRule;

/**
 * Task 3: the LanguageTool 6.x English spell checker (en-GB, the stories' spelling, and en-US for contrast)
 * on every paragraph of both stories, against the core's {@code EditorialChecks} spelling candidates.
 * Counts flags that land on invented proper names (gold PROPER and TITLE mentions and labelled place
 * names), checks whether each story's near-spelling pair is caught (one form flagged with the other
 * among its suggestions), and records the cost: start-up, check time and the jars LanguageTool brings.
 */
class LanguageToolComparisonTest {
    /** Artifacts on the test class path that are not LanguageTool's; everything else is its closure. */
    private static final List<String> NOT_LANGUAGETOOL = List.of("literarynlp-", "opennlp-tools-", "slf4j-api-",
            "lucene-core-", "lucene-analysis-common-", "jgrapht-core-", "jheaps-", "apfloat-", "junit-", "opentest4j-",
            "apiguardian-", "test-classes", "classes");

    private static JLanguageTool gb;
    private static JLanguageTool us;
    private static double startupMs;

    @BeforeAll
    static void start() throws IOException {
        long t0 = System.nanoTime();
        gb = spellingOnly("en-GB");
        gb.check("Warm the dictionaries.");
        startupMs = (System.nanoTime() - t0) / 1e6;
        us = spellingOnly("en-US");
        us.check("Warm the dictionaries.");
    }

    private static JLanguageTool spellingOnly(String code) {
        JLanguageTool lt = new JLanguageTool(Languages.getLanguageForShortCode(code));
        for (Rule r : lt.getAllRules()) {
            if (!(r instanceof SpellingCheckRule)) {
                lt.disableRule(r.getId());
            }
        }
        return lt;
    }

    /** One LanguageTool flag. */
    private record Flag(String paragraphId, int start, int end, String text, List<String> suggestions, boolean onName) {
    }

    private static List<Flag> check(JLanguageTool lt, Book book, Map<String, List<int[]>> names) {
        List<Flag> out = new ArrayList<>();
        for (Paragraph p : book.paragraphs()) {
            if (p.text().isBlank()) {
                continue;
            }
            List<RuleMatch> matches;
            try {
                matches = lt.check(p.text());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            for (RuleMatch m : matches) {
                int a = m.getFromPos();
                int b = m.getToPos();
                boolean onName = false;
                for (int[] n : names.getOrDefault(p.id(), List.of())) {
                    onName |= a < n[1] && n[0] < b;
                }
                List<String> sugg = m.getSuggestedReplacements();
                out.add(new Flag(p.id(), a, b, p.text().substring(a, b), List.copyOf(sugg.subList(0, Math.min(8, sugg.size()))),
                        onName));
            }
        }
        return out;
    }

    /** Gold name spans: PROPER and TITLE mentions and labelled non-person names, by paragraph. */
    private static Map<String, List<int[]>> nameSpans(Book book, Map<String, Object> labels, Set<String> nameWords) {
        Map<String, List<int[]>> out = new LinkedHashMap<>();
        List<Map<String, Object>> anchors = new ArrayList<>();
        for (Map<String, Object> m : Json.objects(labels, "mentions")) {
            if (Set.of("PROPER", "TITLE").contains(Json.str(m, "type"))) {
                anchors.add(m);
            }
        }
        anchors.addAll(Json.objects(labels, "nonPersonNames"));
        for (Map<String, Object> m : anchors) {
            Citation c = Anchor.fromJson(m).resolve(book);
            out.computeIfAbsent(c.paragraphId(), k -> new ArrayList<>()).add(new int[] {c.start(), c.end()});
            for (String w : c.text().split("[^\\p{L}\\p{M}]+")) {
                if (!w.isEmpty() && Character.isUpperCase(w.codePointAt(0))) {
                    nameWords.add(Normalizer.normalize(w, Normalizer.Form.NFC));
                }
            }
        }
        return out;
    }

    private static Map<String, Object> summarise(List<Flag> flags, Set<String> nameWords, Map<String, Object> labels) {
        Map<String, Object> m = Json.obj();
        int onNames = 0;
        Map<String, Integer> nameForms = new TreeMap<>();
        Map<String, Integer> otherForms = new TreeMap<>();
        for (Flag f : flags) {
            if (f.onName()) {
                onNames++;
                nameForms.merge(f.text(), 1, Integer::sum);
            } else {
                otherForms.merge(f.text(), 1, Integer::sum);
            }
        }
        Set<String> flaggedNameWords = new LinkedHashSet<>();
        for (Flag f : flags) {
            String nfc = Normalizer.normalize(f.text(), Normalizer.Form.NFC);
            if (f.onName() && nameWords.contains(nfc)) {
                flaggedNameWords.add(nfc);
            }
        }
        m.put("flags", flags.size());
        m.put("flagsOnInventedNames", onNames);
        m.put("flagsOnOtherWords", flags.size() - onNames);
        m.put("distinctNameWords", nameWords.size());
        m.put("distinctNameWordsFlagged", flaggedNameWords.size());
        m.put("nameWordsFlagged", new ArrayList<>(flaggedNameWords));
        m.put("nameFlagForms", nameForms);
        m.put("otherFlagForms", otherForms);

        List<Object> pairs = new ArrayList<>();
        for (Map<String, Object> c : Json.objects(Json.object(labels, "spelling"), "expectedCandidates")) {
            List<String> forms = Json.strings(c, "forms");
            Map<String, Object> pm = Json.obj();
            pm.put("forms", forms);
            boolean caught = false;
            for (String form : forms) {
                String other = forms.get(0).equals(form) ? forms.get(1) : forms.get(0);
                int count = 0;
                Set<String> sugg = new LinkedHashSet<>();
                for (Flag f : flags) {
                    if (f.text().equals(form)) {
                        count++;
                        sugg.addAll(f.suggestions());
                    }
                }
                Map<String, Object> fm = Json.obj();
                fm.put("timesFlagged", count);
                fm.put("suggestions", new ArrayList<>(sugg));
                fm.put("suggestsOtherForm", sugg.contains(other));
                pm.put(form, fm);
                caught |= count > 0 && sugg.contains(other);
            }
            pm.put("caught", caught);
            pairs.add(pm);
        }
        m.put("nearSpellingPairs", pairs);

        int nfd = 0;
        List<String> nfdForms = new ArrayList<>();
        for (Flag f : flags) {
            if (!Normalizer.isNormalized(f.text(), Normalizer.Form.NFC)) {
                nfd++;
                nfdForms.add(f.paragraphId() + " " + Normalizer.normalize(f.text(), Normalizer.Form.NFC) + " (decomposed)");
            }
        }
        m.put("flagsOnDecomposedForms", nfd);
        m.put("decomposedFormsFlagged", nfdForms);
        return m;
    }

    /** Core spelling candidates as {suspect, other} pairs, with or without the story bible. */
    private static List<List<String>> coreCandidates(Book book, AuthorKnowledge knowledge) {
        List<List<String>> out = new ArrayList<>();
        for (Finding f : Retrospective.of(book, FirstReading.read(book), knowledge).findings()) {
            if (f.kind() == Finding.Kind.SPELLING_CANDIDATE) {
                out.add(List.of(String.valueOf(f.details().get("suspect")), String.valueOf(f.details().get("other"))));
            }
        }
        return out;
    }

    @Test
    void spellCheckerOnInventedNamesVersusCoreCandidates() {
        Map<String, Object> report = Json.obj();
        report.put("languagetool", LtBuildInfo.OS.getVersion());
        report.put("rules", "spelling rules only (every non-spelling rule disabled)");
        int pairs = 0;
        int languageToolCaught = 0;
        int coreFound = 0;
        for (String set : EvalSupport.SETS) {
            Book book = EvalSupport.book(set);
            Map<String, Object> labels = EvalSupport.labels(set);
            Set<String> nameWords = new LinkedHashSet<>();
            Map<String, List<int[]>> names = nameSpans(book, labels, nameWords);
            Map<String, Object> m = Json.obj();
            Map<String, Object> gbSummary = summarise(check(gb, book, names), nameWords, labels);
            m.put("en-GB", gbSummary);
            m.put("en-US", summarise(check(us, book, names), nameWords, labels));

            List<List<String>> withSetting = coreCandidates(book, AuthorKnowledge.of(EvalSupport.setting(set)));
            List<List<String>> without = coreCandidates(book, AuthorKnowledge.none());
            Map<String, Object> core = Json.obj();
            core.put("candidatesWithSetting", withSetting);
            core.put("candidatesWithoutSetting", without);
            int expectedFound = 0;
            List<Map<String, Object>> expected = Json.objects(Json.object(labels, "spelling"), "expectedCandidates");
            for (Map<String, Object> c : expected) {
                Set<String> forms = new HashSet<>(Json.strings(c, "forms"));
                if (withSetting.stream().anyMatch(p -> new HashSet<>(p).equals(forms))) {
                    expectedFound++;
                }
            }
            core.put("expectedPairsFound", expectedFound + "/" + expected.size());
            pairs += expected.size();
            coreFound += expectedFound;
            for (Object o : (List<?>) gbSummary.get("nearSpellingPairs")) {
                languageToolCaught += Boolean.TRUE.equals(((Map<?, ?>) o).get("caught")) ? 1 : 0;
            }
            int violations = 0;
            for (List<String> p : withSetting) {
                String a = Normalizer.normalize(p.get(0), Normalizer.Form.NFC);
                String b = Normalizer.normalize(p.get(1), Normalizer.Form.NFC);
                violations += a.equals(b) ? 1 : 0;
            }
            core.put("identicalOrCanonicallyEquivalentPairsFlagged", violations);
            m.put("core", core);
            report.put(EvalSupport.storyPath(set), m);

            System.out.println("[languagetool] " + set + " en-GB: " + gbSummary.get("flags") + " flags, "
                    + gbSummary.get("flagsOnInventedNames") + " on invented names; name words flagged "
                    + gbSummary.get("distinctNameWordsFlagged") + "/" + gbSummary.get("distinctNameWords") + " "
                    + gbSummary.get("nameWordsFlagged") + "; other " + gbSummary.get("otherFlagForms") + "; pairs "
                    + gbSummary.get("nearSpellingPairs") + "; core " + core);

            assertEquals(expected.size(), expectedFound, set + ": core must find every labelled near-spelling pair");
            assertEquals(0, violations, set + ": core must never flag identical or NFC/NFD-equivalent forms");
            assertTrue((int) gbSummary.get("flagsOnInventedNames") > 0,
                    set + ": LanguageTool no longer flags invented names; revisit docs/TOOL-DECISIONS.md");
        }

        report.put("nearSpellingPairs", Map.of("labelled", pairs, "core", coreFound, "languagetoolEnGb", languageToolCaught));
        assertTrue(languageToolCaught < coreFound,
                "LanguageTool now catches as many near-spelling pairs as the core; revisit docs/TOOL-DECISIONS.md");

        Map<String, Object> cost = Json.obj();
        cost.put("startupMsEnGb", Math.round(startupMs));
        List<Book> books = List.of(EvalSupport.book("dev"), EvalSupport.book("confirmation"));
        cost.put("checkBothStoriesMsEnGb", EvalSupport.bestMillis(2, 3, () -> {
            for (Book b : books) {
                check(gb, b, Map.of());
            }
        }));
        cost.putAll(footprint());
        report.put("cost", cost);
        System.out.println("[languagetool] cost " + cost);
        EvalSupport.writeReport("languagetool-spelling", report);
    }

    @Test
    void languageToolKnowsCommonWordsButNotTheSettingsNames() throws IOException {
        // A control: ordinary prose words pass, the stories' invented place names do not.
        assertTrue(gb.check("The ferryman crossed the river at dawn.").isEmpty());
        assertFalse(gb.check("She rode from Harrowgate to Ostwick.").isEmpty());
    }

    private static Map<String, Object> footprint() {
        String cp = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        long bytes = 0;
        int jars = 0;
        for (String entry : cp.split(File.pathSeparator)) {
            Path p = Path.of(entry);
            String name = p.getFileName() == null ? "" : p.getFileName().toString();
            if (!name.endsWith(".jar") || NOT_LANGUAGETOOL.stream().anyMatch(name::startsWith)) {
                continue;
            }
            try {
                bytes += Files.size(p);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            jars++;
        }
        Map<String, Object> m = Json.obj();
        m.put("languagetoolClosureJars", jars);
        m.put("languagetoolClosureBytes", bytes);
        m.put("note", "language-en 6.8 and its transitive closure on this class path, with LanguageTool's "
                + "Lucene 5.5.5 jars excluded; the core jar has no dependencies");
        return m;
    }
}
