"""Write runs/run-metadata.json and runs/pip-freeze.txt for the recorded reference runs.

Run through collect_metadata.sh (which sources env.sh). Reads $RUN, the BookNLP clone (git
read-only commands), the checked-in pins and the run logs under runs/logs. Absolute paths
are replaced by "$RUN" or "<repo>" in everything it writes. Makes no network access.
"""

import datetime
import hashlib
import json
import os
import platform
import re
import subprocess
import sys

RUN = os.environ["RUN"]
REPO = os.environ["LITNLP_REPO_ROOT"]
HERE = os.environ["LITNLP_PYREF_DIR"]
CLONE = os.environ["BOOKNLP_CLONE"]
REV = os.environ["BOOKNLP_REV"]
PY = os.environ["LITNLP_PY"]
RUNS = os.path.join(HERE, "runs")
DOCS = ["dev-lantern-ferry", "confirm-salt-clerk"]
OUTPUT_EXTS = ["tokens", "entities", "quotes", "supersense", "book", "book.html"]
MODEL_URL = "https://people.ischool.berkeley.edu/~dbamman/booknlp_models/"


def redact(text):
    return text.replace(RUN, "$RUN").replace(REPO, "<repo>")


def rel(path):
    return os.path.relpath(path, REPO)


def sh(*cmd):
    return subprocess.run(cmd, check=True, capture_output=True, text=True).stdout.strip()


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def file_entry(path):
    return {"file": rel(path), "bytes": os.path.getsize(path), "sha256": sha256(path)}


def parse_time(path):
    out = {}
    with open(path, encoding="utf-8") as f:
        text = f.read()
    m = re.search(r"([\d.]+) real\s+([\d.]+) user\s+([\d.]+) sys", text)
    out["wall_seconds"], out["user_seconds"], out["sys_seconds"] = (float(x) for x in m.groups())
    for key, label in [("max_rss_bytes", "maximum resident set size"),
                       ("peak_memory_footprint_bytes", "peak memory footprint"),
                       ("instructions_retired", "instructions retired")]:
        m = re.search(r"(\d+)\s+%s" % label, text)
        out[key] = int(m.group(1)) if m else None
    return out


def parse_stdout(path):
    stages, words = {}, None
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"--- (.+?): ([\d.]+) seconds ---(?:, (\d+) words)?", line)
            if m:
                stages[m.group(1)] = float(m.group(2))
                if m.group(3):
                    words = int(m.group(3))
    return stages, words


def parse_info(path):
    info = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            k, _, v = line.rstrip("\n").partition("=")
            info[k] = v
    return info


def lock_pins(path):
    pins = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"^([A-Za-z0-9_.-]+)(==| @ )(\S+)", line)
            if m:
                pins[m.group(1).lower().replace("_", "-")] = m.group(3)
    return pins


