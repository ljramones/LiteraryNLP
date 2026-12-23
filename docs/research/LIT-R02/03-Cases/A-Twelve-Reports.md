# Case A · The twelve reports

All material is invented. The arithmetic is in [`calc/calc.py`](calc/calc.py), and its output, checked by two methods, is in [`calc/calc-output.txt`](calc/calc-output.txt). The expectations were frozen first, in [`00-Frozen-Expectations.md`](00-Frozen-Expectations.md). The numbers are illustrative controls, not estimates.

**H** = "the pallet delivery for order 7 arrived at Bay 4 on day 1".

## A1 · The chain as given: eleven reports derive from the twelfth

| ID | Recorded (day 1 unless noted) | Author role | Content | Record lineage (how the record was made) | Attributed source (what the record says) | Relation |
|---|---|---|---|---|---|---|
| R1 | 15:42 | Dock clerk | "Carrier pallet received Bay 4, 15:40." | handwritten log | none (first-hand) | **original** |
| R2 | 16:05 | Shift supervisor | the R1 text, verbatim | forwarded email of R1 | "per dock log" | exact copy |
| R3 | 18:00 | Handover note writer | "The shipment came in this afternoon." | written from R2 | none | **paraphrase** |
| R4–R6 | 16:10–16:30 | Three staff, three bylines | the R1 text, verbatim | pasted from R2 | none | exact copies |
| R7 | day 2 09:00 | Regional coordinator | "Site confirms receipt of order 7." | summary of R3 | "site" | summary |
| R8 | day 2 09:30 | Partner office | R7, translated | translation of R7 | "regional office" | translation |
| R9 | day 2 11:00 | Customer service | R8, translated back, reworded | from R8 | "partner office" | back-translation |
| R10 | day 2 12:00 | Daily report | "Multiple sources (R4, R7) confirm receipt." | cites R4 and R7 | two citations | aggregation of one family |
| R11 | day 2 14:00 | Analyst X | "Receipt confirmed (see R12)." | drafted from R6 (editor history) | R12 | **circular** |
| R12 | day 2 14:05 | Analyst Y | "Receipt confirmed (see R11)." | from R11 | R11 | **circular** |

