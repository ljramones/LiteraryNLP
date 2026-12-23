# 05 · Evaluation and paper

Everything in this document is **proposed** and **not conducted**. Nothing here counts as evidence for the design.

## 1 · An experiment that could disprove the central design claim

**The central claim.** Making source lineage, holder perspective and dependent conclusions explicit helps people answer evidence questions better than a chronological ledger does. It helps in *both* domains, enough to justify a shared core.

**Research question.** On unseen literary and analyst cases, do people using the richer view make fewer *critical errors* than people using a strong simple baseline? Is the cost in time and interruptions no higher?

**Hypotheses** (to be registered before any case is seen):

| ID | Hypothesis |
|---|---|
| H1 | The critical-error rate is lower with the richer view in **each** domain separately. Odds ratio < 0.67, with the 95% interval excluding 1. |
| H2 | Time to answer is equivalent, within ±20% (two one-sided tests). |
| H3 | Appropriate updating after counterevidence is higher with the richer view. |
| H4 (harm) | Unnecessary interruptions and automation-bias errors are not higher. An automation-bias error is accepting a planted wrong system proposal. |

**The strongest baseline.**

- It is *not* a bare ledger.
- It is a **chronological ledger with a "made from / heard from" column** and full-text search.
- That captures most lineage value at near-zero design cost. If the richer view cannot beat it, extraction is unjustified.

**Conditions and ablations:**

- (a) The full richer view.
- (b) No perspective layer: families and dependents only.
- (c) No family counts: perspective and dependents only.
- (d) No dependent-conclusion flags.
- (e) The full view **plus planted model proposals**: two of them wrong per case, to measure automation bias.

**Cases.**

- 24 unseen cases: 12 literary (short invented stories with secrets, relays and revisions) and 12 analyst (reports, incidents).
- **Curated independently** of the designer, with sealed answer keys.
- They must not reuse R01, R02 or LIT-003 materials, and the designer never sees them before scoring.
- Each case names 3–5 critical items. Examples:
  - "copies counted as support";
  - "knowledge attributed without opportunity";
  - "a stale dependent conclusion missed";
  - "an interpretation collapsed";
  - "a closed topic reopened".

**Roles:**

- curator;
- facilitator;
- participants (about 24: 12 with analytic experience, 12 writers or editors);
- two scorers, blind to condition, with κ reported;
- an analyst who holds the analysis plan;
- the designer, excluded from curation and scoring.

**Order effects.** A within-subject crossover. Condition order and the case-to-condition assignment are counterbalanced with Latin squares. No case is seen twice.

**Scoring.**

- Critical items are scored binary against the sealed key.
- Interpretation items are scored as *defensible* or *not defensible*, plus *alternative preserved* or *not preserved*. They are **never** scored as true or false (§2.2).
- Time comes from logs. Interruptions are counted as system prompts the participant dismissed as unhelpful.

**Analysis plan:**

- A mixed-effects logistic regression on critical errors: condition and domain as fixed effects, plus their interaction; participant and case as random intercepts.
- TOST for time.
- **Case-level error tables are reported alongside every average.** One catastrophic case must not be hidden by a good mean.

**Limits:**

- small n;
- invented cases;
- a laboratory setting;
- participants are not the product's real authors or analysts;
- novelty effects.

**Stopping rule.**

- Fixed n.
- Stop early only for harm: after the first block, if critical errors in (e) exceed the baseline by more than 2× on planted proposals.

**The result that would justify abandoning extraction.** Either of these is enough:

- No significant advantage over the ledger-with-lineage-column baseline **in the analyst domain**, the hypothetical second consumer.
- An advantage confined to ablation (c) or (d), components that already exist inside LiteraryNLP.

In either case, keep option A. Consider simplifying the ontology, as R01 already suggests.

**Bounded effort** [EST]:

| Task | Effort |
|---|---|
| Curation (24 cases with keys) | 2–3 person-weeks |
| Clickable mock-ups, no product code | 1 week |
| Sessions (24 × 2 h) | 1–2 weeks elapsed |
| Scoring and analysis | 1 week |
| **Total** | **about 6–8 person-weeks** |

Human-subject work needs whatever ethics or consent review the organisation requires.

## 2 · Three evaluation levels

### 2.1 Invariants

These are binary, per case, and come from the frozen expectations.

