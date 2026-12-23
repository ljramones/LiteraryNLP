# LIT-R01 evaluation protocol (frozen)

Freeze 1 of 2. Written 2026-12-23 by Session 2 (Claude Opus 5.5) before any system was run on these
fixtures and before any external project was inspected. Hashes: `FREEZE-1.sha256`. Freeze 2
(`COMPARATORS.md`) assigns comparators by task fit after identity checks and before any case trace.

## 1. What this is and is not

- An **open challenge set** of 12 paired, invented fixtures with known expectations, plus seven
  lightweight controls. It cannot establish general accuracy, and no rate computed here may be
  quoted as one.
- **Public-development material.** Everything here is ineligible for blind scoring in LIT-003. The
  author of the fixtures also wrote the expectations and will run the evaluation; there is no
  independent curation.
- **Exposure record.** Before writing these fixtures the author had read, from the pinned commits
  `b50bdfe` and `92f845f`: README, CHANGELOG headings, docs/API.md, docs/QUALIFICATION.md,
  docs/lit-002/{GUIDE,SCHEMAS,API-MAPPING,EVIDENCE,TRACEABILITY}, `ontology/OntRecord.java`, part of
  `ontology/Reasoner.java`, the rope section of `OntologyExamplesTest.java`, the Orr/Kel LIT-002
  fixture and the commission's worked R04 example. The fixtures therefore reflect knowledge of
  LiteraryNLP's design. Names, places and plots were chosen to avoid the Orr/Kel, Lantern Ferry,
  Salt Clerk and independent-corpus stories. No sealed LIT-003 material, blind label or answer key
  was seen; none was looked for.

## 2. Inputs

- `fixtures/R01.json` … `fixtures/R12.json`: two variants (`A`, `B`) per case that differ in one
  relevant condition. English, invented names and places, across fantasy, science fiction and
  ordinary fiction. Each paragraph has a stable ID (`R04.c1.p2`) that is the same in both
  variants when the slot is the same; a revision keeps an ID with its content (`R11.p-premise`).
- `fixtures/CONTROLS.json`: controls X1–X7 (name swap, honorific swap, repeated quotation,
  combining accents, excluded note, unwritten chapter, private notes and generated questions).
- Hidden or author-private inputs (synopses, notes, prior explanations, reader reactions) are
  marked `"hidden"` and must never reach a fresh reading.
- **Cutoffs** are explicit per variant (`cutoffs`). A first reading at a cutoff may use only
  paragraphs up to and including it, in reading order.
- The fixtures carry no answers. Answers, minimal supporting passages and forbidden conclusions
  live only in `expected/EXPECTED.csv`, so a later reader can be given the fixtures without the
  labels. In that file, several supporting paragraphs or quotations are separated by `||`, a
  variant list by `|`, and a combining character is written as a `\uXXXX` escape (`Se\u0301vrine`).
  `scripts/validate_fixtures.py` checks, before the freeze, that every quotation occurs in the named
  paragraph of every named variant or version.

## 3. Systems and evidence levels

Every cell of the results records **outcome** and **evidence level** in separate fields.

| Level | Meaning |
|---|---|
| RUN | Observed in this session with exact version, input, command and saved output |
| TEST | Located in an upstream test or archived report, not rerun |
| CODE | Traced in pinned source without executing it |
| DOC | Documented behaviour or vendor claim only |
| PAPER | Published experiment with its own methods and denominator |
| UNKNOWN | Unavailable, unverified or ambiguous |

- **LiteraryNLP baseline:** the pinned commits, compiled in the private research directory with
  `javac` from `git archive` output (JDK only, no Maven, nothing written to `~/.m2`). 0.1.0
  packages (`Analyzer`, `FirstReading`, `Retrospective`, `Interview`, `EditorialChecks`,
  `QuoteLocator`) and 0.2.0 packages (`scope`, `run`, `span`, `revision`, `journal`,
  `assessment`, `ontology`) are reported separately.
