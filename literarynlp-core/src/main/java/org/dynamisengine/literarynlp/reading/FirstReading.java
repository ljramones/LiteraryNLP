package org.dynamisengine.literarynlp.reading;

import java.util.ArrayList;
import java.util.List;
import org.dynamisengine.literarynlp.analysis.Analysis;
import org.dynamisengine.literarynlp.analysis.Analyzer;
import org.dynamisengine.literarynlp.cast.CastAnalyzer;
import org.dynamisengine.literarynlp.source.Book;

/**
 * The first reading: for each chapter boundary, a fresh analysis of the text up to that boundary and
 * nothing else. It accepts no setting and no author decisions, and the analyser keeps no state between
 * calls, so a later chapter, a later decision or an earlier full analysis cannot change an earlier
 * journal.
 */
public final class FirstReading {
    private FirstReading() {
    }

    /** One journal per chapter boundary. */
    public static List<Journal> read(Book book) {
        List<Journal> out = new ArrayList<>();
        for (int k = 1; k <= book.chapters().size(); k++) {
            out.add(journalAt(book, k));
        }
        return out;
    }

    /** The journal after reading {@code chapters} chapters. */
    public static Journal journalAt(Book book, int chapters) {
        Book prefix = book.prefix(chapters);
        Analysis a = Analyzer.analyze(prefix, CastAnalyzer.Mode.CAUTIOUS, null);
        return Journal.of(chapters, a);
    }
}
