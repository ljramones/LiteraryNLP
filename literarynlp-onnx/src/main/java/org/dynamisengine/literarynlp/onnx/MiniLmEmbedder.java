package org.dynamisengine.literarynlp.onnx;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.source.BookJson;

/**
 * Sentence embeddings from a local all-MiniLM-L6-v2 ONNX export on ONNX Runtime (CPU).
 *
 * <p>Each text is encoded by the {@link WordPieceTokenizer} the export's {@code tokenizer.json}
 * declares (BERT uncased, truncated to 128 subwords for this export), run through the network, mean
 * pooled over {@code last_hidden_state} with the attention mask and L2-normalised: the
 * sentence-transformers convention for this model. Pooling is done in double precision. Batches are
 * formed from texts of similar length and padded with {@code [PAD]}; padding is masked, so a text's
 * vector does not depend on its batch beyond float rounding.
 *
 * <p>The model directory is always supplied by the caller (or the {@value #MODEL_PROPERTY} system
 * property, or the {@value #MODEL_ENVIRONMENT} environment variable); nothing is downloaded and no weights are bundled. The directory must contain
 * {@code model.onnx} and {@code tokenizer.json}. ONNX Runtime loads a native library through JNI, so
 * run the JVM with {@code --enable-native-access=ALL-UNNAMED} to avoid a restricted-method warning.
 *
 * <p>Instances are thread-safe; close them to release the native session.
 */
public final class MiniLmEmbedder implements TextEmbedder, AutoCloseable {
    /** System property naming the model directory, read by {@link #configuredModelDirectory()}. */
    public static final String MODEL_PROPERTY = "literarynlp.onnx.model";

    private static final String OUTPUT = "last_hidden_state";

    /**
     * Runtime options.
     *
     * @param intraOpThreads ONNX Runtime intra-op threads; 0 lets the runtime choose
     * @param batchSize      texts per inference call
     */
    public record Options(int intraOpThreads, int batchSize) {
        /** Range checks. */
        public Options {
            if (intraOpThreads < 0 || batchSize < 1) {
                throw new IllegalArgumentException("intraOpThreads >= 0 and batchSize >= 1 required");
            }
        }

        /** Runtime-chosen threads, batches of 32. */
        public static Options defaults() {
            return new Options(0, 32);
        }
    }

    /**
     * How long loading took, measured separately for each stage.
     *
     * @param modelDirectory     the directory loaded
     * @param modelId            model name from {@code config.json}, or the directory name
     * @param tokenizer          reading and indexing {@code tokenizer.json}
     * @param runtime            obtaining the ONNX Runtime environment (loads the native library the
     *                           first time in a JVM)
     * @param session            creating the inference session (reads and optimises the graph)
     * @param onnxRuntimeVersion native runtime version
     * @param platform           operating system and architecture
     */
    public record LoadReport(Path modelDirectory, String modelId, Duration tokenizer, Duration runtime,
                             Duration session, String onnxRuntimeVersion, String platform) {
        /** Total load time. */
        public Duration total() {
            return tokenizer.plus(runtime).plus(session);
        }
    }

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final WordPieceTokenizer tokenizer;
    private final boolean feedAttentionMask;
    private final boolean feedTypeIds;
    private final int dimension;
    private final Options options;
    private final LoadReport loadReport;
    private volatile boolean closed;

    private MiniLmEmbedder(OrtEnvironment environment, OrtSession session, WordPieceTokenizer tokenizer,
                           int dimension, Options options, LoadReport loadReport) {
        this.environment = environment;
        this.session = session;
        this.tokenizer = tokenizer;
        this.dimension = dimension;
        this.options = options;
        this.loadReport = loadReport;
        Set<String> inputs = session.getInputNames();
        this.feedAttentionMask = inputs.contains("attention_mask");
        this.feedTypeIds = inputs.contains("token_type_ids");
    }

    /** Environment variable naming the model directory when the system property is unset. */
    public static final String MODEL_ENVIRONMENT = "LITERARYNLP_ONNX_MODEL_DIR";

    /**
     * The model directory named by the {@value #MODEL_PROPERTY} system property or, when that is unset,
     * the {@value #MODEL_ENVIRONMENT} environment variable.
     */
    public static Optional<Path> configuredModelDirectory() {
        String value = System.getProperty(MODEL_PROPERTY);
        if (value == null || value.isBlank()) {
            value = System.getenv(MODEL_ENVIRONMENT);
        }
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(Path.of(value));
    }

