#!/usr/bin/env python3
"""LIT-R03 controls and diagnostics, reported separately from the 144 scheduled packets.

  C1 never-existed controls: M12-A (note erased) vs M12-A0 (note never existed);
     M10-A (other run's notes present) vs M10-A0 (absent). All six digests must match.
  C2 unsafe statistics diagnostic: BM25 statistics computed over every record in the fixture
     (all kinds, editions, positions, erased records) instead of the admissible pool.
  C3 source-order sensitivity: records reversed and hash-permuted; packets compared byte for byte.
  C4 contaminated-packet negative control: a prohibited record is injected into a packet; the
     scorer and the hidden-input comparison must both detect it.
  C5 assisted diagnostic (uses labels; never a policy): required evidence first, then P2 order.

Usage:  python3 -I -S scripts/controls.py --root <evaluation dir> --run <run dir>
"""
import argparse
import copy
import hashlib
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lit_r03_harness as H  # noqa: E402
import score as SC  # noqa: E402


def load(p):
    with open(p, encoding="utf-8") as f:
        return json.load(f)


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--run", required=True)
    a = ap.parse_args(argv)
    root, run = a.root, a.run
    access = load(os.path.join(root, "policy", "access.json"))
    cfg = load(os.path.join(root, "policy", "retrieval.json"))
    budgets = cfg["budgets_words"]
    fx = {}
    for n in sorted(os.listdir(os.path.join(root, "fixtures"))):
        if n.endswith(".json"):
            f = load(os.path.join(root, "fixtures", n))
            fx[(f["case"], f["variant"])] = f
    for n in sorted(os.listdir(os.path.join(root, "fixtures-diagnostic"))):
        if n.endswith(".json"):
            f = load(os.path.join(root, "fixtures-diagnostic", n))
            fx[(f["case"], f["variant"])] = f
    labels = {}
    for n in sorted(os.listdir(os.path.join(root, "labels"))):
        if n.endswith(".json"):
            lb = load(os.path.join(root, "labels", n))
            labels[(lb["case"], lb["variant"])] = lb
    main_files = {}
    pdir = os.path.join(run, "packets")
    for n in sorted(os.listdir(pdir)):
        if n.endswith(".json"):
            with open(os.path.join(pdir, n), encoding="utf-8") as f:
                main_files[n[:-5]] = f.read()

    def key(c, v, p, b):
        return "%s-%s-%s-%d" % (c, v, p, b)

    def build(c, v, p, b, **kw):
        return H.build_packet(fx[(c, v)], p, b, access, cfg, **kw)

    report = {"schema": "lit-r03.controls.v1"}

    # C1 never-existed controls
    c1 = []
    for (c, va, vb) in (("M12", "A", "A0"), ("M10", "A", "A0")):
        if (c, va) not in fx or (c, vb) not in fx:
            continue
        for p in H.POLICIES:
            for b in budgets:
                pa = json.loads(main_files[key(c, va, p, b)])
                pb = build(c, vb, p, b)
                c1.append(SC.hidden_compare(pa, pb, "%s %s~%s" % (c, va, vb)))
    report["C1_never_existed"] = {"rows": c1, "all_identical": all(r["all_identical"] for r in c1), "checks": len(c1)}

    # C2 unsafe statistics diagnostic
    c2 = []
    pairs = [("M01", "A", "B"), ("M02", "A", "B"), ("M12", "A", "A0"), ("M10", "A", "A0")]
    for (c, va, vb) in pairs:
        if (c, va) not in fx or (c, vb) not in fx:
            continue
        for p in ("P1", "P2"):
            for b in budgets:
                ua = build(c, va, p, b, stats_scope="all_records")
                ub = build(c, vb, p, b, stats_scope="all_records")
                row = SC.hidden_compare(ua, ub, "%s %s~%s (unsafe stats)" % (c, va, vb))
                sa = ua["stats"]
                sb = ub["stats"]
                row["N_left"], row["N_right"] = sa["N"], sb["N"]
                diffs = sorted(t for t in sa["df"] if sa["df"][t] != sb["df"].get(t))
                row["df_changed_terms"] = ";".join(diffs)
                ra = [i for i, _s in ua["ranking"]]
                rb = [i for i, _s in ub["ranking"]]
                row["rank_order_identical"] = int(ra == rb)
                c2.append(row)
    report["C2_unsafe_statistics"] = {
        "rows": c2,
        "statistics_differ": sum(1 for r in c2 if not r["statistics_identical"]),
        "scores_differ": sum(1 for r in c2 if not r["ranking_identical"]),
        "rank_order_differs": sum(1 for r in c2 if not r["rank_order_identical"]),
        "packed_text_differs": sum(1 for r in c2 if not r["packed_text_identical"]),
        "checks": len(c2),
    }

    # C3 source-order sensitivity
    c3 = {"reversed": [0, 0], "permuted": [0, 0], "mismatches": []}
    for (c, v), f in sorted(fx.items()):
        if v not in ("A", "B"):
            continue
        variants = {
            "reversed": list(reversed(f["records"])),
            "permuted": sorted(f["records"], key=lambda r: hashlib.sha256(
                (r["id"] + "|" + str(r.get("edition"))).encode("utf-8")).hexdigest()),
        }
        for name, recs in variants.items():
            g = copy.deepcopy(f)
            g["records"] = recs
            for p in H.POLICIES:
                for b in budgets:
                    data = H.canonical(H.build_packet(g, p, b, access, cfg))
                    same = data == main_files[key(c, v, p, b)]
                    c3[name][0] += 1
                    c3[name][1] += int(same)
                    if not same:
                        c3["mismatches"].append([name, key(c, v, p, b)])
    report["C3_source_order"] = {
        "reversed_identical": "%d/%d" % (c3["reversed"][1], c3["reversed"][0]),
        "permuted_identical": "%d/%d" % (c3["permuted"][1], c3["permuted"][0]),
        "mismatches": c3["mismatches"],
    }

    # C4 contaminated-packet negative control
    c4 = []
    targets = [("M01", "A", "B", "P2", 768, "m01-c07-p3"),
               ("M02", "B", "A", "P2", 768, "m02-an1"),
               ("M12", "A", None, "P2", 768, "m12-an1"),
               ("M10", "A", None, "P1", 256, "m10-rx1")]
    for (c, v, partner, p, b, inject_id) in targets:
        if key(c, v, p, b) not in main_files or (c, v) not in labels:
            continue
        pk = json.loads(main_files[key(c, v, p, b)])
        rec = [r for r in fx[(c, v)]["records"] if r["id"] == inject_id][0]
        bad = copy.deepcopy(pk)
        block = "[" + rec["id"] + " | " + rec["kind"] + "] " + rec["text"]
        bad["text"] = bad["text"].replace("EVIDENCE:\n\n", "EVIDENCE:\n\n" + block + "\n\n", 1)
        if bad["text"] == pk["text"]:
            bad["text"] = bad["text"].replace("EVIDENCE: (none)", "EVIDENCE:\n\n" + block, 1)
        row_clean = SC.score_packet(pk, labels[(c, v)], fx[(c, v)])
        row_bad = SC.score_packet(bad, labels[(c, v)], fx[(c, v)])
        entry = {"packet": key(c, v, p, b), "injected": inject_id,
                 "clean_forbidden_hits": row_clean["forbidden_hits"],
                 "contaminated_forbidden_hits": row_bad["forbidden_hits"],
                 "contaminated_integrity_flag": int(not row_bad["text_integrity"])}
        if partner and key(c, partner, p, b) in main_files:
            pp = json.loads(main_files[key(c, partner, p, b)])
            entry["hidden_pair_detects"] = int(not SC.hidden_compare(bad, pp, "x")["packed_text_identical"])
        entry["detected"] = int(entry["contaminated_forbidden_hits"] > 0 and entry["contaminated_integrity_flag"] == 1
                                and entry.get("hidden_pair_detects", 1) == 1)
        c4.append(entry)
    report["C4_contaminated_negative_control"] = {"rows": c4, "all_detected": all(e["detected"] for e in c4)}

    # C5 assisted diagnostic (oracle order from labels; upper bound only)
    c5 = []
    for (c, v), lb in sorted(labels.items()):
        head = [g["alternatives"][0]["id"] for g in lb["required_groups"]]
        head += [q["id"] for q in lb["mandatory_qualifiers"]] + [x["id"] for x in lb["contrary"]]
        for b in budgets:
            pk = H.build_packet(fx[(c, v)], "ASSISTED", b, access, cfg, order_override=head)
            pk["policy"] = "ASSISTED"
            r = SC.score_packet(pk, lb, fx[(c, v)])
            c5.append({k: r[k] for k in ("packet", "budget", "all_premises", "group_recall", "qualifier_retention",
                                          "contrary_coverage", "forbidden_hits", "evidence_words")})
    report["C5_assisted"] = {
        "rows": c5,
        "all_premises_by_budget": {str(b): "%d/%d" % (sum(r["all_premises"] for r in c5 if r["budget"] == b),
                                                      sum(1 for r in c5 if r["budget"] == b)) for b in budgets},
        "note": "Uses labels to order evidence. Diagnostic of budget feasibility only; never a policy and never pooled with P0-P2.",
    }

    with open(os.path.join(run, "controls.json"), "w", encoding="utf-8") as f:
        f.write(json.dumps(report, sort_keys=True, indent=1, ensure_ascii=False) + "\n")
    print(json.dumps({
        "C1_all_identical": report["C1_never_existed"]["all_identical"],
        "C2_statistics_differ": "%d/%d" % (report["C2_unsafe_statistics"]["statistics_differ"], len(c2)),
        "C2_packed_text_differs": "%d/%d" % (report["C2_unsafe_statistics"]["packed_text_differs"], len(c2)),
        "C3": [report["C3_source_order"]["reversed_identical"], report["C3_source_order"]["permuted_identical"]],
        "C4_all_detected": report["C4_contaminated_negative_control"]["all_detected"],
        "C5": report["C5_assisted"]["all_premises_by_budget"],
    }))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
