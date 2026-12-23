# LiteraryNLP

A Java 25 library that reads English fiction on your own machine and gives a novelist evidence they can
check. Every finding cites the exact passage. Where the text is open, it asks instead of guessing, and
it never decides who is who for the author.

**0.2.0** (2026-12-23) · `org.dynamisengine:literarynlp:0.2.0` · Apache-2.0 · JDK 25 only,
no network, no models. Previous release: 0.1.0. Release notes: [CHANGELOG.md](CHANGELOG.md). Consumer
contract: [docs/API.md](docs/API.md) (0.1.0, unchanged) and [docs/lit-002/API-MAPPING.md](docs/lit-002/API-MAPPING.md)
(0.2.0 additions).

## New in 0.2.0: foundations for an independent literary reader

0.2.0 adds the following, without a live reader:

- exact source scopes with content-free gaps;
- leak-free, reproducible first readings;
- a durable decision journal with crash recovery, archive, revoke, marked purge and marker-free erasure;
- a typed ontology with epistemic rules;
- decisions that survive revision;
- a sealed-assessment workflow that keeps the author interview closed until a complete reading has been
  delivered.

See the [guide](docs/lit-002/GUIDE.md). One command runs the whole acceptance scenario on a disposable copy
of an invented story:

```
java -jar literarynlp-core/target/literarynlp-0.2.0.jar demo
```

## What it answers

1. **Who appears, which names may be the same person, and where is the evidence ambiguous?**
   Cautious name linking: "Mr. Hale" with two Hales stays ambiguous, with both candidates cited.
   Identities are only ever proposed.
2. **Who spoke each line, who could have heard it, and what remains unknown?** Attribution with
   candidates, addressees and abstention: a line the text leaves open is never given a speaker.
3. **Which name spellings or dates merit an editorial question?** Spelling variants, travel times
   against the story bible, ages, seasons and hemispheres, inferred years, and kept or broken promises.
4. **What did the first reading suggest before a later revelation changed it?** One journal per
   chapter, computed from that chapter's prefix alone, beside a retrospective that names the cause of
   each change: the text, the setting, or the author.

The author answers questions (confirm, correct, defer, or keep deliberately ambiguous). Answers go
to an append-only log that replays deterministically. Editing a cited passage makes exactly the
decisions that relied on it stale.

## Quick start

```
mvn -pl literarynlp-core -am install
L="java -jar literarynlp-core/target/literarynlp-0.2.0.jar"
$L questions fixtures/dev/lantern-ferry.book.json --setting fixtures/dev/lantern-ferry.setting.json --decisions my-decisions.jsonl
```

Walkthrough: [docs/DEMO.md](docs/DEMO.md). Setup, optional modules and every command:
[docs/SETUP.md](docs/SETUP.md).

## Results in brief

On the invented development story, the library linked no mention to the wrong character (0 of 63) and
gave no line to the wrong speaker (24 right of 25; the one the text leaves open was left open). On the
held-out story's frozen first run: 6 wrong links of 50 and 2 wrong speakers of 17. Python BookNLP on
the same story: 3 and 3. After general fixes made in response, both are 0. Both runs are reported
separately in [docs/QUALIFICATION.md](docs/QUALIFICATION.md) and
[docs/COMPARISON.md](docs/COMPARISON.md).

For the release, an independent author wrote three new stories (5,045 words) built around hard cases:
twin names, disguise, AI and animal speakers, unreliable testimony, nested dialogue and uncertain
chronology. Results:
- **Blind run, unchanged release candidate:** 22 wrong links of 257 and 10 wrong speakers of 167,
  with 69 lines left open. Python BookNLP on the same stories: 32 wrong links of 285 and 52 wrong
  speakers of 154.
- **After six general fixes:** 22 and 6.
- **Still weak:** identical names, revelations, vague dates and relationships. These are listed in
  [QUALIFICATION.md §5](docs/QUALIFICATION.md#5-independent-qualification-release).

A 100k-word novel analyses in about 0.5 s cold and 0.26 s
warm on an Apple M4 Max ([docs/BENCHMARKS.md](docs/BENCHMARKS.md)). The 0.2.0 recomputation after a
decision or edit takes 0.41 s at 100k words and 5.5 s at 1M words (warm, p95;
[docs/lit-002a/PERFORMANCE.md](docs/lit-002a/PERFORMANCE.md)). Qualification and release evidence:
[docs/lit-002a/EVIDENCE.md](docs/lit-002a/EVIDENCE.md).

## Layout

| Path | |
|---|---|
| `literarynlp-core/` | The library and CLI (Apache-2.0 declared, JDK only) |
| `literarynlp-burrtoken/` | Optional: exact model-subword counts through BurrToken (`-Pburrtoken`) |
| `literarynlp-onnx/` | Optional: MiniLM embeddings and passage finding through ONNX Runtime (`-Ponnx`) |
| `literarynlp-eval/` | Comparisons with OpenNLP, spaCy, LanguageTool, Lucene, JGraphT (`-Peval`) |
| `examples/consumer/` | A separate project using the built jar: the minimal consumer and the contract tests |
| `fixtures/` | Invented stories, labels and paired controls, frozen with hashes before tuning; `fixtures/independent/` is the release qualification corpus |
| `reference/python-booknlp/` | Isolated, genuine Python BookNLP runs on the same stories |
| `reports/qualification/` | Score reports, including the preserved first run on the held-out story and the blind run on the independent corpus |

## Documentation

- [ARCHITECTURE.md](docs/ARCHITECTURE.md): modules, packages, identifiers, design principles
- [API.md](docs/API.md): the consumer contract (entry points, offsets, threading, schemas, errors)
- [QUALIFICATION.md](docs/QUALIFICATION.md): method, scores, open misses, post-first-run changes, independent release qualification
- [COMPARISON.md](docs/COMPARISON.md): Python BookNLP vs cautious vs BookNLP-faithful vs baseline
- [BENCHMARKS.md](docs/BENCHMARKS.md): 100k-word timings and memory
- [INVENTORY.md](docs/INVENTORY.md): the archival Java and Python BookNLP, and the capability map
- [TOOL-DECISIONS.md](docs/TOOL-DECISIONS.md): OpenNLP, LanguageTool, Lucene, HeidelTime/Choco, JGraphT, CoreNLP, spaCy
- [BURRTOKEN.md](docs/BURRTOKEN.md) and [ONNX.md](docs/ONNX.md): the optional modules
- [LICENSES.md](docs/LICENSES.md): licence inventory, notices, what the repository redistributes
- [TOMOE-MAPPING.md](docs/TOMOE-MAPPING.md): mapping evidence to TheTomoeProject's occurrence reviews (an untested example)

Deferred by design: RDF stores, vector databases and agent frameworks.

## Licence

Apache License 2.0 ([LICENSE](LICENSE)). The name-clustering port derives from Python BookNLP
(MIT, Copyright (c) 2021 David Bamman); see [NOTICE](NOTICE) and
[licenses/booknlp-MIT.txt](licenses/booknlp-MIT.txt). Every jar carries all three under `META-INF/`.
