# Python BookNLP reference runs (small model)

**These are genuine, unmodified outputs of Python BookNLP 1.0.7 at git
`3d900fc2224e55960c3363826ae28539b77b4204`, run with the small model and pipeline
`entity,quote,supersense,event,coref`.** They ran on CPU, offline, on 2026-12-22, on the machine
described below. Nothing in `runs/<document>/` was edited after BookNLP wrote it. Each file is a
byte-for-byte copy of the run-1 output, and run 2 and every later run produced identical bytes
(see [Determinism](#determinism)). The sha256 of every output file is listed under `outputs` in
`run-metadata.json`.

This folder is a reference for comparing the Java library against BookNLP. It is not part of the
library and is not needed to build it.

## Independent release corpus (added later)

The three stories of `fixtures/independent/` were run the same way on 2026-12-22, after the runs
below. Each story was run twice, offline, with the same environment, and run 2 was byte-identical
to run 1 for every output file. Outputs are in `runs/indep-<story>/`; logs, the raw `/usr/bin/time
-l` reports and the run information for both runs are in `runs/logs/indep-<story>.run{1,2}.*`; the
offset checks are in `runs/indep-<story>.offset-check.json`. `run-metadata.json` and
`pip-freeze.txt` were left as they were recorded for the first two documents, and they still
describe the environment.

| Document | Tokens (verified) | Entity rows | Quotes | Run 1 wall / max RSS |
|---|---:|---:|---:|---|
| indep-tidewell-log | 2176 (2176) | 323 | 68 | 4.79 s / 906.5 MiB |
| indep-bread-before-kings | 2065 (2065) | 331 | 46 | 3.63 s / 863.6 MiB |
| indep-heron-at-saltmarrow | 2057 (2057) | 358 | 47 | 3.62 s / 845.7 MiB |

## Summary

| Document | Tokens | Entity rows | Quotes | Supersense rows | `.book` characters | Run 1: wall / max RSS | Run 2: wall / max RSS |
|---|---:|---:|---:|---:|---:|---|---|
| dev-lantern-ferry | 805 | 147 | 24 | 284 | 14 | 3.10 s / 718.0 MiB | 3.07 s / 715.5 MiB |
| confirm-salt-clerk | 660 | 113 | 16 | 233 | 14 | 3.01 s / 661.2 MiB | 2.99 s / 659.5 MiB |

Offset sanity check (details in [Offsets](#offset-sanity-check)): **805/805** and **660/660** tokens match
the input text, read the way Python reads it, at code-point indices `[byte_onset, byte_offset)`.

## Files

| Path (relative to the repository root) | What it is |
|---|---|
| `reference/python-booknlp/setup.sh` | Builds the isolated environment. It is idempotent and refuses to download unless `LITNLP_ALLOW_DOWNLOADS=1` |
| `reference/python-booknlp/env.sh` | Sourced by the scripts. Sets `$RUN` and points `HOME`, `TMPDIR`, `XDG_*`, the uv, pip, HF and torch caches, and uv's Python install directory into `$RUN` |
| `reference/python-booknlp/run.sh` | Runs one input offline under `/usr/bin/time -l` |
| `reference/python-booknlp/run_small.py` | The driver (`pipeline`, `model: small`, `model_path`) |
| `reference/python-booknlp/prefetch_hf.py` | Fills `$RUN/hf-cache` with the same `from_pretrained` calls BookNLP makes. Used only by `setup.sh` |
| `reference/python-booknlp/requirements.in` | Top-level pins |
| `reference/python-booknlp/requirements.lock` | `uv pip compile --generate-hashes` output: exact versions plus sha256 for all 56 packages. Resolved for macOS arm64, CPython 3.10 |
| `reference/python-booknlp/models.sha256` | sha256 of the three BookNLP model files |
| `reference/python-booknlp/hf-snapshots.txt`, `hf-files.sha256` | Pinned HF commit for each base model, plus sha256 of `config.json`, `vocab.txt` and `pytorch_model.bin` |
| `reference/python-booknlp/check_offsets.py` | Offset sanity check (standard library only) |
| `reference/python-booknlp/collect_metadata.sh` / `.py` | Regenerates `run-metadata.json` and `pip-freeze.txt` |
| `runs/<document>/<document>.{tokens,entities,quotes,supersense,book,book.html}` | Raw BookNLP outputs |
| `runs/<document>.offset-check.json` | Output of `check_offsets.py` |
| `runs/logs/<document>.run{1,2}.{stdout.log,stderr.log,time.txt,run-info.txt}` | Per-run logs, the raw `/usr/bin/time -l` report, and the command with its UTC start and end times |
| `runs/logs/dev-lantern-ferry.sandboxed.*` | An extra verification run with network and outside writes blocked (see below) |
| `runs/logs/setup-verify-offline.log` | Output of the final offline `setup.sh` run, made immediately before the recorded runs |
| `runs/pip-freeze.txt` | `uv pip freeze` of the venv |
| `runs/run-metadata.json` | All of the above in machine-readable form |

In the logs, absolute paths are replaced by `$RUN` (the work directory) or `<repo>`. That substitution is
the only change made to any log. `$RUN` defaults to `.work/python-booknlp`, which is git-ignored.

## How to reproduce

Run from the repository root. The scripts need bash, uv (0.14.0 was used), git, curl and shasum. The BookNLP
clone is expected at `../booknlp` relative to the repository root; override this with `BOOKNLP_CLONE=...`.

```bash
LITNLP_ALLOW_DOWNLOADS=1 reference/python-booknlp/setup.sh    # once (about 700 MB into .work/python-booknlp)
reference/python-booknlp/setup.sh                             # offline re-verification; downloads nothing
for d in dev-lantern-ferry confirm-salt-clerk; do
  for r in run1 run2; do
    reference/python-booknlp/run.sh reference/python-booknlp/input/$d.txt .work/python-booknlp/out/$d/$r
  done
done
for d in dev-lantern-ferry confirm-salt-clerk; do
  .work/python-booknlp/.venv/bin/python -I -X utf8 reference/python-booknlp/check_offsets.py \
      reference/python-booknlp/input/$d.txt reference/python-booknlp/runs/$d/$d.tokens \
      > reference/python-booknlp/runs/$d.offset-check.json
done
reference/python-booknlp/collect_metadata.sh
```

`run.sh` runs the following command from the repository root:
`/usr/bin/time -l -o <out>/<id>.time.txt .work/python-booknlp/.venv/bin/python -I -X utf8 reference/python-booknlp/run_small.py .work/python-booknlp/models <input> <out> <id>`.
It sets `HF_HUB_OFFLINE=1`, `TRANSFORMERS_OFFLINE=1` and `UV_OFFLINE=1`, plus everything in `env.sh`. The flag
`-X utf8` makes BookNLP's `open(filename)` decode UTF-8 regardless of locale. `-I` ignores user site-packages
and `PYTHON*` variables.

**Verified from scratch:** between round B and the recorded round C (see the chronology below), `setup.sh`
was run with downloads allowed in a fresh, empty work directory (`RUN=.work/python-booknlp-fresh`). It downloaded everything again, all checks passed,
and `run.sh` on both inputs reproduced all 12 output files byte for byte. See
[From-scratch check](#from-scratch-check).

## Environment

| Item | Value |
|---|---|
| BookNLP | 1.0.7, git `3d900fc2224e55960c3363826ae28539b77b4204` (tree `4306de19517c234574e64000bd1d4d61121324da`). Exported with `git archive` from the read-only clone and installed with `uv pip install --no-deps --no-build-isolation $RUN/src`. **tensorflow is not installed**: `setup.py` declares it, but nothing imports it |
| Python | CPython 3.10.22, uv-managed (python-build-standalone 20261009, `cpython-3.10.22-macos-aarch64-none`), arm64, `3.10.22 (main, Oct  9 2026, 15:10:41) [Clang 22.1.3 ]`. Installed into `$RUN/python` |
| Key packages | torch 2.1.2 (CPU; `torch.get_num_threads()` = 16; BookNLP prints `using device cpu`), transformers 4.30.2, tokenizers 0.13.3, huggingface-hub 0.16.4, safetensors 0.3.3, numpy 1.26.4, spacy 3.7.5, en_core_web_sm 3.7.1, thinc 8.2.5, setuptools 69.5.1, typer 0.12.5, click 8.5.1. The full list is in `pip-freeze.txt`. It equals `requirements.lock` package for package (56 packages); only `booknlp` is extra |
| uv | 0.14.0 (Homebrew 2026-12-17 aarch64-apple-darwin) |
| Hardware | `sysctl -n machdep.cpu.brand_string hw.memsize` → `Apple M4 Max`, `137438953472` (128 GiB). 16 cores (12 performance + 4 efficiency) |
| OS | macOS 27.0.1 (build 26A434), Darwin 27.0.0, arm64 |
| Other tools | git 2.98.0, curl 8.7.1 (`/usr/bin/curl`), `/usr/bin/time` (BSD) |

### Pins and deviations

The candidate pins were Python 3.10 via uv, torch 2.1.2, numpy 1.26.4, transformers 4.30.2, tokenizers
0.13.3, huggingface-hub 0.16.4, spacy 3.7.5 with en_core_web_sm 3.7.1, and setuptools<70. All of them were
used as given. Python 3.10 resolved to **3.10.22**, and setuptools<70 resolved to **69.5.1**. The changes:

1. **Added `typer<0.13`** (resolved to typer 0.12.5, which brings in click 8.5.1). Without it, the resolver
   chose typer 0.29.1, which no longer depends on click. `import spacy` then failed:
   ```
   File "$RUN/.venv/lib/python3.10/site-packages/spacy/cli/_util.py", line 22, in <module>
     from click import NoSuchOption
   ModuleNotFoundError: No module named 'click'
   ```
   typer 0.12.x is contemporary with spaCy 3.7.5. Apart from adding click and replacing typer/typer-slim
   (0.29.1/0.24.0 → 0.12.5/0.21.2), the re-resolved lock is unchanged.
2. **Added `wheel`** (0.48.0). `setuptools<70` needs it to build BookNLP with `--no-build-isolation`, which
   avoids a separate build-environment download. `safetensors==0.3.3` and `tqdm` were already in the
   candidate recipe; the other transitive versions are whatever uv resolved on 2026-12-22 and are frozen
   in `requirements.lock`.
3. **BookNLP is installed as a normal (non-editable) package from the `git archive` export.** The installed
   package does include `booknlp/english/data/*`. This was checked: all six data files are present in
   site-packages.

No other changes. No wheels were missing for macOS arm64.

### Downloaded artefacts

Everything below went into `$RUN` only. These are exactly the downloads that were opted into, plus the
interpreter that the "Python 3.10 via uv" pin implies, because no arm64 Python 3.10 was installed. A second
copy of the same artefacts was downloaded once more for the from-scratch check.

| Artefact | Source | Size | sha256 |
|---|---|---:|---|
| `entities_google_bert_uncased_L-4_H-256_A-4-v1.0.model` | `https://people.ischool.berkeley.edu/~dbamman/booknlp_models/` (Last-Modified 2021-11-07) | 61,979,735 | `0620eed33c32c9b15dcbf3303bb3809b4f7ea29eef5311ba55db361a848cda5a` |
| `coref_google_bert_uncased_L-2_H-256_A-4-v1.0.model` | same (2021-11-09) | 40,831,851 | `eadd62a0b5d6f1d8908ee31c9949f863b731046e0e64df8c0c46bedf07a56116` |
| `speaker_google_bert_uncased_L-8_H-256_A-4-v1.0.1.model` | same (2021-11-14) | 57,586,985 | `1f530622219b8d6d90881f0d2eaeeec08ff6b73287d9eac66a1505ee0e6887e5` |
| `en_core_web_sm-3.7.1-py3-none-any.whl` | GitHub release `explosion/spacy-models` | — | `86cc141f63942d4b2c5fcee06630fd6f904788d2f0ab005cce45aadb8fb73889` (hash-checked by uv from the lock) |
| PyPI wheels (56 packages) | PyPI | ≈ 500 MB | every wheel hash-checked against `requirements.lock` |
| CPython 3.10.22 | `releases.astral.sh/github/python-build-standalone/releases/download/20261009/…aarch64-apple-darwin-install_only_stripped.tar.gz` | 24.6 MiB | — (checked by uv) |

Notes on the model files:
- They were fetched with `curl --proto '=https' --tlsv1.2` and placed in `$RUN/models` before BookNLP
  started. BookNLP downloads a model over plain HTTP only when the file is missing, so its own download
  never ran. Each `Content-Length` matched the file size.
- **Upstream publishes no checksums.** The values in `models.sha256` were taken from these HTTPS downloads,
  so they rest on trust on first use. They were reproduced exactly by the second, from-scratch download.

**Hugging Face base models.** Each was requested at revision `main` and resolved to the commit below. The
download fetched `config.json`, `vocab.txt` and `pytorch_model.bin` only. The Hub returned 404 for
`model.safetensors`, `model.safetensors.index.json`, `tokenizer_config.json`, `special_tokens_map.json` and
`added_tokens.json`, and these are cached as `.no_exist` markers. BookNLP overwrites the BERT weights with
its own state_dict, so only `config.json` and `vocab.txt` affect the results.

| Repo | Commit (`refs/main`) | `pytorch_model.bin` bytes | `pytorch_model.bin` sha256 |
|---|---|---:|---|
| `google/bert_uncased_L-4_H-256_A-4` | `387825ce42dbb39b87911cdf8e383ee3b25184f8` | 45,088,961 | `01671831dfec6818302153919efbfd6ee4ad91dd9fba7f3649bdd6cb7b0f16e4` |
| `google/bert_uncased_L-2_H-256_A-4` | `4e937a8675e5afd9a4836735c186ec01695bc3ea` | 38,763,567 | `67b710645b099510dba08b7605a60859fff59714628e1d9d1ffa9e0956b51783` |
| `google/bert_uncased_L-8_H-256_A-4` | `fff21c203abcc9365418f2e46bb6801a2b98e3da` | 57,739,749 | `ea6b153cc5310ac3c59193dc30048a941533d96a86320579a6d5a9f2d0fd05b4` |

All three repos share the same `vocab.txt` (231,508 bytes, sha256 `07eced37…38a3`). The `config.json` files
differ. The full hashes are in `hf-files.sha256`. If `main` ever moves, `setup.sh` stops: it checks
`refs/main` against `hf-snapshots.txt`.

## Commands, in the order they were actually run

Steps 1 to 5 were run by hand, with `env.sh` sourced, using the same commands that `setup.sh` now contains.

1. `uv python install 3.10.22 --no-bin` and `uv venv --python 3.10.22 $RUN/.venv`. All uv state was
   redirected by `env.sh`.
2. `uv pip compile --generate-hashes` on `requirements.in`, then `uv pip sync --require-hashes requirements.lock`.
3. `git -C ../booknlp archive 3d900fc… | tar -x -C $RUN/src`, then a trial install that confirmed the data
   files are packaged, then the real install.
4. `curl` of the three model files. Their hashes were written to `models.sha256`.
5. `prefetch_hf.py` run online once. The resolved commits were written to `hf-snapshots.txt` and the file
   hashes to `hf-files.sha256`.
6. `setup.sh` was run offline and failed at its smoke test with the click error above. `typer<0.13` was
   added, the lock was recompiled, and `LITNLP_ALLOW_DOWNLOADS=1 setup.sh` downloaded only click, typer and
   typer-slim and passed.
7. Round A of the four runs, at 20:00 UTC. Wall 3.10/3.05 s and 2.98/3.02 s; max RSS 716.3/715.9 MiB and
   659.4/658.5 MiB.
8. The sandboxed verification run (below), at 20:01 UTC. Then `setup.sh` offline, then round B at 20:03 UTC.
   Wall 3.16/3.13 s and 3.07/3.06 s; max RSS 720.0/720.3 MiB and 662.1/680.8 MiB.
9. `check_offsets.py` and `collect_metadata.sh`. Then the from-scratch check (below) in a separate,
   since-deleted `.work/python-booknlp-fresh`.
10. A small fix to `setup.sh`: the output of the offline-first `uv pip sync` attempt is now labelled. Then a
    check that `setup.sh` without the opt-in refuses, both in an empty `$RUN` and with packages missing from
    the cache.
11. **The final offline `setup.sh`, followed by the recorded runs (round C):** dev-lantern-ferry run1 and
    run2, then confirm-salt-clerk run1 and run2, at 20:07:43–20:07:55 UTC. The logs in `runs/logs` and the
    numbers below come from this round. Then `collect_metadata.sh` again.

Every round, the sandboxed run and the from-scratch environment produced the same bytes for all 12 output
files. `setup.sh` contains steps 1 to 6 as they ended up.

## Measured runs

Each run is a fresh process, offline, timed by `/usr/bin/time -l`. Max RSS is `ru_maxrss` (bytes on macOS).
The run-1/run-2 distinction is weak. Run 1 is the first process for its document after the final
`setup.sh`, so it is cold-ish at most. The OS file cache was already warm from setup's smoke test, which
loads the same libraries and models, and the OS page cache cannot be purged without root. That is why runs
1 and 2 take about the same time.

| Document | Run | Wall s | User s | Sys s | Max RSS bytes (MiB) | Peak footprint MiB | BookNLP startup s | BookNLP processing s (spaCy / entities / attribution / coref) |
|---|---|---:|---:|---:|---:|---:|---:|---|
| dev-lantern-ferry | run1 | 3.10 | 3.29 | 4.44 | 752,877,568 (718.0) | 652.1 | 0.773 | 1.361 (0.065 / 0.372 / 0.110 / 0.812) |
| dev-lantern-ferry | run2 | 3.07 | 3.29 | 4.68 | 750,223,360 (715.5) | 649.6 | 0.772 | 1.323 (0.066 / 0.371 / 0.112 / 0.771) |
| confirm-salt-clerk | run1 | 3.01 | 3.22 | 4.59 | 693,321,728 (661.2) | 594.8 | 0.780 | 1.242 (0.054 / 0.342 / 0.077 / 0.767) |
| confirm-salt-clerk | run2 | 2.99 | 3.16 | 4.52 | 691,535,872 (659.5) | 593.6 | 0.779 | 1.238 (0.054 / 0.342 / 0.076 / 0.763) |

Across rounds A, B and C, wall time ranged 3.05–3.16 s for dev-lantern-ferry and 2.98–3.07 s for
confirm-salt-clerk. Max RSS ranged 715–720 MiB and 658–681 MiB.

- Wall time includes interpreter start and imports (about 1 s). "BookNLP startup" is BookNLP's own figure
  for loading spaCy and the three models. "Processing" is BookNLP's figure for everything after startup.
  Quotes and name coref each take ≤ 0.001 s.
- Sys time exceeds wall time, most likely because torch's 16 intra-op CPU threads spin and synchronise on these very small inputs (not investigated further).
- Stdout is BookNLP's progress printing (`using device cpu`, `model_params` with the relative `model_path`,
  per-stage timings). **Stderr was empty in every run.**

### Isolation and offline verification

One extra run, not included in the measurements, used the same `run.sh` under
`sandbox-exec -p '(version 1)(allow default)(deny network*)(deny file-write* (subpath "/Users") (subpath "/private/var") (subpath "/private/tmp"))(allow file-write* (subpath "$RUN"))'`.
It succeeded: wall 3.15 s, max RSS 751,534,080 bytes. It produced byte-identical outputs. The same profile
was checked to really deny access: a socket connect gave `EPERM`, and a write to `/private/tmp` gave `EPERM`.
So the run needs no network and writes nothing outside `$RUN`. A scan at the end found nothing under `~/.cache`, `~/.local`, `~/.config` or `~/Library/Caches`, and no
`~/booknlp_models`, written since the isolated environment was set up. One exception came earlier: before
`env.sh` existed, a diagnostic `uv python list` run outside the isolation updated 4 small interpreter-metadata
files (`*.msgpack`, about 2 KB each) in the user's global `~/.cache/uv/interpreter-v6/`. No package, model or
interpreter was written there. The BookNLP clone is unchanged: HEAD is still `3d900fc`, and
`git status --porcelain` is empty.

### Determinism

Every run produced byte-identical files for all six outputs of its document. That covers rounds A, B and C,
the sandboxed run (7 runs of dev-lantern-ferry and 6 of confirm-salt-clerk in total) and one run per
document in the from-scratch environment. On this machine and environment, BookNLP's CPU inference is deterministic run to run.

### Warnings

- No warnings during the measured runs. BookNLP sets transformers logging to `error`.
- In `setup-verify-offline.log`, the first compile of BookNLP's `booknlp/booknlp.py` prints
  `SyntaxWarning: "is" with a literal. Did you mean "=="?` for `if __name__ is "__main__":` at line 50. This
  is an upstream quirk; that module's `__main__` block is never used.
- The online prefetch printed transformers' notice `Some weights of the model checkpoint … were not used when
  initializing BertModel: ['cls.…']`. This is expected because the pre-training heads are dropped.
- uv quirk: the PyPI wheel `torch-2.1.2-cp310-none-macosx_11_0_arm64.whl` declares
  `Tag: cp310-cp310-macosx_11_0_x86_64` in its `WHEEL` metadata, although its binaries are arm64 (checked
  with `file`). Because of the mismatched tag, `uv pip sync` reinstalls torch from the local cache on every
  `setup.sh` run (`~ torch==2.1.2`). This is harmless and needs no network.

## Offset sanity check

`check_offsets.py` reads the input as BookNLP does: UTF-8 with universal newlines, so CRLF becomes LF. It
then compares each token's `word` with `text[byte_onset:byte_offset]` in code points.

| | dev-lantern-ferry | confirm-salt-clerk |
|---|---:|---:|
| Tokens | 805 | 660 |
| **Match: text as Python read it (CRLF→LF), code points** | **805** | **660** |
| Match: raw file decoded without newline translation | 268 | 218 |
| …tokens after the CRLF | 537 | 442 |
| …of those, matching the raw text when shifted by +1 | 537 | 442 |
| Match: raw UTF-8 byte slices | 23 | 42 |
| `byte_offset − byte_onset == len(word)` | 805 | 660 |
| Tokens whose onset would differ if counted in UTF-16 units | 770 | 0 |
| Input: bytes / code points raw / code points after CRLF→LF | 3591 / 3472 / 3471 | 2925 / 2841 / 2840 |

Findings:
- **All tokens match** the text as Python reads it, using code-point, end-exclusive offsets. The "byte"
  column names are misleading. Only the tokens before the first non-ASCII character match as UTF-8 byte
  slices.
- **The CRLF does shift offsets relative to the raw file, by exactly 1 for every later token.** Each input
  has a single CRLF, and it is a line break *inside* a paragraph:
  - dev-lantern-ferry: line 19, raw code point 1141, `…Ostwick:\r\nArrived…`.
  - confirm-salt-clerk: line 17, raw code point 912, `…by the door:\r\nNo sailing…`.

  Python's newline translation removes the CR before spaCy sees the text. The first token after the CRLF has
  onset 1142 (`Arrived`) and 913 (`No`). In the raw string those indices point at the `\n`, one code point
  early. Every token from there to the end of the file matches the raw text at `onset + 1`. After
  translation the CRLF is a single `\n`, so it does not start a new paragraph: `paragraph_ID` is unchanged
  across it (dev-lantern-ferry tokens 267 → 268 are both paragraph 9).
- **UTF-16 differs from code points in dev-lantern-ferry.** The emoji `🏮` (U+1F3EE, one token at
  `173–174`) is outside the BMP, so every later token (770 of 805) has a UTF-16 index one higher than its
  code-point index. confirm-salt-clerk has no astral characters; its `⚓` is U+2693, inside the BMP. A Java
  port has to emit code points, not `String` indices.
- Other observations from the same files:
  - `月見屋` and `塩屋` are single tokens.
  - Precomposed `Zoë` (3 code points, `1119–1122`) and decomposed `Renée` (e + U+0301, 5 code points,
    `1428–1433`) are both kept verbatim, with no normalisation.
  - Curly quotes are tokens of their own, with lemmas `"` / `'`.
  - BookNLP's quote detector picked double quotes for dev-lantern-ferry and single quotes for
    confirm-salt-clerk. In confirm-salt-clerk, the nested `“…”` inside a `‘…’` quote stays inside that
    quote.

## From-scratch check

After round B, the procedure was rerun end to end in an empty work directory:
`RUN=$PWD/.work/python-booknlp-fresh LITNLP_ALLOW_DOWNLOADS=1 reference/python-booknlp/setup.sh`.
- It downloaded CPython 3.10.22, the 56 locked wheels (all hash-checked), the three model files over HTTPS,
  and the three HF base models.
- It took 44.6 s and passed every check:
  - the three model files matched `models.sha256`;
  - `refs/main` of all three HF repos resolved to the pinned commits, and all 9 HF files matched
    `hf-files.sha256`;
  - the offline smoke test passed;
  - `uv pip freeze` was identical to `pip-freeze.txt`.
- `run.sh` on both inputs then reproduced all 12 output files byte for byte: dev-lantern-ferry in 3.09 s with
  max RSS 768,704,512 bytes (733.1 MiB), confirm-salt-clerk in 3.03 s with 687,144,960 bytes (655.3 MiB).

The from-scratch setup also printed the offline sync error ("en-core-web-sm was not found in the cache"),
which is expected: `setup.sh` always tries offline first. That output is now labelled as such (step 10
above). The duplicate directory (1.4 GB) was then deleted.

Refusal behaviour was tested as well:
- `setup.sh` without `LITNLP_ALLOW_DOWNLOADS=1` on an empty `$RUN` stops before any download with
  `ERROR: CPython 3.10.22 is missing and would have to be downloaded. Re-run with LITNLP_ALLOW_DOWNLOADS=1 …`.
- With the uv cache removed, it stops with the same kind of message for "one or more locked Python
  packages".
- A relative `RUN` is rejected.
- Sourcing `env.sh` from a shell other than bash is rejected.
