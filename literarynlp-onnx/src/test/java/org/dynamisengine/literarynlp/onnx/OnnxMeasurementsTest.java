package org.dynamisengine.literarynlp.onnx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.dynamisengine.literarynlp.json.Json;
import org.junit.jupiter.api.Test;

/**
 * Records load time, latency, throughput and memory in target/onnx-reports/measurements.json.
 * Surefire forks a fresh JVM for this class, so the model load is cold for the JVM (the operating
 * system's file cache may still hold the model). Numbers are reported, not asserted, beyond sanity.
 */
class OnnxMeasurementsTest {

    @Test
    void measure() throws IOException {
        Map<String, Object> report = OnnxBenchmark.run(TestModel.require());
        Path file = Fixtures.writeReport("measurements.json", report);
        System.out.println("measurements -> " + file);
        System.out.println(Json.writePretty(report));
        Map<String, Object> load = Json.asObject(report.get("coldLoad"));
        assertTrue(((Number) load.get("totalMs")).doubleValue() > 0);
    }
}
