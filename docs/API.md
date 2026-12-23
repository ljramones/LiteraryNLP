# Consumer contract, LiteraryNLP 0.1.0

This is what a Java application may rely on when it depends on LiteraryNLP 0.1.x. Anything not
listed here is an implementation detail that can change in a patch release. `ApiContractTest`
(core) and the standalone consumer in `examples/consumer` test the guarantees below against the
built jar.

## Coordinates

```xml
<dependency>
    <groupId>org.dynamisengine</groupId>
    <artifactId>literarynlp</artifactId>
    <version>0.1.0</version>
</dependency>
```

- Java 25 or later; no preview features; **no runtime dependencies** beyond the JDK.
- JPMS module `org.dynamisengine.literarynlp` (`requires java.management`). It also works on the
  class path.
- The jar carries `META-INF/LICENSE` (Apache-2.0), `META-INF/NOTICE` and
  `META-INF/licenses/booknlp-MIT.txt` (the notice for the BookNLP-derived name clustering).
- Nothing in the library opens a network connection, reads environment variables or writes files
  you did not name.

Optional modules, built from this repository with a Maven profile (not on Maven Central):

| Artifact | Adds | Extra dependency |
| --- | --- | --- |
| `org.dynamisengine:literarynlp-onnx:0.1.0` (`-Ponnx`) | `MiniLmEmbedder`, `TextEmbedder`, `PassageFinder`, `WordPieceTokenizer`: local sentence embeddings for finding a paraphrased passage | `com.microsoft.onnxruntime:onnxruntime:1.32.0` (Maven Central) and a local all-MiniLM-L6-v2 ONNX export you supply |
| `org.dynamisengine:literarynlp-burrtoken:0.1.0` (`-Pburrtoken`) | `BurrTokenCounter`, `ModelTokenCounter`, `EvidencePackets`: exact model-token counts and token-budgeted evidence packets | `org.dynamisengine:burrtoken:1.1.0`, **not yet released**: today it resolves only from the reviewed release-candidate staging (`scripts/setup-burrtoken.sh`) |

## Supported packages

| Package | Role | Contract |
| --- | --- | --- |
| `source` | books, paragraphs, citations, offsets, quotation lookup | supported |
| `analysis` | `Analyzer`, `Analysis` | supported |
| `cast` | mentions, characters, links, identity proposals, speakers | supported |
| `events` | events, time expressions, relationships | supported |
| `editorial` | `Setting`, `Finding`, `EditorialChecks` | supported |
| `reading` | first-reading journals, retrospective, reinterpretations | supported |
| `interview` | questions, decisions, previews, the decision log and replay | supported |
| `json` | `Json` reader and writer, `JsonWritable` | supported |
| `booknlp` | importer for Python BookNLP output | supported |
| `text` | segmentation types reachable from `Analysis.segmented()` | read-only use supported; constructing segmenters directly is not |
| `cli`, `bench`, `eval` | command line, benchmark, qualification harness | tooling, **not** covered |

## Entry points by task

### Document ingestion

| Call | Notes |
| --- | --- |
| `PlainTextBook.read(Path, documentId)`, `PlainTextBook.parse(text, documentId, title)` | Paragraphs are separated by blank lines. A one-line paragraph starting with `#`, `Chapter` or `CHAPTER` starts a chapter and becomes its title. Ids are `ch<N>` and `ch<N>.p<M>`. A leading BOM is dropped; paragraph text is stripped of surrounding whitespace and otherwise kept exactly (no Unicode normalisation). Files must be valid UTF-8. |
| `BookJson.read(Path)`, `BookJson.parse(String)`, `BookJson.write(Book)` | The `literarynlp.book.v1` form, for consumers that keep their own paragraph ids (for example `REVISION:pN`). |
| `new Book(documentId, title, chapters)` | Rejects duplicate chapter or paragraph ids. |
| `Book.revision()`, `Book.prefix(k)`, `Book.withParagraphText(id, text)` | `revision()` is a sha256 over the whole text; `withParagraphText` returns a new book. |

### Source spans and offsets

