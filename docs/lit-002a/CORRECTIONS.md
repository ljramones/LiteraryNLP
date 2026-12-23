# LIT-002A corrections

CLAUDE-LIT-002A started from the accepted LIT-002 handoff (`lit-002-foundations` at
`92f845fdc0345d140db883fbbc33ceff91359213`). Each defect below was first shown by a regression that fails
on a copy of that handoff. The fix then followed in its own commit, apart from performance work. Two
further defects, D2 (K5) and D3 (CLM-05), came from the independent LIT-R01 research package, which
froze the same handoff. They were added to this commission before publication.

The dated LIT-002 records in `docs/lit-002/` are kept as written. Where a correction changes what they
observed, this file says so; the earlier observation is not rewritten.

## Summary

| Id | Defect on the handoff | Fixed in | Regression (fails on the handoff) | Visible change for 0.1.0 and 0.2.0 RC users |
| --- | --- | --- | --- | --- |
| F1 | Manifest extensions were dropped on read, so they were outside the digest. An item-level critical declaration was accepted, and wrong member types were coerced (API-01 partial). | `4e9ac4f` | `ManifestExtensionsTest` (12), `ManifestCliTest` (4), consumer-v2 `PublicApiTest#manifestExtensionsRoundTripThroughThePublicApi` | Manifests with extensions get a `manifest.v2` digest and need a migration receipt to seal against an RC digest. Manifests without extensions are byte-identical (`manifest.v1`). |
| F2 | Machine-readable output varied between launches, because of the salted iteration order of `Map.of` and `Set.of`. Locale-dependent names appeared, such as native digits in generation directories and the Turkish dotless i. | `3787c19`, `eb5186f` | `CliDeterminismTest`, `JournalLocaleTest`, `ApiIterationOrderTest` | `questions --json` member order is now fixed (the values are unchanged). |
| F3 | Honorifics, names and occupation, kinship and animal nouns assigned gender. Gender also pruned candidates and filtered identity proposals. | `62634d4`, `44ff401` | `HonorificPolicyTest` (6) | Fewer genders and more candidates. One 0.1.0 consumer test that answers by position now names another person (see below). |
| F4 | The Orr/Kel prompt offered "Yes: the cutting of the rope (Kel becomes a second witness)". | `4d4604c` | `OrrKelReferentTest`, `RopeJudgmentsTest` | The recorded reading's option wording; the demo has 30 checks (27 kept + 3). |
| F5 | Inherited invariants rechecked. The equivalence harness could not see a broken travel scan, because no setting was given. | `24e3a74` | `SettingSensitivityTest`, `LeakMatrixTest` (12 × 10) | None. |
| D2 / K5 | A paragraph moved intact *within* its item aligned as EDITED (moved to the end) or SPLIT (moved to the start). A sound decision went stale and raised a notice (LIT-R01 R11-O3). | fcfcc45 | `WithinItemMoveTest` | Such moves now refold to MOVED and APPLIED, with no notice. |
| D3 / CLM-05 | "Mrs." gave FEMALE where "Mr." gave UNKNOWN for the same person. "ferryman" and "watchman" gave MALE (LIT-R01 X2-DQ, R04-X2, X3-X1). | `62634d4` (F3) | `R01GenderAcceptanceTest` on the frozen R01 inputs | As F3. |

## F1 · Lossless, private, versioned manifest extensions

On the handoff, `SourceManifest.fromCanonical` kept only the members it defined. Changing a root,
nested or hidden extension value therefore left the digest unchanged. An item-level `critical`
declaration was accepted. `provisionalKey: "yes"` was coerced to a boolean.

- **Retention.** Every extension member, at the root and on items, is kept with its exact JSON type:
  nested objects, array order, `null`, `false`, empty strings, integers within ±(2^53 − 1) and mixed
  scripts. Copies are deep and immutable. Keys that are equal only after Unicode normalisation stay
  distinct. Duplicate keys, malformed UTF-8, a BOM, fractions, and nesting or sizes over the K1
  limits are refused explicitly. Refusal messages never quote extension names or values.
- **Integrity.** A manifest with no extensions keeps the RC's `literarynlp.manifest.v1` form and
  `manifest.v1` digest, byte for byte. A manifest with extensions is encoded as
  `literarynlp.manifest.v2` and digested in the new `manifest.v2` domain. Every retained value is
  covered. Member order, layout and item order are not. Manuscript bytes are digested separately, as
  before.
