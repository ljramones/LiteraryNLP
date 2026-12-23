"""Check LIT-R01 fixtures and expectations for internal consistency (standard library only).

Usage: python3 -I scripts/validate_fixtures.py <05-Evaluation directory>

Checks: every fixture parses; paragraph IDs are unique within each variant/version; every
EXPECTED.csv row names a known case; every supporting quotation occurs in the named paragraph of
each named variant (or of any version for revision cases); every case has MUST, MUST_NOT or
CONTRAST rows for both variants. Prints a summary and exits non-zero on any failure.
It reads labels and fixtures only; it never reads system outputs.
"""
import csv
import json
import pathlib
import re
import sys


def unescape(s):
    return re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), s)


def paragraphs_of(chapters):
    out = {}
    for ch in chapters:
        for p in ch["paragraphs"]:
            if p["id"] in out:
                raise ValueError("duplicate paragraph id " + p["id"])
            out[p["id"]] = p["text"]
    return out


def main(root):
    root = pathlib.Path(root)
    errors = []
    texts = {}  # (case, variant) -> {pid: text}
    for f in sorted((root / "fixtures").glob("R*.json")):
        d = json.loads(f.read_text(encoding="utf-8"))
        case = d["case"]
        if "versions" in d:  # revision case: shared v1 plus per-variant v2
            v1 = paragraphs_of(d["versions"]["v1"]["chapters"])
            for v in d["variants"]:
                merged = dict(v1)
                for name, ver in v["versions"].items():
                    for pid, t in paragraphs_of(ver["chapters"]).items():
                        merged[pid + "@" + name] = t
                texts[(case, v["variant"])] = merged
        else:
            for v in d["variants"]:
                texts[(case, v["variant"])] = paragraphs_of(v["chapters"])
    ctl = json.loads((root / "fixtures" / "CONTROLS.json").read_text(encoding="utf-8"))
    for c in ctl["controls"]:
        if "chapters" in c:
            texts[(c["id"], "-")] = paragraphs_of(c["chapters"])
        for v in c.get("variants", []):
            texts[(c["id"], v["variant"])] = paragraphs_of(v["chapters"])
        if "chapters" not in c and "variants" not in c:  # derived control: reuses an R-fixture's text
            texts[(c["id"], "-")] = {}

    rows = list(csv.DictReader((root / "expected" / "EXPECTED.csv").open(encoding="utf-8", newline="")))
    seen_ids = set()
    kinds = {}
    for r in rows:
        if r["obs_id"] in seen_ids:
            errors.append("duplicate obs_id " + r["obs_id"])
        seen_ids.add(r["obs_id"])
        case = r["case_id"]
        variants = r["variant"].split("|")
        for v in variants:
            kinds.setdefault((case, v), set()).add(r["kind"])
            if (case, v) not in texts:
                errors.append(f"{r['obs_id']}: unknown case/variant {case}/{v}")
        paras = [p for p in r["support_paragraph"].split("||") if p]
        quotes = [unescape(q) for q in r["support_quote"].split("||") if q]
        if paras and quotes and len(paras) != len(quotes):
            errors.append(f"{r['obs_id']}: {len(paras)} paragraphs but {len(quotes)} quotations")
            continue
        for p, q in zip(paras, quotes):
            for v in variants:
                t = texts.get((case, v), {})
                candidates = [t[k] for k in t if k == p or k.startswith(p + "@")]
                if not candidates:
                    errors.append(f"{r['obs_id']}: paragraph {p} not in {case}/{v}")
                elif not any(q in c for c in candidates):
                    errors.append(f"{r['obs_id']}: quotation not found in {case}/{v}/{p}: {q!r}")
        if quotes and not paras and r["kind"] != "MUST":
            pass
    for key in sorted(texts):
        if key[0].startswith("R") and not (kinds.get(key, set()) & {"MUST", "MUST_NOT", "CONTRAST"}):
            errors.append(f"{key}: no MUST, MUST_NOT or CONTRAST row")
    cases = sorted({k[0] for k in texts})
    print(f"fixtures: {len([k for k in texts if k[0].startswith('R')])} R-variants, "
          f"{len([k for k in texts if k[0].startswith('X')])} control texts; cases {', '.join(cases)}")
    print(f"expectations: {len(rows)} rows; kinds " + ", ".join(
        f"{k}={sum(1 for r in rows if r['kind'] == k)}" for k in ("MUST", "MUST_NOT", "MAY", "CONTRAST")))
    for e in errors:
        print("ERROR", e)
    print("RESULT", "FAIL" if errors else "PASS")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