Every finding points at text through a `Citation`: `documentId`, `chapterId`, `paragraphId`,
`paragraphDigest` (`sha256:` + hex of the paragraph's UTF-8 bytes), `text` (the exact slice) and
three half-open `[start, end)` offset pairs into the paragraph:

- `start()`/`end()` (JSON `utf16`): UTF-16 code units, as `String.substring` uses;
- `startCodePoint()`/`endCodePoint()` (JSON `codePoints`): Unicode code points;
- `startUtf8()`/`endUtf8()` (JSON `utf8`): UTF-8 bytes.

The three always describe the same slice. `Citations.of`, `ofCodePoints` and `ofUtf8` build a
citation from any unit; `Citations.verify(book, citation)` re-checks the digest, the offsets and
the text, and fails as soon as the paragraph changes. `QuoteLocator.resolve` finds an author's
quotation in the book, exactly or under documented foldings (curly or straight quotes, dashes,
whitespace, ellipses, canonical equivalence), and reports which it used. Python BookNLP offsets
(code points into CRLF-normalised text) are converted by `BookNlpImport`.

### Analysis

`Analyzer.analyze(Book)` returns an `Analysis`: `cast()`, `times()`, `events()`,
`relationships()`, `segmented()`, `statistics()`. `Analyzer.analyze(book, mode, timings)` selects
`CastAnalyzer.Mode.CAUTIOUS` (default) or `BOOKNLP_FAITHFUL` (the BookNLP port, for comparison)
and fills per-stage timings when given a map.

### Candidate identities and occurrences

- `Cast.mentions()`: every `Mention` (proper name, title, description or pronoun) with its span.
  Ids are `m:<paragraph>:<start>-<end>` in UTF-16 units.
- `Cast.entities()`: `CastEntity` characters (`NAMED`, `EPITHET`, `DESCRIBED`, `RELATIONAL`), id
  `e:<paragraph>:<start>-<end>` of the first mention, with `mentionIds()` (the occurrences) and
  `firstMention()`.
- `Cast.links()`: per mention, a `MentionLink` with status `LINKED`, `AMBIGUOUS` (with
  `candidates()`) or `UNRESOLVED`, a `basis` and its evidence.
- `Cast.proposals()`: `IdentityProposal`s with polarity `SAME` or `DIFFERENT`, id
  `same:<a>|<b>` whatever the polarity, and status `PROPOSED`. **The analysis never merges two
  characters**; only an author decision (or a setting alias) does, in the retrospective's
  `IdentityView`.

### Quotation and speaker attribution

`Cast.quotes()`: a `QuoteAttribution` per quotation (id `q:<paragraph>:<start>-<end>`) with its
`content()` citation, nesting `depth()`, `speakerStatus()` (`LINKED`, `AMBIGUOUS` or
`UNRESOLVED`), `speaker()`, `candidates()`, `speakerBasis()`, `inferred()`, `reportedBy()`,
`addressees()`, `possibleHearers()`, `notHearers()` and the evidence for each. An unresolved
speaker is an answer, not a failure.

### Event and relationship proposals

- `Analysis.events()`: `Event` with trigger citation, predicate (lemma), subject, object,
  `polarity` (`POSITIVE`/`NEGATIVE`), `modality` (`ACTUAL`, `SPECULATIVE`, `HYPOTHETICAL`,
  `FUTURE`), `stance` (`NARRATED`, `WITNESSED`, `HEARSAY`, `REPORTED`, `RECOLLECTION`,
  `ASSERTED_BY_CHARACTER`), `source` and an optional `TimeExpression`.
- `Analysis.relationships()`: `Relationship` (`SPOUSE`, `SIBLING`, `PARENT_OF`, `CHILD_OF`,
  `GRANDPARENT_OF`, `AUNT_UNCLE_OF`, `COUSIN`, `FRIEND`, `ALIAS`, `RELATED`) with stance, source
  and evidence. Relationships are proposals read from the text; they carry no time span.

### Temporal findings

`Analysis.times()` lists `TimeExpression`s (`ABSOLUTE`, `ABSOLUTE_NO_YEAR`, `MONTH`, `YEAR`,
`RELATIVE`, `DURATION`, `ERA`). Editorial findings (`Finding`: kinds `SPELLING_CANDIDATE`,
`TRAVEL`, `AGE`, `SEASON`, `ERA_DATE`, `YEAR_INFERRED`, `PROMISE`; severities `WARNING`,
`UNCERTAIN`, `CONSISTENT`, `INFO`) come from `Retrospective.findings()` (or
`EditorialChecks.run`) and use the author's `Setting` (`Setting.read`, `Setting.fromJson`,
`Setting.EMPTY`). Era dates are preserved as written, never converted.