- **Privacy.** Extensions are never projected. Projection digests and all ten reader channels are
  byte-identical with or without them, as the H2 matrix's new `manifest-extension` cell shows. Record
  `toString()` withholds them. Nothing public is derived from the full-input digest.
- **Compatibility.** `legacyDigest()` reproduces what the RC computed. `ManifestMigration` issues a
  `manifest-migration.v1` receipt when a recording names that old digest. The receipt states that
  values the old digest never covered are unrecoverable. `Assessments.seal` refuses such a recording
  unless the receipt verifies. No store is rewritten.
- **CLI.** `manifest <dir> [--export new-file] [--migrate digest]` reports the encoding, digests and
  counts only. It never overwrites a file.

## F2 · Deterministic output

On the handoff, 10 fresh JVMs (en-US and tr-TR) gave 6 distinct `questions --json` byte streams. The
evaluation report and the decision log varied the same way. The cause was payloads built with `Map.of`
and `Set.of`, whose iteration order is salted per launch. A journal created under Persian or Bengali
named its generation directory with native digits. Enum names were lower-cased with the Turkish
dotless i.

Payload members are now kept in key order. Summaries use a fixed member order. Names use
`Locale.ROOT`. `CanonicalJson` refuses an unordered collection of two or more elements, so no digest
can depend on a launch.

**Evidence:**
- 176 CLI outputs are byte-identical across en, en2 and tr, in 10 launches, at workers 1 and 16.
- Against the handoff, 168 of 176 are byte-identical. The 8 `questions --json` outputs are equal as
  JSON (only member order changed).

The scorer does no sorting of its own.

## F3 · Names, titles and labels establish no gender

The only gender evidence left is the text's own pronoun agreement, cited as `PRONOUN_AGREEMENT`. The
printed title stays part of the mention. Two different printed courtesy titles on one name (for
example "Mr. Penn" and "Mrs. Penn") are kept apart by a lexical `TITLE_DIFFERS` rule. That rule
compares printed words only; it infers no gender. A rank or office (Captain, Dr.) still names one
holder. No gender field is mandatory.

The historical expectations are preserved. The frozen `pairs.json` is unchanged and still scored.
`fixtures/pairs/policy-0.2.0.json` restates the one pair whose expected answer read gender from titles
(PAIR-HONORIFIC) as an abstention. `eval` reports `pairsPolicyAware` beside the historical result. The
movement is in `reports/qualification/policy-aware-0.2.0.json`:
- frozen pairs 29 → 27; policy-aware 29 of 30;
- two speaker links in bread-before-kings become abstentions, with the truth among the candidates;
- one wrong event subject in heron becomes an abstention;
- "Mr. Hale" is now also offered as Edith Hale.

**0.1.0 consumer difference.** `scripts/consumer-check.sh` runs the unmodified 0.1.0 consumer
sources against 0.2.0. It requires exactly one failure: `ReadingSessionTest` answers the "Mr. Hale"
question by position (`x2`). Because a title no longer rules a candidate out, `x2` now names a
different person. A decision recorded with the released 0.1.0 jar still replays as Arthur Hale under
0.2.0, because decisions store the chosen entity, and the log is not rewritten (step 2b).

## F4 · The Orr/Kel prompt

The first option now reads "Yes, Kel means the cutting of the rope". Choosing it resolves only what
"it" refers to. That Kel saw the cutting stays Kel's own claim, and a suspected lie is an
interpretation, not a finding. Three named demo checks were added, and the 27 original checks are kept
unchanged, including the label that the reading is recorded and the author inputs are scripted. The
three new checks:
1. no option claims a witness or a lie;
2. choosing the cutting records the referent only;
3. the unclassified reply's clauses are not promoted.

`RopeJudgmentsTest` adds a narrated sighting as a positive control.

## F5 · Inherited invariants

Rechecked on invented disposable stores. Each invariant is mapped to its tests in
[COVERAGE.md](COVERAGE.md). The H2 prefix-isolation matrix gained two hidden perturbations, a private
manifest extension and an author-approved alias for a hidden-suffix character, each with its own
canary. It is now 12 × 10 cells, all byte-identical at 1 and 16 workers.

