package org.dynamisengine.literarynlp.onnx;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.text.Segmenter;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Sentence;

/**
 * Finds the passages an author's paraphrase most likely refers to, by embedding similarity.
 *
 * <p>An author remembers "the bit where the ferryman says the plank is loose"; the finder ranks the
 * book's sentences (or paragraphs) by cosine similarity to that description and returns the top
 * {@code k} as {@link PassageCandidate}s, each with an exact citation and a score. It proposes; it
 * never confirms. It is optional: the core library has no dependency on it and works without a model.
 *
 * <p>Sentences come from the core {@code Segmenter} over the whole book, so quotation style is chosen
 * from the book itself. Empty paragraphs are skipped. Ties (including repeated wording) are ordered by
 * reading order and all are kept.
 */
public final class PassageFinder {
    /** What a candidate passage is. */
    public enum Unit {
        /** One sentence as the core segmenter splits it. */
        SENTENCE,
        /** One whole paragraph. */
        PARAGRAPH
    }

    private final TextEmbedder embedder;

    /**
     * Creates a finder.
     *
     * @param embedder the embedder, usually a {@link MiniLmEmbedder}
     */
    public PassageFinder(TextEmbedder embedder) {
        this.embedder = Objects.requireNonNull(embedder, "embedder");
    }

    /**
     * Embeds every passage of a book once, for repeated queries.
     *
     * @param book the book
     * @param unit sentences or paragraphs
     * @return the index
     */
    public Index index(Book book, Unit unit) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(unit, "unit");
        List<Citation> passages = new ArrayList<>();
        if (unit == Unit.SENTENCE) {
            for (SegmentedParagraph p : Segmenter.segment(book).paragraphs()) {
                for (Sentence s : p.sentences()) {
                    if (s.end() > s.start()) {
                        passages.add(Citations.of(book, p.paragraphId(), s.start(), s.end()));
                    }
                }
            }
        } else {
            for (Paragraph p : book.paragraphs()) {
                if (!p.text().isBlank()) {
                    passages.add(Citations.of(book, p.id(), 0, p.text().length()));
                }
            }
        }
        List<String> texts = new ArrayList<>(passages.size());
        boolean[] truncated = new boolean[passages.size()];
        for (int i = 0; i < passages.size(); i++) {
            texts.add(passages.get(i).text());
            truncated[i] = embedder.truncates(texts.get(i));
        }
        List<float[]> vectors = embedder.embedAll(texts);
        return new Index(book, unit, passages, vectors, truncated, embedder);
    }

    /**
     * Ranks a book's sentences against a paraphrase. For several queries, build an {@link #index} once.
     *
     * @param book       the book
     * @param paraphrase the author's description of a passage
     * @param k          how many candidates to return
     * @return at most {@code k} candidates, best first; none is confirmed
     */
    public List<PassageCandidate> find(Book book, String paraphrase, int k) {
        return index(book, Unit.SENTENCE).find(paraphrase, k);
    }

    /** Passage vectors for one book, queried many times. Immutable and thread-safe. */
    public static final class Index {
        private final Book book;
        private final Unit unit;
        private final List<Citation> passages;
        private final List<float[]> vectors;
        private final boolean[] truncated;
        private final TextEmbedder embedder;

        private Index(Book book, Unit unit, List<Citation> passages, List<float[]> vectors, boolean[] truncated,
                      TextEmbedder embedder) {
            if (vectors.size() != passages.size()) {
                throw new IllegalStateException("embedder returned " + vectors.size() + " vectors for "
                        + passages.size() + " passages");
            }
            this.book = book;
            this.unit = unit;
            this.passages = List.copyOf(passages);
            List<float[]> copies = new ArrayList<>(vectors.size());
            for (float[] v : vectors) {
                copies.add(v.clone());
            }
            this.vectors = List.copyOf(copies);
            this.truncated = truncated.clone();
            this.embedder = embedder;
        }

        /** The book indexed. */
        public Book book() {
            return book;
        }

        /** Sentences or paragraphs. */
        public Unit unit() {
            return unit;
        }

        /** Every indexed passage in reading order. */
        public List<Citation> passages() {
            return passages;
        }

        /**
         * Ranks every passage against a paraphrase.
         *
         * @param paraphrase the author's description of a passage
         * @param k          how many candidates to return (at least 1)
         * @return at most {@code k} candidates, best first, ties in reading order; none is confirmed
         */
        public List<PassageCandidate> find(String paraphrase, int k) {
            Objects.requireNonNull(paraphrase, "paraphrase");
            if (k < 1) {
                throw new IllegalArgumentException("k must be at least 1");
            }
            float[] query = embedder.embed(paraphrase);
            double[] scores = new double[passages.size()];
            List<Integer> order = new ArrayList<>(passages.size());
            for (int i = 0; i < passages.size(); i++) {
                scores[i] = dot(query, vectors.get(i));
                order.add(i);
            }
            order.sort(Comparator.<Integer>comparingDouble(i -> -scores[i]).thenComparingInt(i -> i));
            List<PassageCandidate> out = new ArrayList<>(Math.min(k, order.size()));
            for (int r = 0; r < Math.min(k, order.size()); r++) {
                int i = order.get(r);
                out.add(new PassageCandidate(r + 1, scores[i], passages.get(i), unit, truncated[i], embedder.modelId()));
            }
            return List.copyOf(out);
        }

        private static double dot(float[] a, float[] b) {
            if (a.length != b.length) {
                throw new IllegalArgumentException("vector lengths differ: " + a.length + " vs " + b.length);
            }
            double s = 0;
            for (int i = 0; i < a.length; i++) {
                s += (double) a[i] * b[i];
            }
            return s;
        }
    }
}
