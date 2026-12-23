# 04 · What the person sees

These are sample screens in plain language. They are **mock-ups of proposed behaviour** [PRO], built on the invented cases.

- LiteraryNLP 0.2.0 produces neither text from a live reader. Its demo replayed a recording (LIT-002), and R01 found that nothing populates its knowledge records from text.
- Where 0.2.0 already enforces a behaviour shown here, the note says so [INS].

---

## Part 1 · The analyst

### Sample assessment (case A, twelve reports)

> **Was the pallet for order 7 received at Bay 4 on day 1?**
> *Assessment, day 2, 15:00. This is a decision aid. It is not a finding of fact.*
>
> **Established**
> - One first-hand account exists: the dock clerk's log, "received Bay 4, 15:40".
> - The other eleven reports all come from that log. They are copies, a paraphrase, a summary, a translation and back-translation, a daily report, and two analyst notes that cite each other.
> - The gate log, an independent record, shows a carrier truck in 14:05–14:20.
>
> **Plausible**
> - Receipt on day 1. It rests on **one** account, not twelve.
>
> **Contradicting**
> - The clerk privately told the supervisor this morning: "Ignore my 15:40 entry; that was yesterday's carrier."
> - The clerk's 15:40 does not match the gate's 14:05–14:20.
>
> **Source-dependent**
> - Everything that says "received" traces back to the clerk's log. "Multiple sources confirm" in the daily report is **one** source repeated.
> - The two analyst notes cite each other. Their own editing history shows both were drafted from a pasted copy of the log, so they add nothing.
>
> **What would change this**
> - The dock scanner record for order 7, or a physical count at Bay 4. Either is independent of the log.
> - The clerk's reason for withdrawing the entry.
>
> **In two minutes**
> - Twelve reports, one source, and that source has privately withdrawn it.
> - We do not know whether the pallet arrived.
> - Check the scanner or count the bay before acting on "received".

**What is deliberately not on this screen:**

- **No confidence score.** If a number is shown, it shows its inputs. For example: "*with the illustrative reliabilities P(+|H)=0.8 and P(+|¬H)=0.1 and a prior of 0.2, one account gives 0.67; the withdrawal returns it to 0.2*". It is never a bare "72% confident".
- **No count of reports as support.** "12 reports" appears only as "12 records, 1 source family".
- **No majority.** The time disagreement is shown as two attributed claims. It is not 11 copies against 1.
- **No polish as evidence.** Every statement links to its records. A well-written paragraph with no records under it is marked *unsupported*.

### Interactions

**1 · Challenge the preferred explanation.** The analyst marks "received on day 1" as preferred. The system responds once:

> Your preferred account rests on a single family (R1).
>
> - Its weakest premise is the clerk's own entry, now privately withdrawn.
> - **If the pallet had *not* arrived on day 1, what would you expect to see?** Nothing in the scanner for day 1, and a scanner entry on day 0.
> - Neither record has been checked.

The challenge is offered once for each material change, not on every view. That avoids a nagging loop, and it avoids a confirmation loop in which the challenge is answered by re-reading the same family.

**2 · Inspect the minority view.** The analyst opens "the clerk's retraction":

> **Holder**
> - The clerk, speaking to the supervisor only.
> - Nobody else received it: the eleven retellings and their readers had **no opportunity** to.
>
> **Content.** The 15:40 entry concerned the previous day's carrier.
>
> **Fits**
> - The gate log shows a truck 14:05–14:20 on day 1. That is not 15:40 (weak).
>
> **Would be confirmed by**
> - A scanner entry for order 7 on day 0.
> - The day-0 gate log.

**3 · Defer the action.**

> The analyst chooses "defer re-shipment until the scanner record is pulled tomorrow 09:00".
>
> The system records the following:
> - the decision and its owner;
> - the option set (re-ship now / wait / invoice as received);
> - the stated reason ("one family, withdrawn; scanner pending");
> - a review trigger (the scanner record arrives).
>
> The decision is labelled **"decision under uncertainty"**. Nothing in the record says "not received", because deferring is not a finding.

---

## Part 2 · The independent literary reading (case B, ending X)

**What the reading was given.** The three scenes as written: Scene 1 *The ferry office*, Scene 2 *The letter* and Scene 3 *The tide*, with ending X.

**What it was not given:**

- the author's note;
- any previous interview;
- the other ending.

In 0.2.0, `Projection.project` with `Scope.firstReading` limits the input to visible text, and the interview refuses to open before the reading is sealed and presented [INS].

### The reading

This comes **before any question**.

