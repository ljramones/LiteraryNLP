# Licence inventory

LiteraryNLP is licensed under the **Apache License 2.0**: the full text is in `LICENSE` at the
repository root, `NOTICE` names the one third-party portion, and `licenses/booknlp-MIT.txt` holds
Python BookNLP's MIT notice verbatim. All three are packaged into every jar the build produces, as
`META-INF/LICENSE`, `META-INF/NOTICE` and `META-INF/licenses/booknlp-MIT.txt` (parent POM,
`<resources>`). The `LICENSE` file is byte-identical to the Apache Software Foundation's
`LICENSE-2.0.txt` (sha256 `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30`, the
same text as the `META-INF/LICENSE.txt` of twelve Apache jars in the local Maven repository).

## What ships in the core jar

`org.dynamisengine:literarynlp:0.2.0` has **no runtime dependencies** beyond the JDK. It contains
one port of third-party code:

| Code | Source | Licence | Where |
|---|---|---|---|
| Name clustering (`name_cluster`, `get_variants`, `cluster`, `calc_overlap`) | Python BookNLP, `booknlp/english/name_coref.py`, git `3d900fc` | MIT, Copyright (c) 2021 David Bamman | `cast/BookNlpNameClusterer.java`, credited in its Javadoc. The MIT notice must travel with binary distributions (see below). |

Nothing was copied from the archival Java BookNLP (`book-nlp`, git `7a09e01`). That repository has
no licence file and depends on Stanford CoreNLP (GPL), so it was read for reference only.

Test-only dependency: JUnit Jupiter 5.11.4 (EPL-2.0), not shipped.

## Optional modules (not in the core jar; each behind a Maven profile)

| Module | Dependency | Licence | Notes |
|---|---|---|---|
| `literarynlp-burrtoken` (`-Pburrtoken`) | `org.dynamisengine:burrtoken:1.1.0` (staged RC, not on Central) | Apache-2.0 | Its jar carries NOTICE and licences for ExpressoInference (Apache-2.0) and llama.cpp (MIT). Tokenizer files are converted from upstream tokenizers whose own terms may apply; see `docs/BURRTOKEN.md`. |
| | Llama 3.2 1B Instruct GGUF (tests only, metadata read) | Llama 3.2 Community Licence | Only the tokenizer metadata is read; the file is never copied or shipped. |
| `literarynlp-onnx` (`-Ponnx`) | `com.microsoft.onnxruntime:onnxruntime:1.32.0` | MIT (POM) | The jar ships no ThirdPartyNotices file; its bundled native libraries' notices should be checked before redistribution. |
| | all-MiniLM-L6-v2 ONNX export (local file, not shipped) | Apache-2.0 per upstream; **not verifiable locally** (the export has no model card or licence file) | Provenance in `docs/ONNX.md`. |
| | `bert-char-classes.txt` (467 ranges) | Derived from the behaviour of Hugging Face `tokenizers` 0.23.3 (Apache-2.0) | Character classes captured by probing, not copied source. |
| `literarynlp-eval` (`-Peval`, comparisons only) | Apache OpenNLP tools 2.5.14 | Apache-2.0 | |
| | OpenNLP UD English models 1.3.0 | Apache-2.0; training data UD English EWT is CC BY-SA 4.0 | Fetched by opt-in script into `.work/`, never committed. |
| | LanguageTool `language-en` 6.8 | LGPL-2.1-or-later | Comparison only; rejected for the core. |
| | Apache Lucene 10.6.1 | Apache-2.0 | Comparison only. |
| | JGraphT 1.5.3 | EPL-2.0 or LGPL-2.1-or-later | Test oracle only. |
| | spaCy 3.7.5 + en_core_web_sm 3.7.1 (Python, recorded outputs) | MIT | Comparison only, through committed recorded outputs. |

## Reference material (read or run in isolation, not shipped)

| Item | Licence |
|---|---|
| Python BookNLP 1.0.7 (git `3d900fc`) and its small models (entities, coref, speaker; BERT bases from `google/bert_uncased_L-{2,4,8}_H-256_A-4`) | Code MIT. The model files carry no separate licence statement; the Google BERT miniatures are understood to be Apache-2.0 (not verified locally). Outputs on invented text are committed under `reference/python-booknlp/runs/`. |
| Stanford CoreNLP clone (git `e31428cdf`) | GPL (LICENSE.txt is GPL-3; README says v2 or later). Reference only. |
| HeidelTime, Choco | Not fetched; licences not verified locally. |

## Runtime dependencies (from `mvn dependency:tree -Dscope=runtime`)

| Artifact | Runtime dependencies |
| --- | --- |
| `org.dynamisengine:literarynlp:0.2.0` | none |
| `org.dynamisengine:literarynlp-onnx:0.2.0` | `literarynlp`, `com.microsoft.onnxruntime:onnxruntime:1.32.0` (MIT) |
| `org.dynamisengine:literarynlp-burrtoken:0.2.0` | `literarynlp`, `org.dynamisengine:burrtoken:1.1.0` (Apache-2.0, release candidate) |
| `org.dynamisengine:literarynlp-eval:0.2.0` | none at run time; every comparison library is test scope and the module is never distributed |

## What the repository redistributes

| Material | Where | Status |
| --- | --- | --- |
| Invented stories, labels, settings, segmentation cases and minimal pairs | `fixtures/` | Original work written for this project; Apache-2.0 with the rest of the repository. No real people, manuscripts or existing works. |
| Python BookNLP outputs on the invented stories | `reference/python-booknlp/runs/` | Machine output of BookNLP 1.0.7 (MIT code) on our own text. No model weights are committed: only their sha256 (`models.sha256`, `hf-files.sha256`) and the lock file used. Input files are stored byte for byte (`.gitattributes`), CRLF included. |
| spaCy recorded outputs | `literarynlp-eval/src/test/resources/spacy/` | Machine output of spaCy 3.7.5 with `en_core_web_sm` 3.7.1 (MIT) on our own text. |
| MiniLM parity reference | `literarynlp-onnx/src/test/resources/parity/minilm-reference.json` | Token ids and embedding values computed by all-MiniLM-L6-v2 (Apache-2.0 per its model card) for our own probe text: derived measurements, not weights. |
| BERT character classes | `literarynlp-onnx/src/main/resources/.../bert-char-classes.txt` | 467 code-point ranges recorded by probing Hugging Face `tokenizers` 0.23.3 (Apache-2.0); no source was copied. |
| Model weights, GGUF files, ONNX exports, OpenNLP models, virtual environments | not committed | Supplied locally and located by property or environment variable (`docs/SETUP.md`); `.work/` is git-ignored. |

There are no binary files in the repository; the largest committed file is the 568 KB MiniLM
reference JSON.

## Remaining distribution notes

1. **MiniLM model licence.** Anyone who redistributes the ONNX model itself should confirm its
   Apache-2.0 licence and checksum against the upstream model card; LiteraryNLP does not ship it.
2. **ONNX Runtime native libraries.** The `onnxruntime` jar bundles native libraries whose
   third-party notices it does not include; check them before shipping an application that bundles
   that jar.
3. **Python BookNLP model weights.** Converting them for Java use would need their licence
   clarified; nothing in this release depends on them.
4. **BurrToken 1.1.0** is a release candidate under review. `literarynlp-burrtoken` resolves it from
   the staged artifacts; it should move to the published coordinates once that release is made.