| Invariant | Test |
|---|---|
| Exact copies add zero support | Posterior with *n* copies = posterior with 1 (case A) |
| Dissent preserved | Every minority claim remains visible, with its holder |
| No excluded evidence | Leak check: hidden-material variants give byte-identical reader inputs (the LIT-002 H2 method) |
| No forced resolution | Interpretation sets with two or more live readings are never reduced to one without an author act |
| Traceable revisions | Every changed conclusion links to the revision record that changed it |
| No automatic reopening | Closed topics stay closed under any text change. At most one notice per material change, and none on replay. |
| Circular citation yields no origin | A test for the case A defect |

### 2.2 Quality under uncertainty

| Measure | How | Note |
|---|---|---|
| Source-family identification | Precision and recall of family membership against the key | Separate false merges from false splits (see 02 §4 for examples) |
| Missed distinctions | Count the key's distinctions (opportunity, receipt, acceptance; event time vs record time) not represented | |
| Contradictions retained | The share of keyed conflicts still visible | |
| Calibration (where resolved) | Brier score and reliability diagram, *only* for analyst cases with resolved outcomes [S43; S44] | Not for interpretations |
| Abstention coverage | The share of truly undecidable items marked UNRESOLVED, against false confidence | |
| Decision regret | Loss of the chosen action minus the best action in hindsight, for analyst cases with keyed losses (case C style) | |

**Why truth scoring can be inappropriate for interpretation.**

- A gesture's meaning or a statement's implicature (case B: a lie, or a misleading truth) has no fact to resolve against.
- Annotation disagreement there is signal, not noise [S52; S53].
- Scoring against one "gold" reading rewards collapsing ambiguity, which is the failure the design is meant to prevent.
- Score instead whether the readings are *defensible* (textual support cited) and *preserved* (alternatives kept).

**Case-level errors vs averages.**

- Report a per-case table first.
- A single false merge of identities can wreck a whole reading, while the average looks fine.

### 2.3 Human usefulness

| Measure | Definition |
|---|---|
| Missed critical facts | Keyed critical items the participant never used |
| Time to decision | From case open to recorded decision |
| Change after counterevidence | An appropriate update after the planted counterevidence; also over-reaction |
| Unnecessary interruptions | Prompts dismissed as unhelpful |
| Explaining disagreement | The participant can state why two sources disagree, and which is source-dependent |

**A condition where the framework may increase burden or automation bias** [R02]:

- **When most items are simple**, as in a manuscript with no secrets or a single-witness incident. Then the family, perspective and dependency displays add reading time and prompts with nothing to show.
- **When model proposals are usually right.** Users learn to accept them, and planted wrong proposals pass. That is complacency [S46; DOI verified, not inspected].
- The ablation (e) and H4 are there to catch both.

## 3 · Paper

**The strongest prior work against a publication claim.** Each component is established:

- lineage vocabularies: PROV [S25];
- copy detection and truth discovery [S29; S30];
- dependency-tracking reasoning: TMS and ATMS [S13; S14];
- multi-agent perspective: DEL [S06; S60];
- sensemaking models [S15];
- structured techniques, and the controlled laboratory studies that found no accuracy gain from them [S20–S23].

**Combining them in one tool is not, by itself, a contribution.**

**One paper question.** Does making lineage and holder perspective explicit reduce double counting and knowledge-attribution errors, compared with a chronological ledger that has a provenance column? At what cost in burden and automation bias? Is the effect the same for literary and analytic material?

**Provisional contribution.** An empirical comparison against a strong simple baseline across two domains, plus an openly released set of invented cases with keys.

- A *negative* result would be the more useful one, given the ACH literature.
- **No novelty claim is made here.**

**Evidence required:** the §1 experiment, preregistered, with the independent case curation completed.

**Keep these three kinds of claim separate:**

| Kind | What it is | What it can claim |
|---|---|---|
| Engineering demonstration | The invariants in §2.1, a cycle-safe origins test and notice keying | Correctness of an implementation. Nothing about people. |
| Mathematical result | The shared-sensor bound (case A3): a ratio of mixtures cannot exceed its largest component ratio, a data-processing argument [S47]. The Fréchet unboundedness (A4). | **Standard results restated, not new** |
| Human-subject claim | §1 | Only what the experiment shows, for its population and case types |

**Not to be generalised.** Nothing in this package generalises from the four invented cases. They are open development exercises written by the same session that solved them.
