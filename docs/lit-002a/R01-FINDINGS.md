# LIT-R01 findings: what LIT-002A fixed and what goes to LIT-003

LIT-R01 ("Comparative literary intelligence and prior art", 2026-12-23) froze the LIT-002 handoff
(`92f845f`) and the 0.1.0 release (`b50bdfe`), then ran invented fixtures R01–R12 and X1–X7 against both.
Its package is read-only input to this commission and is not modified here. Its baseline results
(`case-results.csv` and the corrected `case-results.v2.csv`) still describe the frozen handoff. Where
0.2.0 now behaves differently, that is recorded below, not by editing those results.

The R01 evidence ids are rows of the package's `05-Evaluation/results/case-results.v2.csv`. The inputs
these tests use are byte-for-byte copies in [`fixtures/lit002a/r01`](../../fixtures/lit002a/r01).

## Fixed in LIT-002A

| R01 | Finding | Now | Test |
| --- | --- | --- | --- |
| D2 · R11-O3 | An intact paragraph moved within its item aligns as EDITED or SPLIT, and the decision goes stale | MOVED, APPLIED, no notice. Duplicates are AMBIGUOUS or EDITED, never MOVED | `WithinItemMoveTest` |
| D3 · X2-DQ | "Mrs." gives FEMALE and "Mr." gives UNKNOWN for the same person | Identical analysis. The only gender evidence is the cited pronoun | `R01GenderAcceptanceTest` |
| D3 · R04-X2, X3-X1 | "ferryman" and "watchman" give MALE | UNKNOWN | `R01GenderAcceptanceTest` |
| D3 · R12-O6 | Halloran is FEMALE from "her" (correct before, kept) | Unchanged, cited | `R01GenderAcceptanceTest` |

## Carried into LIT-003

Each item is pinned by a test named `knownLimitation…`. The test asserts the current behaviour on the
frozen R01 input, so it counts as a pass, not a skip. It fails by design once LIT-003 changes the
behaviour, and must then be replaced by the corrected expectation.

### 1. Same-name strangers are merged silently (R01 D1 · R01-O1, O2, O6, X2)

"a second Ines Varro, the harbourmaster's grandmother" is LINKED to the first Ines Varro by name alone
(`OTHER_SAME_NAME`). No identity question is raised, and the merged entity gathers both people's
descriptions. The later bare "Ines Varro" is forced to one answer instead of being AMBIGUOUS. BookNLP
and Renard behave the same way.

- **Required in LIT-003.** A distinctness marker ("a second", "another", "a different", "the other",
  "the elder"/"the younger" plus the full name) blocks the automatic link and raises an identity
  question naming both candidates. It asserts neither SAME nor DIFFERENT. A figurative use ("she was
  another Ines Varro") must give a question or no change, never DIFFERENT. A full solution needs K4
  occurrence-level referents (already carried into LIT-003).
- **Test.** `R01FindingsForLit003Test#knownLimitationSameNameStrangersAreMergedSilently`. R01-A, the
  control where all three mentions are one person, stays linked.

### 2. Reported speech is read as narration (R01 D5 · R05-O2, R04-X1)

The content of "announced … that the northern bridge had fallen" is recorded as narrated and positive.
The narration therefore appears to assert a report that the next paragraph refutes ("The bridge
stood."). `REPORTED` stance is set only after verbs of hearing. The same happens with "told … that the
chain had broken" in R04.

- **Required in LIT-003.** The model reader populates testimony and reception. If the rules stay, the
  cheaper alternative is to abstain on speech complements rather than narrate them.
- **Test.** `R01FindingsForLit003Test#knownLimitationReportedSpeechIsReadAsNarration`.

### 3. A reworded closed discussion reopens (R01 D4 · R11-O6, INT-06)

Closure holds for a structurally identical topic. A reworded aspect of the same question ("did someone
other than Sefa get into the salt store" instead of "could anyone besides Sefa have taken the salt")
is a new topic, and it is OPEN. `Topic.overlapsUncertainly` is false, because it requires an identical
aspect.

- **Required in LIT-003.** The question producer emits a canonical aspect, or the ledger recognises
  reworded aspects, before closure can be claimed for paraphrases. Test it with LIT-003's question
  producer.
- **Test.**
  `WithinItemMoveTest#knownLimitationForLit003ARewordedAspectOpensANewTopic`.

### Other R01 observations (not regressions, recorded for LIT-003)

| R01 | Observation |
| --- | --- |
| R01-X1 | "the clerk" receives FEMALE from "her", which refers to Ines Varro. This is a pronoun-resolution error, not a label: the only evidence is still a pronoun, but the wrong antecedent was chosen. |
| R01-X2, R09-X1 | Places and ships (Kettle Lane, Meridian) are offered as person candidates for "She". |
| R12-X1 | A sentence-initial "Years" is made a named entity and receives "herself". |
| X4-X1 | CLI `cite` does not say when a match needed accent folding (`QuoteLocator.Resolved.folded`). |
| R04-X2 | "the ferryman" is not joined to "Hosk Abernay" despite the apposition. |
| R01 §1 | The text reading derives no knowledge, testimony, reception, origin or obligation from prose. The 0.2.0 ontology can express them, but nothing populates it from text (LIT-003's first gate). |

## Traceability

R01 asked for three classification changes, applied in `TRACEABILITY.csv` (see
[TRACEABILITY.md](TRACEABILITY.md)):
- **K5** was "Passed" on evidence from cross-item moves only. It is Passed again, now with within-item
  evidence (D2).
- **CLM-05** is widened from "honorific gender cue" to honorific, occupational and status labels, with
  evidence `HonorificPolicyTest` and `R01GenderAcceptanceTest`.
- **INT-06** records that closure holds only for a structurally identical topic aspect, and that a
  reworded aspect opens a new topic (R11-O6). It is carried into LIT-003.

## Claims

Following R01 §4 Q6, LiteraryNLP 0.2.0 does not claim:
- that remembering an author while reading independently is unique;
- that it understands what characters know from the text;
- that the text reading improved over 0.1.0.

It can now claim that it does not infer gender from names, honorifics, occupations or status titles,
because D3 is fixed and tested.
