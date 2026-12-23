package org.dynamisengine.literarynlp.cast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.editorial.Setting;
import org.dynamisengine.literarynlp.interview.DecisionLog;
import org.dynamisengine.literarynlp.interview.Interview;
import org.dynamisengine.literarynlp.interview.Question;
import org.dynamisengine.literarynlp.reading.Journal;
import org.dynamisengine.literarynlp.source.Evidence;
import org.dynamisengine.literarynlp.source.PlainTextBook;
import org.junit.jupiter.api.Test;

/**
 * F3 (LIT-002A): honorifics, names, spellings, occupations and kinship or other nouns never establish gender,
 * sex, nationality, ethnicity or species, and nothing is ranked, pruned or broken by an inferred gender.
 * Matched controls fix the syntax and vary only names and printed titles; everything the analysis decides
 * (links, pronouns, speakers, dossiers, proposals, questions, journals) must then be identical. The text's
 * own pronoun use stays grammatical evidence, and the printed title stays part of the mention.
 */
class HonorificPolicyTest {
    static final List<String> TITLES = List.of("", "Mr. ", "Mrs. ", "Ms. ", "Miss ", "Mx. ", "Dr. ", "Captain ", "Lady ",
            "Sir ", "Madame ", "Herr ");
    static final List<String> NAMES = List.of("Vale", "Okafor", "Liang", "Thrennix", "Ysolde", "Quillon");

    /** Two people, ambiguous pronouns of both kinds, dialogue with pronoun-only speech tags, a later return. */
    static String story(String title, String name) {
        String x = title + name;
        return """
                # One

                %s and Arn Tobin waited at the gate. She lifted the lantern.

                "The tide turns at dusk," said %s.

                He shook his head. "Then we wait," he said.

                %s opened the door. He smiled.

                "Not yet," she said.

                # Two

                The ferryman tied the rope. %s watched from the bank. Her coat was wet.

                "Who cut it?" asked %s.
                """.formatted(x, x, x, x, x);
    }

    static Analysis analyse(String text) {
        return Analyzer.analyze(PlainTextBook.parse(text, "control", "control"));
    }

    static Analysis faithful(String text) {
        return Analyzer.analyze(PlainTextBook.parse(text, "control", "control"), CastAnalyzer.Mode.BOOKNLP_FAITHFUL,
                new java.util.LinkedHashMap<>());
    }

    /** Everything decided about the cast and the questions, with surface text and offsets left out. */
    static List<String> signature(Analysis a) {
        Cast c = a.cast();
        Map<String, Integer> ent = new HashMap<>();
        for (CastEntity e : c.entities()) {
            ent.put(e.id(), ent.size());
        }
        Map<String, Integer> men = new HashMap<>();
        for (Mention m : c.mentions()) {
            men.put(m.id(), men.size());
        }
        List<String> out = new ArrayList<>();
        for (Mention m : c.mentions()) {
            MentionLink l = c.links().get(m.id());
            out.add("mention " + m.type() + " " + m.kind() + " " + (l == null ? "-" : l.status() + " " + ent.get(l.entityId())
                    + " " + l.basis() + " " + l.candidates().stream().map(k -> ent.get(k.entityId())).toList()));
        }
        for (CastEntity e : c.entities()) {
            out.add("entity " + e.origin() + " " + e.kind() + " " + e.gender() + " "
                    + e.genderEvidence().stream().map(Evidence::rule).sorted().toList() + " " + e.relation());
        }
        for (QuoteAttribution q : c.quotes()) {
            out.add("quote " + q.speakerStatus() + " " + ent.get(q.speaker()) + " " + q.speakerBasis() + " " + q.inferred()
                    + " " + q.candidates().stream().map(ent::get).toList() + " " + q.addressees().stream().map(ent::get).toList());
        }
        for (IdentityProposal p : c.proposals()) {
            out.add("proposal " + p.polarity() + " " + p.basis() + " " + p.evidence().stream().map(Evidence::rule).toList());
        }
        Interview.State s = Interview.state(a, List.of(), Setting.EMPTY, DecisionLog.empty());
        for (Question q : Interview.questions(s, 0)) {
            out.add("question " + q.kind() + " " + q.explanations().size() + " "
                    + q.explanations().stream().map(x -> x.type().name()).toList());
        }
        Map<?, ?> journal = (Map<?, ?>) Journal.of(2, a).toJson();
        out.add("journal cast " + ((List<?>) ((Map<?, ?>) journal.get("content")).get("cast")).stream()
                .map(o -> ((Map<?, ?>) o).get("origin") + " " + ((Map<?, ?>) o).get("gender") + " "
                        + ((Map<?, ?>) o).get("mentions")).toList());
        return out;
    }

