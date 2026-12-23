# Case C · The engineering incident

Everything here is invented: the line, the people, the costs and the probabilities. The arithmetic is in [`calc/calc.py`](calc/calc.py), and its checked output is in [`calc/calc-output.txt`](calc/calc-output.txt). The expectations were frozen first, in [`00-Frozen-Expectations.md`](00-Frozen-Expectations.md).

## C1 · Situation

**The line.** Line 3 is a carton packaging line. It has stopped without warning 3–6 times a shift for four days. Each stop costs about 10 minutes.

**Hypotheses**, which are not forced to be exclusive (C-I2):

- **S**: the infeed photo-eye is failing.
- **M**: a mechanical obstruction, such as a carton catching on the guide rail.
- **SM**: both.
- **E**: a reporting error. The stops are logged but not real, for example a counter double-counting resets.
- **U**: an unmodelled cause.

### Evidence, in the order it was recorded

| ID | Recorded | Source | Content | Input it rests on |
|---|---|---|---|---|
| e1 | d1 22:10 | Operator's shift note | "Line kept stopping; I cleared a crooked carton once." | own observation |
| e2 | d1–d4 | PLC fault log | Code F-17 "infeed beam blocked" near each stop | the photo-eye and the PLC clock |
| e3 | d2 09:00 | Technician's note | "F-17 comes before every stop, so the sensor is triggering the stops. Likely a failing photo-eye." | **e2** |
| e4 | d2 onward | Dashboard | "Top fault: F-17 (sensor)", 41 events | **e2** |
| e5 | d3 10:00 | Incident summary | "Three sources (technician, dashboard, PLC) identify the sensor as root cause." | **e3, e4, e2** |
| e6 | d3 15:00 | Maintenance inspection | The photo-eye passed a bench test. Guide rail wear is "at the limit". | own observation |
| e7 | d4 11:00 | IT correction | The PLC clock ran **7 min 20 s fast** from d1. Corrected, each stop **precedes** its F-17 by 5–40 s. | clock audit |

**Source families** (C-I1):

- e3, e4 and e5 rest on one input, e2. They form **one family**.
- e5's "three sources" counts the PLC once directly and twice through derivatives. It is one family counted three times.
- e1, e6 and e7 are separate observations.

**The timestamp correction** (C-I3):

- e7 changes **event-time order**: the stop now comes first and the code follows. That fits an obstruction, because a carton jams and then blocks the beam.
- **Record time** is unchanged: e2–e5 were written when they were written.
- Conclusions that relied on the old order are **flagged**: e3's inference "comes before every stop, so…", and e5's root cause, which inherits it.
- Nothing is deleted. Each flagged conclusion keeps its text, plus a marker pointing to e7.

**The conflicting inspection** (C-I4). e6 is shown as evidence *against* the sensor account. It is not hidden, and it is not averaged away.

### Probabilities

These are invented assessments, not estimates.

| | S | M | SM | E | U |
|---|---|---|---|---|---|
| Before e7, using the old order | 0.60 | 0.15 | 0.05 | 0.10 | 0.10 |
| After e7 (base case) | 0.40 | 0.35 | 0.05 | 0.10 | 0.10 |

The rows sum to 1 (checked by the script). U carries 0.10 explicitly and is never dropped.

## C2 · Losses

Units are **EUR over a one-week horizon**.

**Cost components:**

| Component | EUR |
|---|---|
| Replace the photo-eye | 1,200 (part plus 1 h of downtime) |
| Realign or replace the guide rail | 2,400 (4 h of downtime) |
| Unfixed fault | 9,000 per week of continued stops |
| One of two faults fixed (SM) | 4,500 |
| E, in every action | 600 (continued false alarms) |
| Measurement | **700** = camera hire and set-up 300 + one shift of delay ≈ 0.9 × 9,000 / 21 shifts ≈ 386, rounded to 400 |

**Loss table** (action × state; from the script):

