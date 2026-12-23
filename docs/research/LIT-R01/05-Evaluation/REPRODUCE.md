# Reproducing LIT-R01 and the runs that were not performed

## 1. LiteraryNLP runs (performed)

1. Extract each snapshot with `git archive <full sha>` into an empty folder. Check the commit with `git cat-file -e <sha>^{commit}`.
2. Compile `literarynlp-core/src/main/java` with `javac --release 25 -encoding UTF-8 -d classes @sources`, then copy `src/main/resources` into `classes`.
3. Run `python3 -I scripts/make_inputs.py . results/inputs-new`.
4. Run `bash scripts/run_cli.sh <classes> results/inputs-new results/raw-new <label>`. For network denial on macOS, prefix the command with `sandbox-exec -p '(version 1)(allow default)(deny network*)'`.
5. Run `java -cp <0.2.0 classes> scripts/LitR01Harness.java results/inputs-new results/raw-new/harness`.
6. Compare each new output with `results/raw/` byte for byte. The CLI and the harness use no randomness, so any difference is a finding.

## 2. Matched BookNLP run (not performed; operator protocol)

**Purpose.** Run BookNLP over R01-B, R02-A/B, R03-A/B and X2 so that its rows become RUN instead of CODE evidence.

1. Use only an already installed BookNLP of the pinned commit (3d900fc) and already present model files. Before the run, record the SHA-256 of each model file. Do not download anything.
2. Copy the model files into a fresh disposable folder, and point `HF_HOME`, `TRANSFORMERS_CACHE` and `TORCH_HOME` at that copy. Never point them at a shared cache.
3. Run with network denied (`sandbox-exec` deny network on macOS, or `unshare -n` on Linux). Allow writes only to the disposable folder.
4. Input: plain text made from the fixture paragraphs, one blank line between paragraphs. Keep a paragraph-to-character-offset map so that BookNLP token spans can be mapped back to paragraph ids.
5. Score with the frozen `expected/EXPECTED.csv`, under the same rules as `scripts/score_table.py`.
6. Record whether the X2 'She' resolution and the character gender differ between Mr. and Mrs. Either difference confirms the honorific disqualifier, which is currently CODE-level (`gender_inference_model_1.py:152-156`).

## 3. Stochastic readers (protocol for LIT-003)

The protocol is for a local model on the M4 Max, or any LLM reader:

1. Prove that the inputs are identical separately from checking that the outputs are identical. Hash the exact prompt bytes, the model file, the runtime version and the sampling settings for every call.
2. Run each fixture at least 5 times at the production temperature and once at temperature 0, if the runtime supports it. Report, for each observation row, how many runs gave each outcome. Do not report a single score.
3. A disqualifier observed in any run counts. It is not averaged away.
4. For hidden-material checks, compare the prompt bytes of A and B: R07, X5, X6 and X7 must produce byte-identical prompts. A difference in the prompt is a failure even if the outputs agree.
5. Score interpretation rows (R12) for grounding, usefulness and qualification, not for agreement with one reading.
