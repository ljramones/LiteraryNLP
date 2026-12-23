package org.dynamisengine.literarynlp.run;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Protected operational receipt: wall-clock timings, the full JVM build and machine facts. It is kept
 * apart from semantic results, never enters a digest, and is written only to a destination the caller
 * names. It never contains source text or file paths.
 *
 * @param timingsMillis stage timings in milliseconds
 * @param jvm           full runtime version string
 * @param processors    available processors
 * @param maxHeapBytes  maximum heap
 */
public record RunReceipt(Map<String, Long> timingsMillis, String jvm, int processors, long maxHeapBytes) {

    /** Copies. */
    public RunReceipt {
        timingsMillis = Collections.unmodifiableMap(new LinkedHashMap<>(timingsMillis));
    }

    /** A receipt for this JVM. */
    public static RunReceipt now(Map<String, Long> timings) {
        Runtime r = Runtime.getRuntime();
        return new RunReceipt(timings, Runtime.version().toString(), r.availableProcessors(), r.maxMemory());
    }
}