| Action | S | M | SM | E | U |
|---|---|---|---|---|---|
| Replace sensor | 1,200 | 10,200 | 5,700 | 1,800 | 10,200 |
| Realign rail | 11,400 | 2,400 | 6,900 | 3,000 | 11,400 |
| Both fixes | 3,600 | 3,600 | 3,600 | 4,200 | 12,600 |
| Defer one week | 9,000 | 9,000 | 9,000 | 600 | 9,000 |

**The observation.** A high-speed camera over the infeed for one shift. P(the camera shows a physical jam | state) = S 0.05, M 0.90, SM 0.60, E 0.10, U 0.30. The camera is imperfect: a jam can fall outside the shift, and a "jam" can be misread.

## C3 · Act now, measure or defer

**Base case** (after e7). Expected loss of acting now:

| Action | Expected loss (EUR) |
|---|---|
| Replace sensor | 5,535 |
| Realign rail | 7,185 |
| **Both fixes** | **4,560** |
| Defer | 8,160 |

**Value of the camera.** Two methods agree exactly (C-I5):

- **Method 1, preposterior analysis.**
  - With P(jam seen) = 0.405, the posterior favours M (0.78), so realign: 3,859.
  - With P(no jam seen) = 0.595, the posterior favours S (0.64), so replace the sensor: 3,030.
  - Expected loss with free information = 0.405 × 3,859.26 + 0.595 × 3,030.25 = **3,366**.
- **Method 2, normal form.** Enumerate all 16 rules mapping each result to an action. The minimum expected loss is **3,366**, with the rule "jam → realign, no jam → replace sensor".

**Net value:**

- EVSI = 4,560 − 3,366 = **1,194 EUR**.
- Net value of sample information = 1,194 − 700 = **+494 EUR** → **measure first** (under these assumptions).

**Deferral.** Deferring costs 8,160 in expectation. It is the worst action unless E is likely. It is never preferred here: under every probability in this case, a real fault has at least 0.90 probability.

**Sensitivity that changes the decision** (C-I6). Suppose the camera can only be fitted during a line stop, so it costs 1,500. EVSI is unchanged at 1,194, the net value becomes **−306**, and the recommendation becomes **act now: both fixes**.

- The break-even measurement cost is 1,194 EUR.
- A second sensitivity uses the old-order probabilities. Acting now would then favour *Replace sensor* (3,735). Measuring is still marginally better (net +86).
- **The timestamp correction changed which immediate action is best**, from replacing the sensor to doing both fixes. That is the practical cost of the e3/e5 error.

**Checks:**

- **Units.** Every term is EUR per week, and the probabilities are dimensionless.
- **Cross-checks.** The script stops if the preposterior and normal-form results differ, or if the probabilities do not sum to 1.

## C4 · When the probabilities cannot be defended

**The alternative rule is minimax regret.** For each state, take the loss minus the best possible loss in that state, then choose the action with the smallest worst-case regret.

| Action | Worst regret (EUR) | Worst loss (EUR) |
|---|---|---|
| Replace sensor | 7,800 | 10,200 |
| Realign rail | 10,200 | 11,400 |
| **Both fixes** | **3,600** | 12,600 |
| Defer | 7,800 | 9,000 |

- **Minimax regret chooses *both fixes*** without any probabilities.
- **Minimax loss** (pure pessimism) chooses *defer*, because U makes every fix look bad in its worst state. It shows how a rule that ignores likelihood can endorse the action that loses in four of five states.

**The trade-offs:**

- Minimax regret depends on which actions are listed: adding an irrelevant action can change the choice.
- It ignores how improbable the worst state is.
- It is defensible as a *check* on an expected-loss recommendation, or when the parties cannot agree on probabilities. It is not a substitute for them.

ICD 203 asks analysts to separate likelihood statements from confidence statements, and to state what would change a judgment (D.6.e(2); [S16]).

**A middle course: E-admissibility** ([S09], §3.3). Keep every action that is optimal under *some* defensible probability. Take the set to be every mixture of the two assessments in C1. The script checks 101 exact points:

- **Measure first** is optimal throughout.
- Among immediate actions:
  - **Replace sensor** is optimal for mixing weight λ ≤ 0.45 toward the corrected assessment.
  - **Both fixes** is optimal for λ ≥ 0.46.
