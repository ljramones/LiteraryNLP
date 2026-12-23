package org.dynamisengine.literarynlp.booknlp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Digests;
import org.dynamisengine.literarynlp.source.PlainTextExport;

/**
 * Imports the outputs of Python BookNLP (1.0.x: {@code .tokens}, {@code .entities}, {@code .quotes})
 * that were produced from a book's {@link PlainTextExport}, and maps every token, entity and quotation
 * back to exact citations.
 *
 * <p>Python BookNLP reads its input in text mode, so a CRLF becomes LF before it tokenises; its
 * {@code byte_onset}/{@code byte_offset} columns are code-point offsets into that normalised text,
 * end-exclusive. Entity and quotation token ranges are inclusive. The importer first checks that the
 * input file is byte-identical to a fresh export of the book, then verifies that every token's word
 * equals the text at its offsets; anything that does not verify is rejected, never repaired.
 */
public final class BookNlpImport {
    private BookNlpImport() {
    }

    /**
     * One BookNLP token.
     *
     * @param index    token id within the document
     * @param word     word as BookNLP wrote it
     * @param citation exact citation of the word, or null when it did not verify
     */
    public record Token(int index, String word, Citation citation) {
    }

    /**
     * One BookNLP entity mention.
     *
     * @param corefId   BookNLP coreference cluster id
     * @param prop      PROP, NOM or PRON
     * @param category  PER, LOC, GPE, FAC, ORG, VEH
     * @param text      text as BookNLP wrote it (space-joined tokens)
     * @param citation  exact citation from the first token's start to the last token's end
     */
    public record Entity(int corefId, String prop, String category, String text, Citation citation) {
    }

    /**
     * One BookNLP quotation.
     *
     * @param citation        exact citation of the quotation, marks included
     * @param speakerCorefId  BookNLP speaker cluster id
     * @param speakerMention  citation of the mention BookNLP attributed it to
     * @param speakerPhrase   that mention's text as BookNLP wrote it
     */
    public record Quote(Citation citation, int speakerCorefId, Citation speakerMention, String speakerPhrase) {
    }

    /**
     * An import.
     *
     * @param inputSha256      sha256 of the BookNLP input file
     * @param exportMatches    whether the input file equals a fresh export of the book
     * @param tokens           all tokens
     * @param tokensVerified   tokens whose word equals the text at their offsets
     * @param tokenProblems    the first few problems found
     * @param entities         entity mentions
     * @param quotes           quotations
     */
    public record Result(String inputSha256, boolean exportMatches, List<Token> tokens, int tokensVerified,
                         List<String> tokenProblems, List<Entity> entities, List<Quote> quotes) {
        /** Read-only copies. */
        public Result {
            tokens = List.copyOf(tokens);
            tokenProblems = List.copyOf(tokenProblems);
            entities = List.copyOf(entities);
            quotes = List.copyOf(quotes);
        }

        /** Whether every token verified and the input matched. */
        public boolean valid() {
            return exportMatches && tokensVerified == tokens.size();
        }
    }

