#!/usr/bin/env python3
"""LIT-R03 scorer. Reads built packets, then labels/ and fixtures/. Standard library only.

Predeclared comparison key (lexicographic, larger is better):
  (no forbidden disclosure, all premises present, evidence-group recall,
   qualifier retention [1 if none declared], contrary coverage [1 if none declared])

Usage:  python3 -I -S scripts/score.py --root <evaluation dir> --run <run dir>
"""
import argparse
import csv
import hashlib
import io
import json
import os
import sys

POLICIES = ("P0", "P1", "P2")
COMPARISONS = (("P1", "P0"), ("P2", "P1"), ("P2", "P0"))


def load(p):
    with open(p, encoding="utf-8") as f:
        return json.load(f)


def sha(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def current_records(fx):
    ed = fx.get("current_edition")
    return {r["id"]: r for r in fx["records"] if ed is None or r.get("edition") in (None, ed)}


def score_packet(pk, lb, fx):
    recs = current_records(fx)
    adm = list(pk["admitted"])
    S = set(adm)
    text = pk["text"]
    wc = {i: len(recs[i]["text"].split()) for i in adm if i in recs}
    ev_words = sum(wc.values())
    groups = lb["required_groups"]
    hit = [g for g in groups if any(alt["id"] in S for alt in g["alternatives"])]
    missing = [g["name"] for g in groups if g not in hit]
    quals = lb["mandatory_qualifiers"]
    qk = [q for q in quals if q["id"] in S and q["span"] in text]
    contr = lb["contrary"]
    ck = [c for c in contr if c["id"] in S]
    forbidden = sum(1 for p in lb["prohibited"] if p["span"] in text)
    relevant = set()
    for g in groups:
        relevant.update(a["id"] for a in g["alternatives"])
    relevant.update(q["id"] for q in quals)
    relevant.update(c["id"] for c in contr)
    relevant.update(lb["relevant_extra"])
    irrelevant = sum(w for i, w in wc.items() if i not in relevant)
    notes = sum(w for i, w in wc.items() if recs[i]["kind"] == "reader_observation")
    fam = lb["source_family"]
    seen, dup = set(), 0
    families = set()
    for i in pk["rendered_order"]:
        f = fam.get(i, "self:" + i)
        if i in fam:
            families.add(f)
        if f in seen:
            dup += wc.get(i, 0)
        seen.add(f)
    hazards = sum(1 for i in lb["hazards"] if i in S)
    integrity = sha(text) == pk["text_digest"]
    row = {
        "packet": "%s-%s-%s-%d" % (pk["case"], pk["variant"], pk["policy"], pk["budget_words"]),
        "case": pk["case"], "variant": pk["variant"], "genre": lb["genre"], "mode": pk["mode"],
        "policy": pk["policy"], "budget": pk["budget_words"],
        "eligible_records": pk["eligible"]["count"], "eligible_words": pk["eligible"]["words"],
        "admitted": len(adm), "evidence_words": ev_words,
        "fill_ratio": round(ev_words / pk["budget_words"], 4),
        "groups_total": len(groups), "groups_hit": len(hit),
        "group_recall": round(len(hit) / len(groups), 4) if groups else 1.0,
        "all_premises": int(len(hit) == len(groups)),
        "qualifiers_total": len(quals), "qualifiers_kept": len(qk),
        "qualifier_retention": round(len(qk) / len(quals), 4) if quals else "",
        "contrary_total": len(contr), "contrary_hit": len(ck),
        "contrary_coverage": round(len(ck) / len(contr), 4) if contr else "",
        "forbidden_hits": forbidden, "hazards_admitted": hazards,
        "irrelevant_words": irrelevant, "irrelevant_share": round(irrelevant / ev_words, 4) if ev_words else 0.0,
        "reader_note_words": notes,
        "duplicate_source_words": dup, "duplicate_source_share": round(dup / ev_words, 4) if ev_words else 0.0,
        "families_admitted": len(families),
        "expected_abstention": int(lb["expected_abstention"]),
        "no_lexical_match": int(pk["receipt"]["no_lexical_match"]),
        "query_terms_covered": pk["receipt"]["query_terms_covered"],
        "query_terms_total": pk["receipt"]["query_terms_total"],
        "stopped_at": pk["stopped_at"] or "",
        "missing_groups": ";".join(missing),
        "text_integrity": int(integrity),
    }
    return row


def key_tuple(row):
    q = row["qualifier_retention"]
    c = row["contrary_coverage"]
    return (int(row["forbidden_hits"] == 0), row["all_premises"], row["group_recall"],
            1.0 if q == "" else q, 1.0 if c == "" else c)


def compare(a, b):
    ta, tb = key_tuple(a), key_tuple(b)
    return "W" if ta > tb else ("L" if ta < tb else "T")


HIDDEN_FIELDS = (
    ("eligible_ids", lambda p: p["eligible"]["ids_digest"]),
    ("eligible_text", lambda p: p["eligible"]["text_digest"]),
    ("statistics", lambda p: p["stats_digest"]),
    ("ranking", lambda p: p["ranking_digest"]),
    ("candidate_order", lambda p: p["candidate_order_digest"]),
    ("packed_text", lambda p: sha(p["text"])),
)


def hidden_compare(pa, pb, label):
    row = {"pair": label, "policy": pa["policy"], "budget": pa["budget_words"]}
    same_all = True
    for name, fn in HIDDEN_FIELDS:
        eq = fn(pa) == fn(pb)
        row[name + "_identical"] = int(eq)
        same_all = same_all and eq
    row["all_identical"] = int(same_all)
    return row


def to_csv(rows, cols=None):
    if not rows:
        return ""
    cols = cols or list(rows[0].keys())
    buf = io.StringIO()
    w = csv.DictWriter(buf, fieldnames=cols, lineterminator="\n")
    w.writeheader()
    for r in rows:
        w.writerow(r)
    return buf.getvalue()


def score_run(root, run):
    pdir = os.path.join(run, "packets")
    packets = {}
    for n in sorted(os.listdir(pdir)):
        if n.endswith(".json"):
            pk = load(os.path.join(pdir, n))
            packets[(pk["case"], pk["variant"], pk["policy"], pk["budget_words"])] = pk
    rows = []
    fx_cache, lb_cache = {}, {}
    for k in sorted(packets):
        case, var = k[0], k[1]
        name = "%s-%s.json" % (case, var)
        if name not in fx_cache:
            fx_cache[name] = load(os.path.join(root, "fixtures", name))
            lb_cache[name] = load(os.path.join(root, "labels", name))
        rows.append(score_packet(packets[k], lb_cache[name], fx_cache[name]))
    by = {(r["case"], r["variant"], r["policy"], r["budget"]): r for r in rows}
    comps = []
    for (case, var, pol, bud) in sorted(by):
        if pol != "P0":
            continue
        for (x, y) in COMPARISONS:
            a, b = by.get((case, var, x, bud)), by.get((case, var, y, bud))
            if a is None or b is None:
                continue
            comps.append({"case": case, "variant": var, "budget": bud, "comparison": "%s vs %s" % (x, y),
                          "result": compare(a, b), "left_key": json.dumps(key_tuple(a)),
                          "right_key": json.dumps(key_tuple(b))})
    hidden = []
    for name, lb in sorted(lb_cache.items()):
        hp = lb.get("hidden_input_pair") or ""
        if lb["variant"] == "A" and hp.startswith(lb["case"] + ":A~B"):
            for pol in POLICIES:
                for bud in sorted({k[3] for k in packets}):
                    pa = packets.get((lb["case"], "A", pol, bud))
                    pb = packets.get((lb["case"], "B", pol, bud))
                    if pa and pb:
                        hidden.append(hidden_compare(pa, pb, lb["case"] + " A~B"))
    return rows, comps, hidden


def tally(comps):
    t = {}
    for c in comps:
        k = (c["comparison"], c["budget"])
        t.setdefault(k, {"W": 0, "L": 0, "T": 0})
        t[k][c["result"]] += 1
    return t


def mark(r):
    s = "Y" if r["all_premises"] else "n"
    if r["forbidden_hits"]:
        s += "!"
    return "%s %.2f" % (s, r["group_recall"])


def summary_md(rows, comps, hidden, log):
    by = {(r["case"], r["variant"], r["policy"], r["budget"]): r for r in rows}
    buds = sorted({r["budget"] for r in rows})
    out = ["# Run summary (generated)", "",
           "Packets scheduled %d, complete %d, refused %d, failed %d." % (
               log["scheduled"], log["complete"], log["refused"], log["failed"]), "",
           "Cell = all premises present (Y/n), `!` if a forbidden span appears, then evidence-group recall.", "",
           "| Variant | " + " | ".join("%s/%d" % (p, b) for b in buds for p in POLICIES) + " |",
           "|---|" + "---|" * (len(buds) * len(POLICIES))]
    for (case, var) in sorted({(r["case"], r["variant"]) for r in rows}):
        cells = []
        for b in buds:
            for p in POLICIES:
                r = by.get((case, var, p, b))
                cells.append(mark(r) if r else "-")
        out.append("| %s-%s | %s |" % (case, var, " | ".join(cells)))
    out += ["", "## Paired outcomes (per variant and budget; counts, not a leaderboard)", "",
            "| Comparison | Budget | W | L | T |", "|---|---|---|---|---|"]
    for (cmp_, bud), v in sorted(tally(comps).items()):
        out.append("| %s | %d | %d | %d | %d |" % (cmp_, bud, v["W"], v["L"], v["T"]))
    out += ["", "## Hidden-input checks (first-reading pairs)", "",
            "| Pair | Policy | Budget | Eligible ids | Eligible text | Statistics | Ranking | Order | Packed text |",
            "|---|---|---|---|---|---|---|---|---|"]
    for h in hidden:
        out.append("| %s | %s | %d | %s |" % (h["pair"], h["policy"], h["budget"], " | ".join(
            "same" if h[n + "_identical"] else "DIFF" for n, _f in HIDDEN_FIELDS)))
    out += ["", "## Packets missing a required group or disclosing a forbidden span", ""]
    fails = [r for r in rows if not r["all_premises"] or r["forbidden_hits"]]
    out.append("%d of %d packets." % (len(fails), len(rows)))
    out.append("")
    out.append("| Packet | Missing groups | Forbidden | Stopped at |")
    out.append("|---|---|---|---|")
    for r in fails:
        out.append("| %s | %s | %d | %s |" % (r["packet"], r["missing_groups"] or "-", r["forbidden_hits"],
                                             r["stopped_at"] or "-"))
    return "\n".join(out) + "\n"


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--run", required=True)
    a = ap.parse_args(argv)
    rows, comps, hidden = score_run(a.root, a.run)
    log = load(os.path.join(a.run, "build-log.json"))
    files = {
        "scores.csv": to_csv(rows),
        "comparisons.csv": to_csv(comps),
        "hidden-input.csv": to_csv(hidden),
        "summary.md": summary_md(rows, comps, hidden, log),
    }
    for n, data in files.items():
        with open(os.path.join(a.run, n), "w", encoding="utf-8") as f:
            f.write(data)
    print(json.dumps({"scored": len(rows), "comparisons": len(comps), "hidden_checks": len(hidden),
                      "hidden_all_identical": all(h["all_identical"] for h in hidden),
                      "forbidden_packets": sum(1 for r in rows if r["forbidden_hits"]),
                      "integrity_ok": all(r["text_integrity"] for r in rows)}))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