- *Realign* and *Defer* are optimal nowhere, so they are not E-admissible over this set.

So the recommendation survives the disagreement between the two assessments. The choice of immediate action does not.

## C5 · The one-page assessment

**Line 3 intermittent stoppage: assessment as of d4 12:00 (invented)**

**Bottom line.** The stoppages are real: a reporting error is unlikely (assessed 0.10). The evidence does **not** distinguish a failing photo-eye from a mechanical obstruction.

- *Decision under uncertainty, not a finding of root cause.* If a camera can be fitted without a line stop, watch the infeed for one shift and then fix what it shows. Otherwise, do both fixes now.
- The decision belongs to the line manager.

**What is established:**

- Stops of about 10 min, 3–6 per shift, since d1.
- F-17 codes near each stop.
- The photo-eye passed a bench test.
- Rail wear is at its limit.
- The PLC clock was 7 min 20 s fast.

**What is plausible:**

- Obstruction: 0.40, including SM.
- Sensor failure: 0.45, including SM.
- An unmodelled cause (0.10).

**What contradicts the sensor account:**

- The bench test passed (e6).
- With corrected time, each stop precedes its fault code (e7), which fits a jam.

**What is source-dependent:**

- The technician's note, the dashboard and the incident summary all rest on the PLC log.
- Together they are **one** indication, not three.
- The summary's "root cause" relied on the uncorrected clock and is withdrawn as a finding.

**Strongest competing explanation.** Mechanical obstruction: a worn rail catches cartons, and the jam then blocks the beam. The operator's note (e1) mentions clearing one crooked carton.

**What would change this assessment:**

- The camera shows jams → realign the rail.
- No jams in a full shift → replace the sensor.
- Stops continue after both fixes → U becomes the leading hypothesis, and the next step is an electrical audit.

**In two minutes.**

- The stops are real, but the cause is not settled.
- The three reports blaming the sensor all come from one data source, and that source's clock was wrong.
- Corrected, the stops come *before* the sensor alarm, which points as much to a jam as to the sensor.
- One shift of camera footage is worth about 1,200 EUR of avoided expected loss and costs about 700, so look first, unless looking means stopping the line.

## C6 · Comparator: a chronological evidence ledger

The ledger is the e1–e7 table, without the "input it rests on" column.

| Query | Ledger | Richer design |
|---|---|---|
| What did maintenance find on d3, and when? | **Adequate**: e6 | same |
| How many independent indications point to the sensor? | Counts **three** (e3, e4, e5), plus e2 | **Adds value**: one family (e2), then weakened by e7 |
| Which conclusions does the clock correction affect? | Cannot say: the ledger has no dependency links | **Adds value**: flags e3's inference and e5's root cause |
| What is the root cause? | Cannot say | **Also cannot say**. It structures the uncertainty and the value of the next observation. The *decision* calculation (C3) comes from decision analysis, not from the shared reasoning structure. |

## C7 · What this case says about sharing

Most of what made case C work has **no literary counterpart**:

- loss functions;
- EVSI;
- the camera's likelihoods;
- the regret rule.

LiteraryNLP's author decides without costs or probabilities. What C shares with A and B is narrower:

- source families;
- attributed claims;
- event time vs record time;
- flagging the conclusions that depend on a corrected record.

This is recorded as an input to the transfer test in case D and to the architecture decision in `../02-Architecture-Decision.md`.

## Check against the frozen expectations

| Expectation | Result |
|---|---|
| C-I1 one family | Holds; e5's "three sources" shown to be one |
| C-I2 combinations and U | Holds: SM and U carry explicit mass |
| C-I3 event-time correction | Holds: record time kept; e3 and e5 flagged |
| C-I4 the conflicting inspection kept | Holds (e6) |
| C-I5 two methods, units | Holds: exact agreement; EUR per week |
| C-I6 the decision changes | Holds: a measurement cost of 1,500 flips it to act now |
| C-I7 the human decides | Holds: "decision under uncertainty, not a finding of root cause" |

**Deviation noted.** The frozen expectations did not anticipate that the timestamp correction would change the best *immediate* action. It is a sharper demonstration of C-I3 than expected.
