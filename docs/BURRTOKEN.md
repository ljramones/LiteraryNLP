# BurrToken adapter (`literarynlp-burrtoken`)

Optional module. It gives LiteraryNLP exact language-model token counts and token-budgeted evidence packets through
BurrToken 1.1.0, for the tokenizer families where BurrToken reproduced reference token ids exactly. For every other
family it says "native tokenizer required" and refuses. It never estimates a count from words or characters.

Status, 22 December 2026: built and tested against the staged BurrToken 1.1.0 release candidate, which is still under
review and not yet published. LiteraryNLP 0.1.0 leaves the BurrToken repository untouched.

## Coordinates and hashes

`org.dynamisengine:burrtoken:1.1.0`, Apache License 2.0, from the staged release candidate in the BurrToken
repository's `.release-staging/BurrToken-1.1.0-RC-review/artifacts/` folder (read only). Source commit
`97ad88060f52a8bc8aa372f02814240481c89837` (from `stage.json` and the jar manifest's `Burr-Source-Revision`).

| File | SHA-256 | Checked against |
| --- | --- | --- |
| `burrtoken-1.1.0.jar` | `faa195cc845f508961c0aeaf57d2b5209e4f1fda65dc4ae8ebce2818f0825692` | `SHA256SUMS`, `stage.json`, and byte-identical to the copy inside the zip |
| `burrtoken-1.1.0-conformance.jar` | `4114b1fd61af7599e47aeab66417a9fab3b5ceb456d05825276e941b24cfd443` | `SHA256SUMS`, `stage.json`, and byte-identical to the copy inside the zip |
| `burrtoken-1.1.0-maven.zip` | `7fb8d8a9aae92e5960237472b07566cd8119bfa285baf3994e5ad27737bf1f5b` | `SHA256SUMS`, `stage.json` |
| `burrtoken-1.1.0.pom` (inside the zip) | `3d6c798bca6d0e48cf99e554d2179932a2aee2d797ffd3720ce1d54db8236eb7` | names `org.dynamisengine:burrtoken:1.1.0`, Apache-2.0, no runtime dependencies |

The runtime jar needs only `java.base`; `jdk.incubator.vector` is optional (`stage.json`, `META-INF/jpms.args`).

## Setup and build

```sh
scripts/setup-burrtoken.sh      # verify hashes, unpack, install into .work/burrtoken-repo and .work/m2; offline, idempotent
mvn -q -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository -Pburrtoken -pl literarynlp-burrtoken test
```

The script takes the staging folder as its first argument or `$BURRTOKEN_STAGING`; there is no default. It refuses to overwrite a
different file already installed. After one online build has cached the Maven plugins, add `-o`: the tests need no
network. The module's POM also lists `.work/burrtoken-repo` as a `file://` repository, as the parent POM's profile
comment describes.

Tests read three kinds of local file in place. Each is named by a system property or, when that is unset, an
environment variable; there are no built-in defaults. A test whose file is not configured or absent is skipped with
a message (all of them ran for the release verification):

| System property | Environment variable | What |
| --- | --- | --- |
| `burrtoken.vocab.dir` | `LITERARYNLP_BURRTOKEN_VOCAB_DIR` | llama.cpp b12977's `models` folder: vocabulary-only test models `ggml-vocab-*.gguf` with their `.inp`/`.out` reference pairs |
| `burrtoken.llama32.gguf` | `LITERARYNLP_BURRTOKEN_LLAMA32_GGUF` | a Llama 3.2 model file (Llama-3.2-1B-Instruct-Q4_K_M.gguf was used); only its tokenizer metadata is read |
| `burrtoken.oracle` | `LITERARYNLP_BURRTOKEN_ORACLE` | a vocabulary-only tokenizer oracle built against llama.cpp b12977 (the one used is ExpressoInference's `src/test/tokenizer/oracle.cpp`) |

```sh
mvn -o -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository -Pburrtoken -pl literarynlp-burrtoken test \
    -Dburrtoken.vocab.dir=<llama.cpp>/models -Dburrtoken.llama32.gguf=<file.gguf> -Dburrtoken.oracle=<oracle>
```

Surefire runs twice: every test on BurrToken's scalar path, then `ParityTest` again with
`--add-modules jdk.incubator.vector` (execution `vector-path`).

## BurrToken API used

Every signature was checked with `javap -public` against the staged jar and read in a source checkout of the
release-candidate commit (read only).

- `new TokenizerDefinition(String model, String preTokenizer, Map<String,Boolean> flags, String[] vocabulary, int[] tokenTypes, String[] merges, int bos, int eos)`
- `Tokenizer.prepare(TokenizerDefinition)`, `Tokenizer.prepare(TokenizerDefinition, String expectedDefinitionId)`
- `Tokenizer.encode(String, EncodeOptions)`, `tokenBytes(int, boolean)`, `decode(int[], boolean)`, `definitionId()`,
  `encoderPath()`, `bosTokenId()`, `eosTokenId()`
- `new EncodeOptions(boolean addBos, boolean parseSpecial, boolean skipMissingBytes)` and `EncodeOptions.RAW`
- `TokenizerFailure.code()`, `unit()`, `position()` on BurrToken's exceptions

Present but not used: `encodeUtf8` (1.1.0's addition), `newEncoder`, `WordTable`, `StreamDecoder`.

Corrections to what was believed beforehand:

- `EncodeOptions.RAW` is `(addBos = true, parseSpecial = false, skipMissingBytes = false)`. "Raw" refers to special
  tokens, not to BOS: `RAW` prepends BOS. Counting therefore uses `new EncodeOptions(false, false, false)`, the
  options of llama.cpp's test (`add_special = false, parse_special = false`), and parity was checked under exactly
  those options.
- BurrToken exposes no per-token offsets. `tokenBytes(id, false)` gives each token's raw bytes; laid end to end they
  reproduce the input's UTF-8 exactly, which this module uses to derive offsets (below). `TokenizerFailure` positions
  (`UTF16_INDEX`, `UTF8_INDEX`) exist for errors only.
- Families: `gpt2` with `llama-bpe` (a separate, qualified profile that requires the Llama 3.1/3.2 vocabulary of
  exactly 128,256 tokens), and `gpt2` with `gpt-2`, `smollm`, `qwen2` or `gpt-4o`. Any other model or pre-tokenizer is
  refused with `UNSUPPORTED_RULE` when the definition is built. There is no WordPiece, SentencePiece or Unigram.

## What the module provides

Package `org.dynamisengine.literarynlp.burrtoken`:

| Type | Role |
| --- | --- |
| `GgufTokenizerReader`, `GgufTokenizerData`, `GgufFormatException` | Reads a GGUF v2/v3 header and the `tokenizer.ggml.*` keys (model, pre, tokens, token_type, merges, bos/eos, every boolean setting) plus `general.architecture`/`general.name`; skips all other values and all tensor data without loading them. Strict: lengths checked against the file size before allocation, strict UTF-8, duplicate keys and unknown types refused |
| `BurrTokenDefinitions` | GGUF metadata to `TokenizerDefinition`, passing every boolean `tokenizer.ggml.*` setting so BurrToken refuses unsupported ones rather than ignoring them |
| `ModelTokenCounter` | `Result count(String)`: `Count(tokens, tokenizerId)` or `Unavailable(reason)`; `ModelTokenCounter.unavailable(reason)` |
| `BurrTokenCounter` | `open(Path gguf)`, `open(Path gguf, String pinnedTokenizerId)`, `openOrUnavailable(Path gguf)`; `count`, `subwords`, `family`, `encoderPath`, `localParity` |
| `TokenizerFamilies` | The evidence table: `EXACT_PARITY` or `NATIVE_TOKENIZER_REQUIRED`, with the reason |
| `ModelSubword`, `ModelSubwords` | Model tokens located in UTF-8 bytes and UTF-16 code units |
| `EvidencePackets`, `EvidencePacket` | Ranked `Evidence` fitted to a token budget, whole items only |
| `LlamaCppReference`, `ReferenceCase`, `ParityCheck`, `ParityReport`, `TokenizerRefusedException` | Reference pairs, exact comparison and refusals |

```java
ModelTokenCounter counter = BurrTokenCounter.openOrUnavailable(Path.of("model.gguf"));
EvidencePacket packet = EvidencePackets.build(rankedEvidence, counter, 1_500);
if (packet.budgetAvailable()) {
    send(packet.text());                       // exactly packet.totalTokens() tokens, never above 1,500
} else {
    log(((EvidencePacket.Unbudgeted) packet.budget()).reason());   // nothing was included
}
```

`BurrTokenCounter.open` refuses a file (`TokenizerRefusedException`, message "native tokenizer required for
model/pre: reason") when its family is not exact-parity here, when BurrToken refuses the data, when it does not match
a pinned identity (`IDENTITY_MISMATCH`), or when a llama.cpp `.inp`/`.out` pair lies next to the file and any case
differs (that check runs on every open; it is how the reference vocabularies are re-verified).

### Evidence packets

Items are taken in rank order and rendered (default `[paragraphId[start,end)] cited text`; a custom renderer may be
passed). An item is added only if the exact count of the whole packet text, separators (`"\n\n"`) included, stays
within `maxTokens`. The total is re-counted on the joined text each time, never summed. For the six dev-story items,
GPT-2 counts 283 tokens joined against 273 for the items alone: before `[` each separator becomes two tokens (`\n`,
`\n`), though `"\n\n"` alone is one. Qwen2 and Llama 3.2 count 252 and 240 joined, exactly the items alone, because
the separator merges into the preceding full stop (`.\n\n` is one token). The first item that does not fit is `OVER_BUDGET`, later ones are `AFTER_CUTOFF` (the packet is always a
prefix of the ranking), and no citation is ever shortened. Every item records its own exact count and, when included
or over budget, how much it added. An item whose text the tokenizer refuses (for example an unpaired surrogate) is
`UNCOUNTABLE` and the next one is tried. If the counter cannot count at all, nothing is included, every item is
`NOT_BUDGETED`, and `budget()` is `Unbudgeted("token budgeting unavailable: <reason>")`. The budget covers the packet
text only; the caller reserves room for instructions, chat template and BOS with the same tokenizer.

### Three kinds of position, kept apart

- **Document offsets**: `source.Citation`, paragraph-relative UTF-16, code-point and UTF-8 spans.
- **Linguistic tokens**: `text.Token` from LiteraryNLP's segmenter. On the dev story: 803 of them.
- **Model subwords**: `ModelSubword`, from `BurrTokenCounter.subwords(text)`. On the dev story: 940 (GPT-2), 863
  (Qwen2), 854 (Llama 3.2); 76–83% of linguistic tokens straddle a subword edge, mostly because subwords carry the
  preceding space.

Subword offsets are derived, not estimated: each call checks that the token bytes tile the text's UTF-8 with no gap or
overlap and throws otherwise. Byte offsets are exact. A byte-level token may hold part of a character: alone, 🏮
(`F0 9F 8F AE`) is three GPT-2 tokens at bytes 0, 2 and 3; after a space, GPT-2 and Qwen2 both merge the space with
`F0 9F` and split the rest. Such a token's UTF-16 span is widened to the whole code point and `splitsCodePoint` is
set. `citable` is true only when both edges are valid citation boundaries in the core library's sense (no split code
point, surrogate pair, CR LF pair or combining sequence); tests confirm `Citations.of` accepts every citable subword
of a citation, shifted into paragraph offsets with `shifted(citation.start(), citation.startUtf8())`, with identical
UTF-8 offsets.

## Parity

Reference: llama.cpp's `models/ggml-vocab-*.gguf.inp`/`.out` at b12977. Format checked in
`tests/test-tokenizer-0.cpp`: texts separated by `"\n__ggml_vocab_test__\n"`, one line of space-separated ids per
text. The ids were written by llama.cpp's `convert_hf_to_gguf_update.py` from Hugging Face
`tokenizer.encode(text, add_special_tokens=False)`, and llama.cpp's own CI asserts it matches them. Comparison is
exact: same ids, same length, in order; a refusal counts as a mismatch.

| Family | Vocabulary file | Cases | Exact | First mismatch | Encoder path (default / `--add-modules jdk.incubator.vector`) | Token bytes reproduce input | `decode` reproduces input | Adapter |
| --- | --- | ---: | ---: | --- | --- | ---: | ---: | --- |
| `gpt2/gpt-2` | `ggml-vocab-gpt-2.gguf` | 46 | 46 | none | SCALAR / VECTOR | 46 | 44 | counts |
| `gpt2/qwen2` | `ggml-vocab-qwen2.gguf` | 46 | 46 | none | REFERENCE / REFERENCE | 46 | 46 | counts |
| `gpt2/llama-bpe` | `ggml-vocab-llama-bpe.gguf` (Llama 3) | 46 | 0 | BurrToken refuses the file: `INVALID_DEFINITION: Missing required control token` (no `<|eom_id|>`) | n/a | n/a | n/a | refuses this file |
| `gpt2/llama-bpe` | Llama 3.2 1B Instruct GGUF, with the Llama 3 pair above | 46 | 46 | none | SCALAR / VECTOR | 46 | 44 | counts |
| `gpt2/smollm` | none here | – | – | – | – | – | – | refuses: not verified |
| `gpt2/gpt-4o` | none here (a gpt-oss GGUF exists, with no reference pair) | – | – | – | – | – | – | refuses: not verified |

Using the Llama 3 reference for Llama 3.2 is valid only because the test proves, on every run, that the two files
have identical ordinary tokens (ids 0–127,999), token types and merges (280,147), and that the 249 differing entries
are all control tokens, which are never matched without special parsing. BurrToken's identity for the Llama 3.2 file
is `burr.llama31-bpe.v1:18dce9a168352b6fb4fbcd86a0a0355b68b3488f16db6a889e3c70370594d3e3`, the same value BurrToken's
own qualification log records for Llama 3.1 and 3.2.

Native spot check on literary text (`NativeLlamaCppTest`): the llama.cpp b12977 vocabulary-only oracle encoded the 37
dev-story paragraphs, the whole story, an empty text, a text naming `<|eot_id|>` and one starting with
`<|begin_of_text|>`, each with BOS on/off and special parsing on/off, and decoded each with special tokens hidden and
shown. BurrToken (Llama 3.2): 164 encodes and 328 decodes, 0 differences. That includes BOS under `RAW` and control
tokens under special parsing. The oracle accepts only 128,256-token vocabularies, so this check exists for llama-bpe
only.

Every other reference vocabulary is refused, by this module and by BurrToken itself (`UNSUPPORTED_RULE`):

| Vocabulary | Family | Why a native tokenizer is required |
| --- | --- | --- |
| bert-bge | `bert/bert-bge` | WordPiece: BurrToken has no WordPiece encoder |
| llama-spm, phi-3 | `llama/default` | SentencePiece: none in BurrToken (on its roadmap) |
| gemma-4 | `gemma4/(none)` | model `gemma4` not supported |
| qwen35 | `gpt2/qwen35` | byte-level BPE, pre-tokenizer refused by name (Qwen3.5 is on BurrToken's roadmap) |
| command-r, deepseek-coder, deepseek-llm, falcon, mpt, refact, starcoder | `gpt2/<name>` | byte-level BPE, pre-tokenizer refused by name |

Vocabularies without a reference pair are refused too (`RefusalTest`): aquila and gpt-neox (`gpt2` naming no
pre-tokenizer), baichuan (`llama`, SentencePiece) and nomic-bert-moe (`t5`, Unigram).

What 46 cases show: the published llama.cpp test set, with whitespace runs, digits, contractions, emoji (including
ZWJ sequences), Cyrillic, Khmer and Chinese. It is a small set; BurrToken's own 1.1.0 qualification compared 8,848
encodes per family with llama.cpp. This module re-checks parity locally and fails the build if it ever breaks.

### Special tokens, normalisation, decoding

- `RAW` prepends BOS: Llama 3.2 `"Hello"` → `[128000, 9906]`; counting gives `[9906]`. GPT-2 `RAW` → `[50256, 15496]`.
  No option appends EOS. BOS renders as no bytes unless special tokens are shown.
- Special parsing off: `"She wrote <|eot_id|> on the slate."` never contains 128009 when counting; with parsing on
  it does. A manuscript cannot inject a control token into a count. User-defined tokens are still matched, as
  llama.cpp matches them: Qwen2's 290 tokens such as `[PAD151646]` count as one token.
- No normalisation: NFC `Zoë’s café` and its NFD form tokenize differently in all three families, and each one's
  token bytes reproduce its own UTF-8 exactly.
- `decode(ids, false)` applies llama.cpp's `clean_spaces` for GPT-2 and Llama (`" ?"` → `"?"`, `" ,"` → `","`, …), so
  it is lossy: reference cases 32 and 45 do not round-trip. Qwen2 does not tidy. Token bytes are always lossless.
- Unpaired surrogates are refused (`MALFORMED_INPUT at UTF16_INDEX n`): `count` returns `Unavailable`, never a guess.

## What is unavailable, and why

- **WordPiece, SentencePiece, Unigram, and byte-level families other than the four above**: BurrToken 1.1.0 refuses
  them. Counting for such a model needs its native tokenizer.
- **`smollm` and `gpt-4o`**: BurrToken supports them and its own qualification matched llama.cpp, but no reference
  pair exists on this machine, so this module has no local evidence and refuses them.
- **Llama 3 (3.0) GGUF files**: BurrToken's llama-bpe profile requires the Llama 3.1/3.2 control tokens.
- **Token budgeting without a tokenizer**: the packet says so and includes nothing. There is no fallback estimate.

## Measurements

Apple M4 Max (16 cores, 128 GB), macOS 27.0.1, Temurin 25.0.4+7, BurrToken 1.1.0 staged jar, one thread. Text: the
dev story (`fixtures/dev/lantern-ferry.book.json`), 37 paragraphs joined by blank lines: 3,476 UTF-16 code units,
3,594 UTF-8 bytes. Harness: `BurrTokenMeasure` (test sources), one family per fresh JVM, five JVMs per family and
path, medians reported. "Cold" is the first call in the JVM. "Warm prepare" is the median of 7 re-prepares. "Warm
encode" is the median of 25 batches of 200 encodes of the same story after a 3 s warm-up. Repeating the same text
favours caches; this is not new-text throughput and not a benchmark. The machine had other work running (load
average about 3).

| Family | Encoder | GGUF read | Definition | Prepare, cold | First encode, cold | Prepare, warm | Encode, warm | Throughput, warm | Story tokens |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `gpt2/gpt-2` | SCALAR | 22.0 ms | 13.9 ms | 182 ms | 23.9 ms | 109 ms | 12.2 µs | 294 MB/s | 1,010 |
| `gpt2/gpt-2` | VECTOR | 22.1 ms | 12.5 ms | 177 ms | 79.7 ms | 91 ms | 11.3 µs | 318 MB/s | 1,010 |
| `gpt2/qwen2` | REFERENCE (10 JVMs) | 40.9 ms | 20.0 ms | 133 ms | 10.0 ms | 63 ms | 608 µs | 5.9 MB/s | 863 |
| `gpt2/llama-bpe` (Llama 3.2) | SCALAR | 50.4 ms | 18.7 ms | 268 ms | 2.4 ms | 165 ms | 9.8 µs | 367 MB/s | 854 |
| `gpt2/llama-bpe` (Llama 3.2) | VECTOR | 48.9 ms | 18.0 ms | 258 ms | 57.5 ms | 157 ms | 8.7 µs | 413 MB/s | 854 |

GGUF read for Llama 3.2 is of the 800 MB model file, of which only the metadata is read. Across the five JVMs the
warm-encode medians varied by at most 6%; prepare times varied more (one warm Llama prepare took 223 ms against a
165 ms median), and single batches were occasionally slow (49.5 µs once for GPT-2 on the Vector path). Observations:
Qwen2 runs only on BurrToken's reference encoder, 50–60 times slower than the packed encoders on this text; the
Vector API path costs 55–80 ms on its first encode in a fresh JVM. To repeat:

```sh
mvn -q -Dmaven.repo.local=$PWD/.work/m2 -Dmaven.repo.local.tail=$HOME/.m2/repository -Pburrtoken -pl literarynlp-burrtoken test-compile
CP=literarynlp-burrtoken/target/classes:literarynlp-burrtoken/target/test-classes:.work/m2/org/dynamisengine/literarynlp/0.1.0/literarynlp-0.1.0.jar:.work/m2/org/dynamisengine/burrtoken/1.1.0/burrtoken-1.1.0.jar
java [--add-modules jdk.incubator.vector] -cp $CP org.dynamisengine.literarynlp.burrtoken.BurrTokenMeasure \
    <llama.cpp>/models/ggml-vocab-gpt-2.gguf fixtures/dev/lantern-ferry.book.json
```

Raw lines from the run are in `.work/burrtoken-measure/results.tsv` (git-ignored).

## Licences

- **BurrToken 1.1.0**: Apache License 2.0 (POM and `LICENSE`). Its jar carries `META-INF/NOTICE` and
  `META-INF/licenses/` for ExpressoInference (Apache 2.0) and llama.cpp (MIT), whose character data it was generated
  with. A compile and runtime dependency of this optional module only; the core stays dependency-free.
- **llama.cpp b12977** (`1579b02545274244eb159d204218d8dfab37baf0`): MIT ("Copyright (c) 2023-2026 The ggml authors").
  The tests also run its locally built vocabulary-only tokenizer oracle.
- **`ggml-vocab-*.gguf` and their `.inp`/`.out`**: vocabulary-only files in the llama.cpp repository's `models/`
  folder, under its MIT licence. They are converted from upstream tokenizers (GPT-2, Qwen2, Llama 3 and others) whose
  own terms may also apply; the files carry no `general.license` key and no separate licence note was found in the
  tree. They are read in place and never copied into or redistributed with LiteraryNLP.
- **Llama 3.2 1B Instruct GGUF**: `general.license = llama3.2` (Meta's Llama 3.2 licence). Only its tokenizer
  metadata is read, in place; nothing from it is copied or redistributed.
- **The dev story** is LiteraryNLP's own invented fixture.

## BurrToken limitations found

None needed a change to BurrToken for this module, and none was made.

1. **No WordPiece** (and no SentencePiece or Unigram). This matters if LiteraryNLP wants BurrToken to tokenize for a
   BERT-family encoder such as all-MiniLM-L6-v2 in the ONNX module: that would need a BurrToken WordPiece extension
   or a native tokenizer. Counting for LLM prompts does not need it.
2. **llama-bpe accepts only the Llama 3.1/3.2 vocabulary.** A Llama 3 (3.0) GGUF, including llama.cpp's own test
   vocabulary, is refused (`Missing required control token`), though its ordinary tokens and merges are identical.
   A small extension would be needed only if Llama 3.0 models are targeted.
3. **`addBos` with no BOS id emits -1.** For the general families `TokenizerDefinition` accepts `bos = -1`, and
   `encode(text, RAW)` then returns `[-1, …]` rather than refusing (pinned by `SpecialTokensTest`). This module never
   asks for BOS, so it is unaffected; worth fixing upstream.
4. **No offsets API.** Offsets are derived from `tokenBytes`, which is exact for byte-level BPE but costs a second
   pass. An `encode` that also returns byte offsets would be a convenience, not a need.
5. **Qwen2 has only the reference encoder** (5.9 MB/s here, against 290–410 MB/s for the packed families).
6. **`RAW` adds BOS** despite its name; callers counting text must build their own `EncodeOptions`.

## Open questions

- Enable `smollm` and `gpt-4o`? That needs reference ids: a Hugging Face reference pair (downloads), or a native
  oracle for vocabularies that are not 128,256 tokens.
- Packet policy: strict rank prefix (current) or skip an item that does not fit and try smaller later ones?
- The default rendering `[paragraphId[start,end)] text` and the `"\n\n"` separator are placeholders for whatever prompt
  format LiteraryNLP settles on; both are replaceable.
- Keep the `file://` repository in the module POM (it matches the parent's profile comment), or rely only on
  `.work/m2`?
- The tests read files outside the repository (llama.cpp cache, a Llama 3.2 model file) and run the local oracle
  binary; elsewhere they skip. Acceptable for CI, or should a vocabulary-only Llama 3.1 file be prepared?
