package org.dynamisengine.literarynlp.cast;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.text.Segmenter;

/**
 * The simple speaker baseline: each quotation goes to the nearest proper name outside quotation
 * marks in the same paragraph, else in the nearest earlier paragraph. This mirrors the archival
 * Java BookNLP's nearest-mention heuristic in spirit (no code is taken from it). It never abstains.
 */
public final class NearestNameBaseline {
    private NearestNameBaseline() {
    }

    /**
     * Attributes every quotation of an analysed cast.
     *
     * @return entity id per quotation id; quotations with no name anywhere before them are absent
     */
    public static Map<String, String> attribute(Cast cast, Segmenter.SegmentedBook book) {
        Map<String, String> out = new LinkedHashMap<>();
        List<Mention> mentions = cast.mentions();
        for (QuoteAttribution q : cast.quotes()) {
            String pid = q.content().paragraphId();
            int pIndex = book.paragraph(pid).globalIndex();
            Mention best = null;
            long bestDistance = Long.MAX_VALUE;
            for (Mention m : mentions) {
                if (m.type() != Mention.Type.PROPER || m.inQuote()) {
                    continue;
                }
                MentionLink l = cast.links().get(m.id());
                if (l == null || l.status() != MentionLink.Status.LINKED) {
                    continue;
                }
                long distance;
                if (m.paragraphIndex() == pIndex) {
                    distance = m.start() >= q.content().end() ? m.start() - q.content().end()
                            : Math.max(0, q.content().start() - m.end());
                } else if (m.paragraphIndex() < pIndex) {
                    distance = 1_000_000L * (pIndex - m.paragraphIndex()) - m.start();
                } else {
                    continue;
                }
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = m;
                }
            }
            if (best != null) {
                out.put(q.id(), cast.links().get(best.id()).entityId());
            }
        }
        return out;
    }
}