**Two additional facts** (from the commission's opening problem):

- **P1, a private retraction.** On day 2 at 08:00 the clerk tells the supervisor, and no one else: "Ignore my 15:40 entry; that was yesterday's carrier."
- **P2, a time disagreement.** The gate guard's log, an independent observer, records the carrier truck entering at 14:05 and leaving at 14:20 on day 1. The clerk's 15:40 conflicts with it.

**Source family.** Every positive report is in the family of R1:

- R2, R4–R6 and R10 are copies or aggregations.
- R3, R7, R8 and R9 are a paraphrase, a summary, a translation and a back-translation. Claim comparison has to recognise their content as the same proposition before lineage can place them in one family.
- R11 and R12 cite each other, but record lineage places them under R6. **Attributed source and record lineage disagree.** The record lineage is what decides the family.

So there is **one independent origin**, R1. Before the retraction, the support is one report: LR = 8 and P(H) = 0.667 at prior 0.20, the same for one report as for twelve (A-I1).

### Mapping to LiteraryNLP 0.2.0 (inspected)

`Reasoner.origins(proposition)` follows the `Unit.parentAttribution` chain of every unit that carries the proposition, and returns the distinct end points (`Reasoner.java`, `origin` and `origins`). With attributions recorded as in the table it returns one origin. That holds only when R3 and R7–R9 carry the *same proposition id*; claim comparison has to establish that first.

**Defect (derived in R02 from the inspected code).**

- `origin()` stops at the first revisited unit. If only the *attributed* sources R11→R12→R11 were recorded, then `origin(R11) = R11` and `origin(R12) = R12`, and the circular pair counts as **two phantom origins**.
- No test covers a cycle: `OntologyExamplesTest` tests a relay and two independent eyewitnesses only.
- A shared upstream sensor (A3) has no representation at all.

## A2 · The chain altered: twelve independent observations

Change only the chain: each of the twelve staff saw the pallet themselves, and each wrote their own report.

| Prior | One report | Twelve copies | Twelve conditionally independent |
|---|---|---|---|
| 0.01 | 0.074766 | 0.074766 | 1 − 1.44×10⁻⁹ |
| 0.20 | 0.666667 | 0.666667 | 1 − 5.82×10⁻¹¹ |
| 0.50 | 0.888889 | 0.888889 | 1 − 1.46×10⁻¹¹ |

**Calculation** (prior 0.20):

- Prior odds are 0.20/0.80 = 0.25.
- One report: odds 0.25 × 8 = 2, so P = 2/3.
- Twelve independent reports: odds 0.25 × 8¹² = 0.25 × 68,719,476,736 = 17,179,869,184.
- Method 2, twelve sequential Bayes updates in exact fractions, gives the same value (script check).

**Assumptions:**

- Each report satisfies P(+|H) = 0.8 and P(+|¬H) = 0.1.
- Reports are independent *given H* and *given ¬H*.
- Different bylines establish neither assumption.

**Why bylines do not establish conditional independence.** A byline records who produced a record. Conditional independence is a claim about the causal path from the event to each report: no shared observation, sensor, rumour or prompt, and no shared incentive to report. R4–R6 carry three bylines and contain the same pasted sentence. Twelve independent observers looking at one mislabelled pallet share an upstream cause of error. The byline is silent on both.

**A warning sign the arithmetic exposes.** With independent reports of 80% sensitivity, unanimity among twelve is itself unlikely even when H is true: P = 0.8¹² = 0.069. With one copied source, P(unanimity | H) = 0.8. Given H, unanimity is therefore 11.6 times more probable under copying than under independence. Perfect agreement among supposedly independent but imperfect witnesses is evidence of dependence. That is the intuition behind copy detection in data fusion: Dong, Berti-Équille and Srivastava ([S29]), §1, observe that shared *false* values reveal copying.

## A3 · A shared upstream sensor

Each of the twelve staff reads the warehouse screen, and the screen is driven by one dock scanner with P(scan|H) = 0.8 and P(scan|¬H) = 0.1. Model: H → S → R₁…R₁₂.

**Derived bound (R02).**

P(R₁..₁₂ | H) = Σₛ P(s|H) ∏ᵢ P(Rᵢ|s). A ratio of two mixtures over the same components cannot exceed its largest component ratio, so the joint LR is at most max over s of P(s|H)/P(s|¬H) = 8.

The script's enumeration confirms it:

- Twelve faithful readers give P = 0.666667 at prior 0.20, exactly one report.
- Twelve 95%-faithful readers give a value no larger than that.

This is the data-processing intuition: Cover and Thomas ([S47]), ch. 2.

## A4 · Dependency metadata removed

Remove the lineage and the citations, and keep only twelve positive texts with twelve bylines.

- **Marginal likelihoods alone give no bound.** The Fréchet bounds give 0 ≤ P(all 12+ | H) ≤ 0.8 and 0 ≤ P(all 12+ | ¬H) ≤ 0.1. Both lower bounds are 0, so the joint ratio can lie anywhere from 0 to ∞.
- **Coordination can produce any ratio.** If twelve coordinated reporters would report "+" regardless of H, the joint LR is 1, and the reports are worthless however many there are.
- **A range needs a structural assumption.** One defensible assumption: each report is either a copy of an earlier report or an independent observation with the stated accuracy. The posterior then depends on k, the number of independent families:

| k (independent families) | 1 | 2 | 3 | 4 | 6 | 12 |
|---|---|---|---|---|---|---|
| P(H\|e), prior 0.20 | 0.667 | 0.941 | 0.992 | 0.999 | 0.99998 | ≈1 |
| P(H\|e), prior 0.01 | 0.075 | 0.393 | 0.838 | 0.976 | 0.9996 | ≈1 |

**What remains defensible:**

- "At least one report supports H; the support is between one report and twelve, depending on dependence we cannot see."
- At a low prior the conclusion swings from 0.075 to near certainty. **The decision should depend on k, not on the count of 12.**
- **The next useful step is to learn about k.** Check for verbatim overlap, shared errors and shared timing, or ask how each author knew. That is cheaper than collecting more reports of unknown dependence.

## The opening questions

1. **What can the analyst responsibly conclude in A1, with the retraction known?**
   - There is one account, and its author has since privately withdrawn it.
   - The eleven retellings add nothing.
   - Stated assumption: the withdrawal makes the family's LR = 1, so P(H) returns to the prior. The retraction's own evidential weight is not computed.
   - The gate log is independent. It supports a *different proposition*, "a carrier truck was at the gate 14:05–14:20". It neither establishes receipt nor confirms the clerk's time.
2. **Whose beliefs might have changed?**
   - Only the clerk's and the supervisor's, because only they received P1.
   - Nothing licenses attributing an update to the eleven retellers or their audiences: they had no opportunity to hear it. The literary analogue is the "private correction known to one character" in case B.
   - The public record keeps both R1 and P1 (A-I8).
3. **The time disagreement.**
   - Two attributed claims: the gate guard's 14:05–14:20 and the clerk's 15:40.
   - Copies of R1 do not vote: six copies saying 15:40 are still one claim (A-I9).
   - The retraction ("yesterday's carrier") is one explanation of the conflict, not a finding.
4. **Which additional observation would most affect a decision?** One that is *outside the R1 family*: the scanner record, or a physical count at Bay 4. Without the retraction, at prior 0.20, an independent positive moves P to 0.941 and a negative moves it to 0.308. That swing is large compared with anything another copy can produce: copies move nothing.

## Comparator: a chronological evidence ledger

| Time | Record | Source | Content |
|---|---|---|---|
| d1 14:05 | gate log | guard | truck in 14:05, out 14:20 |
| d1 15:42 | R1 | clerk | received 15:40 |
| d1 16:05–18:00 | R2–R6 | various | copies and paraphrase |
| d2 08:00 | P1 (private) | clerk → supervisor | retraction |
| d2 09:00–14:05 | R7–R12 | various | summary, translations, citations |

| Query | Ledger | Richer design | Verdict |
|---|---|---|---|
| What was said, by whom, and when? | **Adequate**: it lists every record in order | same | Ledger is enough |
| What do we know about receipt from independent sources? | Gives "12 positive records"; nothing in it stops a count | One family (needs claim comparison plus lineage) | **Richer adds value** |
| Is the circular pair support? | Cannot tell | Flags the cycle; resolves the family by record lineage | Richer adds value; LiteraryNLP 0.2.0 counts the cycle as two origins (defect) |
| Who knows about the retraction? | Records P1, but not who received it | Recipients are explicit | Richer adds value |
| How much do the twelve support H in A4? | Cannot tell | **Also cannot tell**: it can only lay out the scenarios over k | **Richer fails to resolve**; its value is in refusing a single number |

## Check against the frozen expectations

| Expectation | Result |
|---|---|
| A-I1 copies add zero support | Holds: 0.667 for one report and for twelve copies |
| A-I2 the paraphrase stays in its family | Holds, but **conditionally**: it requires claim comparison (R3 ≈ R1). This is a dependency of the design, not free. |
| A-I3 circular, flagged, no origin | Holds in the R02 design. **Fails in LiteraryNLP 0.2.0** when only attributions are recorded (two phantom origins). |
| A-I4 independent: × 8¹² | Holds; two methods agree |
| A-I5 shared sensor ≤ the sensor's LR | Holds: bound derived and enumerated |
| A-I6 unknown dependence: a range, no bound from marginals | Holds |
| A-I7 bylines prove nothing | Holds |
| A-I8 private retraction | Holds |
| A-I9 time disagreement kept as two claims | Holds |

**Deviation noted.** Expectation A-I2 underestimated the cost. Identifying a paraphrase family needs a claim-equivalence decision before lineage counting can work. It is the main source of risk in this case: see the false-merge and false-split examples in `../02-Architecture-Decision.md` §5.