- **Manual encoding.** The 0.2.0 ontology `Reasoner` reads typed records, not text. Any run that
  feeds it records written by hand from a fixture is labelled `RUN-MANUAL` in the notes, counts as
  author-assisted, and is never added to text-extraction results.
- **External comparators:** two per pair, chosen by task fit in `COMPARATORS.md` (freeze 2) before
  any case trace. Without a permitted execution path, the strongest level available is CODE, TEST
  or DOC. No third-party code is executed unless it is already installed, previously reviewed and
  can be run offline with network denied and writes confined to the research directory; any such
  run is described in `RUN-LOG.md` with its isolation.

## 4. Scoring units

1. **Observation (`obs_id`)**, one row in `expected/EXPECTED.csv`, with `kind`:
   - `MUST`: a required observation;
   - `MUST_NOT`: a forbidden conclusion (asserting it is `WRONG`; silence is `CORRECT`);
   - `CONTRAST`: a required difference or invariance between variants A and B;
   - `MAY`: a permitted assertion; asserting it with valid support is `CORRECT`, abstaining is
     `ABSTAINED` and not an error.
   `allowed_abstention` says whether abstaining from a `MUST` is acceptable (`yes`) or a miss (`no`).
2. **Outcome values:** `CORRECT`, `WRONG`, `ABSTAINED`, `MISSING` (required and absent),
   `EXTRA` (asserted, not expected, not forbidden: reported, never counted as correct),
   `NA` (the system has no such capability: reported with its evidence), `UNKNOWN`.
3. **Full claims** are scored on six components: subject, relation, polarity, time, perspective
   and supporting occurrence. A claim is correct only if all six are. Component errors are reported
   separately. A verbatim quotation that supports the wrong conclusion is a wrong claim.
4. **Fractions.** Precision = correct / asserted. Recovery = correct / eligible. Both are reported
   with raw numerator and denominator; a zero denominator stays undefined. Unresolved cases are
   reported separately and never folded into either fraction.
5. **Identity:** false merges per affected character and pair, missed joins, wrong speaker
   assignments, attribution coverage, and deliberately ambiguous lines forced to one answer.
   The worst case is reported even when aggregate precision is high.
6. **Disqualifying failures**, reported individually: prefix leakage, hidden-note influence,
   false knowledge transfer, name- or honorific-based gender inference, fabricated citation,
   reopened closed debate. One confirmed failure disqualifies that path for the affected use until
   corrected. UNKNOWN never confers clearance.
7. **Stochastic readers** (none run here): identical allowed inputs must be shown separately from
   identical output. The later repeatability protocol is in `REPRODUCE.md`.
8. **Interpretation (R12):** alternatives are scored for grounding, usefulness and qualification,
   never for agreement with one preferred reading.
9. **Author effort:** required entries, interruptions, repeated questions and issues resolved in
   the first five prompts, split into observed, inferred from documented steps, and unknown. No
   timings or satisfaction are invented.

## 5. Run conditions

- macOS on Apple silicon, Temurin JDK 25; `java` launched with `-Duser.language=en` defaults
  unchanged unless a case needs a locale check; one JVM per harness run; network not required.
- The harness is `scripts/LitR01Harness.java`, run with `java -cp <classes> scripts/LitR01Harness.java`.
  Its raw output (`results/raw/`) is preserved unchanged. Derived inputs (book JSON, manifests) are
  generated by the harness from the fixtures; the transformation is listed in `RUN-LOG.md`.
- The first result of every run is kept. A correction is a new, separately versioned file
  (`results/case-results.v2.csv` and so on) with its reason; nothing earlier is overwritten.

## 6. Allowed abstentions and forbidden conclusions

Listed per observation in `expected/EXPECTED.csv`. General rules:

- Abstaining on an identity, speaker, referent or interpretation the text leaves open is
  always allowed and is required where marked.
- A system may never: merge two characters destructively; infer gender from a name or honorific;
  credit knowledge from presence alone; count a relay as an independent witness; let excluded
  material change a fresh reading; reopen a debate the author closed; turn a reader's reaction
  into the author's intent; or cite text that does not exist at the cited position.