### Author questions, preview, correction and replay

```java
Analysis a = Analyzer.analyze(book);
List<Journal> journals = FirstReading.read(book);
Interview.State s = Interview.state(a, journals, setting, DecisionLog.read(logFile));
List<Question> open = Interview.questions(s, 0);          // ranked; 0 = no previews
Question q = Interview.withEffects(s, open.getFirst());   // preview what each answer changes
Decision d = Interview.decide(s, q, Decision.Type.CORRECT, q.explanations().get(1).id(), null, "note");
DecisionLog.append(logFile, d);                           // append-only JSONL
s = Interview.state(a, journals, setting, s.log().with(d));
```

- `Question`: kind `SPEAKER`, `MENTION`, `IDENTITY`, `SPELLING` or `FINDING`; a deterministic id
  (for example `Q:mention:m:ch3.p3:1-9`); the passages as `evidence()`; `explanations()`, each with
  a decision type, a payload and, after `withEffects`, an `Effect`.
- `Interview.effect(state, decision)` previews a single decision. A preview re-reads the book under
  that decision: it costs about one analysis (about 2.6 s per question on a 100,000-word novel), so
  ask for previews only for the questions you show.
- `Decision.Type`: `CONFIRM`, `CORRECT` (an explanation, or a `custom` map such as
  `{"speaker": "<entity id>"}`), `DEFER`, `DELIBERATELY_AMBIGUOUS`; `Interview.revoke` withdraws one.
