package org.dynamisengine.literarynlp.span;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * SRC-03 search form of an item: the decoded text normalised to NFC one extended grapheme cluster at
 * a time, with a reversible map from every normalised character back to its original cluster and so
 * to exact original bytes. The original bytes and decoded text are never modified. A match that does
 * not start and end on cluster edges in the search form cannot be mapped back exactly and is reported
 * as an ambiguous correspondence rather than trimmed or widened.
 */
public final class SearchForm {
    private final TextItem item;
    private final String normalized;
    private final int[] clusterOf;
    private final int[] clusterStartUtf16;
    private final int[] clusterFirstNorm;
    private final int collapsed;

    private SearchForm(TextItem item) {
        this.item = item;
        String text = item.text();
        int[] b = item.graphemeBoundaries();
        int clusters = Math.max(0, b.length - 1);
        StringBuilder n = new StringBuilder(text.length());
        List<Integer> owner = new ArrayList<>(text.length());
        clusterStartUtf16 = new int[clusters + 1];
        clusterFirstNorm = new int[clusters + 1];
        int changed = 0;
        for (int c = 0; c < clusters; c++) {
            String g = text.substring(b[c], b[c + 1]);
            String ng = normalize(g);
            if (!ng.equals(g)) {
                changed++;
            }
            clusterStartUtf16[c] = b[c];
            clusterFirstNorm[c] = n.length();
            n.append(ng);
            for (int i = 0; i < ng.length(); i++) {
                owner.add(c);
            }
        }
        clusterStartUtf16[clusters] = text.length();
        clusterFirstNorm[clusters] = n.length();
        this.normalized = n.toString();
        this.clusterOf = owner.stream().mapToInt(Integer::intValue).toArray();
        this.collapsed = changed;
    }

    /** Builds the search form of an item. */
    public static SearchForm of(TextItem item) {
        return new SearchForm(item);
    }

    /** NFC, applied per extended grapheme cluster, exactly as the item's search form is built. */
    public static String normalize(String text) {
        int[] b = Graphemes.boundaries(text);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i + 1 < b.length; i++) {
            out.append(Normalizer.normalize(text.substring(b[i], b[i + 1]), Normalizer.Form.NFC));
        }
        return out.toString();
    }

    /** The normalised text. */
    public String text() {
        return normalized;
    }

    /** Clusters whose normalised form differs from the original. */
    public int collapsedClusters() {
        return collapsed;
    }

    /**
     * The original byte span of a normalised range, or null when the range does not begin and end on
     * cluster edges (an ambiguous correspondence).
     */
    public ByteSpan original(int normStart, int normEnd) {
        if (normStart < 0 || normEnd > normalized.length() || normStart >= normEnd) {
            return null;
        }
        int cs = clusterOf[normStart];
        int ce = clusterOf[normEnd - 1];
        if (clusterFirstNorm[cs] != normStart || clusterFirstNorm[ce + 1] != normEnd) {
            return null;
        }
        return new ByteSpan(item.byteAt(clusterStartUtf16[cs]), item.byteAt(clusterStartUtf16[ce + 1]));
    }
}