    @Test
    void matchedTitlesAndNamesChangeNothingButTheText() {
        List<String> reference = signature(analyse(story("", "Vale")));
        List<String> faithfulReference = signature(faithful(story("", "Vale")));
        for (String name : NAMES) {
            for (String title : TITLES) {
                assertEquals(reference, signature(analyse(story(title, name))), "title '" + title + "' name " + name);
                assertEquals(faithfulReference, signature(faithful(story(title, name))),
                        "BookNLP-faithful mode, title '" + title + "' name " + name);
            }
        }
    }

    @Test
    void theCliAnalysisOutputCarriesNoGenderReadFromATitle(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        // The 0.1.0 entry point (the CLI's analyze JSON) and the 0.2.0 one (Analyzer and the journal) agree.
        String[] json = new String[2];
        int i = 0;
        for (String title : List.of("", "Mrs. ")) {
            java.nio.file.Path book = dir.resolve("b" + i + ".txt");
            java.nio.file.Files.writeString(book, story(title, "Vale"));
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int code = org.dynamisengine.literarynlp.cli.Main.run(new String[] {"analyze", book.toString()},
                    new java.io.PrintStream(out, true, java.nio.charset.StandardCharsets.UTF_8),
                    new java.io.PrintStream(java.io.OutputStream.nullOutputStream()));
            assertEquals(0, code);
            json[i++] = out.toString(java.nio.charset.StandardCharsets.UTF_8);
        }
        Map<?, ?> plain = org.dynamisengine.literarynlp.json.Json.parseObject(json[0]);
        Map<?, ?> titled = org.dynamisengine.literarynlp.json.Json.parseObject(json[1]);
        assertEquals(genders(plain), genders(titled));
        assertFalse(json[1].contains("HONORIFIC_GENDER") || json[1].contains("GENDERED_NOUN"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> genders(Map<?, ?> analysis) {
        Map<?, ?> cast = analysis.containsKey("cast") ? (Map<?, ?>) analysis.get("cast") : analysis;
        return ((List<Map<?, ?>>) cast.get("entities")).stream().map(e -> e.get("gender") + " "
                + ((List<Map<?, ?>>) e.get("genderEvidence")).stream().map(ev -> ev.get("rule") + "/" + ev.get("direction")).toList())
                .toList();
    }

    @Test
    void theTextsOwnPronounIsGrammaticalEvidenceWhateverTheTitle() {
        for (String[] t : new String[][] {{"Mr. ", "She"}, {"Mrs. ", "He"}, {"Lady ", "He"}, {"Sir ", "She"}, {"Mx. ", "He"}}) {
            Cast c = analyse("# One\n\n" + t[0] + "Arden opened the door. " + t[1] + " smiled.\n").cast();
            Mention pronoun = c.mentions().stream().filter(m -> m.text().equals(t[1])).findFirst().orElseThrow();
            Mention name = c.mentions().stream().filter(m -> m.type() == Mention.Type.PROPER).findFirst().orElseThrow();
            MentionLink pl = c.links().get(pronoun.id());
            assertEquals(MentionLink.Status.LINKED, pl.status(), t[0] + t[1]);
            assertEquals(c.links().get(name.id()).entityId(), pl.entityId(), "'" + t[1] + "' after " + t[0] + "Arden");
            assertEquals(t[0].isEmpty() ? null : t[0].strip(), name.honorific(), "the printed title is kept");
        }
    }

    @Test
    void occupationsKinshipAndAnimalNounsEstablishNoGenderOrSex() {
        for (String noun : List.of("ferryman", "ferry-keeper", "waitress", "mother", "uncle", "stranger")) {
            Cast c = analyse("# One\n\nThe " + noun + " tied the rope. She checked the knot. He nodded.\n").cast();
            for (CastEntity e : c.entities()) {
                assertTrue(e.genderEvidence().stream().allMatch(ev -> ev.rule().equals("PRONOUN_AGREEMENT")),
                        noun + ": only the text's pronouns count, got " + e.genderEvidence());
            }
            Set<String> rules = new java.util.TreeSet<>();
            c.entities().forEach(e -> e.genderEvidence().forEach(ev -> rules.add(ev.rule())));
            assertFalse(rules.contains("GENDERED_NOUN") || rules.contains("HONORIFIC") || rules.contains("APPOSITION"));
        }
        Cast mare = analyse("# One\n\nThe grey mare stood by the gate. Pell was her name.\n").cast();
        assertTrue(mare.entities().stream().flatMap(e -> e.genderEvidence().stream())
                .allMatch(ev -> ev.rule().equals("PRONOUN_AGREEMENT")), "'mare' establishes no sex; 'her' is the text's own word");
        Cast plain = analyse("# One\n\nThe grey mare stood by the gate.\n").cast();
        assertTrue(plain.entities().stream().allMatch(e -> e.gender() == org.dynamisengine.literarynlp.text.Lexicon.Gender.UNKNOWN));
        assertTrue(mare.mentions().stream().filter(m -> m.text().contains("mare")).allMatch(m -> m.kind() == Mention.Kind.ANIMAL),
                "the text's own word still says it is a horse");
    }

    @Test
    void twoNamesakesWithDifferentPrintedTitlesAreKeptApartByTheTitleAlone() {
        Cast c = analyse("""
                # One

                Mr. Penn and Mrs. Penn walked to the mill. Mrs. Penn carried the sack. Mr. Penn followed her.
                """).cast();
        List<Mention> penns = c.mentions().stream().filter(m -> m.text().endsWith("Penn")).toList();
        assertEquals(4, penns.size());
        String mr = c.links().get(penns.get(0).id()).entityId();
        String mrs = c.links().get(penns.get(1).id()).entityId();
        assertNotEquals(mr, mrs, "two printed titles on one surname name two people until the author says otherwise");
        assertEquals(mrs, c.links().get(penns.get(2).id()).entityId());
        assertEquals(mr, c.links().get(penns.get(3).id()).entityId());
        assertTrue(c.links().values().stream().flatMap(l -> l.evidence().stream()).map(Evidence::rule)
                .noneMatch(r -> r.contains("GENDER")), "no gender reasoning is used to separate them");
        for (String t : List.of("Captain ", "Dr. ")) {
            Cast same = analyse("# One\n\n" + t + "Penn walked to the mill. Later " + t + "Penn carried the sack.\n").cast();
            List<Mention> ms = same.mentions().stream().filter(m -> m.text().endsWith("Penn")).toList();
            assertEquals(same.links().get(ms.get(0).id()).entityId(), same.links().get(ms.get(1).id()).entityId(),
                    "a repeated title identifies the same named holder");
        }
    }

    @Test
    void aNonhumanSpeakerIsAttributedAndItsNameDecidesNothing() {
        List<String> reference = null;
        for (String name : List.of("Quillon", "Mrs. Quillon", "Ash")) {
            Analysis a = analyse("""
                    # One

                    %s the crow landed on the rail. "Fair winds," said the crow.

                    "Fair winds," said %s.
                    """.formatted(name, name));
            Cast c = a.cast();
            assertEquals(MentionLink.Status.LINKED, c.quotes().getFirst().speakerStatus(), name);
            List<String> sig = signature(a);
            if (reference == null) {
                reference = sig;
            }
            assertEquals(reference, sig, name);
        }
    }
}
