package org.dynamisengine.literarynlp.analysis;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.cast.Cast;
import org.dynamisengine.literarynlp.cast.CastAnalyzer;
import org.dynamisengine.literarynlp.cast.Mention;
import org.dynamisengine.literarynlp.events.Event;
import org.dynamisengine.literarynlp.events.EventExtractor;
import org.dynamisengine.literarynlp.events.Relationship;
import org.dynamisengine.literarynlp.events.Relationships;
import org.dynamisengine.literarynlp.events.TemporalExpressions;
import org.dynamisengine.literarynlp.events.TimeExpression;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.text.SegmentedParagraph;
import org.dynamisengine.literarynlp.text.Segmenter;

/**
 * Runs the whole pipeline on one text. It keeps no state between calls: no caches, no global
 * frequency tables, no network, no files. Every statistic it uses is recomputed from the text given.
 */
public final class Analyzer {
    private Analyzer() {
    }

    /** The stage names, in order, used as keys of the timings map {@link #analyze(Book, CastAnalyzer.Mode, Map)} fills. */
    public static final java.util.List<String> STAGES = java.util.List.of("segment", "cast", "times", "events", "relationships");

    /** Analyses a book in cautious mode. */
    public static Analysis analyze(Book book) {
        return analyze(book, CastAnalyzer.Mode.CAUTIOUS, null);
    }

    /**
     * Analyses a book.
     *
     * @param timings when not null, receives elapsed nanoseconds per stage
     */
    public static Analysis analyze(Book book, CastAnalyzer.Mode mode, Map<String, Long> timings) {
        long t0 = System.nanoTime();
        Segmenter.SegmentedBook seg = Segmenter.segment(book);
        long t1 = System.nanoTime();
        Cast cast = CastAnalyzer.analyze(book, seg, mode);
        long t2 = System.nanoTime();
        List<TimeExpression> times = TemporalExpressions.find(book, seg);
        long t3 = System.nanoTime();
        List<Event> events = EventExtractor.extract(book, seg, cast, times);
        long t4 = System.nanoTime();
        List<Relationship> relationships = Relationships.extract(book, cast);
        long t5 = System.nanoTime();
        if (timings != null) {
            timings.merge("segment", t1 - t0, Long::sum);
            timings.merge("cast", t2 - t1, Long::sum);
            timings.merge("times", t3 - t2, Long::sum);
            timings.merge("events", t4 - t3, Long::sum);
            timings.merge("relationships", t5 - t4, Long::sum);
        }
        return new Analysis(book, seg, cast, times, events, relationships, statistics(seg, cast));
    }

    private static Map<String, Object> statistics(Segmenter.SegmentedBook seg, Cast cast) {
        Map<String, Object> m = new LinkedHashMap<>();
        int tokens = 0;
        int sentences = 0;
        int quotes = 0;
        int nonEmpty = 0;
        for (SegmentedParagraph p : seg.paragraphs()) {
            tokens += p.tokens().size();
            sentences += p.sentences().size();
            quotes += p.quotes().size();
            nonEmpty += p.tokens().isEmpty() ? 0 : 1;
        }
        m.put("quoteStyle", seg.style().name());
        m.put("paragraphs", seg.paragraphs().size());
        m.put("nonEmptyParagraphs", nonEmpty);
        m.put("tokens", tokens);
        m.put("sentences", sentences);
        m.put("quotations", quotes);
        m.put("mentions", cast.mentions().size());
        m.put("entities", cast.entities().size());
        Map<String, Integer> names = new TreeMap<>();
        for (Mention mention : cast.mentions()) {
            if (mention.type() == Mention.Type.PROPER) {
                names.merge(mention.form(), 1, Integer::sum);
            }
        }
        m.put("nameFrequencies", names);
        return m;
    }
}
