package org.dynamisengine.literarynlp.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Paragraph;

/**
 * Tokenizes, pairs quotations and splits sentences for a whole book (or a prefix of one).
 * Everything is derived from the given book alone; nothing is cached between calls.
 */
public final class Segmenter {
    private Segmenter() {
    }

    /**
     * A segmented book.
     *
     * @param style      dialogue style chosen from this book's own text
     * @param paragraphs segmented paragraphs in reading order, empty ones included
     */
    public record SegmentedBook(QuoteDetector.Style style, List<SegmentedParagraph> paragraphs,
                                Map<String, SegmentedParagraph> index) {
        /** Defensive copies; the index is rebuilt from the paragraphs. */
        public SegmentedBook {
            paragraphs = List.copyOf(paragraphs);
            Map<String, SegmentedParagraph> m = new LinkedHashMap<>();
            for (SegmentedParagraph p : paragraphs) {
                m.put(p.paragraphId(), p);
            }
            index = Collections.unmodifiableMap(m);
        }

        /** A segmented book from its paragraphs in reading order. */
        public SegmentedBook(QuoteDetector.Style style, List<SegmentedParagraph> paragraphs) {
            this(style, paragraphs, Map.of());
        }

        /** Looks up a paragraph. */
        public SegmentedParagraph paragraph(String id) {
            SegmentedParagraph p = index.get(id);
            if (p == null) {
                throw new IllegalArgumentException("unknown paragraph " + id);
            }
            return p;
        }

        /** Paragraphs keyed by id, in reading order. */
        public Map<String, SegmentedParagraph> byId() {
            return index;
        }
    }

    /** Segments every paragraph of a book. */
    public static SegmentedBook segment(Book book) {
        return segment(book, null);
    }

    /** Segments a book with a fixed dialogue style, or the style chosen from the book when {@code style} is null. */
    public static SegmentedBook segment(Book book, QuoteDetector.Style style) {
        List<Paragraph> paragraphs = book.paragraphs();
        List<List<Token>> tokens = new ArrayList<>(paragraphs.size());
        for (Paragraph p : paragraphs) {
            tokens.add(Tokenizer.tokenize(p.text()));
        }
        QuoteDetector.Style chosen = style != null ? style : QuoteDetector.chooseStyle(tokens);
        List<SegmentedParagraph> out = new ArrayList<>(paragraphs.size());
        boolean previousOpen = false;
        for (int i = 0; i < paragraphs.size(); i++) {
            Paragraph p = paragraphs.get(i);
            List<Token> ts = tokens.get(i);
            boolean nextOpens = false;
            for (int k = i + 1; k < paragraphs.size(); k++) {
                if (!tokens.get(k).isEmpty()) {
                    nextOpens = QuoteDetector.opensWithQuote(tokens.get(k), chosen);
                    break;
                }
            }
            boolean continues = previousOpen && QuoteDetector.opensWithQuote(ts, chosen);
            QuoteDetector.Result quotes = QuoteDetector.detect(p.text(), ts, chosen, continues, nextOpens);
            List<Sentence> sentences = SentenceSplitter.split(ts, quotes.roles());
            int[] quoteOf = new int[ts.size()];
            java.util.Arrays.fill(quoteOf, -1);
            for (QuoteSpan q : quotes.quotes()) {
                for (Token t : ts) {
                    if (t.start() >= q.start() && t.end() <= q.end()) {
                        if (quoteOf[t.index()] < 0 || quotes.quotes().get(quoteOf[t.index()]).depth() < q.depth()) {
                            quoteOf[t.index()] = q.index();
                        }
                    }
                }
            }
            String chapterId = book.location(p.id()).orElseThrow().chapterId();
            out.add(new SegmentedParagraph(p.id(), chapterId, i, p.text(), ts, sentences, quotes.quotes(), quotes.roles(), quoteOf));
            if (!ts.isEmpty()) {
                previousOpen = quotes.quotes().stream().anyMatch(q -> q.depth() == 0 && q.continuesNext());
            }
        }
        return new SegmentedBook(chosen, out);
    }

    /** Segments a single loose paragraph (tests and one-off use). */
    public static SegmentedParagraph segmentText(String text) {
        Book book = new Book("adhoc", "", List.of(new org.dynamisengine.literarynlp.source.Chapter("c", "",
                List.of(new Paragraph("p", text)))));
        return segment(book).paragraphs().getFirst();
    }
}
