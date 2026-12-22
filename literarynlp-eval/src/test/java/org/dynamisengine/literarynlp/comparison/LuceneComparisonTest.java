package org.dynamisengine.literarynlp.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.LowerCaseFilter;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.Tokenizer;
import org.apache.lucene.analysis.miscellaneous.ASCIIFoldingFilter;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.analysis.standard.StandardTokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.FieldType;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.ReaderUtil;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Matches;
import org.apache.lucene.search.MatchesIterator;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.ScoreMode;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.Weight;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Chapter;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.source.QuoteLocator;
import org.junit.jupiter.api.Test;

/**
 * Task 4: Lucene 10 full-text search against the core {@link QuoteLocator} for in-scope passage lookup.
 * Each paragraph is a document (positions and offsets indexed). The test shows where they differ:
 * repeated wording (the locator refuses to guess, Lucene ranks), curly versus straight quotation marks
 * (both match once Lucene is given a folding analyser), punctuation (Lucene ignores it, so it cannot
 * certify a verbatim quotation), the span returned, and the cost over many books.
 */
class LuceneComparisonTest {
    private static final String REPEATED = "The river keeps what it takes";

    /** StandardTokenizer, lower case, and ASCII folding (curly quotes and apostrophes become straight ones). */
    static final class FoldingAnalyzer extends Analyzer {
        @Override
        protected TokenStreamComponents createComponents(String fieldName) {
            Tokenizer source = new StandardTokenizer();
            TokenStream sink = new ASCIIFoldingFilter(new LowerCaseFilter(source));
            return new TokenStreamComponents(source, sink);
        }
    }

    /** One Lucene hit: the paragraph, its score and the matched span. */
    private record Hit(String paragraphId, float score, int start, int end, String text) {
    }

    private static Directory index(List<Book> books, Analyzer analyzer) throws IOException {
        Directory dir = new ByteBuffersDirectory();
        FieldType type = new FieldType();
        type.setTokenized(true);
        type.setStored(true);
        type.setIndexOptions(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS);
        type.freeze();
        try (IndexWriter w = new IndexWriter(dir, new IndexWriterConfig(analyzer))) {
            for (Book book : books) {
                for (Paragraph p : book.paragraphs()) {
                    Document d = new Document();
                    d.add(new StringField("book", book.documentId(), Field.Store.YES));
                    d.add(new StringField("chapter", book.location(p.id()).orElseThrow().chapterId(), Field.Store.YES));
                    d.add(new StringField("p", p.id(), Field.Store.YES));
                    d.add(new Field("text", p.text(), type));
                    w.addDocument(d);
                }
            }
        }
        return dir;
    }

    private static Query phrase(Analyzer analyzer, String text, String chapter) throws IOException {
        PhraseQuery.Builder b = new PhraseQuery.Builder();
        try (TokenStream ts = analyzer.tokenStream("text", text)) {
            CharTermAttribute term = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            while (ts.incrementToken()) {
                b.add(new Term("text", term.toString()));
            }
            ts.end();
        }
        if (chapter == null) {
            return b.build();
        }
        return new BooleanQuery.Builder().add(b.build(), BooleanClause.Occur.MUST)
                .add(new TermQuery(new Term("chapter", chapter)), BooleanClause.Occur.FILTER).build();
    }

    private static List<Hit> search(Directory dir, Analyzer analyzer, String text, String chapter) throws IOException {
        List<Hit> out = new ArrayList<>();
        try (DirectoryReader reader = DirectoryReader.open(dir)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            Query q = searcher.rewrite(phrase(analyzer, text, chapter));
            TopDocs top = searcher.search(q, 10);
            Weight weight = searcher.createWeight(q, ScoreMode.COMPLETE_NO_SCORES, 1f);
            for (ScoreDoc sd : top.scoreDocs) {
                Document d = searcher.storedFields().document(sd.doc);
                String body = d.get("text");
                LeafReaderContext leaf = reader.leaves().get(ReaderUtil.subIndex(sd.doc, reader.leaves()));
                Matches matches = weight.matches(leaf, sd.doc - leaf.docBase);
                int start = -1;
                int end = -1;
                if (matches != null) {
                    MatchesIterator it = matches.getMatches("text");
                    if (it != null && it.next()) {
                        start = it.startOffset();
                        end = it.endOffset();
                    }
                }
                out.add(new Hit(d.get("p"), sd.score, start, end, start < 0 ? "" : body.substring(start, end)));
            }
        }
        return out;
    }

