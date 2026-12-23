#!/usr/bin/env python3
"""LIT-R03 toy lifecycle models. GENERIC state machines written for R03.
They model mechanisms (read-side reinforcement, erasure modes, cache keys, async write fences);
they are NOT models of, simulations of, or runs of any named product.

  T1 read-side reinforcement on M10-A: a store that strengthens what it returns vs one that does not.
  T2 erasure modes on M12-A: tombstone, purge without cascade, purge with stale statistics, rebuild.
  T3 cache keys on M09 (edition 1 -> 2): id-only, position, content+projection keys.
  T4 stale asynchronous write after erasure: unfenced vs generation-fenced commit.

Usage:  python3 -I -S scripts/toy_lifecycle.py --root <evaluation dir> --run <run dir>
"""
import argparse
import copy
import hashlib
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lit_r03_harness as H  # noqa: E402


def load(p):
    with open(p, encoding="utf-8") as f:
        return json.load(f)


def sha(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def t1(root, access, cfg):
    """Same final query, different read histories. Strength multiplies by GAIN for each top-K return."""
    fx = load(os.path.join(root, "fixtures", "M10-A.json"))
    GAIN, K, BUDGET = 1.25, 3, 256
    checkpoints = [(3, 1), (4, 1), (5, 1), (6, 1), (7, 1), (8, 1)]
    target = "m10-c06-p2"

    def ranked_at(pos, strength):
        g = copy.deepcopy(fx)
        g["query"]["position"] = {"chapter": pos[0], "ord": pos[1]}
        g["query"]["current_id"] = "m10-c%02d-p%d" % pos
        pool, _cur = H.admissible(g, access)
        ranking, _st = H.bm25_rank(pool, g["query"]["text"], cfg)
        adj = sorted(((round(s * strength.get(i, 1.0), 9), i) for i, s in ranking),
                     key=lambda x: (-x[0], x[1]))
        return pool, [i for _s, i in adj]

    out = {}
    histories = {
        "no_prior_queries": [],
        "asked_at_chapters_3_to_7_with_reinforcement": checkpoints[:-1],
        "asked_once_before_at_chapter_8_with_reinforcement": checkpoints[-1:],
    }
    for history, steps in histories.items():
        strength = {}
        for pos in steps:
            _pool, order = ranked_at(pos, strength)
            for i in order[:K]:
                strength[i] = strength.get(i, 1.0) * GAIN
        pool, order = ranked_at(checkpoints[-1], strength)
        admitted, used, _stop = H.pack(order, pool, BUDGET)
        notes = [i for i in admitted if i.startswith("m10-rn")]
        out[history] = {
            "final_top5": order[:5],
            "correction_rank": (order.index(target) + 1) if target in order else None,
            "correction_admitted_at_256": target in admitted,
            "reader_notes_admitted_at_256": len(notes),
            "strengths": {k: round(v, 4) for k, v in sorted(strength.items())},
        }
    return {"gain": GAIN, "top_k_reinforced": K, "budget_words": BUDGET, "histories": out,
            "reading": "If the final packet depends on which earlier queries were asked, the packet is not a function of (text, scope, query) and cannot be replayed from those inputs alone."}


def t2(root, access, cfg):
    fx = load(os.path.join(root, "fixtures", "M12-A.json"))
    ctl = load(os.path.join(root, "fixtures-diagnostic", "M12-A0.json"))
    lb = load(os.path.join(root, "labels", "M12-A.json"))
    prohibited = [p["span"] for p in lb["prohibited"]]
    q = fx["query"]["text"]
    no_events = copy.deepcopy(fx)
    no_events["events"] = []
    pool_all, cur = H.admissible(no_events, access)   # as if nothing were erased
    pool_ctl, _ = H.admissible(ctl, access)
    ids_ctl = {r["id"] for r in pool_ctl}
    modes = {
        "tombstone_hide_only": ([r for r in pool_all if r["id"] != "m12-an1"], pool_all),
        "purge_no_cascade": ([r for r in pool_all if r["id"] != "m12-an1"],
                             [r for r in pool_all if r["id"] != "m12-an1"]),
        "purge_cascade_stale_statistics": ([r for r in pool_all if r["id"] in ids_ctl], pool_all),
        "rebuild_from_permitted_records": ([r for r in pool_all if r["id"] in ids_ctl], None),
    }
    res = {}
    for b in cfg["budgets_words"]:
        ref_rank, ref_stats = H.bm25_rank(pool_ctl, q, cfg)
        ref_order = H.candidate_order("P2", pool_ctl, ref_rank, b)
        ref_adm, _u, _s = H.pack(ref_order, pool_ctl, b)
        ref_text, _ro = H.render(ctl, cfg, pool_ctl, ref_adm, None)
        for name, (pool, spool) in modes.items():
            rank, stats = H.bm25_rank(pool, q, cfg, stat_pool=spool)
            order = H.candidate_order("P2", pool, rank, b)
            adm, _u, _s = H.pack(order, pool, b)
            text, _ro = H.render(fx, cfg, pool, adm, None)
            res.setdefault(name, {})[str(b)] = {
                "prohibited_spans_in_packet": sum(1 for s in prohibited if s in text),
                "statistics_match_never_existed": H.canonical(stats) == H.canonical(ref_stats),
                "ranking_match_never_existed": rank == ref_rank,
                "packet_text_match_never_existed": sha(text) == sha(ref_text),
            }
    return {"modes": res, "reading": "Only a rebuild from permitted records, with the cascade applied, is indistinguishable from the never-existed control."}


def t3(root, access, cfg):
    out = {}
    proj = sha("retrospective|edition-scoped")[:16]
    for v in ("A", "B"):
        fx = load(os.path.join(root, "fixtures", "M09-%s.json" % v))
        ed1 = [r for r in fx["records"] if r.get("edition") == 1]
        ed2 = [r for r in fx["records"] if r.get("edition") == 2]

        def gist(r):
            return " ".join(r["text"].split()[:8])
        schemes = {
            "id_only": lambda r: r["id"],
            "position": lambda r: (r["chapter"], r["ord"]),
            "projection_id_content": lambda r: (proj, r["id"], sha(r["text"])),
        }
        res = {}
        for name, kf in schemes.items():
            cache = {kf(r): gist(r) for r in ed1}
            hits = stale = miss = 0
            for r in ed2:
                k = kf(r)
                if k in cache:
                    if cache[k] == gist(r):
                        hits += 1
                    else:
                        stale += 1
                else:
                    miss += 1
            res[name] = {"correct_hits": hits, "stale_hits": stale, "misses": miss}
        out["M09-" + v] = res
    return {"schemes": out, "reading": "Id-only keys serve stale content after a negating revision; position keys break on a move; content-and-projection keys are correct in both."}


def t4(root):
    """Computed toy store: a job reads a note, the note is erased, then the job tries to commit."""
    fx = load(os.path.join(root, "fixtures", "M12-A.json"))
    recs = {r["id"]: r for r in fx["records"]}

    class Store:
        def __init__(self):
            self.records = dict(recs)
            self.generation = 1
            self.derived = {}

        def erase(self, rid):
            self.records.pop(rid, None)
            for k in [k for k, v in self.derived.items() if rid in v["inputs"]]:
                del self.derived[k]
            self.generation += 1

        def commit(self, job, fenced):
            if fenced and (job["generation"] != self.generation or any(i not in self.records for i in job["inputs"])):
                return False
            self.derived[job["id"]] = {"inputs": job["inputs"], "text": job["text"]}
            return True

    out = {}
    for fenced in (False, True):
        st = Store()
        src = st.records["m12-an1"]["text"]
        job = {"id": "summary-1", "inputs": ["m12-an1"], "generation": st.generation,
               "text": "Derived summary: " + " ".join(src.split()[3:12])}
        st.erase("m12-an1")
        committed = st.commit(job, fenced)
        leaked = any("Priya Venn" in v["text"] for v in st.derived.values())
        out["fenced" if fenced else "unfenced"] = {"committed_after_erase": committed,
                                                   "erased_content_reachable": leaked,
                                                   "store_generation": st.generation}
    out["sequence"] = ["job reads m12-an1 at generation 1", "erase m12-an1 with cascade (generation 2)",
                       "job attempts commit"]
    out["fence_rule"] = "commit only if job generation equals store generation and every input is still admissible"
    out["replay_vs_erasure"] = ("A receipt produced at generation 1 cannot be replayed byte-for-byte after the purge; "
                                "the log keeps digests and the erase event, so replay yields 'input erased' rather than the text.")
    return out


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--run", required=True)
    a = ap.parse_args(argv)
    access = load(os.path.join(a.root, "policy", "access.json"))
    cfg = load(os.path.join(a.root, "policy", "retrieval.json"))
    rep = {
        "schema": "lit-r03.toy-lifecycle.v1",
        "label": "Toy generic state machines written for R03. Not a model, simulation or run of any named product.",
        "T1_read_side_reinforcement": t1(a.root, access, cfg),
        "T2_erasure_modes": t2(a.root, access, cfg),
        "T3_cache_keys": t3(a.root, access, cfg),
        "T4_stale_async_write": t4(a.root),
    }
    with open(os.path.join(a.run, "toy-lifecycle.json"), "w", encoding="utf-8") as f:
        f.write(json.dumps(rep, sort_keys=True, indent=1, ensure_ascii=False) + "\n")
    t1r = rep["T1_read_side_reinforcement"]["histories"]
    print(json.dumps({
        "T1_correction_rank": {k: v["correction_rank"] for k, v in t1r.items()},
        "T2": {k: v["256"]["packet_text_match_never_existed"] for k, v in rep["T2_erasure_modes"]["modes"].items()},
        "T3": rep["T3_cache_keys"]["schemes"],
    }))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