> **What happens**
> - A courier's parcel is asked after, denied, and finally handed over to a traveller who asks for it under another name.
>
> **What I took as established by the text**
> - Ada turns the drawer key twice before telling Tobin "No parcel today".
> - Tobin passes on what Fenn said: Merrin sailed at noon.
> - Next morning Fenn privately tells Tobin the sailor wore Merrin's coat, but Fenn never saw a face. Tobin tells no one.
> - A letter signed Hask asks Ada to hold "the usual".
> - At the tide, the grey-coated traveller asks "For Hask", receives a parcel "that had been there all along", and starts to sign "Mer—" before writing "Hask".
> - Ada turns the key twice again, "the sign, between them, that the drawer was not empty".
>
> **What I think is likely, but the text never says**
> - The traveller is Merrin, and Hask is a name Merrin uses. The struck-out signature is the only direct clue.
> - The traveller by the stove on the first night was the same person.
> - So Ada's double turn on the first night was a signal, made in front of Tobin.
>
> **What stays open, and I think should**
> - Was "No parcel today" a lie to Tobin, or a careful truth (the parcel came earlier than "today")? Both fit.
> - Was Ada's first double turn nervous as well as a signal? Nothing rules that out.
>
> **What depends on one source**
> - "Merrin sailed at noon" has one origin, Fenn. Tobin only repeats it, and Fenn then weakened it, privately.
> - Ada never hears the weakening.
>
> **What would change my reading**
> - Any line placing Merrin elsewhere at the tide.
> - A second signature.
> - A line showing Tobin understood the double turn.
>
> **In two minutes**
> - A quiet handover story whose last line recasts the first scene.
> - The double turn was a signal, probably to Merrin in disguise.
> - The only proof is a half-written signature, so the identification is strong but deliberately unstated.

### Questions for the author

There are at most three, in priority order. One is deliberately withheld.

**1 · The signature.**

> "Mer—" struck out is the only textual evidence that the traveller is Merrin. Most first-time readers will probably make the link. Do you want it made, or should it stay a suspicion?

*Why it deserves your time:*

- It decides what the climax means.
- One answer settles how the reading treats every earlier mention of the traveller.

**2 · "No parcel today".**

> Readers can take this as a lie to Tobin or as a precise truth. Do you want both available?

*Why it deserves your time:*

- It changes how Ada reads as a character across the whole story.
- The text supports both.

**3 · Withheld.**

> "Did Tobin ever tell Ada what Fenn said?"

*Why it is not asked:*

- The text already answers it: "Tobin said nothing about it to anyone".
- The topic, *who sailed at noon*, is one you closed earlier ("We've debated enough").
- Closed topics are not reopened by questions. Only you can reopen them.

0.2.0 enforces this: only the author may reopen a closed topic (`Ledger`; `AuthorInterview.reopen`) [INS].

### Four ways the author can respond

Each response does something different, and each is kept apart from the others.

| Author says | Applied to | What the system records | What happens next |
|---|---|---|---|
| **"I don't know."** | "Did Ada believe Fenn's report in scene 1?" | The author is unsure. **Not** an answer, and **not** a request for ambiguity. | The topic stays OPEN with low priority. The reading keeps "unknown". It is not re-asked unless the text changes. |
| **"Leave this ambiguous."** | whether Ada's first double turn was also nervous | A deliberate-ambiguity decision. Both readings are protected. | The topic is CLOSED with an ambiguity answer. Later readings must keep both, and none may ask the author to choose. (0.2.0 interview: `ambiguous` [INS]) |
| **"That fact is wrong."** | "The traveller by the stove was Merrin" | An author correction: *the first-night traveller is Hask's courier, not Merrin*. Authority over the story is the author's. | **The retrospective author view changes.** The first-night signal was to the courier. **The sealed first reading stays byte-identical** and now has a note pointing to the correction. The *reader* view, built from the text, still says what the text supports. One note, offered once: "s3.1's 'the traveller' invites readers to take them as one person; you may want to revise it." There is no debate. (`IdentityCorrection` preview/confirm/undo exists in 0.2.0 [INS]) |
| **"We've debated enough."** | who sailed at noon | Closure. It is a decision to stop, not a finding. | The topic is CLOSED. No further questions. If the text later changes **materially**, for example Fenn now saw the face, the author gets **one notice**, and the topic is not reopened. 0.2.0 sends no notice for that particular change: see [case B §B4](03-Cases/B-Delayed-Revelation.md). |

### A correction, before and after

| View | Before "That fact is wrong" | After |
|---|---|---|
| Sealed first reading (k = end) | "The traveller is probably Merrin; the first double turn was a signal to them." | **Unchanged, byte for byte**, plus a link: "see author correction C-1" |
| Retrospective author view | as above | The first-night traveller is Hask's courier, a different person. The signal was to the courier. Merrin appears only at the tide. |
| Reader view (text only) | traveller ≈ one person | Unchanged. The text has not changed, so readers will still read it this way. |
| Open questions | Q1 (signature) | Q1 is answered by the correction and leaves the list. No new question is generated about the same topic. |

---

## Part 3 · Where the two sides must differ

| Behaviour | Analyst | Literary |
|---|---|---|
| Who settles facts | No one. Evidence, then a decision by the owner. | The author, for story facts |
| Ambiguity | A gap to be reduced or stated explicitly | Can be the goal |
| Numbers | Allowed, with inputs shown | Never on interpretations |
| Closure | A decision to stop | A decision about the work |
| Challenge | Targets the preferred explanation | Never challenges the author's decision; offers one note on textual gaps |