    private static Map<String, Object> hits(List<Hit> hits) {
        Map<String, Object> m = Json.obj();
        m.put("totalHits", hits.size());
        List<Object> list = new ArrayList<>();
        for (Hit h : hits) {
            list.add(h.paragraphId() + " score " + Math.round(h.score() * 1000) / 1000.0 + " span [" + h.start() + ","
                    + h.end() + ") '" + h.text() + "'");
        }
        m.put("ranked", list);
        return m;
    }

    @Test
    void repeatedWordingFoldingPunctuationAndScope() throws IOException {
        Book dev = EvalSupport.book("dev");
        Analyzer folding = new FoldingAnalyzer();
        Directory dir = index(List.of(dev), folding);
        Map<String, Object> report = Json.obj();
        report.put("lucene", org.apache.lucene.util.Version.LATEST.toString());

        // 1. Repeated wording: ch1.p8 and ch4.p3 both contain it. The locator refuses to choose; Lucene ranks.
        QuoteLocator.Resolution repeated = QuoteLocator.resolve(dev, QuoteLocator.Request.of(REPEATED));
        QuoteLocator.Ambiguous amb = assertInstanceOf(QuoteLocator.Ambiguous.class, repeated);
        assertEquals(List.of("ch1.p8", "ch4.p3"), amb.candidates().stream().map(c -> c.paragraphId()).toList());
        List<Hit> ranked = search(dir, folding, REPEATED, null);
        assertEquals(2, ranked.size());
        Map<String, Object> r1 = Json.obj();
        r1.put("quoteLocator", "Ambiguous: " + amb.candidates().size() + " candidates "
                + amb.candidates().stream().map(c -> c.locator()).toList());
        r1.put("lucene", hits(ranked));
        r1.put("luceneTopHit", ranked.getFirst().paragraphId() + " (chosen by BM25 length normalisation, not by evidence)");
        QuoteLocator.Resolution scoped = QuoteLocator.resolve(dev, QuoteLocator.Request.of(REPEATED).in("ch4"));
        QuoteLocator.Resolved inCh4 = assertInstanceOf(QuoteLocator.Resolved.class, scoped);
        assertEquals("ch4.p3", inCh4.citation().paragraphId());
        List<Hit> luceneCh4 = search(dir, folding, REPEATED, "ch4");
        assertEquals(List.of("ch4.p3"), luceneCh4.stream().map(Hit::paragraphId).toList());
        r1.put("scopedToCh4", "both resolve ch4.p3; Lucene needs a chapter filter clause");
        report.put("repeatedWording", r1);

        // 2. Straight quotes typed against curly ones in the text (ch1.p3).
        String typed = "\"You'll want the crossing,\" Kenji said.";
        QuoteLocator.Resolved folded = assertInstanceOf(QuoteLocator.Resolved.class,
                QuoteLocator.resolve(dev, QuoteLocator.Request.of(typed)));
        assertTrue(folded.folded());
        assertEquals("“You’ll want the crossing,” Kenji said.", folded.citation().text());
        assertInstanceOf(QuoteLocator.NotFound.class, QuoteLocator.resolve(dev, QuoteLocator.Request.of(typed).exactOnly()));
        List<Hit> foldedHits = search(dir, folding, typed, null);
        assertEquals(List.of("ch1.p3"), foldedHits.stream().map(Hit::paragraphId).toList());
        assertNotEquals(folded.citation().text(), foldedHits.getFirst().text(), "Lucene's span drops the quotation marks");
        Analyzer standard = new StandardAnalyzer();
        Directory plain = index(List.of(dev), standard);
        List<Hit> unfoldedHits = search(plain, standard, typed, null);
        assertEquals(0, unfoldedHits.size(), "StandardAnalyzer keeps ’ and ' apart");
        Map<String, Object> r2 = Json.obj();
        r2.put("query", typed);
        r2.put("quoteLocator", "Resolved folded=" + folded.folded() + " " + folded.citation().locator() + " '"
                + folded.citation().text() + "'");
        r2.put("luceneFoldingAnalyzer", hits(foldedHits));
        r2.put("luceneStandardAnalyzer", hits(unfoldedHits));
        report.put("curlyVersusStraight", r2);

        // 3. Wording with different punctuation: not a verbatim quotation, yet Lucene matches it.
        String altered = "The river keeps; what it takes";
        QuoteLocator.Resolution notQuoted = QuoteLocator.resolve(dev, QuoteLocator.Request.of(altered));
        assertInstanceOf(QuoteLocator.NotFound.class, notQuoted);
        List<Hit> punct = search(dir, folding, altered, null);
        assertEquals(2, punct.size());
        Map<String, Object> r3 = Json.obj();
        r3.put("query", altered);
        r3.put("quoteLocator", "NotFound");
        r3.put("lucene", hits(punct));
        report.put("punctuationIgnored", r3);
        EvalSupport.writeReport("lucene-lookup", report);
    }

