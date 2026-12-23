# Changelog

## 0.2.0 (2026-12-23)

Foundations for independent literary reading (CLAUDE-LIT-002). Additive: every 0.1.0 API and behaviour is
unchanged and pinned by characterization tests. The core still needs only Java 25.

### Added

- **Contracts** (`contract`): K1 canonical JSON with an independent Python oracle, and canonical JSON Lines
  for large results; K2 typed digests; K8 `Outcome` and `Status` results; fail-closed critical extensions.
- **Exact text** (`span`): byte-exact spans with UTF-16, code-point and grapheme views; quote binding
  with exact, ambiguous and unbound results; the commission's Unicode fixture.
- **Scope** (`scope`): source manifests with independent composition, authorization and processing;
  projections that expose only visible text, content-free gaps and coverage; local IDs.
- **Providers and runs** (`provider`, `run`): explicit provider plans; import admission bound to the
  exact projection; reproducible first-reading runs with run manifests and receipts; an H2 leak matrix
  (10 perturbations × 10 channels, 1 and 16 workers, two locales, fresh JVMs).
- **Journal** (`journal`): K9 durable store with framed records, retry-first appends, optimistic heads,
  roll-forward and quarantine recovery, and read-only on ambiguous damage. Also AD-06 archive, revoke,
  marked purge and marker-free erasure, reversible migration of 0.1.0 decision logs, and a seeded
  1,000-write crash campaign with real process kills.
- **Ontology** (`ontology`): typed records with provenance, the R1–R12 epistemic reasoner with H10
  perspective checks, an identity graph and a temporal network.
- **Revision** (`revision`): K5 alignment with proof and lineage, and the K10 four-axis decision ledger
  (evidence, authority, applicability, discussion), with topics, author-only reopen, declined proposals
  and deduplicated notices.
- **Assessment and interview** (`assessment`): K12 sealed assessments, durable presentation receipts
  and the interview gate; a one-question-at-a-time author interview with exact answers, unconfirmed
  echoes, suppression and closure; and direct identity correction with preview, confirmation, undo and
  comparison.
- CLI `demo`: the LIT-002 acceptance scenario on a disposable store.
- `Interview.compare(State, State)`.
- `examples/consumer-v2`: a named-module consumer; `scripts/consumer-check.sh` now also checks 0.1.0
  source compatibility and network denial.

### Fixed

- A first reading of a whole novel (about 50k words or more) failed because its output exceeded the 16 MiB
  parse limit. Library output now uses `CanonicalJson.Limits.OUTPUT`.

### Corrected in qualification (CLAUDE-LIT-002A)

Each fix has a regression test that fails on the LIT-002 handoff (`92f845f`). See
[docs/lit-002a/CORRECTIONS.md](docs/lit-002a/CORRECTIONS.md).

- **F1:** source manifests keep private, versioned extensions losslessly. Extensions are inside the
  digest (`manifest.v2`). Critical item-level declarations are rejected, and wrong member types are no
  longer coerced (API-01).
- **F2:** machine-readable output is identical between launches and locales. `questions --json` member
  order is now fixed.
- **F3 and CLM-05:** gender is never inferred from names, honorifics, or occupational, kinship or
  status labels. Only a cited pronoun gives a gender cue, and gender no longer prunes candidates. LIT-R01
  cases X2, R04, X3 and R12 are regression tests.
- **F4:** the Orr/Kel option reads exactly "Yes, Kel means the cutting of the rope", and a narrated
  sighting is a positive control.
- **F5:** the inherited invariants are rechecked: prefix isolation under hidden extensions, notes, aliases
  and preferences; opaque visible IDs; and a setting that changes a permitted result.
- **K5:** an intact paragraph moved within its item aligns as MOVED (it was EDITED or SPLIT). Its
  decision stays applied, and its discussion closed (LIT-R01 D2). Ambiguous, duplicate, negated and
  changed-context moves are not transferred.
- The CoreNLP comparison is configured explicitly (`-Dliterarynlp.corenlp`); unconfigured, it reports a
  skip.

### Performance

- Editorial checks use an immutable per-call index. Edited recomputation, warm p95: 591 → 406 ms at
  100k words, and 66 → 5.5 s at 1M words. Results are identical. 1M peak RSS is 8.5 GiB at `-Xmx8g`. See
  [docs/lit-002a/PERFORMANCE.md](docs/lit-002a/PERFORMANCE.md).

### Not included

- A live literary reader (LIT-003). The bundled reading is a recording that proves the workflow only; its
  author inputs are scripted.
- Carried into LIT-003: same-name identity collisions, reported speech read as narration, reworded
  closed discussions (INT-06), and CLM-04, QA-01 and K4. H9 goes to LIT-004 and B-05 to LIT-008. See
  [docs/lit-002a/R01-FINDINGS.md](docs/lit-002a/R01-FINDINGS.md).
- Casts with hundreds of distinct names still recompute slowly at novel length (about 31 s at 1M words
  with 1,000 names).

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
