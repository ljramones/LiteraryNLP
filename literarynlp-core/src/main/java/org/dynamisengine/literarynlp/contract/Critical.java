package org.dynamisengine.literarynlp.contract;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Fail-closed handling of critical extensions (K8, API-01). A record may list member names under
 * {@code "critical"}; a reader that does not understand every listed name refuses the record with
 * {@link Status#UNSUPPORTED}. Unknown non-critical members are preserved and ignored.
 */
public final class Critical {
    private Critical() {
    }

    /** The critical names a record declares that the reader does not understand, sorted. */
    public static Set<String> unsupported(Map<String, Object> record, Set<String> understood) {
        Object c = record.get("critical");
        Set<String> out = new TreeSet<>();
        if (c == null) {
            return out;
        }
        if (!(c instanceof List<?> list)) {
            out.add("critical");
            return out;
        }
        for (Object o : list) {
            if (!(o instanceof String s) || !understood.contains(s)) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }

    /** A refusal when the record declares critical semantics the reader lacks, otherwise null. */
    public static <T> Outcome.Refused<T> check(Map<String, Object> record, Set<String> understood) {
        Set<String> missing = unsupported(record, understood);
        return missing.isEmpty() ? null
                : new Outcome.Refused<>(Status.UNSUPPORTED, "unsupported critical extension(s) " + missing);
    }
}
