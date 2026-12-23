# Comparison: Python BookNLP, LiteraryNLP cautious, BookNLP-faithful and the baseline

Four systems were scored on the same two invented stories, with the same scorer and gold labels.
The same four on the three stories of the independent release corpus are in
[QUALIFICATION.md §5](QUALIFICATION.md#5-independent-qualification-release).

| System | What it is |
|---|---|
| **Python BookNLP** | Genuine, unmodified outputs of Python BookNLP 1.0.7 (git `3d900fc`, small model, CPU, offline), imported with `BookNlpImport`, which refuses any file whose bytes differ from the exported text and verifies every token (805/805 dev, 660/660 confirmation). Run details: `reference/python-booknlp/runs/RUNS.md`. |
| **LiteraryNLP cautious** | The library's default: names link incrementally, and two or more remaining candidates give AMBIGUOUS. |
| **BookNLP-faithful** | The same pipeline with the Java port of Python BookNLP's name clustering (`BookNlpNameClusterer`, from `name_coref.py`) in place of the cautious linker. |
| **Nearest-name baseline** | Each quote goes to the nearest named person before it. It never abstains. |

Python BookNLP's speaker and coreference models are neural (BERT); the Java modes are rule-based
and need no model files.

Scoring: a mention counts as "linked to the wrong character" when the gold character of its system
cluster (or entity) differs from its own gold character. "Same-person pairs" counts mention pairs
placed together. Pairs are only counted among span-matched mentions, which is why Python BookNLP
has fewer gold mentions to pair. Speakers are scored per gold quote. Abstaining is never counted as
correct, and attributing a line the text leaves open counts as an error. Source:
`literarynlp-core/src/main/java/org/dynamisengine/literarynlp/eval/` (`CastScorer`, `BookNlpComparison`).

## Dev story (lantern-ferry: 64 gold mentions, 25 quotes, 1 unattributable)

| | Python BookNLP | Cautious | Faithful | Baseline |
|---|---:|---:|---:|---:|
| Mentions span-matched | 57/64 | 64/64 | 64/64 | — |
| Mentions linked | 57 | 63 | 64 | — |
| **Linked to the wrong character** | **0** | **0** | **3** | — |
| Left ambiguous | 0 | 1 | 0 | — |
| Same-person pairs correct / emitted (gold 255) | 123/123 | 142/142 | 136/148 | — |
| Quotes matched | 24/25 | 25/25 | 25/25 | 25/25 |
| Speakers correct | 22 | 24 | 22 | 15 |
| **Speakers wrong** | **1** | **0** | **2** | **9** |
| Unattributable line: abstained / attributed | 0 / 1 | 1 / 0 | 0 / 1 | 0 / 1 |

## Confirmation story (salt-clerk: 51 gold mentions, 17 quotes, 1 unattributable)

Python BookNLP never saw the code, so its numbers are the same in both columns. The cautious mode is
shown at its preserved first run (frozen code) and after the post-first-run fixes in
[QUALIFICATION.md](QUALIFICATION.md) section 4. Faithful mode was not affected by those fixes.

| | Python BookNLP | Cautious (1st run) | Cautious (now) | Faithful | Baseline (1st / now) |
|---|---:|---:|---:|---:|---:|
| Mentions span-matched | 45/51 | 51/51 | 51/51 | 51/51 | — |
| Mentions linked | 45 | 50 | 50 | 51 | — |
| **Linked to the wrong character** | **3** | **6** | **0** | **3** | — |
| Left ambiguous | 0 | 1 | 1 | 0 | — |
| Same-person pairs correct / emitted (gold 162) | 72/84 | 111/139 | 118/118 | 104/116 | — |
| Quotes matched | 16/17 | 17/17 | 17/17 | 17/17 | 17/17 |
| Speakers correct | 12 | 11 | 15 | 15 | 9 / 13 |
| **Speakers wrong** | **3** | **2** | **0** | **1** | 7 / 3 |
| Abstained (truth among candidates) | 0 | 3 (3) | 1 (1) | 0 | 0 |
| Unattributable line: abstained / attributed | 0 / 1 | 1 / 0 | 1 / 0 | 0 / 1 | 0 / 1 |

Python BookNLP's confirmation errors: the cook "Rui" (3 mentions) is clustered with the
harbourmaster Rui Okada, the same subset-name merge that the cautious first run and the faithful
port make. Its three wrong speakers are Rui Okada for the cook's line, Greta for a line of Oskar's,
and Captain Shore for Oskar's "You let them toll the bell for you"; it also attributes the
unattributable "Leave it." On dev its one wrong speaker gives a line of Mara's to the ferryman.

## Reading the comparison

- On wrong-character links, Python BookNLP and the cautious mode are close on dev (0 and 0). On the
  held-out first run, Python made 3 errors and cautious made 6. That first-run gap is the honest
  held-out result. The fixes that brought cautious to 0 were made after seeing it.
- The cautious mode's advantage is that it abstains: it leaves the unattributable line alone in both
  stories, where all three other systems attribute it.
- The faithful port reproduces BookNLP's whole-book clustering behaviour: all 3 of its dev errors
  put the boy Kenji with Kenji Mori, and all 3 confirmation errors put the cook Rui with Rui Okada.
  Keeping shared names apart is the main reason the cautious linker exists.
- Python BookNLP misses 7 and 6 gold mention spans, so it emits fewer pairs. It also gives entity
  types, supersenses and events that LiteraryNLP does not compare here.

## What is Java, optional, Python-only, or parity work remaining

| Capability | Where it lives | Status |
|---|---|---|
| Name clustering (BookNLP algorithm) | Java core, faithful mode | Ported; compared above |
| Mention detection, pronoun linking, quote attribution | Java core (rules) | Replaces BookNLP's neural models; measured above, not parity |
| Sentence/token segmentation | Java core | Replaces spaCy (used by BookNLP); spaCy and OpenNLP measured in `literarynlp-eval` |
| Events with stance/modality/time, editorial checks, first reading, interview | Java core | New; BookNLP has no equivalent |
| Model-subword token counts | `literarynlp-burrtoken` (optional) | Exact parity with three tokenizer families; other families refused |
| Sentence embeddings, passage finding | `literarynlp-onnx` (optional, MiniLM) | Exact WordPiece parity; embeddings within 7.9e-9 |
| Entity types (PER/LOC/FAC/GPE/VEH/ORG), supersense tagging, BookNLP event tagging | Python BookNLP only | Not ported; only person entities are in scope |
| Neural coreference and speaker attribution | Python BookNLP only | Not ported; would need its PyTorch weights converted (licence and size questions open) |
| Gender inference from names | Python BookNLP only | Deliberately not ported (a name does not establish gender) |

Re-run: `java -jar literarynlp-core/target/literarynlp-0.1.0.jar eval fixtures --stories all --reference reference`.
