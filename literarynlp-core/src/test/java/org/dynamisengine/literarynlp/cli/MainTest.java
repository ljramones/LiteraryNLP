package org.dynamisengine.literarynlp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.dynamisengine.literarynlp.Fixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The demo flow through the command line: question, passages, correction, retrospective, replay. */
class MainTest {

    private record Run(int code, String out, String err) {
    }

    private static Run run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void demoFlow(@TempDir Path dir) throws Exception {
        String book = Fixtures.root().resolve("dev/lantern-ferry.book.json").toString();
        String setting = Fixtures.root().resolve("dev/lantern-ferry.setting.json").toString();
        String log = dir.resolve("decisions.jsonl").toString();

        Path journals = dir.resolve("journals.jsonl");
        assertEquals(0, run("first-reading", book, "--out", journals.toString()).code());
        String journalsBefore = Files.readString(journals);

        Run questions = run("questions", book, "--setting", setting, "--decisions", log, "--top", "5", "--effects", "0");
        assertEquals(0, questions.code(), questions.err());
        assertTrue(questions.out().contains("Q:mention:m:ch3.p3:1-9"), questions.out());

        Run show = run("show", book, "--setting", setting, "--decisions", log, "--question", "Q:mention:m:ch3.p3:1-9");
        assertEquals(0, show.code(), show.err());
        assertTrue(show.out().contains("ch3.p3[1,9)"), show.out());
        assertTrue(show.out().contains("Arthur Hale") && show.out().contains("Tomas Hale"));

        Run decide = run("decide", book, "--setting", setting, "--decisions", log, "--question", "Q:mention:m:ch3.p3:1-9",
                "--type", "CORRECT", "--answer", "x2", "--note", "the father");
        assertEquals(0, decide.code(), decide.err());
        assertTrue(decide.out().contains("Recorded d1"), decide.out());
        assertTrue(decide.out().contains("Arthur Hale"), decide.out());

        Run retro = run("retrospective", book, "--setting", setting, "--decisions", log);
        assertEquals(0, retro.code(), retro.err());
        assertTrue(retro.out().contains("MENTION_RESOLVED") && retro.out().contains("cause AUTHOR"), retro.out());

        assertEquals(0, run("first-reading", book, "--out", journals.toString()).code());
        assertEquals(journalsBefore, Files.readString(journals), "first-reading journals are unchanged by the decision");

        Run replay = run("replay", book, "--setting", setting, "--decisions", log);
        assertTrue(replay.out().startsWith("d1  ACTIVE  CORRECT"), replay.out());
    }

    @Test
    void citeVerifyAndExport(@TempDir Path dir) throws Exception {
        String book = Fixtures.root().resolve("dev/lantern-ferry.book.json").toString();
        Run ambiguous = run("cite", book, "--text", "Mara");
        assertEquals(3, ambiguous.code());
        Run cite = run("cite", book, "--text", "Mr. Hale", "--in", "ch3.p3");
        assertEquals(0, cite.code(), cite.err());
        Path c = dir.resolve("c.json");
        Files.writeString(c, cite.out());
        Run verify = run("verify", book, c.toString());
        assertEquals(0, verify.code(), verify.out());
        assertTrue(verify.out().startsWith("VALID"));
        assertEquals(0, run("export-text", book, dir.resolve("story.txt").toString()).code());
        assertTrue(Files.exists(dir.resolve("story.txt.manifest.json")));
    }

    @Test
    void plainTextInput(@TempDir Path dir) throws Exception {
        Path txt = dir.resolve("tale.txt");
        Files.writeString(txt, "# One\n\n“Come,” said Ada.\n\nBen followed.\n\n# Two\n\nAda waited.\n");
        Run r = run("analyze", txt.toString());
        assertEquals(0, r.code(), r.err());
        assertTrue(r.out().contains("\"documentId\": \"tale\""), r.out().substring(0, 200));
    }

    @Test
    void usageErrorsAreReported() {
        assertEquals(2, run().code());
        assertEquals(2, run("nonsense").code());
    }
}
