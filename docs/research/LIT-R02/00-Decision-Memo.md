# 00 · Decision memo: LIT-R02

**The question.** Should LiteraryNLP eventually consume a general-purpose reasoning framework, shared with analytic work?

## Recommendation now

**No extraction.** Keep reasoning inside LiteraryNLP (option A), and make three small in-place changes:

1. **Cycle-safe source origins.** `Reasoner.origins` counts a citation loop as two independent origins. Flag the cycle instead, and add the missing test.
2. **One notice per material change.** Today a premise that is moved and *then negated* triggers a notice only for the move. The negation, the more important change, is silent.
3. **An import-boundary test.** It freezes today's four couplings between the reasoning packages and the manuscript packages, so a later extraction costs no more than it does now.

**The smallest part worth sharing, if a second consumer ever appears:**

- `contract` (records and digests), then `journal`.
- A W3C PROV export of lineage only, if exchange is demanded.

**What must stay domain-specific:**

- author authority and the interview;
- reader audiences and cutoffs;
- interpretation sets;
- every probability, loss or value-of-information calculation.

**What would justify extraction:**

- a second, real product committing to the contracts;
- measured duplication of a contract across products;
- the experiment in [05](05-Evaluation-and-Paper.md) showing a gain over a ledger that has a provenance column.

**Would an external service ever pay for itself?** Not for reasoning. Possibly for a multi-user provenance registry.

## Why

1. **What transfers already exists, and what a second domain needs, this product does not.** The concepts that survived the transfer test were records, time axes, revision, flagged dependents and erasure. LiteraryNLP 0.2.0 already implements all of them. A replication domain needed effect-size intervals, shared-process dependencies and defeasible lineage, none of which a literary reading uses ([change log](03-Cases/D-Transfer-Change-Log.md)).
2. **Structured reasoning formats have not been shown to make analysts more accurate.**
   - In laboratory tasks, ACH training gave no accuracy gain (Mandel et al. 2018) and no coherence gain (Karvetski & Mandel 2020).
   - In the 2018 study's single task (50 early-career UK analysts; error measured against computed Bayesian posteriors), pooling the analysts' coherentized judgments cut error by 61%. That describes a pooled estimate, mostly an averaging effect. It is not evidence about individual judgment or real outcomes ([01 §1](01-Research-Synthesis.md)).
   - The defensible case for structure is *auditability and lineage*, which LiteraryNLP already offers ([01 §1](01-Research-Synthesis.md)).
3. **Independent corroboration cannot be computed from structure alone.**
   - With unknown dependence, twelve positive reports support anything from nothing to near certainty. The per-report reliabilities do not bound it ([case A4](03-Cases/A-Twelve-Reports.md)).
   - The binding problem is *discovering* lineage: paraphrase, translation, shared instruments. That is a statistical and text-matching task, not a reasoning core.
4. **The bottleneck is reading, not reasoning.** Nothing populates the 0.2.0 ontology from text. A shared engine would improve no reading. LIT-R01 reached the same conclusion; the two studies are not independent.

## Strongest counterargument

The case A defect is general reasoning logic living in a literary package. An independently tested shared core is the kind of thing that catches it. Coupling grows with each release: `OntologyStore.View` is typed by literary audiences, and premises are anchored on manuscript spans. Waiting therefore makes extraction dearer.

**Response.** Fix the bug where it lives, and freeze the coupling with a test. That keeps extraction cheap without paying for it now.

## A concrete example

A dock clerk logs "pallet received 15:40". Eleven records follow:

- copies;
- a paraphrase;
- a translation and a back-translation;
- a daily report claiming "multiple sources confirm";
- two analyst notes citing each other.

The clerk then privately withdraws the entry.

| | Answer |
|---|---|
| A chronological ledger | lists twelve "received" records |
| The richer design | one source family, privately withdrawn |
| LiteraryNLP 0.2.0, given only the citation loop | **two** origins (the defect) |

**Illustrative odds.** Prior 0.20, P(+|H)=0.8, P(+|¬H)=0.1:

- One report gives a posterior of 0.67.
- Twelve copies also give 0.67.
- Twelve truly independent reports give 1 − 6×10⁻¹¹.

The decision should turn on how many independent families exist, not on twelve.

## Changes to LIT-003

These are optional; R02 is not a release prerequisite.

- **The model reader should emit "heard from" or "made from" for every attributed claim**, so origins have inputs.
- **Paraphrase and translation matches stay *proposals*** until confirmed. A similarity score never merges claims.
- **A missing time anchor should mean UNRESOLVED, not UNRELATED.** `compare` currently splits identical claims when one side lacks a date.
- **Score readings for defensibility and preserved alternatives, never for truth against one gold reading.**

## One next decision

**Approve, or log as named known limits, the three in-place changes above before LIT-003 starts populating the ontology.** Otherwise LIT-003 will measure a model reader on top of a known double-counting bug.
