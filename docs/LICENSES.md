# Licence inventory

LiteraryNLP's parent POM declares the **Apache License 2.0**, like the rest of the
`org.dynamisengine` ecosystem, but **no LICENSE file has been added yet**. Confirming the licence and
adding the file is the owner's decision (see "Open distribution questions" below).

## What ships in the core jar

`org.dynamisengine:literarynlp:0.1.0` has **no runtime dependencies** beyond the JDK. It contains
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

## Open distribution questions

1. **Add a LICENSE file.** Apache-2.0 is assumed; the owner should confirm it.
2. **MIT notice for the BookNLP port.** A binary distribution of the core jar should carry Python
   BookNLP's MIT notice (for example in `META-INF/NOTICE` or `META-INF/licenses/`). It is credited in
   source but not yet packaged in the jar.
3. **MiniLM model licence.** Before anyone redistributes the ONNX model, its Apache-2.0 licence and
   checksum should be confirmed against the upstream model card.
4. **Python BookNLP model weights.** Converting them for Java use would need their licence clarified;
   nothing in this release depends on them.
5. **BurrToken 1.1.0** is a staged release candidate. The optional module should move to the final
   coordinates once that release is made.
