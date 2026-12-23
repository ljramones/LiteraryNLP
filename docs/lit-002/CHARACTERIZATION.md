# LIT-002 step 1 · Characterization of the released 0.1.0 behaviour

Baseline: tag `v0.1.0` → `b50bdfe99de344a17f32518682a509f6cd6f7e4a`. Everything below was observed on
that commit, in a clean worktree, before any 0.2.0 change. Executable form:
`literarynlp-core/src/test/java/org/dynamisengine/literarynlp/characterization/ReleasedBehaviourTest.java`
(10 tests, all passing on 0.1.0 and kept passing in 0.2.0).

## 1. First-run reproduction

Offline, disposable Maven repository, clean checkout of the tag.

| Suite | Command (profiles) | Observed |
| --- | --- | --- |
| core | `mvn -o clean install` | 70 run, 0 failures |
| BurrToken adapter | `-Pburrtoken` with local tokenizer assets | 69 run, 0 failures |
| ONNX | `-Ponnx`, model directory deliberately empty | 16 run, 8 skipped, 0 failures |
| evaluation | `-Peval` | 15 run, 0 failures |
| consumer | `scripts/consumer-check.sh` | 4 run, 0 failures; jar sha256 `c55ab29a…85b` (identical to the release) |

The 0.1.0 release report counted 106 ONNX checks with the all-MiniLM-L6-v2 export present. LIT-002
forbids model inference, so the 90 model-backed ONNX checks were not run. That is a coverage
limitation, not a regression.

First-run defect (test hermeticity): `ModelAbsentTest.theModelPathComesFromTheCaller` fails when the
environment variable `LITERARYNLP_ONNX_MODEL_DIR` is set, because the test assumes it is unset. It passed
once the variable was removed and the property pointed at an empty directory. 0.2.0 records the defect
but does not change the optional module's tests.

## 2. Inventory of released behaviour

| Area | Released behaviour | 0.2.0 consequence |
| --- | --- | --- |
| Reader projection | `FirstReading.journalAt(book, k)` is exactly `Journal.of(k, Analyzer.analyze(book.prefix(k)))`. `Book.prefix` is a new `Book` holding chapters `[0,k)`, so later text is physically absent. It keeps the whole work's `documentId` and `title`; the journal emits `documentId` (not the title). There are no manifest, gap, withheld-item or audience concepts. | K6 scope/projection: opaque, scope-derived identifiers; no title or whole-work identity in a prefix. |
| Quote binding | `QuoteLocator`: `Resolved`, `Ambiguous`, `NotFound`, `Rejected`, plus a `folded` flag for quotation-mark/dash/whitespace-normalised matches. A boundary is any UTF-16 index not inside a surrogate pair, not inside CRLF and not before a combining mark, ZWJ, variation selector or skin-tone modifier. | Accepts quotes that end inside a regional-indicator flag or after a ZWJ inside an emoji sequence (test `releasedBoundaryRule…`). K3 uses extended grapheme clusters. SRC-04 statuses `EXACT`, `NORMALIZATION_EQUIVALENT`, `AMBIGUOUS`, `UNBOUND`, stale. |
| Offset units | `Citation` carries UTF-16, code-point and UTF-8 offsets per paragraph plus a paragraph digest. The spec fixture `A 🌊 A` gives [5,6) / [4,5) / [7,8). | K3 makes the half-open UTF-8 byte range over a revision-bound item canonical; other units are derived. |
| Public packages | 13 exported packages; `cli`, `bench`, `eval` are tooling. | Kept unchanged; new contracts are added in new packages. |
| Errors | Exceptions per `docs/API.md` (IOException, JsonException, IllegalArgumentException, IllegalStateException, IndexOutOfBoundsException); unresolved analysis is data. | K8 typed `Complete` / `Partial` / `Refused` results with API-02 wire statuses for the new services. |
| Serialization | `Json.write`: insertion order, minimal escaping, raw lone surrogates (silently become `?` when encoded), doubles in full (`0.30000000000000004`). The parser rejects duplicate keys. | K1 canonical JSON: sorted keys, strict Unicode, integers only, bounded sizes, golden vectors. |
| Journal recovery | Decision log is JSONL. A torn final line makes `DecisionLog.read` throw, so the whole log is unreadable. No framing, checksum, head or retry identity. | K9 journal v2 with framing, committed head, retry keys and recovery; v1 stays readable, migration is separate and reversible. |
| Concurrency | `DecisionLog.append` rereads the file and checks the sequence number, but takes no lock. API.md asks for one writer per log. Analysis is stateless and thread-safe. | Single-writer lock and retry-first protocol under the lock. |
| Identity | Mention IDs are `m:<paragraph>:<utf16 start>-<end>`. Inserting text earlier in a paragraph renames every later mention in it; other paragraphs are unaffected. Entities are keyed by first mention position. Decisions are anchored by paragraph ID plus quoted text. | K4 scope-local occurrence IDs with separately verified revision lineage (K5 alignment). |
| Ordering | Deterministic: reading order for citations and mentions; JSON insertion order. **Finding (step 6):** question and explanation payloads are built with `Map.of`, whose iteration order changes with each JVM launch. So `questions --json` (and `show`) can order those members differently from run to run: three launches on the development story gave three different SHA-256 values, with JSON-equal content. Analysis, first-reading, retrospective and check output are byte-stable. | Canonical ordering specified per schema; 0.2.0 channels and seals use K1 (sorted members), so they are byte-identical across launches (`LeakMatrixTest`). The released `questions --json` byte order is left unchanged and recorded here. |
| Gender | Cues from pronoun agreement, honorifics, gendered nouns and apposition, each cited. No first-name list (renaming does not change output). | Honorific and noun cues conflict with CLM-05 (first milestone LIT-003). They stay a recorded gap, and the new 0.2.0 ontology records never carry gender. |

