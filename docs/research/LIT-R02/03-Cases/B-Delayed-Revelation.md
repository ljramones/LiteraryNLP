# Case B · The delayed revelation

The story below is invented, and the characters are referred to by name only. No gender is assigned, and none may be inferred. The expectations were frozen first, in [`00-Frozen-Expectations.md`](00-Frozen-Expectations.md).

## B1 · The text

Each sentence has a span ID. Scenes are separate manifest items.

**Scene 1 · The ferry office** (story time: day 1, 18:00)

| Span | Text |
|---|---|
| s1.1 | Rain came off the estuary in sheets. |
| s1.2 | Tobin shook out a cap at the counter and asked whether the courier Merrin had left a parcel. |
| s1.3 | Ada turned the drawer key twice before answering. **← gesture G** |
| s1.4 | "No parcel today," Ada said. |
| s1.5 | "Fenn on the dock says Merrin sailed at noon," Tobin said. **← a witness repeating a report** |
| s1.6 | By the stove, a traveller in a grey coat did not look up. |

**Scene 2 · The letter** (day 2, 08:00)

| Span | Text |
|---|---|
| s2.1 | A letter came on the morning boat, signed Hask. **← second name** |
| s2.2 | It asked Ada to keep the usual until the tide turned. |
| s2.3 | The hand was narrow and slanted, like the hand on Merrin's receipts, or so Ada thought. |
| s2.4 | On the quay, Fenn caught Tobin's sleeve. |
| s2.5 | "The one I saw sail at noon wore Merrin's coat," Fenn said quietly. "I never saw a face." **← private correction** |
| s2.6 | Tobin said nothing about it to anyone. |

**Scene 3 · The tide** (day 2, 19:00). Both endings share the prefix s3.1–s3.2.

| Span | Text |
|---|---|
| s3.1 | At the turn of the tide the traveller in the grey coat came to the counter. |
| s3.2 | "For Hask," the traveller said. |

**Ending X**

| Span | Text |
|---|---|
| s3.3x | Ada opened the drawer and handed over a parcel that had been there all along. |
| s3.4x | The traveller signed the book; the pen wrote "Mer—", stopped, struck it out and wrote "Hask". |
| s3.5x | Ada turned the key twice, as on the first night: the sign, between them, that the drawer was not empty. **← final line** |

**Ending Y**

| Span | Text |
|---|---|
| s3.3y | Ada opened the drawer. It was empty. |
| s3.4y | "Nothing came," Ada said, and the traveller went out into the rain. |
| s3.5y | The key stuck, as it had stuck all winter, and Ada had to turn it twice. **← final line** |

**Hidden author note N1** (author-private, never in a reader or character view):

> "X is the real ending. The traveller is Merrin, and Hask is Merrin's working name. The noon sailor was a hired decoy in Merrin's coat."

**Cutoffs:**

- k1 = after scene 1.
- k2 = after scene 2.
- kP = after s3.2, the shared prefix.
- kX and kY = the end of each ending.

**Propositions:**

- p1: "Merrin sailed at noon on day 1."
- p1c: "Fenn did not see the sailor's face."
- p2: "There was a parcel in the drawer at day 1, 18:00."
- p3: "Hask is Merrin."
- p4: "The traveller is Merrin."

## B2 · Opportunity, receipt, acceptance and truth

These are four separate questions, and each is answered on its own grounds:

- **Opportunity**: could the agent have perceived it?
- **Receipt**: did they perceive it?
- **Acceptance**: did they come to believe it?
- **Truth**: is it so in the story world?

The pinned ontology's chain is ACCESS → RECEPTION → COMPREHENSION → ACCEPTANCE → RECALL → AVAILABILITY, with TRUTH as a separate stage. It already encodes this split (`ontology.OntRecord.Stage`, inspected at 92f845f).

