package org.dynamisengine.literarynlp.booknlp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.dynamisengine.literarynlp.Fixtures;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.CitationCheck;
import org.dynamisengine.literarynlp.source.Citations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Imports the genuine Python BookNLP reference outputs and validates every offset against the source. */
class BookNlpImportTest {

    private static Path reference() {
        String p = System.getProperty("literarynlp.reference");
        return p != null ? Path.of(p) : Path.of("..", "reference");
    }

    private static Path run(String doc) {
        return reference().resolve("python-booknlp/runs/" + doc);
    }

    private static Path input(String doc) {
        return reference().resolve("python-booknlp/input/" + doc + ".txt");
    }

    @Test
    void everyTokenEntityAndQuoteMapsToAnExactCitation() throws Exception {
        assumeTrue(Files.isDirectory(run("dev-lantern-ferry")), "Python BookNLP reference outputs are absent");
        Book book = Fixtures.devBook();
        BookNlpImport.Result r = BookNlpImport.read(book, input("dev-lantern-ferry"), run("dev-lantern-ferry"),
                "dev-lantern-ferry");
        assertTrue(r.valid(), r.tokenProblems().toString());
        assertEquals(805, r.tokens().size());
        assertEquals(805, r.tokensVerified());
        assertEquals(147, r.entities().size());
        assertEquals(24, r.quotes().size());
        for (BookNlpImport.Entity e : r.entities()) {
            assertEquals(CitationCheck.Status.VALID, Citations.verify(book, e.citation()).status());
            assertEquals(e.text().replace(" ", ""), e.citation().text().replaceAll("\\s+", ""), e.text());
        }
        for (BookNlpImport.Quote q : r.quotes()) {
            assertEquals(CitationCheck.Status.VALID, Citations.verify(book, q.citation()).status());
        }
        // After the 🏮 lantern, BookNLP's code-point offsets and the UTF-16 offsets differ by one.
        BookNlpImport.Token travellers = r.tokens().stream().filter(t -> t.word().equals("travellers")).findFirst()
                .orElseThrow();
        assertEquals(travellers.citation().start() - 1, travellers.citation().startCodePoint());
    }

    @Test
    void crlfInsideAParagraphIsMappedBack() throws Exception {
        assumeTrue(Files.isDirectory(run("dev-lantern-ferry")), "Python BookNLP reference outputs are absent");
        Book book = Fixtures.devBook();
        BookNlpImport.Result r = BookNlpImport.read(book, input("dev-lantern-ferry"), run("dev-lantern-ferry"),
                "dev-lantern-ferry");
        String crlfParagraph = book.paragraphs().stream().filter(p -> p.text().contains("\r\n")).findFirst().orElseThrow().id();
        List<BookNlpImport.Token> inIt = r.tokens().stream()
                .filter(t -> t.citation().paragraphId().equals(crlfParagraph)).toList();
        assertTrue(inIt.size() > 2);
        String text = book.paragraph(crlfParagraph).orElseThrow().text();
        int crlf = text.indexOf("\r\n");
        assertTrue(inIt.stream().anyMatch(t -> t.citation().start() > crlf), "tokens after the CRLF still verify");
    }

    @Test
    void aDifferentRevisionIsRefused(@TempDir Path dir) throws Exception {
        assumeTrue(Files.isDirectory(run("dev-lantern-ferry")), "Python BookNLP reference outputs are absent");
        Book edited = Fixtures.devBook().withParagraphText("ch1.p1", "Mara Quill reached Harrowgate late.");
        assertThrows(IllegalArgumentException.class, () -> BookNlpImport.read(edited, input("dev-lantern-ferry"),
                run("dev-lantern-ferry"), "dev-lantern-ferry"));
    }

    @Test
    void aWordThatDoesNotMatchItsOffsetsIsRejectedNotRepaired(@TempDir Path dir) throws Exception {
        assumeTrue(Files.isDirectory(run("dev-lantern-ferry")), "Python BookNLP reference outputs are absent");
        Path copy = dir.resolve("out");
        Files.createDirectories(copy);
        for (String ext : List.of("entities", "quotes")) {
            Files.copy(run("dev-lantern-ferry").resolve("dev-lantern-ferry." + ext), copy.resolve("dev-lantern-ferry." + ext));
        }
        List<String> lines = Files.readAllLines(run("dev-lantern-ferry").resolve("dev-lantern-ferry.tokens"));
        lines.set(1, lines.get(1).replaceFirst("\tMara\t", "\tMarra\t"));
        Files.write(copy.resolve("dev-lantern-ferry.tokens"), lines);
        BookNlpImport.Result r = BookNlpImport.read(Fixtures.devBook(), input("dev-lantern-ferry"), copy, "dev-lantern-ferry");
        assertEquals(804, r.tokensVerified());
        assertTrue(r.tokenProblems().getFirst().contains("Marra"));
        assertTrue(!r.valid());
    }
}
