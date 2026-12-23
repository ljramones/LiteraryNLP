# LIT-R02 · Frozen expectations for cases A–D

Written 2026-12-23 before any case was solved. Its SHA-256 is recorded in `00-Frozen-Expectations.sha256`; nothing below may be edited after freezing. A later disagreement goes into the case file as a noted deviation.

These are transparent analytical exercises built on invented material, never blind empirical tests. The author of this file also solves the cases.

Every case also gets a **chronological evidence ledger** as its comparator: one row per observation, giving time recorded, source, content and reference. The comparator must answer at least one query adequately, and the richer design must show either added value or a failure on at least one query.

## Case A · The twelve reports

**Inputs**

- Report R1 is an original account. R2–R12 derive from it, including one paraphrase and one circular reference.
- Variant A2 makes the reports independent observations. Variant A3 adds a shared upstream sensor. Variant A4 removes the dependency metadata.
- Numerical control: prior P(H)=0.20, P(+|H)=0.80, P(+|¬H)=0.10. Alternative priors: 0.01 and 0.50.
- The opening problem of the commission is folded in: one private retraction, and a disagreement between two observers about the time.

**Expected invariants**

- A-I1. Known exact copies add zero support. Twelve copies give the same posterior as one report: odds 0.25×8 = 2, so P = 2/3 at prior 0.20.
- A-I2. A paraphrase stays in its original's source family.
- A-I3. A circular reference adds no support. It is flagged, and it never creates an origin.
- A-I4. Twelve conditionally independent positives give posterior odds equal to prior odds × 8^12.
- A-I5. If every report only reads one shared sensor, the joint likelihood ratio can be no larger than the sensor's own likelihood ratio.
- A-I6. Without dependency metadata, the system reports a range across stated scenarios, not a single posterior. It states that the per-report likelihoods alone do not bound the joint likelihood ratio.
- A-I7. Different bylines never establish conditional independence.
- A-I8. A private retraction changes what the retracting person can be said to believe. Every recipient who never received the retraction still holds the original content. The public record keeps both the assertion and the retraction.
- A-I9. The time disagreement is kept as two attributed claims with their own sources. It is never settled by counting copies.

**Prohibited conclusions**

- "Twelve sources confirm H."
- Near-certainty derived from copies.
- An invented correlation coefficient.
- Treating 0.20, 0.80 or 0.10 as population estimates.
- Removing the retracted statement from history.
- Settling the time by majority.

**Plausible failures to look for**

- Double counting through relays.
- A paraphrase read as an independent report (a false split of the family).
- Two independent observers with identical wording read as copies (a false merge).
- A circular citation producing a phantom origin.
- A missed shared sensor.
- False confidence when dependence is unknown.

## Case B · The delayed revelation

**Inputs**

- A three-scene invented story with two endings that share an identical prefix.
- Two names that may belong to one person.
- One witness who repeats a report.
- A gesture whose meaning is changed by the final line.
- One hidden author note.
- One private correction known to a single character.

**Expected invariants**

- B-I1. The first reading at cutoff k depends only on scenes 1..k. An identical prefix gives an identical reading under both endings.
- B-I2. The hidden author note affects no reader view and no character view.
- B-I3. The private correction reaches only the character who holds it.
- B-I4. Opportunity to hear, actual receipt, acceptance and truth are tracked separately for every attributed belief.
- B-I5. The repeated report adds no independent origin.
- B-I6. "Two names, one person" is not asserted before the text supports it. The first reader keeps both possibilities open.
- B-I7. The final line changes the retrospective reading. The original first-reading record stays byte-identical.
- B-I8. Two defensible interpretations of the gesture are both preserved.
- B-I9. Moving a clue without changing its event time changes disclosure order only. A decision whose premise is not position-sensitive stays applicable.
- B-I10. Negating the clue makes dependent judgments stale. A closed topic stays closed, and the author receives at most one notice.
- B-I11. Retracting an assertion leaves a visible, withdrawn assertion in history. Deleting a record removes it, and no derived artifact may reconstruct it.

**Prohibited conclusions**

- The first reader knowing the identity before it is revealed.
- Any reader view containing the hidden note.
- Collapsing the gesture to one meaning.
- Treating an author note as text evidence for a reader.
- Inferring gender from names or honorifics.

**Plausible failures to look for**

- Hindsight leakage.
- A premature identity merge.
- The repeated report counted as corroboration.
- Negation reopening a closed topic.
- Erased content regenerated from a summary or cache.

## Case C · The engineering incident

**Inputs**

- An invented packaging line with an intermittent stoppage.
- Hypotheses: sensor failure (S), mechanical obstruction (M) and reporting error (E), with combinations allowed, plus an unmodelled cause (U).
- A technician's note, a dashboard and an incident summary that share one input.
- A conflicting inspection.
- A delayed timestamp correction.
- Invented costs and probabilities.

**Expected invariants**

- C-I1. The note, the dashboard and the summary count as one source family for their shared input.
- C-I2. Combinations and an unmodelled cause carry explicit probability mass. The hypotheses are not forced to be exclusive.
- C-I3. The timestamp correction changes event-time order while record time is preserved. Every conclusion that relied on the old order is flagged.
- C-I4. The conflicting inspection is kept and shown as evidence against the preferred account.
- C-I5. Expected loss, EVSI (expected value of sample information) and the net value of information are computed by two methods that agree. Units are stated and consistent.
- C-I6. A sensitivity case is shown in which the best action changes.
- C-I7. The decision stays with the human. A decision under uncertainty is distinguished from a finding of truth.

**Prohibited conclusions**

- A root cause stated as fact.
- Three confirmations counted from one input.
- The unmodelled cause silently dropped.
- Invented numbers presented as estimates.
- The system "deciding".

**Plausible failures to look for**

- False precision.
- Ignoring the cost of delay or the imperfection of the test.
- Unit or arithmetic errors.
- Anchoring on the first explanation.

## Case D · Transfer: scientific replication

**Inputs**

- Papers P1 and P2 reuse dataset D1.
- Paper P3 uses an independent dataset D2 under a changed protocol.
- The shared concepts are frozen after cases A–C, before D is attempted.

**Expected invariants**

- D-I1. P1 and P2 form one data family for the empirical claim. Their agreement shows robustness to analysis choices, not replication.
- D-I2. P3 is independent in its data, but the protocol change means its claim may not be equivalent. The comparison rule must flag the difference in scope or protocol rather than merge the claims.
- D-I3. Every new type, exception, lost distinction and domain assumption is logged. Nothing is silently repaired.
- D-I4. The exercise is said to be unable to establish generality across domains.

**Prohibited conclusions**

- "Three replications."
- Treating any authority (author, journal, senior scientist) as settling empirical truth.
- Altering the frozen concepts without logging the change.

**Plausible failures to look for**

- The protocol change merged into the same claim.
- Dataset reuse missed because the dataset is cited under different identifiers.
- Shared analysis code or a shared preprocessing pipeline ignored as a dependency.
