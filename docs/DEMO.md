# Demo: a question, two passages, a correction, and an intact first reading

> **0.2.0 acceptance demonstration.** From the repository root in a fresh shell:
>
> ```
> mvn -o -q -pl literarynlp-core -am package -DskipTests && java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo
> ```
>
> It runs the nine LIT-002 acceptance steps on a disposable copy of the invented Orr/Kel story and prints
> one line per observation. It exits 0 only when all 27 hold. Add `--dir <empty dir> --keep` to inspect the
> store afterwards. The literary reading in it is a recording: it proves the workflow, not reading
> quality. A full transcript is in [lit-002/EVIDENCE.md](lit-002/EVIDENCE.md). The 0.1.0 walkthrough below
> still applies unchanged.

This is the hand-off demo on the invented dev story `fixtures/dev/lantern-ferry` (4 chapters). The
output below was produced by the released 0.1.0 jar exactly as shown, trimmed only where marked `…`. To
run it yourself, build once (see [SETUP.md](SETUP.md)), then:

```
L="java -jar literarynlp-core/target/literarynlp-0.2.0.jar"
B=fixtures/dev/lantern-ferry.book.json
S=fixtures/dev/lantern-ferry.setting.json
LOG=/tmp/demo-decisions.jsonl     # any new file; it is created on the first answer
```

## 1. Keep a copy of the first reading

```
$L first-reading $B --out journals-before.jsonl
```

One journal per chapter: what a reader could know at the end of that chapter, computed from the text
up to that point only, with no setting and no author decisions.

## 2. Read the questions

```
$ $L questions $B --setting $S --decisions $LOG --top 5
 1. [MENTION 93.0] Who is 'Mr. Hale' in ch3.p3? It could be Tomas Hale or Arthur Hale.
    id: Q:mention:m:ch3.p3:1-9
 2. [SPELLING 83.5] Is 'Marra' meant to be 'Mara'? 'Marra' (2×) differs from 'Mara' (9×) by 1 letter.
    id: Q:spelling:Mara|Marra
 3. [SPEAKER 83.0] Who says “Not tonight,” (ch3.p8)? The text leaves Mara Quill or Zoë Brandt possible.
    id: Q:speaker:q:ch3.p8:64-76
 4. [FINDING 76.5] Marra travels Harrowgate to Ostwick in 1 day(s); the setting needs at least 3. Is this what you intend?
    id: Q:travel:ch3.p1[42,49)
 5. [IDENTITY 64.5] Are 'Edith Hale's father' (ch1.p8) and 'Old Crow' (ch1.p8) the same person?
    id: Q:identity:same:e:ch1.p8:1-7|e:ch1.p8:47-55
```

These cover three of the commission's questions: who may be the same person (1, 5), who spoke a line
the text leaves open (3), and which spelling or date deserves an editorial question (2, 4).

## 3. Inspect both passages

```
$ $L show $B --question "Q:mention:m:ch3.p3:1-9" --setting $S --decisions $LOG
Who is 'Mr. Hale' in ch3.p3? It could be Tomas Hale or Arthur Hale.
  (a name that could belong to the wrong character; an answer changes up to 2 readings)

Passages:
  ch3.p3[1,9)  NAME — the name
    “Mr. Hale”
    in: “⟦Mr. Hale⟧ wants the survey finished before the thaw,” Zoë said.
  ch1.p6[89,94)  SHARED_NAME — 'Mr. Hale' fits Tomas Hale
    “Tomas”
    in: …er?” Edith asked. “Everyone who comes asking is looking for ⟦Tomas⟧.”
  ch1.p2[86,98)  FIRST_MENTION — Tomas Hale first appears
    “the ferryman”
    in: … set a bowl of barley soup in front of her. By the fire sat ⟦the ferryman⟧, his hood still raised. Nobody spoke his name.
  ch1.p7[18,29)  SHARED_NAME — 'Mr. Hale' fits Arthur Hale
    “Arthur Hale”
    in: “I am looking for ⟦Arthur Hale⟧,” Mara said.
  …

Explanations:
  x1  [CONFIRM]  'Mr. Hale' is Tomas Hale
      → mention m:ch3.p3:1-9: ambiguous → Tomas Hale
      → reinterpretation: 'Mr. Hale' is ambiguous among 'Tomas Hale', 'Arthur Hale' ⇒ 'Mr. Hale' is Tomas Hale
  x2  [CORRECT]  'Mr. Hale' is Arthur Hale
      → mention m:ch3.p3:1-9: ambiguous → Arthur Hale
      → reinterpretation: 'Mr. Hale' is ambiguous among 'Tomas Hale', 'Arthur Hale' ⇒ 'Mr. Hale' is Arthur Hale
  open  [DELIBERATELY_AMBIGUOUS]  'Mr. Hale' is meant to stay uncertain
      → no change to the retrospective view; the question is closed
```

Every passage is a citation: paragraph id, UTF-16 span, and the exact words, which
`$L verify` checks against the paragraph's sha256. The library has not chosen; it shows what each
answer would change before the author commits to one.

## 4. Correct the interpretation

```
$ $L decide $B --question "Q:mention:m:ch3.p3:1-9" --type CORRECT --answer x2 \
      --note "Mr. Hale is Edith's father" --decisions $LOG --setting $S
Recorded d1: CORRECT x2 for Q:mention:m:ch3.p3:1-9
  → mention m:ch3.p3:1-9: ambiguous → Arthur Hale
  → reinterpretation: 'Mr. Hale' is ambiguous among 'Tomas Hale', 'Arthur Hale' ⇒ 'Mr. Hale' is Arthur Hale
The text and the first-reading journals are unchanged.
```

The log is one JSON line per decision (`literarynlp.decision.v1`), carrying the citations it relied on.

## 5. See the retrospective change, and the first reading stay intact

```
$ $L retrospective $B --setting $S --decisions $LOG --out retro.json
```

Among the reinterpretations, alongside the ones the text itself causes (the ferryman revealed as
Tomas Hale, cause TEXT) and the setting causes (Arthur Hale = "Old Crow", cause SETTING), there is
now one caused by the author:

```
MENTION_RESOLVED | 'Mr. Hale' is ambiguous among 'Tomas Hale', 'Arthur Hale' => 'Mr. Hale' is Arthur Hale | AUTHOR
```

```
$ $L first-reading $B --out journals-after.jsonl
$ cmp journals-before.jsonl journals-after.jsonl && echo identical
identical
```

## 6. Edit the passage, and watch only that decision go stale

```
$ $L replay $B --decisions $LOG --setting $S
d1  ACTIVE  CORRECT  Q:mention:m:ch3.p3:1-9
```

After changing "before the thaw" to "before the spring thaw" in `ch3.p3`:

```
$ $L replay edited.book.json --decisions $LOG --setting $S
d1  STALE  CORRECT  Q:mention:m:ch3.p3:1-9  (ch3.p3[1,9): paragraph ch3.p3 changed since the citation was made)
```

A decision citing other paragraphs stays ACTIVE through the same edit (`DecisionReplayTest`).

## The same flow from Java

`examples/consumer` is a separate Maven project that does steps 2–5 through the public API
(`ReadingSession`) and asserts the outcome in a JUnit test. `scripts/consumer-check.sh` builds the
library from clean, installs it into an isolated repository, and builds and runs the consumer against
that repository only.