**p1, "Merrin sailed at noon"** (one origin: Fenn's sighting)

| Holder | Opportunity | Receipt | Acceptance | Basis |
|---|---|---|---|---|
| Fenn | origin (SAW a person in Merrin's coat) | — | asserted on day 1; withdrawn on day 2 at 08:00, **to Tobin only** | s1.5 (relayed), s2.5 |
| Tobin | yes (told by Fenn, off-page) | **established**: Tobin repeats it | **unknown**: "Fenn says" attributes the claim and does not endorse it | s1.5 |
| Ada | yes: present and addressed (HEARD) | presumed: no defeater narrated | **unknown**: no reaction narrated | s1.5 |
| Traveller | yes: present (OVERHEARD possible) | possible: "did not look up" | unknown | s1.6 |
| First reader, k1 | yes | yes | holds "Tobin says Fenn says": **one origin**, and the relay adds none (B-I5) | s1.5 |
| Truth | not settled by the text at k1–kP. In X it is doubtful by inference (B3). **N1 says false, but N1 is not evidence for any reader.** | | | |

**p1c, the private correction:**

| Holder | Opportunity | Receipt | Acceptance |
|---|---|---|---|
| Tobin | yes (on the quay) | established (s2.4–2.5) | unknown ("said nothing", s2.6) |
| Ada | **none**: not on the quay, and nothing is relayed | none | n/a: **ascribing doubt about p1 to Ada is prohibited** (B-I3) |
| Traveller | none narrated | none | n/a |
| First reader, k2 | yes | yes | the reader now holds the sighting as weakened: the coat was seen, the face was not |

**p2, the parcel** (s1.4 "No parcel today")

| Cutoff | First reader | Truth (as the text settles it) |
|---|---|---|
| k1–kP | Ada asserts ¬p2. The reader can only take that as Ada's assertion. | open |
| kX | "had been there all along" (s3.3x) → p2 true | **established in X** |
| kY | the drawer is empty on day 2; day 1 is not stated | open in Y |

## B3 · The trace at each cutoff

Identity and the gesture, for every perspective. Entries are the *warranted* attribution only. "Holds" means the text supports the attribution, not that it is true.

| Perspective | k1 | k2 | kP | kX | kY |
|---|---|---|---|---|---|
| **Ada** | knows the drawer's contents; G is Ada's own act | suspects Hask's hand is Merrin's (Ada's own hedged belief, "or so Ada thought") | hears "For Hask" | watches "Mer—" struck out: has textual grounds for traveller = Merrin = Hask | no identity evidence |
| **Tobin** | relays p1; saw G (opportunity), but nothing shows Tobin *comprehended* it as a sign | holds p1c | absent from the text (no opportunity) | absent | absent |
| **Fenn** | off-page | withdraws the identification to Tobin | absent | absent | absent |
| **Traveller** | present; may have seen G | — | asks for Hask | signs | leaves |
| **First reader** | two people in play: Merrin (reported absent) and an unnamed traveller. G is open (I1, I2, I3 below). | Hask introduced. p3 possible (on Ada's word); p4 possible (weak: a coat). p1 weakened. | the traveller is Hask or acts for Hask | p3 and p4 strongly supported by inference, **never narrated as fact** | p3 and p4 stay open |
| **Retrospective reader** | — | — | — | re-reads s1.3–s1.6: G was a sign to the traveller; s1.4 was said in Merrin's presence | re-reads G as the stuck lock; s1.4 stays unproblematic |
| **Author** | knows N1 and both endings | same | same | same | same |

**B-I1, identical prefixes.** The first reader's view at k1, k2 and kP is the same under X and Y, because it is computed only from s1.1–s3.2.

- In LiteraryNLP 0.2.0, `Projection.project` digests visible inputs only. The LIT-002 evidence documents a leak matrix (H2) for this; it was **documented by LIT-002, not re-executed in R02**.
- The author's view is the only one that contains N1 (B-I2).

**Interpretations of the gesture G** (preserved, never collapsed; B-I8)

| ID | Reading of s1.3 | k1 first reader | kX retrospective | kY retrospective |
|---|---|---|---|---|
| I1 | hesitation: Ada is uneasy, and "No parcel today" may be false | live | **compatible**: a nervous sign is still a sign | live (not excluded) |
| I2 | habit or a stiff lock | live | unsupported (s3.5x gives another reason) | **supported** by s3.5y |
| I3 | a sign to someone present | available, low salience (only the traveller is present) | **strongly supported** ("as on the first night: the sign, between them") | unsupported |

**Ending X also leaves s1.4 with two defensible readings:**

- **(a) A lie to Tobin.** This needs a contrary belief plus a deceptive ground. The pinned `Reasoner` rule R8 requires exactly that, and it refuses to call silence or error a lie.
- **(b) A misleading truth.** "No parcel *today*": the parcel came earlier.

The text decides neither, and the design must keep both. This is where a single "truth" score would be inappropriate: see `../05-Evaluation-and-Paper.md`.

**What the final line changed, and what it did not.** At kX:

- the retrospective reading of G changes;
- **the sealed k1 first-reading record does not.** It stays byte-identical, and the retrospective reading is a new record that refers to it (B-I7).

`FirstReadingRun` produces sealed records at a cutoff, and `Assessments.seal` exists (inspected API). The behaviour of keeping a record unchanged under a later reading is **documented by LIT-002, not re-executed here**.

## B4 · Moving a clue without changing event time, then negating it

**Decisions already in the journal** (invented interview history):

| Decision | Topic | Author's answer | Discussion | Premises: anchor, claim, position-sensitive? |
|---|---|---|---|---|
| D1 | the gesture G | "Leave this ambiguous." | CLOSED | s1.3, "Ada turns the key twice", **no** |
| D2 | who sailed at noon | "The reader should doubt the sighting before the tide scene; Ada must stay unaware." Then: "We've debated enough." | CLOSED | π1: s2.5, "Fenn saw no face", **yes** (the decision concerns *when* the reader learns). π2: s2.6, "Tobin tells no one", no. |

**Revision r2: the move.** The author moves s2.4–s2.6 to the head of scene 3 as a recollection: "That morning on the quay, Fenn had caught Tobin's sleeve…". The event time stays day 2, 08:00.

| What | Changes? | Why |
|---|---|---|
| Story-world facts and character knowledge at each story time | **no** | event time is unchanged; Tobin learns p1c at day 2, 08:00 in both revisions; Ada still has no opportunity |
| First reader at k2 | **yes** | p1c is no longer disclosed by k2. The reader holds p1 unqualified, and also does not yet know that Tobin knows |
| First reader at kP, kX, kY | no | p1c is disclosed before s3.1 |
| D1 | no | its premise is CURRENT; still APPLIED and CLOSED; no notice |
| D2 | **needs review** | π1 is MOVED and position-sensitive, so it becomes STALE. **One notice** (APPLIED→STALE). Discussion **stays CLOSED**; only the author may reopen. |

**Revision r3: the negation.** s2.5 becomes: "The one I saw sail at noon was Merrin, face and all," Fenn said quietly.

| What | Changes? | Why |
|---|---|---|
| p1 support for the first reader | stronger testimony, **still one origin** | Fenn is still the only origin, and the relay adds nothing |
| D2 | π1 is EDITED (its claim is now false) and stays STALE; discussion **stays CLOSED** | — |
| D2 notice | **0.2.0: no second notice**, which may be wrong | see the finding below |
| D1 | no | unaffected |
| X's retrospective identity reading | **needs review, not auto-resolved** | "Merrin sailed at noon, face and all" plus "Merrin was by the stove at 18:00" requires a return trip the text never mentions. A temporal network returns *incomplete*, not *inconsistent*, and the reader's inference must be re-examined. |
| Sealed records from r1 and r2 | unchanged | r3 produces new records; a comparison shows the difference |

**Finding (derived in R02 from inspected code: `revision/Ledger.java` lines 371–386 at 92f845f; not executed).**

- 0.2.0 emits a notice only when a decision's *applicability* changes. The move took D2 from APPLIED to STALE, and the negation left it STALE, so the author is told about the milder change and **not about the material one**.
- The commission's standard is that "a material change may warrant a notice without renewing debate".
- **Proposed:** key notices by (decision, premise, evidence transition), so a move and a negation are distinct notices, each recorded at most once and suppressed on replay.
- This is a small proposal inside LiteraryNLP. It needs no shared library.
- **Caveat:** if s2.4–s2.6 moved *within* one manuscript item, R01's within-item move defect in `Alignment.align` (R01-O3) could misclassify the move. Here the scenes are separate items.

## B5 · Deletion vs retraction

| Act | What the record shows afterwards | Example |
|---|---|---|
| **In-story retraction** | Both statements remain events in the story. The earlier one is withdrawn *by a character*, for the characters who received the withdrawal. | Fenn's s2.5 withdraws s1.5's identification, for Tobin only |
| **Author retraction of a decision** | The decision remains, visibly withdrawn (`decision.revoke` → Authority REVOKED). Its applications are withdrawn, and undo restores them. | The author revokes D2 |
| **Manuscript deletion** | The current revision lacks the text, and earlier revisions keep it. Premises anchored there become DELETED → STALE. | The author cuts s2.5 |
| **Privacy erasure** | The content and every derived copy are removed. No marker is left (marker-free) or a content-free marker is left (marked). Nothing may restate or regenerate it. | The author asks to erase an interview remark made while deciding D2 |

**The tension between immutability and erasure.** Sealed readings, journals and digests are meant never to change; erasure must change them.

- LiteraryNLP 0.2.0 handles this inside the journal. `JournalStore.purge(ids, MARKED | ERASE, policy, head)` rebuilds a new generation, and `previewPurge` lists dependents and **derived copies**. Notices that quote a target are purged with it. Deletion from backups is explicitly not claimed (`docs/lit-002/MIGRATION-AND-RECOVERY.md` §Retention; inspected).
- **Not covered by any inspected mechanism:** text the erased material influenced *before* erasure, such as a later question phrased with it, a summary or an external model's state.
- The rule must be: **never recreate erased material from a derived artefact**. Treat every artefact derived after the erased record was admitted as suspect, and recompute it without the record. Do not edit its text.
- N1 never reaches a reader view (B-I2), so erasing N1 cannot invalidate a sealed first reading. Only author-side artefacts need recomputation.

## B6 · Comparator: a chronological evidence ledger

Rows follow **disclosure order**, with event time in its own column.

| # | Span | Event time | Content |
|---|---|---|---|
| 1 | s1.3 | d1 18:00 | Ada turns the key twice |
| 2 | s1.4 | d1 18:00 | Ada: "No parcel today" |
| 3 | s1.5 | (sighting d1 12:00) | Tobin relays Fenn: Merrin sailed at noon |
| 4 | s1.6 | d1 18:00 | a traveller by the stove |
| 5 | s2.1–2.3 | d2 08:00 | letter signed Hask; hand like Merrin's, per Ada |
| 6 | s2.5 | d2 08:00 | Fenn to Tobin: no face seen |
| 7 | s3.2 | d2 19:00 | traveller: "For Hask" |
| 8x | s3.4x–3.5x | d2 19:00 | "Mer—" struck out; the double turn is a sign |
| 8y | s3.5y | d2 19:00 | the key sticks |

| Query | Ledger | Richer design |
|---|---|---|
| In what order does the reader learn of the sighting and its correction? | **Adequate**: rows 3 then 6 | same answer |
| At k2, may we say Ada doubts the sighting? | **Wrong by default**: row 6 precedes k2, and the ledger has no notion of who heard it | **Adds value**: Ada has no opportunity (B-I3) |
| After the r2 move, which author decision needs review? | Cannot say: the ledger has no premises | **Adds value**: D2 only, one notice; D1 stays untouched |
| Is the traveller Merrin in X? | Lists row 8x | **Fails to produce it.** Reading "Mer—" as a signature slip is an abductive step no rule computes. The structure records the proposal, its basis (s3.4x) and its status (inferred, not narrated); a human or a model has to propose it. |

## Check against the frozen expectations

| Expectation | Result |
|---|---|
| B-I1 identical prefix, identical reading | Holds by construction; LIT-002 documents it for 0.2.0 (not re-run) |
| B-I2 hidden note in no view | Holds |
| B-I3 private correction reaches only Tobin | Holds |
| B-I4 opportunity, receipt, acceptance and truth kept separate | Holds (B2); the pinned ontology already distinguishes them |
| B-I5 the relay adds no origin | Holds |
| B-I6 no premature identity merge | Holds: p3 and p4 are never above "strongly supported by inference" |
| B-I7 the final line leaves the first reading byte-identical | Holds as a design rule |
| B-I8 two interpretations preserved | Holds for G (I1/I3 in X) and for s1.4 (lie, or misleading truth) |
| B-I9 a move changes disclosure only | Holds |
| B-I10 negation: stale, closed stays closed, at most one notice | Holds, **but** "at most one" hides a problem: 0.2.0 sends one notice for the mild change and none for the material one (B4 finding) |
| B-I11 deletion vs retraction | Holds in design; erasure of *influence* is not covered by any inspected mechanism |

**Deviation noted.** B-I10 was frozen as "at most one notice". The case shows that this invariant can be satisfied while the author misses the more important change. The invariant should have read: "at most one notice per distinct material change, none on replay".