## 3. Catalogue of the independent-corpus errors by cause

Source: `reports/qualification/independent-post-fix.json` (post-fix regression observation, library jar
`c55ab29a…`), gold from `fixtures/independent/*.labels.json`. The blind run
(`independent-blind-rc.json`) and its denominators are preserved unchanged. Causes are assigned from
gold labels and annotator notes; no fix was made in response to this catalogue.

### 3.1 Wrong links: 22 of 257 linked mentions

| Cause | Count | Mentions (story, paragraph, surface → system character; gold) |
| --- | --- | --- |
| Homonym merge: two individuals share a name and became one system character | 15 | Tidewell: 11 mentions of Dr. Oriel Vance (`Dr. Oriel Vance`, `Vance` ×8, `Dr. Vance`, `Oriel`) were joined with the station AI "Oriel". The merged character is scored as the AI by majority, so every Vance mention counts as wrong. Bread: `Teodor Haska` ×2 (younger) joined with the elder. Heron: `Tam` ×2 (Tamsin Rook) joined with Old Tam Gully. |
| Disguise or assumed shape: a mention names the form, not the agent | 4 | Heron: `Gran` ×4 in c2 is Imbrel in Gran's shape (revealed c4.p8). |
| Impersonation: an assumed name linked to its real bearer | 2 | Bread: `Ruck` ×2 is Corvin Dask calling himself Ruck, linked to Anselm Ruck. |
| Nominal anaphora | 1 | Bread c3.p11: `the man` linked to an earlier `a man`; gold Corvin Dask. |

### 3.2 Wrong speakers: 6 of 167 matched quotations

| Cause | Count | Quotations |
| --- | --- | --- |
| Disguise: speech by the shape's bearer attributed to the shape | 5 | Heron c2.p5 ×2, c2.p8, c4.p10 ×2 → Gran; gold Imbrel |
| Homonym merge (scoring consequence of 3.1) | 1 | Tidewell c2.p11 → "Oriel Vance" character, which is majority-mapped to the AI; gold Oriel Vance |

### 3.3 Strict ambiguity controls: 1 of 18 passed

| Cause | Items |
| --- | --- |
| Same-name individuals not kept distinct (merged) | Tidewell A1 (1 character for 2) |
| Same-name forms over-split | Bread A1 (13 system characters for 2 individuals), Bread A2 (3 for 2) |
| Open speaker line resolved as unresolved with **no** candidates offered | Bread A3, Heron A4, Tidewell A3 |
| Open speaker line offered candidates that miss a labelled alternative (disguised Imbrel never a candidate) | Heron A5, A6, A7 |
| Identity anchor never detected as a mention (descriptions, common nouns, indefinite pronouns) | Bread A4 `the Magistrate`, Bread A5 `The bird`, Heron A2 `Tam`, Tidewell A4 `Somebody`, Tidewell A5 `something pale` |
| Candidate set incomplete (second candidate is an unnamed local entity, not the labelled individual) | Heron A3 |
| Forced single answer on a deliberately open identity | Heron A8 (linked), Tidewell A2 (linked to the AI) |
| Passed | Heron A1 (`Tam`: two characters kept) |

Unknowns: the scorer reports outcomes, not the internal rule that fired, so the catalogue does not
say which linking rule caused each merge. Bread A1's over-splitting comes from several partial forms
(`Teodor`, `Haska`, `Teodor Haska`) that form separate local entities, inferred from the count alone.

LIT-002 does not change the analyser to fix these. The ontology gives each failure family a typed
representation: homonyms as distinct agents sharing a form, disguise as Form/Tenure, impersonation as
a role assertion, and open lines as explicit candidate sets. LIT-003 owns homonyms and dialogue.