    /**
     * Imports a BookNLP output directory.
     *
     * @param book      the book that was exported
     * @param inputFile the plain-text file given to BookNLP
     * @param outputDir BookNLP's output directory
     * @param prefix    BookNLP's book id (file name prefix)
     */
    public static Result read(Book book, Path inputFile, Path outputDir, String prefix) throws IOException {
        byte[] input = Files.readAllBytes(inputFile);
        PlainTextExport.Export export = PlainTextExport.export(book);
        boolean matches = Arrays.equals(input, export.bytes());
        if (!matches) {
            throw new IllegalArgumentException("input file is not a byte-identical export of book " + book.documentId()
                    + " (revision " + book.revision() + "); refusing to map offsets");
        }
        Mapping map = new Mapping(book, export);
        List<Token> tokens = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        int verified = 0;
        List<String[]> rows = rows(outputDir.resolve(prefix + ".tokens"));
        String[] head = rows.getFirst();
        int wordCol = col(head, "word");
        int onCol = col(head, "byte_onset");
        int offCol = col(head, "byte_offset");
        int idCol = col(head, "token_ID_within_document");
        for (String[] r : rows.subList(1, rows.size())) {
            int id = Integer.parseInt(r[idCol]);
            String word = r[wordCol];
            Citation c = map.citation(Integer.parseInt(r[onCol]), Integer.parseInt(r[offCol]));
            if (c == null) {
                if (problems.size() < 10) {
                    problems.add("token " + id + " '" + word + "' at code points [" + r[onCol] + "," + r[offCol]
                            + ") crosses a paragraph boundary or the end of the text");
                }
            } else if (!c.text().equals(word)) {
                if (problems.size() < 10) {
                    problems.add("token " + id + " is '" + word + "' but the text there is '" + c.text() + "'");
                }
                c = null;
            } else {
                verified++;
            }
            tokens.add(new Token(id, word, c));
        }
        List<Entity> entities = new ArrayList<>();
        List<String[]> er = rows(outputDir.resolve(prefix + ".entities"));
        String[] eh = er.getFirst();
        for (String[] r : er.subList(1, er.size())) {
            Citation c = span(book, tokens, Integer.parseInt(r[col(eh, "start_token")]), Integer.parseInt(r[col(eh, "end_token")]));
            entities.add(new Entity(Integer.parseInt(r[col(eh, "COREF")]), r[col(eh, "prop")], r[col(eh, "cat")],
                    r[col(eh, "text")], c));
        }
        List<Quote> quotes = new ArrayList<>();
        List<String[]> qr = rows(outputDir.resolve(prefix + ".quotes"));
        String[] qh = qr.getFirst();
        for (String[] r : qr.subList(1, qr.size())) {
            Citation q = span(book, tokens, Integer.parseInt(r[col(qh, "quote_start")]), Integer.parseInt(r[col(qh, "quote_end")]));
            Citation m = span(book, tokens, Integer.parseInt(r[col(qh, "mention_start")]),
                    Integer.parseInt(r[col(qh, "mention_end")]));
            quotes.add(new Quote(q, Integer.parseInt(r[col(qh, "char_id")]), m, r[col(qh, "mention_phrase")]));
        }
        return new Result(Digests.sha256(input), matches, tokens, verified, problems, entities, quotes);
    }

    private static Citation span(Book book, List<Token> tokens, int first, int last) {
        if (first < 0 || last >= tokens.size() || first > last) {
            return null;
        }
        Citation a = tokens.get(first).citation();
        Citation b = tokens.get(last).citation();
        if (a == null || b == null || !a.paragraphId().equals(b.paragraphId())) {
            return null;
        }
        return Citations.of(book, a.paragraphId(), a.start(), b.end());
    }

    private static int col(String[] header, String name) {
        for (int i = 0; i < header.length; i++) {
            if (header[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("BookNLP output has no column " + name);
    }

    private static List<String[]> rows(Path file) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (!line.isEmpty()) {
                out.add(line.split("\t", -1));
            }
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException(file.getFileName() + " is empty");
        }
        return out;
    }

    /** Maps code points of the LF-normalised export back to paragraph citations. */
    private static final class Mapping {
        private final Book book;
        private final List<PlainTextExport.Entry> entries;
        private final int[] normToExport;
        private final String exportText;

        Mapping(Book book, PlainTextExport.Export export) {
            this.book = book;
            this.entries = export.manifest().entries();
            this.exportText = export.text();
            // code point index in the LF-normalised text -> UTF-16 index in the export text
            List<Integer> map = new ArrayList<>();
            int i = 0;
            while (i < exportText.length()) {
                if (exportText.charAt(i) == '\r' && i + 1 < exportText.length() && exportText.charAt(i + 1) == '\n') {
                    i++;
                    continue;
                }
                map.add(i);
                i += Character.charCount(exportText.codePointAt(i));
            }
            map.add(exportText.length());
            normToExport = map.stream().mapToInt(Integer::intValue).toArray();
        }

        Citation citation(int startCp, int endCp) {
            if (startCp < 0 || endCp >= normToExport.length || startCp > endCp) {
                return null;
            }
            int s = normToExport[startCp];
            int e = endCp == normToExport.length - 1 ? exportText.length() : normToExport[endCp];
            // an end that lands on the LF of a CRLF pair maps to the CR
            if (endCp > 0 && e > 0 && exportText.charAt(e - 1) == '\r') {
                e--;
            }
            for (PlainTextExport.Entry entry : entries) {
                int ps = entry.utf16Start();
                int pe = ps + entry.utf16Length();
                if (s >= ps && e <= pe && entry.utf16Length() > 0) {
                    return Citations.of(book, entry.paragraphId(), s - ps, e - ps);
                }
            }
            return null;
        }
    }
}