def main():
    # Packages
    freeze = redact(sh("uv", "pip", "freeze", "--python", PY))
    with open(os.path.join(RUNS, "pip-freeze.txt"), "w", encoding="utf-8") as f:
        f.write(freeze + "\n")
    frozen = {}
    for line in freeze.splitlines():
        m = re.match(r"^([A-Za-z0-9_.-]+)(==| @ )(\S+)", line)
        if m:
            frozen[m.group(1).lower().replace("_", "-")] = m.group(3)
    locked = lock_pins(os.path.join(HERE, "requirements.lock"))
    lock_vs_freeze = {k: (locked.get(k), frozen.get(k)) for k in sorted(set(locked) | set(frozen))
                      if locked.get(k) != frozen.get(k)}

    probe = json.loads(sh(PY, "-I", "-c", (
        "import json, platform, sys, torch; "
        "print(json.dumps({'python': platform.python_version(), 'implementation': platform.python_implementation(), "
        "'build': sys.version, 'machine': platform.machine(), 'torch_num_threads': torch.get_num_threads(), "
        "'torch_cuda_available': torch.cuda.is_available()}))")))

    with open(os.path.join(HERE, "models.sha256"), encoding="utf-8") as f:
        model_lines = [l.split() for l in f if l.strip()]
    models = []
    for sha, name in model_lines:
        p = os.path.join(RUN, "models", name)
        models.append({"file": name, "url": MODEL_URL + name, "bytes": os.path.getsize(p),
                       "sha256": sha256(p), "sha256_matches_models.sha256": sha256(p) == sha})

    hf = []
    with open(os.path.join(HERE, "hf-snapshots.txt"), encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            repo, commit = line.split()
            d = os.path.join(RUN, "hf-cache", "hub", "models--" + repo.replace("/", "--"))
            with open(os.path.join(d, "refs", "main"), encoding="utf-8") as r:
                resolved = r.read().strip()
            snap = os.path.join(d, "snapshots", resolved)
            files = [{"file": n, "bytes": os.path.getsize(os.path.join(snap, n)),
                      "sha256": sha256(os.path.join(snap, n))} for n in sorted(os.listdir(snap))]
            no_exist_dir = os.path.join(d, ".no_exist", resolved)
            hf.append({"repo": repo, "revision_requested": "main", "commit": resolved,
                       "commit_matches_pin": resolved == commit, "files": files,
                       "absent_on_hub_(.no_exist)": sorted(os.listdir(no_exist_dir))
                       if os.path.isdir(no_exist_dir) else []})

    inputs = []
    for doc in DOCS:
        p = os.path.join(HERE, "input", doc + ".txt")
        e = file_entry(p)
        raw = open(p, "rb").read()
        e["code_points"] = len(raw.decode("utf-8"))
        e["crlf_count"] = raw.count(b"\r\n")
        inputs.append(e)

    outputs, runs, offset_checks = [], [], {}
    for doc in DOCS:
        for ext in OUTPUT_EXTS:
            outputs.append(file_entry(os.path.join(RUNS, doc, "%s.%s" % (doc, ext))))
        chk = os.path.join(RUNS, doc + ".offset-check.json")
        if os.path.exists(chk):
            with open(chk, encoding="utf-8") as f:
                c = json.load(f)
            offset_checks[doc] = {k: v for k, v in c.items() if k not in ("mismatches_translated",)}
            offset_checks[doc]["mismatches_translated_count"] = len(c["mismatches_translated"])
        for label in ("run1", "run2", "sandboxed"):
            base = os.path.join(RUNS, "logs", "%s.%s" % (doc, label))
            if not os.path.exists(base + ".time.txt"):
                continue
            stages, words = parse_stdout(base + ".stdout.log")
            info = parse_info(base + ".run-info.txt")
            entry = {"document": doc, "run": label}
            entry["role"] = {
                "run1": "first process for this document after the final setup.sh (cold-ish: new process, "
                        "but the OS file cache was already warm from setup's smoke test)",
                "run2": "immediate repeat (warm process start)",
                "sandboxed": "extra verification run (not a measured run) under sandbox-exec denying all "
                             "network access and file writes outside $RUN",
            }[label]
            entry.update(parse_time(base + ".time.txt"))
            entry["booknlp_stage_seconds"] = stages
            entry["words"] = words
            entry["started_utc"] = info.get("started_utc")
            entry["ended_utc"] = info.get("ended_utc")
            entry["exit_status"] = int(info.get("exit_status", "-1"))
            entry["command"] = info.get("command")
            # run-info line is "HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1"
            entry["offline_env"] = "HF_HUB_OFFLINE=" + info.get("HF_HUB_OFFLINE", "?")
            entry["stdout_log"] = rel(base + ".stdout.log")
            entry["stderr_log"] = rel(base + ".stderr.log")
            entry["stderr_bytes"] = os.path.getsize(base + ".stderr.log")
            entry["time_report"] = rel(base + ".time.txt")
            runs.append(entry)

    warnings = []
    for name in sorted(os.listdir(os.path.join(RUNS, "logs"))):
        if name.endswith(".log"):
            with open(os.path.join(RUNS, "logs", name), encoding="utf-8") as f:
                for line in f:
                    if re.search(r"warn", line, re.I):
                        warnings.append({"log": "reference/python-booknlp/runs/logs/" + name,
                                         "line": line.rstrip("\n")})

    def sysctl(key):
        return sh("sysctl", "-n", key)

    meta = {
        "statement": ("Genuine, unmodified outputs of Python BookNLP 1.0.7 (git %s), small model, "
                      "pipeline entity,quote,supersense,event,coref, run on CPU on the machine below." % REV),
        "generated_utc": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "booknlp": {
            "version": "1.0.7",
            "git_commit": REV,
            "git_tree": sh("git", "--no-optional-locks", "-C", CLONE, "rev-parse", REV + "^{tree}"),
            "source": "git archive of the commit from a clone of https://github.com/booknlp/booknlp",
            "install": "uv pip install --no-deps --no-build-isolation $RUN/src (tensorflow not installed)",
            "model_params": {"pipeline": "entity,quote,supersense,event,coref", "model": "small",
                             "model_path": "$RUN/models"},
        },
        "python": dict(probe, source="uv-managed CPython (python-build-standalone) in $RUN/python",
                       invocation_flags="-I -X utf8"),
        "uv_version": sh("uv", "--version"),
        "packages_freeze": freeze.splitlines(),
        "requirements_lock_vs_freeze_differences": lock_vs_freeze,
        "booknlp_models": models,
        "hf_base_models": hf,
        "spacy_model": {"name": "en_core_web_sm", "version": frozen.get("en-core-web-sm"),
                        "wheel": locked.get("en-core-web-sm")},
        "hardware": {"cpu": sysctl("machdep.cpu.brand_string"), "memory_bytes": int(sysctl("hw.memsize")),
                     "logical_cpus": int(sysctl("hw.ncpu")),
                     "performance_cores": int(sysctl("hw.perflevel0.physicalcpu")),
                     "efficiency_cores": int(sysctl("hw.perflevel1.physicalcpu"))},
        "os": {"product": sh("sw_vers", "-productName"), "version": sh("sw_vers", "-productVersion"),
               "build": sh("sw_vers", "-buildVersion"), "kernel": platform.release(),
               "arch": platform.machine()},
        "tools": {"git": sh("git", "--version"), "curl": sh("curl", "--version").splitlines()[0]},
        "commands": {
            "setup_first_time": "LITNLP_ALLOW_DOWNLOADS=1 reference/python-booknlp/setup.sh",
            "setup_verify_offline": "reference/python-booknlp/setup.sh",
            "run": ["reference/python-booknlp/run.sh reference/python-booknlp/input/%s.txt "
                    ".work/python-booknlp/out/%s/%s" % (d, d, r) for d in DOCS for r in ("run1", "run2")],
            "offset_check": ["$RUN/.venv/bin/python -I -X utf8 reference/python-booknlp/check_offsets.py "
                             "reference/python-booknlp/input/%s.txt reference/python-booknlp/runs/%s/%s.tokens"
                             % (d, d, d) for d in DOCS],
        },
        "run_environment": {"HF_HUB_OFFLINE": "1", "TRANSFORMERS_OFFLINE": "1", "UV_OFFLINE": "1",
                            "HF_HOME": "$RUN/hf-cache", "TORCH_HOME": "$RUN/torch-cache",
                            "HOME": "$RUN/home", "TMPDIR": "$RUN/tmp", "XDG_CACHE_HOME": "$RUN/xdg/cache",
                            "UV_CACHE_DIR": "$RUN/uv-cache"},
        "inputs": inputs,
        "outputs": outputs,
        "runs": runs,
        "offset_check": offset_checks,
        "warnings_in_logs": warnings,
    }
    with open(os.path.join(RUNS, "run-metadata.json"), "w", encoding="utf-8") as f:
        f.write(redact(json.dumps(meta, ensure_ascii=False, indent=2)) + "\n")
    print("wrote", rel(os.path.join(RUNS, "run-metadata.json")), "and", rel(os.path.join(RUNS, "pip-freeze.txt")))


if __name__ == "__main__":
    sys.exit(main())
