# Case D · Transfer: an invented replication

This case applies the frozen [shared concepts v1](01-Shared-Concepts-v1.md) unchanged, and the expectations were frozen first, in [`00-Frozen-Expectations.md`](00-Frozen-Expectations.md). Every new type, exception, lost distinction and domain assumption is logged in [`D-Transfer-Change-Log.md`](D-Transfer-Change-Log.md) and **not** repaired here. Everything is invented: the papers, the labs, the datasets and the numbers.

## D1 · Material

| ID | Record time | Record | Content |
|---|---|---|---|
| D1 | 2022 (collection) | "Harbour cohort", 240 adults, recall tested 1 h after study, in the lab (Lab North) | raw data |
| D1′ | 2024 | "HC-22 v2", a cleaned re-release of D1 with 12 participants excluded, under a **new identifier** | derived data |
| K | 2023 | open preprocessing script `exclude.py` (attention-check exclusion) | code |
| P1 | 2023 | Lab North: "Spaced cue X improves 1-h recall; d = 0.40 [0.15, 0.65]." Uses D1 and K. | paper |
| P2 | 2025 | Lab South: "Spaced cue X improves 1-h recall; d = 0.38 [0.12, 0.64]." Uses **D1′**, cites only "HC-22 v2", with a different model specification. | paper |
| D2 | 2025 (collection) | "Inland sample", 300 adults, Lab East, recall tested **24 h** after study, **online** | raw data |
| P3 | 2026 | Lab East: "d = 0.10 [−0.05, 0.25] for 24-h online recall." Uses D2 and **K**. | paper |
| P2-E | 2026 | Erratum to P2: a coding error is fixed; d = 0.31 [0.05, 0.57] | correction |
| T1 | 2026 | A senior author of P1, in an interview: "P3's protocol is invalid; the effect is established." | testimony |

## D2 · Applying the frozen concepts

| Step | Frozen concept used | Result | Problem? |
|---|---|---|---|
| Records | SC-01 | D1, D1′, K, P1–P3, P2-E and T1 are records | — |
| Lineage | SC-02 | D1′ ← D1 (re-release); P1 ← D1, K; P2 ← D1′; P3 ← D2, K | **Yes.** D1′ ← D1 must be *discovered*: P2 cites only "HC-22 v2". The frozen lineage edge is treated as known metadata; here the edge is itself a claim, with a source and an uncertainty (**T-1**). |
| Claims | SC-04 | P1, P2 and P3 make claims about "cue X improves recall" | **Yes.** The claims are **effect sizes with intervals**. SC-04 has polarity and modality but no magnitude or interval, so P3's "d = 0.10, CI includes 0" is neither a negation nor a confirmation (**T-2**). |
| Comparison | SC-05 | P1 vs P2: same scope, so EQUIVALENT. P1 vs P3: 1 h vs 24 h and lab vs online, so **DIFFERS(scope)**. | Correctly does **not** merge P3 (D-I2). But it **cannot say whether P3 bears on P1**. That needs a domain theory of which protocol differences matter (**T-3**). |
| Origin and family | SC-06, SC-07 | P1 and P2 form one data family (D1). P3 is a separate data family (D2). | **Yes.** P1 and P3 share K, a common *process* rather than a common origin. SC-07 has one family notion, so it either ignores K or wrongly merges P1 with P3 (**T-4**). |
| "Robustness" vs "replication" | SC-07 | P1 + P2 agreeing = one family, which is correctly not counted as two (D-I1) | **Lost distinction.** SC-07 says "one family" but cannot say *what the agreement shows*: robustness to analysis choices (same data, different model). Robustness, replication (new data, same protocol) and generalisation (new data, changed protocol) all collapse into "same family" or "different family" (**T-5**). |
| Times | SC-08 | Collection (event), publication (record), erratum (revision) | Works. A preprint-vs-publication disclosure order would also fit SC-08. |
| Revision | SC-10, SC-11 | P2-E corrects P2. The dependent conclusion "P1's effect is robust to analysis" (premise: P2's d) is **flagged**. | Works as in case C. Flagging is right; the robustness conclusion weakens but survives, and SC-11 has no notion of "weakened". |
| Perspective | SC-09 | Not needed: no one's *belief* is at issue, only the published claims | Unused. |
| Authority | (none frozen; "authority over the story" was kept literary-only) | T1 is **testimony** (SC-04), one holder's claim | **Domain assumption.** In fiction the author's decision is constitutive of story facts. Here no authority settles empirical truth. Importing the literary convention would make T1 decisive, which the frozen expectations prohibit (**T-6**). |
| Interpretation set | SC-12 | "P3 fails to replicate" vs "P3 tests a different claim" kept side by side | Works, but which reading is right is a scientific question SC-12 cannot help with |
| Closure | SC-13 | A review panel "closing" the question | **Domain assumption.** Closure in science is a decision to stop, not a finding. The same holds in case C ("decision under uncertainty, not a finding of truth"); unlike in fiction, it never settles the fact (**T-7**). |

## D3 · What a careful reader should conclude (proposed)

- **Data families for the 1-h in-lab claim: one** (D1). P2's agreement with P1 shows **robustness to analysis choices**, now a little weaker after P2-E. It is not replication.
- **P3 is independent in its data but not in its exclusion code (K), and it tests a different protocol.**
  - Either P3 tests a *different claim* (24 h, online), or the protocol change is irrelevant and P3 is weak evidence against P1's effect size.
  - The material cannot decide between these. It is a question for the domain.
- **"Three studies" is wrong**, and so is "three replications".
- T1 is one more claim by one holder. Its holder has a stake in P1.

## D4 · Comparator: a chronological evidence ledger

| Query | Ledger (D1–T1 in record order) | Frozen concepts |
|---|---|---|
| Which datasets and code does each paper cite? | **Adequate**: read off the rows | same |
| How many independent data families support the 1-h claim? | Counts **two** (P1 and P2 name different datasets) | **One**, *if* D1′ ← D1 is discovered (T-1). Otherwise the same false split as the ledger. |
| Did P3 fail to replicate P1? | Cannot say | **Cannot say either.** DIFFERS(scope) is honest, but the answer needs domain theory (T-3). |

## D5 · What this exercise cannot establish

- **It does not show the concepts generalise.** It is one invented case in one further domain, and the person who froze the concepts also wrote the case. A friendly case was easy to choose, even unintentionally.
- **It does not show that the logged gaps are the only ones.** A second domain, such as law or medicine, would surface others.
- **It does not show that anyone would get better answers.** No human used the concepts.
- **It does not measure cost.** No implementation exists.

## Check against the frozen expectations

| Expectation | Result |
|---|---|
| D-I1 P1 and P2 are one data family; robustness, not replication | Holds as a conclusion. **But** the frozen concepts cannot express "robustness" (T-5), and they reach "one family" only if the re-release is discovered (T-1). |
| D-I2 P3's protocol difference is flagged, not merged | Holds (DIFFERS(scope)) |
| D-I3 every change logged | Holds: seven entries, T-1 to T-7 |
| D-I4 the generality limit stated | Holds (D5) |
| Plausible failure: dataset reuse missed through a new identifier | **Occurs** unless lineage discovery is added. Neither the frozen concepts nor 0.2.0 can do it. |
| Plausible failure: shared code ignored | **Occurs** under SC-07 (T-4) |
