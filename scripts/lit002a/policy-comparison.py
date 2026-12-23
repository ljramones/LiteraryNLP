#!/usr/bin/env python3
"""Policy-aware comparison of two evaluation reports (LIT-002A, F3).

Usage: policy-comparison.py <before eval.json> <after eval.json> <out.json> [before label] [after label]

Lists every scalar metric and list that differs between the two reports, story by story, plus the
pairs under their frozen expectations and, when the after report has one, the policy-aware pairs.
It writes nothing else; historical reports are inputs only and are never changed.
"""
import hashlib
import json
import sys


def load(path):
    with open(path, "rb") as f:
        raw = f.read()
    return json.loads(raw.decode("utf-8")), hashlib.sha256(raw).hexdigest()


def diff(x, y, path, out):
    if isinstance(x, dict) and isinstance(y, dict):
        for k in sorted(set(x) | set(y)):
            diff(x.get(k), y.get(k), path + "/" + k, out)
    elif isinstance(x, list) and isinstance(y, list) and all(isinstance(i, (str, int, float)) for i in x + y):
        if x != y:
            out.append({"path": path, "removed": [i for i in x if i not in y], "added": [i for i in y if i not in x]})
    elif isinstance(x, list) and isinstance(y, list) and len(x) == len(y):
        for i, (p, q) in enumerate(zip(x, y)):
            diff(p, q, "%s[%d]" % (path, i), out)
    elif x != y:
        out.append({"path": path, "before": x, "after": y})


def main(argv):
    if len(argv) < 4:
        sys.exit(__doc__)
    before, hb = load(argv[1])
    after, ha = load(argv[2])
    out = []
    for key in ("segmentation", "stories", "pairs"):
        diff(before.get(key), after.get(key), "/" + key, out)
    report = {
        "schema": "literarynlp.policy-comparison.v1",
        "policy": "F3 (LIT-002A): honorifics, names, spellings, occupations, kinship and other nouns never "
                  "establish gender, sex, nationality, ethnicity or species; only the text's own pronoun "
                  "agreement is used, and two different printed courtesy titles on one name are not merged",
        "before": {"label": argv[4] if len(argv) > 4 else "before", "sha256": hb},
        "after": {"label": argv[5] if len(argv) > 5 else "after", "sha256": ha},
        "fixturesUnchanged": {k: v for k, v in before.get("fixtureHashes", {}).items()
                              if after.get("fixtureHashes", {}).get(k) == v} == before.get("fixtureHashes", {}),
        "differences": out,
        "pairsFrozen": {"before": before["pairs"]["passed"], "after": after["pairs"]["passed"],
                        "total": after["pairs"]["total"]},
    }
    aware = after.get("pairsPolicyAware")
    if aware is not None:
        report["pairsPolicyAware"] = {"passed": aware["passed"], "total": aware["total"],
                                      "failed": [o["pair"] + " " + o["side"] for o in aware["outcomes"] if not o["passed"]]}
    with open(argv[3], "w", encoding="utf-8", newline="\n") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("%d differences; frozen pairs %d -> %d of %d%s" % (
        len(out), report["pairsFrozen"]["before"], report["pairsFrozen"]["after"], report["pairsFrozen"]["total"],
        "" if aware is None else "; policy-aware %d of %d" % (aware["passed"], aware["total"])))


if __name__ == "__main__":
    main(sys.argv)