    /**
     * Opens the model named by the {@value #MODEL_PROPERTY} system property.
     *
     * @throws IOException if the property is unset or the model cannot be read
     */
    public static MiniLmEmbedder openConfigured() throws IOException {
        Path dir = configuredModelDirectory().orElseThrow(() -> new IOException(
                "set -D" + MODEL_PROPERTY + "=<directory with model.onnx and tokenizer.json>"));
        return open(dir, Options.defaults());
    }

    /** Opens a model directory with default options. */
    public static MiniLmEmbedder open(Path modelDirectory) throws IOException {
        return open(modelDirectory, Options.defaults());
    }

    /**
     * Opens a model directory.
     *
     * @param modelDirectory directory with {@code model.onnx} and {@code tokenizer.json}
     * @param options        runtime options
     * @return an open embedder
     * @throws NoSuchFileException if a required file is missing
     * @throws IOException         if the tokenizer cannot be read
     * @throws EmbeddingException  if ONNX Runtime cannot load the model
     */
    public static MiniLmEmbedder open(Path modelDirectory, Options options) throws IOException {
        Objects.requireNonNull(modelDirectory, "modelDirectory");
        Objects.requireNonNull(options, "options");
        Path model = modelDirectory.resolve("model.onnx");
        Path tokenizerJson = modelDirectory.resolve("tokenizer.json");
        for (Path required : List.of(model, tokenizerJson)) {
            if (!Files.isRegularFile(required)) {
                throw new NoSuchFileException(required.toString(), null, "the model directory has no " + required.getFileName());
            }
        }
        long t0 = System.nanoTime();
        WordPieceTokenizer tokenizer = WordPieceTokenizer.fromTokenizerJson(tokenizerJson);
        long t1 = System.nanoTime();
        OrtEnvironment environment;
        try {
            environment = OrtEnvironment.getEnvironment();
        } catch (RuntimeException | LinkageError e) {
            throw new EmbeddingException("ONNX Runtime could not start on " + platform(), e);
        }
        long t2 = System.nanoTime();
        OrtSession session;
        try (OrtSession.SessionOptions sessionOptions = new OrtSession.SessionOptions()) {
            if (options.intraOpThreads() > 0) {
                sessionOptions.setIntraOpNumThreads(options.intraOpThreads());
            }
            session = environment.createSession(model.toString(), sessionOptions);
        } catch (OrtException e) {
            throw new EmbeddingException("ONNX Runtime could not load " + model.getFileName(), e);
        }
        long t3 = System.nanoTime();
        try {
            if (!session.getInputNames().contains("input_ids")) {
                throw new IOException("model.onnx has no input_ids input; inputs are " + session.getInputNames());
            }
            NodeInfo output = session.getOutputInfo().get(OUTPUT);
            if (output == null || !(output.getInfo() instanceof TensorInfo info) || info.getShape().length != 3
                    || info.getShape()[2] <= 0) {
                throw new IOException("model.onnx has no [batch, sequence, hidden] " + OUTPUT + " output");
            }
            int dimension = Math.toIntExact(info.getShape()[2]);
            LoadReport report = new LoadReport(modelDirectory, modelId(modelDirectory), Duration.ofNanos(t1 - t0),
                    Duration.ofNanos(t2 - t1), Duration.ofNanos(t3 - t2), environment.getVersion(), platform());
            return new MiniLmEmbedder(environment, session, tokenizer, dimension, options, report);
        } catch (IOException | RuntimeException e) {
            closeQuietly(session);
            throw e;
        } catch (OrtException e) {
            closeQuietly(session);
            throw new EmbeddingException("ONNX Runtime could not describe " + model.getFileName(), e);
        }
    }

    /** Load timings and versions. */
    public LoadReport loadReport() {
        return loadReport;
    }

    /** The tokenizer the model was trained with. */
    public WordPieceTokenizer tokenizer() {
        return tokenizer;
    }

    /** Runtime options in use. */
    public Options options() {
        return options;
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public String modelId() {
        return loadReport.modelId();
    }

    @Override
    public boolean truncates(String text) {
        return tokenizer.encode(text).truncated();
    }

    @Override
    public float[] embed(String text) {
        return embedEncodings(List.of(tokenizer.encode(text))).getFirst();
    }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        List<Encoding> encodings = new ArrayList<>(texts.size());
        for (String text : texts) {
            encodings.add(tokenizer.encode(text));
        }
        return embedEncodings(encodings);
    }

