# Changelog

## 0.1.0 (2026-12-22)

First release. `org.dynamisengine:literarynlp:0.1.0` needs Java 25 and nothing else at run time.

### Contents

- **Core library and CLI** (`literarynlp`):
  - ingestion of book JSON or plain text, with exact three-unit offsets (UTF-16, code points, UTF-8)
    and paragraph-digest citations
  - cautious cast linking; identities are proposals only
  - quotation attribution with candidates and abstention
  - events, dates and relationships
  - editorial checks: spelling variants, travel, age, season, era and promises
  - the author interview: questions, preview, decisions, an append-only log and replay
  - first-reading journals and a retrospective view
- **Optional modules**, built only with their Maven profiles:
  - `literarynlp-onnx` (`-Ponnx`): MiniLM embeddings and passage finding through ONNX Runtime 1.32.0
  - `literarynlp-burrtoken` (`-Pburrtoken`): exact model-token counts through BurrToken 1.1.0, which
    is not yet released
  - `literarynlp-eval` (`-Peval`): comparisons with other tools; not a runtime dependency
- **Qualification:**
  - frozen dev, confirmation and independent fixtures
  - preserved first runs: `confirmation-first-run.json` and `independent-blind-rc.json`
  - genuine Python BookNLP 1.0.7 reference runs
  - see [docs/QUALIFICATION.md](docs/QUALIFICATION.md)

### Since the release candidate

**Licensing and distribution**
- Added the full Apache-2.0 `LICENSE` and a `NOTICE`.
- Added the MIT notice for the code derived from BookNLP (`licenses/booknlp-MIT.txt`).
- Every jar now carries all three under `META-INF/`.
- The licence inventory was rewritten ([docs/LICENSES.md](docs/LICENSES.md)).

**Portability**
- No machine-specific paths remain.
- Optional model and tokenizer assets are located by system property or environment variable:
  - `LITERARYNLP_ONNX_MODEL_DIR`
  - `LITERARYNLP_BURRTOKEN_VOCAB_DIR`
  - `LITERARYNLP_BURRTOKEN_LLAMA32_GGUF`
  - `LITERARYNLP_BURRTOKEN_ORACLE`
- Tests skip when an asset is absent.

**Consumer contract**
- Added [docs/API.md](docs/API.md), covering entry points, offsets, thread safety, memory ownership,
  determinism, schema versioning and errors.
- Added `ApiContractTest` and the consumer project's `ConsumerContractTest`.
- `scripts/consumer-check.sh` verifies that the consumer's class path uses the freshly built jar.

**Immutability**
- Results are now deeply unmodifiable: `Analysis.statistics`, `Finding.details`, `Journal.content`
  and the record collections.
- `Analyzer.STAGES` is now a `List<String>` instead of an array.

**Fixes after the independent blind run** (each with new controls, see QUALIFICATION.md §5)
- **Speaker tags:** in "…, and Y said", the speaker is the name directly before the speech verb.
- **Sentence-initial words:** capitalised first words before a preposition, a subject pronoun or a
  determiner are not names, and neither are number words or adverbs such as "Afterwards".
- **Number abbreviations:** "No.", "Mk.", "Vol.", "Fig.", "Op." and "pp." do not end a sentence
  before a numeral.
- **Pronoun candidates:** a resolved pronoun keeps its character in the scene as a candidate for
  later pronouns.
- **Shared setting aliases:** an alias the setting gives to two people asserts no identity.

**Evaluation**
- `eval --stories independent`.
- `scripts/IndependentQualification.java` and `scripts/check-labels.py`.

### Known limitations

These are listed in full in [docs/QUALIFICATION.md](docs/QUALIFICATION.md), sections 3 and 5.

- **Shared names:** people with identical full names, or a shared name, are joined into one
  character.
- **Revelations:** disguises are not recognised automatically. The retrospective view changes only
  through the setting or the author's answers.
- **Dates:** vague, seasonal and in-world calendar dates are often missed.
- **Promises, relationships and addressees:** these are sparse.
- **False characters:** all-caps signage and some imperatives become characters.
- **Gender:** there is no given-name gender lexicon, by design.
- **Preview cost:** previewing the effects of one question takes about 2.6 s on a 100k-word book.
- **BurrToken:** the `literarynlp-burrtoken` module needs BurrToken 1.1.0, which is not yet
  released. The WordPiece tokenizer stays in `literarynlp-onnx` until BurrToken 1.1.0 is released
  and reviewed ([docs/ONNX.md](docs/ONNX.md)).