    @Test
    void costOverManyBooks() throws IOException {
        Book dev = EvalSupport.book("dev");
        Book conf = EvalSupport.book("confirmation");
        int copies = 250;
        List<Book> library = new ArrayList<>();
        for (int i = 0; i < copies; i++) {
            library.add(copy(dev, "dev-" + i));
            library.add(copy(conf, "conf-" + i));
        }
        int paragraphs = library.stream().mapToInt(b -> b.paragraphs().size()).sum();
        long chars = library.stream().flatMap(b -> b.paragraphs().stream()).mapToLong(p -> p.text().length()).sum();
        Analyzer folding = new FoldingAnalyzer();
        long t0 = System.nanoTime();
        Directory dir = index(library, folding);
        double indexMs = (System.nanoTime() - t0) / 1e6;
        long indexBytes = 0;
        for (String f : dir.listAll()) {
            indexBytes += dir.fileLength(f);
        }
        String needle = "Mind the third plank";
        double luceneMs = EvalSupport.bestMillis(20, 20, () -> {
            try {
                search(dir, folding, needle, null);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        double locatorMs = EvalSupport.bestMillis(5, 10, () -> {
            for (Book b : library) {
                QuoteLocator.resolve(b, QuoteLocator.Request.of(needle));
            }
        });
        String typed = "\"Mind the third plank,\" the ferryman said";
        double locatorFoldedMs = EvalSupport.bestMillis(5, 10, () -> {
            for (Book b : library) {
                QuoteLocator.resolve(b, QuoteLocator.Request.of(typed));
            }
        });
        Map<String, Object> m = Json.obj();
        m.put("books", library.size());
        m.put("paragraphs", paragraphs);
        m.put("utf16Chars", chars);
        m.put("luceneIndexBuildMs", Math.round(indexMs));
        m.put("luceneIndexBytes", indexBytes);
        m.put("luceneTop10PhraseQueryMs", luceneMs);
        m.put("quoteLocatorExactScanAllBooksMs", locatorMs);
        m.put("quoteLocatorFoldedScanAllBooksMs", locatorFoldedMs);
        m.put("queries", List.of(needle, typed + " (straight quotes: exact fails, folded matching runs)"));
        m.put("method", "in-memory ByteBuffersDirectory; best of 10-20 warm runs; one JVM");
        System.out.println("[lucene] cost " + m);
        EvalSupport.writeReport("lucene-cost", m);
        assertTrue(indexBytes > 0);
    }

    private static Book copy(Book book, String id) {
        List<Chapter> chapters = new ArrayList<>(book.chapters());
        return new Book(id, book.title(), chapters);
    }
}