    /**
     * Embeds already-encoded texts, batching texts of similar length together.
     *
     * @param encodings encodings from {@link #tokenizer()}
     * @return one unit vector per encoding, in order
     */
    public List<float[]> embedEncodings(List<Encoding> encodings) {
        if (closed) {
            throw new IllegalStateException("embedder is closed");
        }
        int n = encodings.size();
        float[][] out = new float[n][];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> {
            int c = Integer.compare(encodings.get(b).size(), encodings.get(a).size());
            return c != 0 ? c : Integer.compare(a, b);
        });
        for (int from = 0; from < n; from += options.batchSize()) {
            int to = Math.min(n, from + options.batchSize());
            runBatch(encodings, Arrays.copyOfRange(order, from, to), out);
        }
        return Collections.unmodifiableList(Arrays.asList(out));
    }

    private void runBatch(List<Encoding> encodings, Integer[] rows, float[][] out) {
        int width = 0;
        for (int r : rows) {
            width = Math.max(width, encodings.get(r).size());
        }
        int count = rows.length;
        long[] ids = new long[count * width];
        long[] mask = new long[count * width];
        long[] types = new long[count * width];
        Arrays.fill(ids, tokenizer.padId());
        for (int k = 0; k < count; k++) {
            Encoding e = encodings.get(rows[k]);
            for (int t = 0; t < e.size(); t++) {
                ids[k * width + t] = e.subwords().get(t).id();
                mask[k * width + t] = 1L;
            }
        }
        long[] shape = {count, width};
        Map<String, OnnxTensor> feeds = new HashMap<>();
        try {
            feeds.put("input_ids", OnnxTensor.createTensor(environment, LongBuffer.wrap(ids), shape));
            if (feedAttentionMask) {
                feeds.put("attention_mask", OnnxTensor.createTensor(environment, LongBuffer.wrap(mask), shape));
            }
            if (feedTypeIds) {
                feeds.put("token_type_ids", OnnxTensor.createTensor(environment, LongBuffer.wrap(types), shape));
            }
            try (OrtSession.Result result = session.run(feeds, Set.of(OUTPUT))) {
                OnnxValue value = result.get(OUTPUT).orElseThrow();
                FloatBuffer hidden = ((OnnxTensor) value).getFloatBuffer();
                for (int k = 0; k < count; k++) {
                    out[rows[k]] = pool(hidden, k, width, mask);
                }
            }
        } catch (OrtException e) {
            throw new EmbeddingException("ONNX Runtime inference failed", e);
        } finally {
            for (OnnxTensor tensor : feeds.values()) {
                tensor.close();
            }
        }
    }

    private float[] pool(FloatBuffer hidden, int row, int width, long[] mask) {
        double[] sum = new double[dimension];
        double tokens = 0;
        for (int t = 0; t < width; t++) {
            if (mask[row * width + t] == 0) {
                continue;
            }
            tokens++;
            int base = (row * width + t) * dimension;
            for (int d = 0; d < dimension; d++) {
                sum[d] += hidden.get(base + d);
            }
        }
        double divisor = Math.max(tokens, 1e-9);
        double norm = 0;
        for (int d = 0; d < dimension; d++) {
            sum[d] /= divisor;
            norm += sum[d] * sum[d];
        }
        norm = Math.max(Math.sqrt(norm), 1e-12);
        float[] v = new float[dimension];
        for (int d = 0; d < dimension; d++) {
            v[d] = (float) (sum[d] / norm);
        }
        return v;
    }

    /** Releases the native session. Idempotent. */
    @Override
    public void close() {
        if (!closed) {
            closed = true;
            closeQuietly(session);
        }
    }

    private static void closeQuietly(OrtSession session) {
        try {
            session.close();
        } catch (OrtException e) {
            // Nothing useful to do while closing.
        }
    }

    private static String modelId(Path dir) {
        Path config = dir.resolve("config.json");
        try {
            if (Files.isRegularFile(config)) {
                String name = Json.str(Json.parseObject(BookJson.readStrictUtf8(config)), "_name_or_path", null);
                if (name != null && !name.isBlank()) {
                    return name;
                }
            }
        } catch (IOException | RuntimeException e) {
            // Fall back to the directory name.
        }
        Path name = dir.toAbsolutePath().normalize().getFileName();
        return name == null ? "onnx-model" : name.toString();
    }

    private static String platform() {
        return System.getProperty("os.name") + " " + System.getProperty("os.arch");
    }
}
