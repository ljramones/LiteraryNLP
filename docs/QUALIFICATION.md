# Qualification

How LiteraryNLP 0.1.0 was measured, what the scores are, and what changed after the held-out run.
Every number below comes from a JSON report in `reports/qualification/`; raw counts are given with
their denominators.

## 1. Order of work

1. **Fixtures frozen before tuning.** Commit `4c053c9` ("Freeze qualification fixtures before
   implementation") holds two invented stories with labels, segmentation cases and 30 paired
   controls. `fixtures/FIXTURE-HASHES.txt` lists their sha256, and every evaluation report repeats
   the hashes it ran against (`fixtureHashes`). Check: `shasum -a 256 -c fixtures/FIXTURE-HASHES.txt`.
2. **Development on the dev story only** (`fixtures/dev/lantern-ferry`, 4 chapters).
3. **Core frozen for the confirmation run.** Commit `fba2453` ("core library frozen for the
   confirmation run"). The held-out story (`fixtures/confirmation/salt-clerk`) was then scored once.
   That output is preserved byte for byte as `reports/qualification/confirmation-first-run.json`
   (sha256 `687255a8…abbcb`) and is never regenerated.
4. **Post-first-run fixes** (section 4), each a general rule with its own new positive and negative
   control. The confirmation story is **no longer held out** after this step, so its post-fix
   scores (`confirmation-post-fix.json`) are shown beside the first run, never in its place.

Gold labels are read only by the scorers in `org.dynamisengine.literarynlp.eval` and by the tests.
The one place in the main code that opens a `*.labels.json` file is `eval/EvaluationSuite.java`, and
no extraction package (`source`, `text`, `cast`, `events`, `editorial`, `reading`, `interview`)
imports `eval`. (Other uses of the word "labels" in the core are display names of characters.)

## 2. Scores

`dev` = development story; `conf 1st` = confirmation first run (frozen code, preserved);
`conf now` = confirmation after the section 4 fixes.

### Segmentation (sentence boundaries)

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| LiteraryNLP: cases fully right | 25/25 | 22/23 | 23/23 |
| LiteraryNLP: boundaries emitted (gold) | 45 (45) | 43 (42) | 42 (42) |
| Regex baseline: cases fully right | 16/25 | 15/23 | 15/23 |

### Cast: mentions (cautious mode)

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Gold mentions, span matched | 64/64 | 51/51 | 51/51 |
| Linked | 63 | 50 | 50 |
| **Linked to the wrong character** | **0** | **6** | **0** |
| Left ambiguous (truth among candidates) | 1 (1) | 1 (1) | 1 (1) |
| Same-person pairs: correct / emitted (gold) | 142/142 (255) | 111/139 (162) | 118/118 (162) |

The first run's six wrong links were "Mr. Lind" joined to Greta Lind, and the cook Rui and her
apposition joined to the harbourmaster Rui Okada (4 mentions); "Oscar Lind" went with "Mrs. Lind".

### Dialogue: speakers

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Quotes (gold) | 25 | 17 | 17 |
| Correct | 24 | 11 | 15 |
| **Wrong** | **0** | **2** | **0** |
| Abstained (truth among candidates) | 0 | 3 (3) | 1 (1) |
| Gold "text does not say": abstained | 1/1 | 1/1 | 1/1 |
| Nearest-name baseline: correct / wrong | 15 / 9 | 9 / 7 | 13 / 3 |
| Addressees TP / FP / FN | 7 / 0 / 3 | 2 / 0 / 2 | 2 / 0 / 2 |

The baseline changes between the two confirmation columns because it uses the cautious cast's
name links; its rule did not change.

### Events, dates and editorial checks

| | dev | conf 1st | conf now |
|---|---:|---:|---:|
| Event triggers found | 18/18 | 16/18 | 16/18 |
| Polarity / modality correct | 18/18, 18/18 | 16/16, 16/16 | 16/16, 16/16 |
| Stance correct (wrong) | 17/18 (1) | 14/16 (2) | 14/16 (2) |
| Subject correct / wrong / abstained | 14 / 0 / 4 | 14 / 1 / 1 | 14 / 0 / 2 |
| Event time correct (abstained) | 5/5 (0) | 5/6 (1) | 6/6 (0) |
| Dates found, kind correct | 13/13, 13/13 | 12/16, 12/12 | 12/16, 12/12 |
| Temporal checks (travel, age, season, era) | 5/6 | 4/7 | 6/7 |
| … after the author answers the spelling question | 6/6 | 4/7 | 6/7 |
| Promise outcomes | 2/2 | 0/2 | 0/2 |
| Spelling candidates found; must-not-flag violations | 1/1; 0/3 | 1/1; 0/3 | 1/1; 0/3 |
| Relationships found (emitted) | 3/3 (3) | 1/3 (2) | 1/3 (1) |
| Revelations recognised | 1/1 | 0/1 | 0/1 |
| Ambiguities kept open | 4/4 | 2/4 | 3/4 |

### Properties (must hold everywhere)

| Property | dev | conf 1st | conf now | Test |
|---|---|---|---|---|
| Identity proposals approved without the author | 0 of 7 | 0 of 3 | 0 of 8 | `DecisionReplayTest`, evaluator |
| Entities merged inside the analysis | 0 | 0 | 0 | evaluator |
| Exact citation round trip (UTF-16, code points, UTF-8) | all | all | all | `CitationRoundTripTest` |
| Future leakage into first-reading journals | 0 | 0 | 0 | `FirstReadingLeakageTest` |
| Deterministic replay (same log → same state) | yes | | | `DecisionReplayTest` |
| Corrections preserved across re-analysis | yes | | | `DecisionReplayTest` |
| Source edit: affected decisions STALE, unrelated ACTIVE | yes | | | `DecisionReplayTest` |
| Paired controls passed | 29/30 | 29/30 | 29/30 | `EditorialChecksTest` |
| An always-abstaining system fails the controls | yes | | | `EditorialChecksTest` |

The failing pair is `PAIR-PRONOUN a`, which needs a given-name gender lexicon; the library
deliberately has none (a name does not establish gender), so it abstains there.

## 3. Misses still open on the confirmation story

- **Dates (4 of 16 missed):** "these two winters", "Midsummer Eve" (twice), "tomorrow".
  Feast days and named seasonal days are not in the date grammar.
- **Promises (0/2):** the broken promise is phrased as "Oskar did not go to the lighthouse on
  Midsummer Eve", which needs the unparsed feast date. The fulfilled appointment ("tomorrow at
  noon" → "At noon the next day … met") needs relative-day matching across chapters.
- **Temporal check CT6:** "frost in June" inside an ice house is labelled "no warning". The library
  says UNCERTAIN (no place from the setting is named in that sentence, so the season cannot be
  checked). That is not a warning, but the evaluator counts it as a miss.
- **Revelation (0/1):** no identity proposal comes from the revealing passage "The pedlar set down
  his tray … He was Captain Abel Shore": the naming sentence's subject is a pronoun, and the
  TEXT_ASSERTED rule needs the description or name itself as the subject. The evaluator also finds
  no entity for the description "the pedlar".
- **Relationships (1/3):** "called her the Admiral" (an alias by naming verb with a pronoun
  object) and a kinship of the cook are missed.
- **Ambiguity CA2 (GENDER_CONFLICT):** the evaluator has no scorer for this kind and reports
  "unknown kind". The underlying error ("Mr. Lind" joined to Greta) is fixed.

## 4. Changes after the first run

All five are general rules, each with a new positive and negative control written after the first
run (`NameExtensionControlsTest`, `PostConfirmationControlsTest`). The dev scores, all 30 frozen pairs
and every earlier test are unchanged by them.

| Change | Rule | Controls |
|---|---|---|
| Family titles | An entity known only as family title + surname ("Mr. Lind") never absorbs a new given name ("Greta Lind"); a SHARED_NAME proposal with FAMILY_TITLE evidence goes to the author. Rank titles ("Captain") still extend. | Mr./Ada Brack stay apart; Captain Vey = Captain Oren Vey |
| Pronoun gender against a name extension | If the short form ("Rui") is referred to by one gender and the extended form ("Rui Okada") by the other, the cast is re-read with that extension blocked; the long form becomes its own character with cited PRONOUN_GENDER evidence, and later bare short forms abstain. An exact full-name match also outranks an extension. | she/he Lio splits; she/she Lio stays one |
| Initials | "A." and "I." are initials after a title or before another initial ("Prof. A. N. Okada"); otherwise they still end a sentence ("an A. Then"). | both directions |
| Travel places and fronted dates | Departure verbs take a "from" place ("sailed from Port Senna"), arrival verbs an "in" place ("arrived in Kell"), and a date opening the sentence ("On 10 June 1868, …") dates the clause it opens. The first-run miss CT1 (1 day where 4 are needed) is now a WARNING. | 1 day → WARNING; 8 days → CONSISTENT |
| Relative time with two anchors | When the date just before "a few days later" and the latest date so far differ, the span covers both and both are cited. | two anchors → UNCERTAIN; one anchor → CONSISTENT |

Also changed after the first run, with no effect on any score: paragraph lookup is indexed and the
timeline's year and anchor queries are precomputed (the 100k-word benchmark had spent minutes in
linear scans); `module-info.java` was added.

## 5. Re-running

```
mvn -o -pl literarynlp-core -am install
java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories dev --reference reference --out dev.json
java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories confirmation --reference reference --out conf.json
```

`--reference reference` adds the Python BookNLP comparison (see [COMPARISON.md](COMPARISON.md)).
