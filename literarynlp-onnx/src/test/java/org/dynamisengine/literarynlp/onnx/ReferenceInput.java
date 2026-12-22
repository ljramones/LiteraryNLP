package org.dynamisengine.literarynlp.onnx;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;

/**
 * One input of the parity reference.
 *
 * @param id                stable id ({@code dev:<paragraph>} or {@code hard:<case>})
 * @param text              exact input
 * @param ids               reference ids
 * @param typeIds           reference token type ids
 * @param attentionMask     reference attention mask
 * @param pieces            reference vocabulary entries
 * @param words             reference word indices, -1 for special tokens
 * @param special           reference special-token flags
 * @param spans             reference UTF-16 spans, {@code null} for special tokens
 * @param untruncatedLength subwords needed without truncation
 * @param embedding         reference pooled, normalised embedding (9 significant digits)
 */
record ReferenceInput(String id, String text, List<Integer> ids, List<Integer> typeIds, List<Integer> attentionMask,
                      List<String> pieces, List<Integer> words, List<Boolean> special, List<int[]> spans,
                      int untruncatedLength, double[] embedding) {

    /** Every input of the reference, in file order. */
    static List<ReferenceInput> all(Map<String, Object> reference) {
        List<ReferenceInput> out = new ArrayList<>();
        for (Object o : (List<?>) reference.get("inputs")) {
            Map<String, Object> m = Json.asObject(o);
            Map<String, Object> e = Json.object(m, "encoding");
            List<int[]> spans = new ArrayList<>();
            for (Object s : (List<?>) e.get("spansUtf16")) {
                spans.add(s == null ? null : new int[] {toInt(((List<?>) s).get(0)), toInt(((List<?>) s).get(1))});
            }
            List<Integer> words = new ArrayList<>();
            for (Object w : (List<?>) e.get("words")) {
                words.add(w == null ? -1 : toInt(w));
            }
            List<Boolean> special = new ArrayList<>();
            for (Object s : (List<?>) e.get("special")) {
                special.add(toInt(s) == 1);
            }
            List<?> emb = (List<?>) m.get("embedding");
            double[] embedding = new double[emb.size()];
            for (int i = 0; i < embedding.length; i++) {
                embedding[i] = toDouble(emb.get(i));
            }
            out.add(new ReferenceInput(Json.str(m, "id"), Json.str(m, "text"), ints(e.get("ids")), ints(e.get("typeIds")),
                    ints(e.get("attentionMask")), Json.strings(e, "pieces"), words, special, spans,
                    Json.integer(e, "untruncatedLength"), embedding));
        }
        return out;
    }

    private static List<Integer> ints(Object list) {
        List<Integer> out = new ArrayList<>();
        for (Object o : (List<?>) list) {
            out.add(toInt(o));
        }
        return out;
    }

    private static int toInt(Object o) {
        return Math.toIntExact((Long) o);
    }

    private static double toDouble(Object o) {
        return o instanceof BigDecimal d ? d.doubleValue() : ((Long) o).doubleValue();
    }
}