The LIT-002 equivalence harness ran the large synthetic books without a setting. That produces no
travel findings at all, so a broken travel scan would have compared equal. The invented
`fixtures/lit002a/synthetic.setting.json` turns on travel (all three severities) and season findings,
and `SettingSensitivityTest` proves it. The harness now has 60 outputs and a byte-strict mode.

## D2 / K5 · Moves within an item (from LIT-R01)

**Cause.** `Alignment.align` diffs tokens at the anchor's old position first. A paragraph moved intact
within its own item fails that diff in one of two ways:
- moved to the end, the common prefix and suffix trim part of it away, which gives EDITED (21 of 22
  tokens retained);
- moved to the start, its words match a neighbouring paragraph across a break, which gives SPLIT.

`Alignment.relocate` already gave MOVED for both. Every existing MOVED test moved text across items.

**Fix.** When the in-place diff would answer EDITED or SPLIT, the anchor is MOVED only if all three
of these hold:
1. the old revision held its exact quote with its paragraph context only at the anchor;
2. the new revision holds that quote with that context exactly once;
3. what the diff matched at the old position is that relocated text, so the old position no longer
   holds an edited version.

If the new revision holds it more than once, the result is AMBIGUOUS and nothing transfers. Otherwise
the in-place verdict stands.

The one branch that already searched elsewhere gets the same pre-existing-twin guard. Without it, a
context change in place could move a decision onto an unchanged twin that was already there.
`Ledger.applicabilityOf` keeps a MOVED, position-insensitive premise APPLIED, with no notice. A
position-sensitive premise still recomputes its positional claim.

**Controls in `WithinItemMoveTest`:**
- R11-A moved to the end, and moved to the start, give MOVED with lineage.
- An insertion before the paragraph still gives SHIFTED.
- The cross-item move is unchanged.
- R11-B, a negation in place, still gives EDITED and STALE with exactly one notice.
- A moved and negated paragraph is not MOVED.
- A move that changes the paragraph context is not MOVED.
- Two identical paragraphs after a move give AMBIGUOUS.
- Editing one of two identical paragraphs never moves the decision to the other.
- An edit in place plus a fresh copy elsewhere is not a move.
- A context change does not jump to a pre-existing twin.
- At the ledger level, R11-A stays MOVED, APPLIED and CLOSED with no notice, and R11-B goes EDITED,
  STALE and CLOSED with one notice. Discussion closure and authority are unchanged in both, and a
  refold adds no notice.

**Compatibility.** This is a behavioural change. A journal whose decision went STALE because of such
a move refolds to MOVED and APPLIED. Its notice entries are kept, because the journal is append-only,
and they are not reissued. All 11 existing `AlignmentTest` cases pass unchanged.

## D3 / CLM-05 · Labels establish no gender (from LIT-R01)

This was resolved by F3 before the R01 package arrived. F3 removed the honorific, gendered-noun and
apposition cues, which cover occupational and status labels, kinship nouns and animal nouns.
`R01GenderAcceptanceTest` runs R01's acceptance cases on the frozen R01 inputs, copied byte for byte
into `fixtures/lit002a/r01`:
- **X2.** "Mr. Kerr" and "Mrs. Kerr" give identical cast, links, questions and journals. Kerr's only
  gender evidence is the cited "She".
- **R04 and X3.** The ferryman and the watchman have no gender, and nobody in R04 has one.
- **R12.** Halloran is FEMALE from "her", with that citation. "husband" and "mother" are labels and
  give nothing.
- **Status titles and occupational labels.** These include Lord, Lady, Sir, Dame, duke, duchess, king,
  queen, governess, seamstress, maid, postman, master, abbess, priest, widow and bride. They give no
  gender. A following pronoun decides whichever way it points, and the label never contradicts it.

This is stricter than R01's proposal, which would have kept kinship nouns such as "his mother" as
evidence. A kinship noun is a label, so it is not extrapolated to gender. The mention text and any
stated relation are kept.

## LIT-R01 findings not fixed here

The remaining findings are handed to LIT-003 in [R01-FINDINGS.md](R01-FINDINGS.md). They include
same-name identity collisions, reported speech read as narration and reworded closed discussions, each
with a reproducing test.
