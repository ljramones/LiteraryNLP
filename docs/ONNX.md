# literarynlp-onnx: the optional learned component

`literarynlp-onnx` adds one learned component to LiteraryNLP. A sentence-embedding model,
all-MiniLM-L6-v2, runs on ONNX Runtime and powers a **passage finder**. Given a book and an
author's paraphrase ("the bit where the ferryman says the plank is loose"), the finder ranks the
book's sentences or paragraphs and returns the top *k* as **candidates**. Each candidate carries
an exact citation and a similarity score, and each one requires confirmation.

The core library does not depend on this module. It builds and works without a model. The
module is a Maven profile (`-Ponnx`). It bundles no weights: you supply the path to a local
model export at runtime.

Contents: [setup](#setup-opt-in) · [model files](#model-files-and-provenance) ·
[tokenizer parity](#tokenizer-parity) · [embedding parity](#embedding-parity-tolerances-and-observed-error) ·
[measurements](#measurements) · [passage finder](#passage-finder-results) ·
[purpose and limits](#what-it-is-for-and-its-limits) · [licences](#licences) ·
[moving WordPiece into BurrToken](#moving-wordpiece-into-burrtoken)

## Setup (opt-in)

### Build and test the module

The parent POM declares the `onnx` profile. ONNX Runtime comes from Maven Central as
`com.microsoft.onnxruntime:onnxruntime:1.32.0`, the newest release as of 2026-11-13. Its jar
contains `ai/onnxruntime/native/osx-aarch64/libonnxruntime.dylib`, along with linux-x64,
linux-aarch64 and win-x64 libraries.

In this repository the core jar is installed in the isolated local repository `.work/m2`, so
build only the module:

```bash
cd ROOT
mvn -q -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository \
    -Ponnx -pl literarynlp-onnx test
```

In an ordinary checkout, `mvn -Ponnx install` builds the core and this module together.

Tests that need the model look in `-Dliterarynlp.onnx.model=<dir>` first, then in the directory named by
the `LITERARYNLP_ONNX_MODEL_DIR` environment variable, and last in the conventional place where the Chroma
library caches this export, `$HOME/.cache/chroma/onnx_models/all-MiniLM-L6-v2/onnx`. If none holds `model.onnx`,
`tokenizer.json` and `vocab.txt`, those tests are skipped through JUnit assumptions. Classes that
open the model in `@BeforeAll` are skipped as a whole. With the model absent, the run reports 16
tests, 8 of them skipped, and the build succeeds.

### Use from code

```java
Book book = BookJson.read(Path.of("fixtures/dev/lantern-ferry.book.json"));
// java --enable-native-access=ALL-UNNAMED -Dliterarynlp.onnx.model=$HOME/.cache/chroma/onnx_models/all-MiniLM-L6-v2/onnx ...
try (MiniLmEmbedder embedder = MiniLmEmbedder.openConfigured()) {
    PassageFinder.Index index = new PassageFinder(embedder).index(book, PassageFinder.Unit.SENTENCE);
    for (PassageCandidate c : index.find("the ferryman warns her about a loose board", 5)) {
        System.out.println(c.rank() + " " + c.score() + " " + c.citation().locator() + " " + c.citation().text());
        // c.requiresConfirmation() is always true
    }
}
```

`MiniLmEmbedder.openConfigured()` reads the `literarynlp.onnx.model` system property;
`MiniLmEmbedder.open(Path)` takes the directory directly. No path is hard-coded in main code.

**JVM flags.** ONNX Runtime loads JNI libraries with `System.load`. Run the JVM with
`--enable-native-access=ALL-UNNAMED` to avoid the JDK's restricted-method warning. At startup,
the runtime also extracts its native library (47 MB on macOS arm64) into `java.io.tmpdir`. The
module's surefire configuration points `java.io.tmpdir` at `target/` so tests write nothing to the
system temp directory. ONNX Runtime deletes the extracted files but leaves an empty
`onnxruntime-java*` directory behind.

### Parity tooling (opt-in, regenerates committed reference data)

```bash
LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-onnx-parity.sh   # first time: creates the venv, then generates
scripts/setup-onnx-parity.sh                            # later: regenerate with the existing venv
scripts/setup-onnx-parity.sh --check                    # verify the environment and model only
LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-onnx-parity.sh --lock   # re-resolve the pinned lock
```

- **Download gate.** Nothing is downloaded unless `LITNLP_ALLOW_DOWNLOADS=1` is set. Without
  it, the script refuses with exit code 3 if the venv or the lock is missing. Only Python
  packages are ever downloaded; the script never downloads model weights. It reads the local
  export, or `LITERARYNLP_ONNX_MODEL_DIR` (or the older `LITNLP_ONNX_MODEL_DIR`) if set.
- **Isolation.** The venv lives at `.work/onnx-parity/venv`. `UV_CACHE_DIR`,
  `UV_PYTHON_INSTALL_DIR`, `HF_HOME` and the other caches all point inside `.work/onnx-parity`.
  `UV_PYTHON_DOWNLOADS=never` means an existing interpreter is used: the first of Python 3.14,
  3.13 or 3.12 that uv finds, or `LITNLP_PARITY_PYTHON`. `HF_HUB_OFFLINE=1` is set. Python runs
  with `-I`.
- **Pins.** `scripts/onnx-parity/requirements.in` pins `tokenizers==0.23.3`,
  `onnxruntime==1.32.0` and `numpy==2.5.5`. `scripts/onnx-parity/requirements.lock` is uv's
  universal lock (Python ≥ 3.12) with SHA-256 hashes for every distribution, and it is installed
  with `--require-hashes`. The environment used here was Python 3.14.11 (Homebrew, arm64), with
  the lock's sha256 `e6cd8214…bb7b`. Versions are also written to `.work/onnx-parity/versions.txt`.
- **Why not tokenizers 1.0.0.** In tokenizers 1.0.0 (the newest release), the Python
  `Encoding` exposes only ids, type ids and the attention mask: it has no offsets, pieces or
  word indices. The 0.x line is therefore pinned at its last release, 0.23.3.
- **Outputs.** The script writes two files, both derived data with no weights:
  - `literarynlp-onnx/src/test/resources/parity/minilm-reference.json` (≈ 580 KB): tool
    versions, the model files' hashes, the model's inputs and outputs, and for each of 76 inputs
    the ids, type ids, attention mask, pieces, word indices, special flags, spans in code points
    and in UTF-16, the untruncated length and the pooled embedding (9 significant digits). It also
    holds the exhaustive single-code-point digests and Python's own padded-batch statistics.
  - `literarynlp-onnx/src/main/resources/org/dynamisengine/literarynlp/onnx/bert-char-classes.txt`
    (467 ranges): the character classes the Java tokenizer reads. See below.

  Regenerating with the same pins gives byte-identical files: I ran the script twice and compared
  the outputs. Timings go to stderr, not into the files.

## Model files and provenance

Local export (read only, never copied into the repository or the jar):
`$HOME/.cache/chroma/onnx_models/all-MiniLM-L6-v2/onnx/`

| File | Bytes | SHA-256 |
|---|---:|---|
| `model.onnx` | 90,387,606 | `4f148ba8ae9c2c7fbee4af2b132db8d06c6a6545b47fc83bbb98c3d22b8393e6` |
| `tokenizer.json` | 711,661 | `da0e79933b9ed51798a3ae27893d3c5fa4a201126cef75586296df9b4d2c62a0` |
| `vocab.txt` | 231,508 | `07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3` |
| `config.json` | 650 | `b567c7d5a55b636c95186aaf993f9a8920842b7e05a9e703e68b23cab2c3a670` |
| `tokenizer_config.json` | 518 | `7702051bbc4953b94d47fa1d61b42ed4cbb3c71b501a8dd7183a823f8bea1f20` |
| `special_tokens_map.json` | 125 | `b6d346be366a7d1d48332dbc9fdf3bf8960b5d879522b7799ddba59e76237ee3` |
| `../onnx.tar.gz` (Chroma's download archive) | 83,178,821 | `913d7300ceae3b2dbc2c50d1de4baacab4be7b9380491c27fab7418616a16ec3` |

A test (`modelFilesAreTheOnesTheReferenceWasMadeFrom`) checks the hashes of `tokenizer.json`,
`vocab.txt`, `model.onnx` and `config.json` against the reference.

**Provenance.** The files are a Chroma cache of the sentence-transformers export of
all-MiniLM-L6-v2.

What I could verify locally:

- Every extracted file is byte-identical to its member in `onnx.tar.gz`. I checked this by
  streaming each member through `shasum`, without extracting.
- The archive's SHA-256 is the value Chroma's `ONNXMiniLM_L6_V2` downloader pins. I recalled that
  value from Chroma's source and did not re-check it online.
- `config.json` names `sentence-transformers/all-MiniLM-L6-v2` (`BertModel`: 6 layers, hidden
  size 384, 12 heads, vocabulary of 30,522, `transformers` 4.27.4).
- `tokenizer_config.json` records the Hugging Face hub snapshot
  `7dbbc90392e2f80f3d3c277d6e90027e55de9125` of that repository.
- The ONNX metadata names the producer `pytorch` (graph `torch_jit`).
- The model takes `input_ids`, `attention_mask` and `token_type_ids` (int64,
  `[batch_size, sequence_length]`) and outputs `last_hidden_state` (float, `[batch, seq, 384]`).

What I could not verify locally:

- The export ships no README, model card or LICENSE.
- I could not compare the weights against the upstream PyTorch checkpoint, because that would
  mean downloading weights.

**Tokenizer configuration (verified in the files).** The tokenizer is BERT uncased WordPiece:
`BertNormalizer` (clean_text, handle_chinese_chars and lowercase on; `strip_accents: null`, which
follows lowercase and so is on), `BertPreTokenizer`, and a `WordPiece` model with `[UNK]`, `##`
and at most 100 characters per word. The post-processor is a `TemplateProcessing`
`[CLS] $A [SEP]`. `tokenizer.json` sets truncation to 128 (right, longest-first) and padding to
a fixed 128. `tokenizer_config.json` says `model_max_length: 512`. Two further facts are recalled from
upstream sources and could not be checked locally: the model card says sentence-transformers runs
this model with `max_seq_length = 256` by default, and Chroma's embedding function overrides
truncation to 256. **This module follows `tokenizer.json`: 128.** Inputs of 126 subwords or fewer
embed identically under both settings; longer inputs differ.
`WordPieceTokenizer.withMaxLength(256)` reproduces the 256 behaviour if needed; the model accepts
up to 512 positions.

**Pooling (verified against Python).** The model output is mean-pooled over `last_hidden_state`,
weighted by the attention mask (divisor clamped at 1e-9), then L2-normalised (norm clamped at
1e-12). The model card gives this as the sentence-transformers recipe for this model, and Chroma's
`ONNXMiniLM_L6_V2` applies the same recipe to this export (both recalled from upstream, not
re-checked online). The Python reference computes it with onnxruntime and
numpy (pooling in float64). The Java embedder matches it to 8e-9 (see below). I could not compare
against sentence-transformers itself, because that would require torch and the upstream weights.

## Tokenizer parity

`WordPieceTokenizer` reproduces Hugging Face `tokenizers` exactly for the configuration
`tokenizer.json` declares. It rejects other configurations rather than approximating them: another
normaliser, model or post-processor, normalised or word-bounded added tokens, left truncation, or a
stride. For every token it returns the id, the vocabulary entry, the word index, a special flag and
the **UTF-16 span in the original string**. `[CLS]` and `[SEP]` have no span.

The module keeps three kinds of position distinct:

- **Document offsets** are core `Citation`s.
- **Linguistic tokens** are core `text.Token`s.
- **Model subwords** are `Subword`s.

`Encoding.citeSubword(book, paragraphId, offset, index)` turns a subword span into a verified
`Citation`, widening it to the nearest valid boundary when needed.

| Reference set | Inputs | Subwords | Id parity | Offset, word and special-flag parity |
|---|---:|---:|---:|---:|
| Dev story: every non-empty paragraph | 35 | 914 | 35/35 | 35/35 |
| Hard cases | 41 | 980 | 41/41 | 41/41 |
| **Total** | **76** | **1,894** | **76/76** | **76/76** |
| Every code point U+0000–U+10FFFF except surrogates, encoded as `a<c>b` | 1,112,064 | — | 272/272 block digests | (same digests) |

The exhaustive check hashes the ids, UTF-16 spans and word indices of every `a<c>b` encoding in
blocks of 4,096 code points. Java recomputes the hashes in 0.7 s. All 272 blocks match.

Hard cases (all 41 match). The table gives each case's subword count, including `[CLS]` and
`[SEP]`, and the number of `[UNK]`s:

| Case | Subwords | `[UNK]` | What it covers |
|---|---:|---:|---|
| `curly-quotes` | 21 | 0 | “ ” ‘ ’ and U+2019 as apostrophe |
| `straight-quotes` | 32 | 0 | ASCII quotes and apostrophes, `rock 'n' roll`, `O'Brien's` |
| `em-dash` | 15 | 0 | em dashes with and without spaces |
| `en-dash-hyphen` | 23 | 0 | en dash, hyphens, `--` |
| `ellipsis` | 14 | 0 | U+2026, `...`, `. . .` |
| `zoe-nfc` / `zoe-nfd` | 10 / 10 | 0 | Zoë as U+00EB and as e + U+0308: same ids; the NFD span of `zoe` is [0,3) and stops before the mark |
| `cjk-han` | 15 | 1 | 月見屋: each Han character isolated; 屋 is `[UNK]` |
| `cjk-kana-hangul` | 18 | 0 | kana as `##` pieces; Hangul decomposes to jamo under NFD and several jamo share one syllable's span |
| `cjk-extensions` | 14 | 6 | the reference's Chinese ranges: U+2B820–U+2B91F and Extension G are *not* isolated |
| `emoji-lantern` | 8 | 1 | 🏮 → `[UNK]` spanning the surrogate pair |
| `emoji-attached` | 6 | 2 | `lantern🏮light` → one `[UNK]` for the whole word |
| `emoji-sequences` | 7 | 5 | ZWJ family, skin tone, flag, keycap, ❤️ (its span excludes the stripped VS16) |
| `emoji-new` | 5 | 1 | 🫠 (Unicode 14) |
| `accented-names` | 40 | 0 | Renée, Façade, Bjørn (ø has no decomposition), Ångström, Dvořák, Łukasz, Đorđe, İstanbul, ŒUVRE, straße |
| `combining-reorder` | 6 | 1 | stacked marks are stripped; enclosing mark U+20DD is kept (`[UNK]`) |
| `greek-sigma` | 16 | 0 | `ΟΔΥΣΣΕΥΣ` → … `##σ`: lowercasing is per character, so a final Σ becomes σ, not ς |
| `turkish-i` | 11 | 0 | İ → i (NFD strips the dot), ı is kept |
| `fullwidth-ligature` | 7 | 1 | fullwidth letters are not folded (NFD, not NFKD); ﬁ and ﬂ are vocabulary entries |
| `rtl` | 11 | 0 | Hebrew and Arabic points stripped (Mn) |
| `indic-thai` | 12 | 1 | Devanagari Mn stripped, Mc kept; Thai word → `[UNK]` |
| `symbols` | 45 | 0 | ASCII symbols that are not Unicode punctuation ($ + < = > ^ ~, the backtick and the vertical bar) are isolated; £ € © ° stay inside words (`£3` is one entry) |
| `numbers-dates` | 33 | 0 | `11:30 p.m.`, `Mr.`, `1,250.75` |
| `special-token-text` | 18 | 0 | literal `[MASK]`, `[CLS]`, `[SEP]` in text become their ids, with spans; `[unk]` does not |
| `controls` | 22 | 0 | BEL, soft hyphen, ZWSP, BOM, NUL, U+FFFD and VT removed (`soft` + U+00AD + `hyphen` → `soft ##hy ##ph ##en`) |
| `private-unassigned` | 5 | 1 | private use removed; unassigned U+0378 kept (the word becomes `[UNK]`) |
| `whitespace-runs` | 12 | 0 | NBSP, U+3000, U+2028/9 and U+2003 split; NEL (U+0085) is a control, removed, so `i` + NEL + `j` stays one word (`i ##j`) |
| `crlf` | 16 | 0 | CRLF is whitespace |
| `empty`, `space`, `whitespace-only`, `format-only` | 2 each | 0 | `[CLS] [SEP]` only |
| `punct-only` | 7 | 0 | `…!?“”` |
| `word-100` / `word-101` | 52 / 4 | 0 / 1 | the 100-character limit is inclusive |
| `word-100-accented` | 28 | 1 | the limit counts normalised characters: 50 × (e + U+0301) is 50 characters |
| `unk-word` | 7 | 2 | one unknown character makes the whole word `[UNK]` |
| `long-wordpieces` | 38 | 0 | `anti ##dis ##est ##ab ##lish ##ment ##arian ##ism`, … |
| `long-128` | 128 (of 186) | 0 | truncated to 126 + `[CLS]` + `[SEP]` |
| `long-boundary` / `-plus` | 128 / 128 (of 129) | 0 | 126 content subwords fit; 127 truncate |

**Unicode tables.** The reference classifies characters with its own tables. In
`tokenizers` 0.23.3 these date from around Unicode 8.0, while JDK 25 uses Unicode 16. Probing
every code point showed 606 later-assigned code points (446 Mn, 129 Po, 20 Cf, 11 Ps, Pe or Pd)
that the reference treats as ordinary letters. Four code points also changed category since
Unicode 8.0 (U+166D, U+1734, U+111C9, U+1171E). Unassigned code points are kept, not removed.

The Java tokenizer therefore reads the captured table `bert-char-classes.txt` for four classes:
removed by clean_text, removed as a non-spacing mark, punctuation, and whitespace (informational).
It does not use `Character.getType`, so these decisions do not depend on the JDK's Unicode version.
Whitespace is the stable Unicode `White_Space` property (Rust `char::is_whitespace`). NFD and
lowercasing use the JDK (`Normalizer`, `Character.toLowerCase`, with U+0130 special-cased); the
exhaustive test guards both.

There is one theoretical divergence. Canonical reordering is applied within each source character,
not across characters. That can matter only for two or more stacked combining marks that survive
accent stripping, i.e. are not Mn, and arrive out of canonical order. A lone surrogate, which the
reference cannot receive, is removed like a control character.

## Embedding parity: tolerances and observed error

Both sides run ONNX Runtime 1.32.0 on the CPU, with the default session options and the same
graph.

| Comparison (76 reference inputs unless noted) | Worst max \|Δ\| per component | Worst cosine | Tolerance |
|---|---|---|---|
| Java, one text at a time, vs Python single | **7.9e-9** (`hard:whitespace-runs`) | 1 − 8e-16 | max \|Δ\| ≤ 1e-5 and cosine ≥ 1 − 1e-6 |
| Java batched (batch 32, padded) vs Python single | **1.9e-7** (`hard:emoji-sequences`) | 1 − 6.8e-13 | same |
| Python padded batch vs Python single (reference self-check) | 1.9e-7 | 1 − 7e-13 | — |
| Java batch sizes 1, 7, 32, 256 vs Java single (63 dev sentences) | 1.6e-7 | — | ≤ 1e-6 |
| Java repeated runs, and a second session | 0 (bitwise identical) | 1 | bitwise |

**Why these tolerances.** A component of a unit 384-vector is about 0.05, and float32 resolves it
to about 4e-9. Single-text Java and Python agree at that level (7.9e-9 includes the reference's
nine-digit rounding), so the hidden states are effectively identical. Padding changes the matrix
shapes the kernels see, and Python itself moves components by 1.9e-7 between padded and unpadded
runs. Java's batched error matches that exactly.

A bound of 1e-5 leaves a 50× margin over that noise floor. The margin is there for other CPUs and
kernel paths, such as x86 AVX2/AVX-512 or different thread counts. Any real defect (a wrong token,
mask, pooling or normalisation) moves components by 1e-3 or more and cosine by far more than 1e-6.
Batch-versus-single inside Java gets a tighter 1e-6, since the kernels are the same.

## Measurements

Hardware and software: Apple M4 Max (16 cores: 12 performance, 4 efficiency), 128 GB, macOS 27.0.1
arm64; Temurin JDK 25.0.4+7; ONNX Runtime 1.32.0 (CPU execution provider, default threads unless
stated). The workload is the dev story's 63 sentences, averaging 15.4 subwords. Figures come from
four runs: two as the first load in a fresh surefire JVM (`OnnxMeasurementsTest`, written to
`literarynlp-onnx/target/onnx-reports/measurements.json`) and two standalone runs under
`/usr/bin/time -l`. "Cold" means cold for the JVM; the OS file cache already held the model.

| Measure | Result (range over 4 runs) |
|---|---|
| Model load, total | **0.66–0.74 s** |
| · read and index `tokenizer.json` | 39–53 ms |
| · ONNX Runtime init (extract and `dlopen` the 47 MB native library, first time per JVM) | 565–657 ms |
| · create the session (read and optimise the 90 MB graph) | 34–53 ms |
| First inference (one sentence) | 3.7–6.5 ms |
| Warm latency, one sentence per call (315 calls) | median **0.81–0.95 ms**, p90 0.99–1.35 ms |
| Batch throughput, batch 32, default threads | **1,830–2,440 sentences/s** (median of 10 passes) |
| Batch throughput, batch 32, 1 intra-op thread | 800–883 sentences/s |
| Tokenizer alone | 0.67–0.73 M sentences/s (10.4–11.2 M subwords/s) |
| Java heap after GC | 5–6 MiB |
| Peak RSS before the model loads (JVM, fixtures, segmenter) | 68 MiB standalone (102 MiB in surefire) |
| Peak RSS with one session, after warm-up and batch runs | **353–378 MiB**, so the runtime and model add about 275–285 MiB |
| Peak RSS with a second session open (the one-thread run) | 581–623 MiB; `/usr/bin/time -l` reported 609–624 MB maximum resident set |

Python's onnxruntime created the same session in 27–30 ms, inside an already-initialised process.
Almost all of Java's load time is the one-off native-library extraction. ONNX Runtime's
`onnxruntime.native.path` property, which points at pre-extracted libraries, should avoid the
extraction; I did not measure that. Batch throughput varied by about ±15 % from run to run on
this machine.

To reproduce the standalone figures, use `java --enable-native-access=ALL-UNNAMED -cp <test
classpath> org.dynamisengine.literarynlp.onnx.OnnxBenchmark [modelDir]`. The classpath comes from
`dependency:build-classpath`.

## Passage finder results

Index: 63 sentences or 35 paragraphs of the dev story. I wrote the paraphrases before seeing any
result, the way an author describes a scene from memory. For each probe the test records the rank
of the target in the full ranking and reports every miss.

**Set 1: 14 paraphrases.** These share some names or nouns with their targets ("ledger",
"1801", "stable yard").

| Unit | Top-1 | Top-3 | Top-5 |
|---|---:|---:|---:|
| Sentence | **14/14** | 14/14 | 14/14 |
| Paragraph | 12/14 | 13/14 | 14/14 |

Two probes missed rank 1 at paragraph level. "Edith says her brother Tomas died in the river last
winter" ranked `ch1.p8` 5th: that paragraph is long and covers several topics, so the sentence
that answers the probe is diluted. At sentence level it ranks 1st (score 0.572). The other was
`ch1.p11`, at rank 2. Target scores at sentence level ranged from 0.37 to 0.72.

**Set 2: 10 low-overlap paraphrases.** I wrote these after set 1 scored 14/14. They have almost no
content word in common with the target ("someone thought dead turns out to be alive" for "He was
Tomas Hale, and he had not drowned.").

| Unit | Top-1 | Top-3 | Top-5 |
|---|---:|---:|---:|
| Sentence | **10/10** | 10/10 | 10/10 |
| Paragraph | 7/10 | 9/10 | 10/10 |

Target scores were 0.28–0.59: lower, but each target still ranked first.

**With distractors.** I appended the confirmation story's text (`c1`–`c4`: 57 more sentences and
30 more paragraphs, for 120 sentences and 65 paragraphs in all; its labels were never read) to the
index and reran both sets.

- Set 1 is unchanged at sentence level (14/14 top-1). At paragraph level it gets 11 top-1 and 13
  top-3.
- Set 2 drops to **7/10 top-1**, with 10/10 still in the top 3. All three misses rank 2nd behind a
  sentence from the other story:
  - "a warning about a damaged step on the boat": 0.313 for the target, 0.336 for a boarding-house
    sign (`c1.p2`).
  - "the man who runs the lodging serves her a hot meal": 0.395 for the target, 0.435 for a cold
    kitchen stove (`c2.p2`).
  - "someone thought dead turns out to be alive": 0.278 for the target, 0.484 for a line of
    dialogue that contains the word "dead" (`c2.p3`). This shows surface attraction overriding
    meaning.

**Repeated wording.** "The river keeps what it takes" appears in `ch1.p8` and in `ch4.p3`. Both
come back as the top two candidates (0.730 and 0.722), and the finder does not choose between
them. With a model-free embedder, identical sentences receive identical scores and are returned in
reading order (`ModelAbsentTest`).

The thresholds in `PassageFinderTest` are regression guards set slightly below these first-run
results to absorb cross-platform float drift between close scores. They are not targets.

## What it is for, and its limits

**What it is for.** The finder turns an author's vague memory ("where does Edith say she'll meet
her at the mill?") into a short reading list of exact, verifiable passages. Every
`PassageCandidate` has an exact `Citation` that `Citations.verify` accepts. Its
`requiresConfirmation()` is always `true`, and its JSON says `"status": "candidate"`. Nothing in
this module confirms a citation.

That keeps the core rule intact: never guess repeated wording. Exact wording should be resolved
with the core `QuoteLocator`, which reports ambiguity rather than picking.

**Limits.**

- **Similarity is not meaning.** Negation and roles blur: "he had not drowned" sits close to "he
  drowned", and in the distractor run a sentence containing "dead" outranked the real answer.
  Scores are cosines, not probabilities. There is no threshold: rank 1 in a small book can score
  0.28.
- **Scale.** These results come from an invented 63-sentence story (120 sentences with
  distractors). A novel has thousands of sentences, so expect more near-misses. Treat the top 5
  as a reading list, not an answer.
- **128 subwords (about 90–100 English words).** Longer passages are truncated and flagged
  `truncated`, and only their beginning is compared. Prefer the `SENTENCE` unit. Paragraph ranking
  dilutes multi-topic paragraphs (see `ch1.p8` above).
- **Uncased, accent-stripped, English-centric vocabulary.** Zoë and Zoe are the same to the model.
  Emoji, most CJK and many scripts become `[UNK]`. Invented names split into arbitrary pieces.
- **Model behaviour comes from its training data.** Training details are on the sentence-transformers
  model card; I did not verify them locally. The model can reflect that data's biases and gaps.
- **Cost.** About 0.6 s of native start-up per JVM and about 280 MiB of resident memory per
  session. The tokenizer and the finder logic are pure Java.
- **Platforms.** The ONNX Runtime jar carries native libraries for macOS arm64, Linux x64 and
  arm64, and Windows x64. Only macOS arm64 was exercised here.

## Licences

- **ONNX Runtime Java 1.32.0: MIT.** The POM inside the jar declares `MIT License`. The jar ships
  no LICENSE or ThirdPartyNotices file, so check upstream's ThirdPartyNotices before
  redistributing the native libraries.
- **all-MiniLM-L6-v2 weights: Apache-2.0, per the sentence-transformers model card.** I could not
  verify this locally, because the Chroma export contains no model card or licence file.
  LiteraryNLP does not redistribute the weights; users supply their own copy.
- **Parity tooling (developer-only, never distributed).** tokenizers 0.23.3 is Apache-2.0, per its
  PyPI classifier. onnxruntime 1.32.0 is MIT. numpy 2.5.5 is BSD-3-Clause, with 0BSD, MIT, Zlib
  and CC0-1.0 parts. I read all three from the installed `dist-info` metadata.
- **This module: Apache-2.0**, as for LiteraryNLP. The committed reference JSON and the character
  table are derived measurements, not model weights.

## Moving WordPiece into BurrToken

BurrToken (the BurrToken repository, package `org.dynamisengine.burr`) currently implements one
profile, Llama 3.1 byte-level BPE. Its shape is `TokenizerDefinition` → `Tokenizer.prepare` →
`int[] encode(String, EncodeOptions)`, with pinned character classes in `Llama3CharacterClasses`.
Moving WordPiece there would take the following. BurrToken has not been modified.

1. **A second profile.** Add a `bert-wordpiece` definition schema (for example
   `burr.bert-wordpiece.v1`) that carries the vocabulary, the normaliser flags, the `##` prefix,
   the character limit, the added tokens, the `[CLS]`/`[SEP]` template and the maximum length. It
   would include a definition digest, as the Llama profile has. Loading a `tokenizer.json` would
   need BurrToken's own reader, because this module uses LiteraryNLP core's `Json`, which BurrToken
   must not depend on.
2. **Pinned classes.** Ship the four-class table as a `BertCharacterClasses` transition array
   built the way `Llama3CharacterClasses` is, generated from tokenizers 0.23.3 by
   `scripts/onnx-parity/make_reference.py`. Record its provenance and regeneration in BurrToken's
   qualification docs.
3. **An offsets API.** BurrToken's `encode` returns ids only. WordPiece needs
   `encodeWithSpans(String)` returning ids, UTF-16 spans, word indices and special flags, ideally
   in primitive arrays to fit BurrToken's zero-allocation style. The `Encoding`/`Subword` records,
   `citeSubword` and everything about `Citation`s should stay in LiteraryNLP: document offsets are
   LiteraryNLP's concept, not a tokenizer's.
4. **Qualification.** Port the 76-input reference and the exhaustive 272-block digests into
   BurrToken's evidence. Keep the policy that unsupported configurations are rejected, not
   approximated. Add a benchmark next to the Llama one; the current Java tokenizer manages about
   10 M subwords/s on M4 Max with a straightforward implementation.
5. **Release and adoption.** This needs a minor version, after the staged 1.1.0 RC. Then
   `literarynlp-onnx` would depend on that BurrToken version and keep `MiniLmEmbedder`,
   `PassageFinder` and the citation glue.

**Status for LiteraryNLP 0.1.0:** WordPiece stays in `literarynlp-onnx`, and the BurrToken repository
is untouched. This proposal waits until BurrToken 1.1.0 has been independently released and
reviewed.
