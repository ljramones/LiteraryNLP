# Architecture

LiteraryNLP reads English fiction locally and returns evidence an author can check: every finding
cites exact passages, and every identity or interpretation it is unsure of goes to the author as a
question, never into the analysis as a fact.

## Modules

```
literarynlp-parent (pom)            org.dynamisengine:literarynlp-parent:0.2.0
├── literarynlp-core                org.dynamisengine:literarynlp:0.2.0   JPMS module org.dynamisengine.literarynlp
│                                   Java 25 (no preview), JDK only, no network, no models
├── literarynlp-burrtoken  -Pburrtoken  model-subword counts and offsets via BurrToken 1.1.0
├── literarynlp-onnx       -Ponnx       MiniLM sentence embeddings + passage finder (ONNX Runtime)
└── literarynlp-eval       -Peval       comparisons only: OpenNLP, spaCy (recorded), LanguageTool, Lucene, JGraphT
examples/consumer                     a separate Maven project built against the installed jar
```

The optional modules depend on the core, never the reverse. Normal analysis makes no network calls.
Downloads happen only in the opt-in setup scripts (`scripts/setup-opennlp-models.sh`,
`scripts/setup-onnx-parity.sh`, `reference/python-booknlp/setup.sh`), which refuse to fetch anything
unless `LITNLP_ALLOW_DOWNLOADS=1` is set. The other scripts are offline.

## Packages of the core (dependency order)

| Package | Responsibility |
|---|---|
| `json` | A small JSON reader/writer with deterministic key order (no dependency). |
| `source` | `Book` → `Chapter` → `Paragraph` (exact text, sha256 per paragraph); `Citation` (UTF-16, code-point and UTF-8 spans plus the paragraph digest); `Citations.verify` round trip; `PlainTextBook` and `PlainTextExport`. |
| `text` | Tokenizer, quote detection (US/UK style chosen per book), sentence splitter, `Segmenter`, small lexicons. Document offsets, linguistic tokens and model subwords are separate types; subwords live only in the optional modules. |
| `cast` | Mentions, cautious name linking, pronouns, quote attribution with addressees, identity proposals; `BookNlpNameClusterer` (faithful mode); `IdentityView` (the author's and the text's identity assertions applied on top). |
| `events` | Event triggers with polarity, modality, stance, source, subject and time; temporal expressions; relationships. |
| `editorial` | `Setting` (the author's story bible), `Timeline` (year inference and relative-time anchors), `EditorialChecks` (spelling, travel, age, season, era, promises). |
| `analysis` | `Analyzer`: segment → cast → times → events → relationships, with stage timings. |
| `reading` | `FirstReading` (per-chapter journals), `Retrospective` (whole-book view with causes), `AuthorKnowledge`. |
| `interview` | `Question`, `Decision`, `DecisionLog` (append-only JSONL), `Interview` (ranking, effects, decide, revoke, replay). |
| `booknlp` | `BookNlpImport`: reads Python BookNLP outputs and validates every offset against the exported bytes. |
| `eval`, `bench`, `cli` | Scorers, the synthetic benchmark novel, and the `literarynlp` command line. Only these read gold labels. |

## Data and identifiers

Every output is versioned JSON or JSONL: `literarynlp.book.v1`, `.setting.v1`, `.analysis.v1`,
`.journal.v1`, `.retrospective.v1`, `.decision.v1`, `.benchmark.v1`.

| Thing | Id | Notes |
|---|---|---|
| Paragraph | caller-chosen, e.g. `ch3.p3` | ASCII letters, digits, `. - _ :` |
| Citation | paragraph + span + paragraph digest | Valid only while the paragraph's sha256 matches |
| Mention | `m:<paragraph>:<start>-<end>` | UTF-16 offsets within the paragraph |
| Entity | `e:<paragraph>:<start>-<end>` | Named after its first mention, so it is stable across re-analysis |
| Quote | `q:<paragraph>:<start>-<end>` | Content span, without the marks |
| Identity proposal | `same:<a>\|<b>` | Its `polarity` says SAME or DIFFERENT; status is always `PROPOSED` |
| Question | `Q:<kind>:<subject>` | e.g. `Q:mention:m:ch3.p3:1-9`, `Q:spelling:Mara\|Marra` |
| Decision | `d1`, `d2`, … | Sequence-checked on append |

## Principles in the code

1. **Never merge, only propose.** The analysis never joins two entities. Identity proposals (shared
   name, spelling variant, text assertion, relational description) carry supporting and opposing
   evidence. `IdentityView` applies assertions in order of authority (author > setting > text). A
   "different" assertion blocks a "same" assertion from an equal or weaker source.
2. **Abstain when the text is open.** A mention with two or more remaining candidates is AMBIGUOUS
   with its candidates listed. A quote with no decisive cue has no speaker. The family-title and
   pronoun-gender rules (see QUALIFICATION.md) turn would-be wrong links into proposals or
   abstentions.
3. **First reading cannot see the future.** `FirstReading.journalAt(book, k)` is
   `Analyzer.analyze(book.prefix(k))`. It takes no `Setting`, no decisions and no later text.
   `FirstReadingLeakageTest` checks that appending a revelation after chapter k, or adding author
   decisions, leaves journals 1..k byte-identical, and that the revelation appears only from its own
   chapter onward.
4. **The retrospective names its causes.** Each reinterpretation records what the first reading
   said, what the whole book says, and why (cause TEXT, SETTING or AUTHOR, with a reference and
   evidence). Nothing changes silently.
5. **Decisions are an append-only log, replayed.** `DecisionLog.replay` rebuilds author knowledge
   from the log against the current text. A decision whose cited paragraph digest changed becomes
   STALE; one whose entity anchor text changed becomes ORPHANED; all others stay ACTIVE. Revoking
   appends a REVOCATION; nothing is rewritten.
6. **Deterministic.** Outputs are built in reading order, with no wall-clock time or randomness in
   them (timings are reported separately, and the benchmark novel uses a seeded generator). This is
   checked, not assumed: replaying a log gives the same state (`DecisionReplayTest`), journals are
   byte-identical across runs, and the benchmark compares every warm output with the cold one.

## Data flow for the four questions

```
Book ──Analyzer──► Analysis (cast, quotes, events, times, relationships)
  │                   │
  │                   ├──► FirstReading: journal per chapter prefix (no author knowledge)
  │                   │
Setting + DecisionLog ─replay─► AuthorKnowledge ─► IdentityView
                      │                                │
                      └──────► Retrospective ◄─────────┘ (reinterpretations with causes)
                                    │
                                    ├──► EditorialChecks (findings with evidence)
                                    └──► Interview: questions ranked, effects previewed,
                                                     answers appended to the log
```

## The optional modules

- **BurrToken adapter** (`docs/BURRTOKEN.md`): counts model subwords exactly for families where
  parity with the reference tokenizer was proven (GPT-2, Qwen2, Llama 3 BPE, 46/46 each), and refuses
  every other family instead of estimating. Subword spans map back to document citations.
- **ONNX module** (`docs/ONNX.md`): a Java WordPiece tokenizer that matches Hugging Face `tokenizers`
  exactly (76/76 inputs, 1,112,064 single-code-point probes) and MiniLM embeddings within 7.9e-9 of
  Python ONNX Runtime. `PassageFinder` returns candidate passages that always need confirmation.
  No neural component is required by the core.
