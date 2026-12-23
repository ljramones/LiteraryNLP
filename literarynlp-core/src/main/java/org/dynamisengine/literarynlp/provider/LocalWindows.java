package org.dynamisengine.literarynlp.provider;

import java.util.ArrayList;
import java.util.List;
import org.dynamisengine.literarynlp.scope.Projection;

/**
 * Bounded local analysis windows clipped to the visible boundary. Windows are recomputed from the
 * projection being read, never cut from a longer run, so a window at the boundary contains only
 * visible items even when the same item has later neighbours in a longer projection.
 */
public final class LocalWindows {
    private LocalWindows() {
    }

    /**
     * One window per visible item: up to {@code before} items before it and {@code after} items after it.
     *
     * @return item local IDs per window, in reading order
     */
    public static List<List<String>> of(Projection projection, int before, int after) {
        List<String> ids = projection.itemIds();
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            out.add(List.copyOf(ids.subList(Math.max(0, i - before), Math.min(ids.size(), i + after + 1))));
        }
        return List.copyOf(out);
    }
}