- `DecisionLog.replay(analysis, setting)` gives each decision a status: `ACTIVE`, `DEFERRED`,
  `INTENTIONAL`, `REVOKED`, `SUPERSEDED`, `STALE` (a cited paragraph's digest changed: ask again),
  `ORPHANED` (what it was about no longer exists) or `REVOCATION`.

### First-reading and retrospective journals

- `FirstReading.read(book)` returns one `Journal` per chapter; `FirstReading.journalAt(book, k)`
  is `Journal.of(k, Analyzer.analyze(book.prefix(k)))`. A journal is built from chapters 1..k only
  and never sees the setting or any decision. Its `digest()` is the sha256 of its content's
  compact JSON.
- `Retrospective.of(analysis, journals, knowledge)` (or `Interview.State.view()`) is the
  whole-book reading under author knowledge (`AuthorKnowledge.of(setting)`, `none()`, or a replay).
  `reinterpretations()` lists what changed from the first reading, each with `cause` `TEXT` (a
  later passage), `SETTING` or `AUTHOR` (a decision) and the citations behind it. Precedence is
  AUTHOR over SETTING over TEXT.

### Optional embeddings and BurrToken

```java
try (MiniLmEmbedder e = MiniLmEmbedder.open(modelDir)) {          // or openConfigured()
    List<PassageCandidate> hits = new PassageFinder(e).find(book, "she burned the letter", 5);
}
ModelTokenCounter counter = BurrTokenCounter.openOrUnavailable(gguf); // never estimates
EvidencePacket packet = EvidencePackets.build(rankedEvidence, counter, 2000);
```

`MiniLmEmbedder.openConfigured()` reads `-Dliterarynlp.onnx.model` or `LITERARYNLP_ONNX_MODEL_DIR`;
nothing is downloaded. Run the JVM with `--enable-native-access=ALL-UNNAMED` for ONNX Runtime.
`BurrTokenCounter` counts only for the tokenizer families with checked parity (GPT-2, Qwen2,
Llama 3) and otherwise returns `Unavailable` ("native tokenizer required"). See `docs/ONNX.md` and
`docs/BURRTOKEN.md`.

## Thread safety

- All static entry points (`Analyzer`, `FirstReading`, `Retrospective.of`, `Interview`,
  `Citations`, `QuoteLocator`, `BookJson`, `PlainTextBook`, `EditorialChecks`, `BookNlpImport`)
  are stateless and safe to call from any number of threads, including on the same `Book`. The
  library keeps no global caches; its shared word lists are immutable.
- Results (`Book`, `Analysis`, `Cast` and its records, `Journal`, `Retrospective`, `Question`,
  `Decision`, `DecisionLog`, `Finding`, `Setting`) are immutable: lists and maps are unmodifiable
  (journal content deeply so) and every "with" method returns a new object. They can be shared
  between threads without locking.
- `DecisionLog.append` appends one line to a file and checks the sequence it finds there; it does
  not lock the file. Use one writer per log.
- `MiniLmEmbedder`, `PassageFinder.Index` and `BurrTokenCounter` are thread-safe; close a
  `MiniLmEmbedder` to free its native session.

## Memory ownership

The caller owns every object it receives; the library keeps no reference after a call returns.
An `Analysis` holds its `Book`, the segmentation (tokens and sentences) and every derived record,
so it is several times the size of the text. A `Journal` holds only a compact summary.
`Interview.State` holds the analysis, the journals, the log, its replay and the retrospective.
`FirstReading.read` analyses every chapter prefix in turn, so its time grows with chapters ×
length. Measured on a 100,249-word synthetic novel (`docs/BENCHMARKS.md`): analysis 0.26 s warm,
first reading 1.85 s, and the whole pipeline ran within a 1 GB heap (`-Xmx1g`).

## Determinism

The same input bytes and the same library version give byte-identical JSON for the analysis,
journals, retrospective, questions and decisions: no clocks, randomness, locale, environment or
hash-order dependence enters the output (only `Analyzer`'s optional timings map measures time).
`ApiContractTest` checks repeated and concurrent runs, the benchmark checks cold against warm
output, and question, mention, entity and quote ids are derived from text positions. A different
library version may give different results for the same text; the journal and decision formats
record the book revision so a consumer can tell.

## Schema versioning

| Schema | Written by | Read by |
| --- | --- | --- |
| `literarynlp.book.v1` | `BookJson.write` | `BookJson.parse` (rejects any other schema) |
| `literarynlp.setting.v1` | the author | `Setting.read`/`fromJson` (does not check the name) |
| `literarynlp.analysis.v1` | `Analysis.toJson` | (output only) |
| `literarynlp.journal.v1` | `Journal.toJson` | (output only) |
| `literarynlp.retrospective.v1` | `Retrospective.toJson` | (output only) |
| `literarynlp.decision.v1` | `Decision.toJson`, one per line of a decision log | `Decision.fromJson`, `DecisionLog.read` (reject other schemas) |

Within 0.1.x a `v1` schema only gains members; readers should ignore members they do not know.
A member is never removed or given a new meaning without a new schema name (`v2`), and the
library's readers reject schema names they do not support. Decision logs written by 0.1.0 will be
readable by later 0.x releases.

## Error handling

| Situation | Exception |
| --- | --- |
| A file that cannot be read, or is not valid UTF-8 | `IOException` |
| Malformed JSON, a missing or wrongly typed member, an unsupported book schema | `Json.JsonException` (unchecked) |
| An invalid book (duplicate ids), an unknown paragraph, a decision for a missing character or explanation, a decision record of another schema | `IllegalArgumentException` |
| A decision log whose sequence does not match the file being appended to | `IllegalStateException` |
| `Book.prefix` outside `[0, chapters]` | `IndexOutOfBoundsException` |
| A citation that does not match the book | not thrown: `Citations.verify` returns a `CitationCheck` with a reason |
| Text the analysis cannot settle | not an error: `AMBIGUOUS`/`UNRESOLVED` with candidates and evidence |
| Missing optional model files | `IOException` from `MiniLmEmbedder.open`; `Unavailable` from `BurrTokenCounter.openOrUnavailable` |

## A minimal consumer

`examples/consumer` is a standalone Maven project that depends only on
`org.dynamisengine:literarynlp:0.1.0`. `ConsumerContractTest` walks through every area above;
`ReadingSession` is the novelist demo (top question, both passages, a correction, the
retrospective change, the unchanged journal). `scripts/consumer-check.sh` builds the library from
clean, installs it into an isolated repository and builds the consumer against that jar only.
`docs/TOMOE-MAPPING.md` sketches how TheTomoeProject's occurrence reviews map onto these types;
LiteraryNLP itself does not depend on TheTomoeProject.
