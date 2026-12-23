# Limitations of the four cases

**Contents of this folder:**

| File | What it is |
|---|---|
| [`00-Frozen-Expectations.md`](00-Frozen-Expectations.md) + [`.sha256`](00-Frozen-Expectations.sha256) | Expectations frozen before any case was solved (15:34Z) |
| [`A-Twelve-Reports.md`](A-Twelve-Reports.md) | Case A |
| [`B-Delayed-Revelation.md`](B-Delayed-Revelation.md) | Case B |
| [`C-Engineering-Incident.md`](C-Engineering-Incident.md) | Case C |
| [`01-Shared-Concepts-v1.md`](01-Shared-Concepts-v1.md) + [`.sha256`](01-Shared-Concepts-v1.sha256) | Concepts frozen after A–C (15:51Z) |
| [`D-Transfer-Replication.md`](D-Transfer-Replication.md) and [`D-Transfer-Change-Log.md`](D-Transfer-Change-Log.md) | Case D and its change log |
| [`calc/calc.py`](calc/calc.py) and [`calc/calc-output.txt`](calc/calc-output.txt) | Arithmetic with its inputs. Standard library only, exact fractions; every result computed two ways |

**Limitations:**

1. **Same author for the cases and the solutions.**
   - The session that froze the expectations also solved the cases.
   - Freezing with a digest prevents silent revision. It does not prevent the expectations being written to suit a design the author already had in mind.
   - Each case records its deviations honestly; there are four. Independence is still absent.
2. **Invented and small.**
   - Four cases, each built to contain the phenomena the commission listed.
   - Real material would be messier: vague claims, missing records, more than one change at a time.
3. **Illustrative numbers.**
   - The prior 0.20, the likelihoods 0.80 and 0.10, the costs and the camera accuracies are all invented.
   - They show the *shape* of the reasoning. They estimate nothing.
4. **No execution against LiteraryNLP.**
   - The 0.2.0 behaviour cited is read from the code at `92f845f`, or from LIT-002's documented evidence.
   - No LiteraryNLP code was run in R02, so the cycle defect and the notice gap are *derived from inspected code*, not observed in a run.
5. **The literary case depends on a reader that does not exist.**
   - Case B assumes a reader that can find "Mer—" and the double turn.
   - 0.2.0 has no such reader (R01).
6. **One transfer domain.**
   - Case D tests one further domain. Law, medicine and journalism would probably surface other gaps.
7. **No humans.**
   - No author or analyst used any of this.
   - Usefulness claims wait for the experiment in [`../05-Evaluation-and-Paper.md`](../05-Evaluation-and-Paper.md).
