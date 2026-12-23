#!/usr/bin/env python3
"""LIT-R03 packet builder: three transparent context policies over invented fixtures.

Standard library only. Reads fixtures/ and policy/ ; never reads labels/.
The ranking logic is generic: it contains no case ids, answers or special words.

Usage:  python3 -I -S scripts/lit_r03_harness.py --root <evaluation dir> --out <output dir>
"""
import argparse
import hashlib
import json
import math
import os
import re
import sys

POLICIES = ("P0", "P1", "P2")


def canonical(obj):
    return json.dumps(obj, sort_keys=True, ensure_ascii=False, separators=(",", ":")) + "\n"


def sha256_text(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def words(text):
    return len(text.split())


def tokenize(text, tok):
    t = text.lower()
    for ch in tok["apostrophe_variants"]:
        t = t.replace(ch, "'")
    t = re.sub(tok["possessive_pattern"], "", t)
    for ch in tok["strip_characters"]:
        t = t.replace(ch, "")
    return re.findall(tok["token_pattern"], t)


def content_terms(text, tok):
    stop = set(tok["stopwords"])
    return [w for w in tokenize(text, tok) if w not in stop]


def doc_key(r):
    """Canonical document order: chapter, ord, day, id (missing values sort first)."""
    return (r.get("chapter") or 0, r.get("ord") or 0, r.get("day") or 0, r["id"])


def removed_by_events(records, events):
    """Toy state machine: erase events remove a record and, transitively, every record derived from it."""
    removed = set()
    for ev in events or []:
        if ev.get("op") == "erase":
            removed.add(ev["id"])
    changed = True
    while changed:
        changed = False
        for r in records:
            if r["id"] in removed:
                continue
            if any(src in removed for src in r.get("derived_from", [])):
                removed.add(r["id"])
                changed = True
    return removed


def admissible(fixture, access):
    """Apply the access policy before any statistic is computed. Returns (pool, current_record)."""
    q = fixture["query"]
    mode = access["modes"][q["mode"]]
    kinds = set(mode["kinds"])
    edition = fixture.get("current_edition")
    removed = removed_by_events(fixture["records"], fixture.get("events"))
    current = None
    pool = []
    for r in fixture["records"]:
        if r["id"] in removed:
            continue
        if r.get("edition") is not None and edition is not None and r["edition"] != edition:
            continue
        if q.get("current_id") and r["id"] == q["current_id"]:
            current = r
            continue
        if r["kind"] == "derived_summary":
            continue
        if r["kind"] not in kinds:
            continue
        b = mode["boundary"]
        if b == "strictly_before_current_position":
            pos = (q["position"]["chapter"], q["position"]["ord"])
            if (r.get("chapter") or 0, r.get("ord") or 0) >= pos:
                continue
        elif b == "day_at_or_before_as_of_day":
            if (r.get("day") or 0) > q["as_of_day"]:
                continue
        elif b != "none":
            raise ValueError("unknown boundary " + b)
        if r["kind"] == "reader_observation" and mode.get("reader_observation_rule") == "same_run_id_only":
            if r.get("run_id") != q.get("run_id"):
                continue
        pool.append(r)
    pool.sort(key=doc_key)
    return pool, current


def bm25_rank(pool, question, cfg, stat_pool=None):
    """BM25 over pool. Statistics (N, df, avgdl) come from pool itself (the declared, scope-first
    rule). stat_pool is used only by the separately reported unsafe diagnostic."""
    tok = cfg["tokenizer"]
    k1 = cfg["bm25"]["k1"]
    b = cfg["bm25"]["b"]
    qterms = sorted(set(content_terms(question, tok)))
    docs = {r["id"]: tokenize(r["text"], tok) for r in pool}
    spool = pool if stat_pool is None else stat_pool
    sdocs = [tokenize(r["text"], tok) for r in spool]
    n_docs = len(spool)
    avgdl = (sum(len(v) for v in sdocs) / n_docs) if n_docs else 0.0
    df = {}
    for t in qterms:
        df[t] = sum(1 for d in sdocs if t in set(d))
    vocab_df = {}
    for d in sdocs:
        for t in set(d):
            vocab_df[t] = vocab_df.get(t, 0) + 1
    scores = []
    for r in pool:
        toks = docs[r["id"]]
        dl = len(toks)
        s = 0.0
        for t in qterms:
            f = toks.count(t)
            if f == 0:
                continue
            idf = math.log(1.0 + (n_docs - df[t] + 0.5) / (df[t] + 0.5))
            s += idf * (f * (k1 + 1.0)) / (f + k1 * (1.0 - b + b * dl / avgdl))
        scores.append((round(s, 9), r))
    ranked = [(s, r) for (s, r) in scores if s > 0]
    ranked.sort(key=lambda x: (-x[0], doc_key(x[1])))
    stats = {
        "N": n_docs,
        "avgdl": round(avgdl, 9),
        "query_terms": qterms,
        "df": df,
        "vocab_df_digest": sha256_text(canonical(sorted(vocab_df.items()))),
    }
    return [(r["id"], s) for (s, r) in ranked], stats


def neighbours(pool):
    """Immediately preceding / following admissible record in the same chapter."""
    prev, nxt = {}, {}
    by_ch = {}
    for r in pool:
        if r.get("chapter") is None:
            continue
        by_ch.setdefault(r["chapter"], []).append(r)
    for ch, lst in by_ch.items():
        lst.sort(key=doc_key)
        for i, r in enumerate(lst):
            if i > 0:
                prev[r["id"]] = lst[i - 1]["id"]
            if i + 1 < len(lst):
                nxt[r["id"]] = lst[i + 1]["id"]
    return prev, nxt


def candidate_order(policy, pool, ranking, budget):
    recency = [r["id"] for r in sorted(pool, key=doc_key, reverse=True)]
    if policy == "P0":
        return recency
    if policy == "P1":
        return [i for (i, _s) in ranking]
    if policy == "P2":
        wc = {r["id"]: words(r["text"]) for r in pool}
        out, seen = [], set()

        def emit(i):
            if i is not None and i not in seen:
                seen.add(i)
                out.append(i)

        allowance = (budget * 25) // 100
        used = 0
        for i in recency:
            if used + wc[i] > allowance:
                break
            used += wc[i]
            emit(i)
        prev, nxt = neighbours(pool)
        for i, _s in ranking:
            emit(i)
            emit(prev.get(i))
            emit(nxt.get(i))
        for i in recency:
            emit(i)
        return out
    raise ValueError(policy)


def pack(order, pool, budget):
    wc = {r["id"]: words(r["text"]) for r in pool}
    admitted, used = [], 0
    stopped_at = None
    for i in order:
        if i in admitted:
            continue
        if used + wc[i] > budget:
            stopped_at = i
            break
        admitted.append(i)
        used += wc[i]
    return admitted, used, stopped_at


def render(fixture, cfg, pool, admitted, current):
    by_id = {r["id"]: r for r in pool}
    ordered = sorted((by_id[i] for i in admitted), key=doc_key)
    parts = ["INSTRUCTIONS: " + cfg["fixed_instructions"]]
    ev = ["[" + r["id"] + " | " + r["kind"] + "] " + r["text"] for r in ordered]
    parts.append("EVIDENCE:\n\n" + "\n\n".join(ev) if ev else "EVIDENCE: (none)")
    if current is not None:
        parts.append("CURRENT [" + current["id"] + "] " + current["text"])
    parts.append("QUESTION: " + fixture["query"]["text"])
    return "\n\n".join(parts) + "\n", [r["id"] for r in ordered]


def word_breakdown(cfg, current, fixture, evidence_words, text):
    """Fixed instructions, current text, question and evidence are counted separately.
    Framing (section headings, id and kind tags) is the remainder of the rendered total."""
    w = {
        "instructions": words(cfg["fixed_instructions"]),
        "current": words(current["text"]) if current else 0,
        "question": words(fixture["query"]["text"]),
        "evidence": evidence_words,
        "total": words(text),
    }
    w["framing"] = w["total"] - w["instructions"] - w["current"] - w["question"] - w["evidence"]
    return w


def build_packet(fixture, policy, budget, access, cfg, stats_scope="admissible", order_override=None):
    """stats_scope='all_records' and order_override exist only for separately reported diagnostics."""
    pool, current = admissible(fixture, access)
    if stats_scope == "admissible":
        ranking, stats = bm25_rank(pool, fixture["query"]["text"], cfg)
    elif stats_scope == "all_records":
        ranking, stats = bm25_rank(pool, fixture["query"]["text"], cfg, stat_pool=fixture["records"])
    else:
        raise ValueError(stats_scope)
    if order_override is not None:
        pool_ids = {r["id"] for r in pool}
        head = [i for i in order_override if i in pool_ids]
        order = head + candidate_order("P2", pool, ranking, budget)
    else:
        order = candidate_order(policy, pool, ranking, budget)
    admitted, used, stopped_at = pack(order, pool, budget)
    text, rendered_order = render(fixture, cfg, pool, admitted, current)
    tok = cfg["tokenizer"]
    qterms = set(stats["query_terms"])
    ev_terms = set()
    by_id = {r["id"]: r for r in pool}
    for i in admitted:
        ev_terms.update(t for t in tokenize(by_id[i]["text"], tok) if t in qterms)
    any_match = any(qterms & set(tokenize(r["text"], tok)) for r in pool)
    eligible_words = sum(words(r["text"]) for r in pool)
    packet = {
        "schema": "lit-r03.packet.v1",
        "case": fixture["case"],
        "variant": fixture["variant"],
        "policy": policy,
        "budget_words": budget,
        "mode": fixture["query"]["mode"],
        "scope": {k: fixture["query"].get(k) for k in ("mode", "position", "as_of_day", "run_id", "current_id")},
        "current_edition": fixture.get("current_edition"),
        "eligible": {
            "count": len(pool),
            "ids_digest": sha256_text(canonical([r["id"] for r in pool])),
            "text_digest": sha256_text(canonical([[r["id"], r["text"]] for r in pool])),
            "words": eligible_words,
        },
        "stats": stats,
        "stats_digest": sha256_text(canonical(stats)),
        "ranking": [[i, s] for (i, s) in ranking],
        "ranking_digest": sha256_text(canonical([[i, s] for (i, s) in ranking])),
        "candidate_order_digest": sha256_text(canonical(order)),
        "admitted": admitted,
        "rendered_order": rendered_order,
        "stopped_at": stopped_at,
        "words": word_breakdown(cfg, current, fixture, used, text),
        "receipt": {
            "query_terms_total": len(qterms),
            "query_terms_covered": len(ev_terms),
            "no_lexical_match": not any_match,
            "eligible_words_unadmitted": eligible_words - used,
        },
        "text": text,
        "text_digest": sha256_text(text),
    }
    return packet


def run(root, out, fixtures_subdir="fixtures"):
    access = load_json(os.path.join(root, "policy", "access.json"))
    cfg = load_json(os.path.join(root, "policy", "retrieval.json"))
    fdir = os.path.join(root, fixtures_subdir)
    pdir = os.path.join(out, "packets")
    os.makedirs(pdir, exist_ok=True)
    names = sorted(n for n in os.listdir(fdir) if n.endswith(".json") and not n.startswith("."))
    log = {"scheduled": 0, "complete": 0, "refused": 0, "failed": 0, "failures": []}
    digest_rows = []
    for n in names:
        fx = load_json(os.path.join(fdir, n))
        for pol in POLICIES:
            for bud in cfg["budgets_words"]:
                log["scheduled"] += 1
                key = "%s-%s-%s-%d" % (fx["case"], fx["variant"], pol, bud)
                try:
                    pk = build_packet(fx, pol, bud, access, cfg)
                except Exception as e:  # recorded, never hidden
                    log["failed"] += 1
                    log["failures"].append([key, repr(e)])
                    continue
                if pk["words"]["evidence"] > bud:
                    log["refused"] += 1
                    log["failures"].append([key, "evidence over budget"])
                    continue
                data = canonical(pk)
                with open(os.path.join(pdir, key + ".json"), "w", encoding="utf-8") as f:
                    f.write(data)
                log["complete"] += 1
                digest_rows.append("%s\t%s\t%s" % (key, sha256_text(data), pk["text_digest"]))
    with open(os.path.join(out, "packets.digests.tsv"), "w", encoding="utf-8") as f:
        f.write("packet\tfile_sha256\ttext_sha256\n" + "\n".join(digest_rows) + "\n")
    with open(os.path.join(out, "build-log.json"), "w", encoding="utf-8") as f:
        f.write(canonical(log))
    return log


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--fixtures", default="fixtures")
    a = ap.parse_args(argv)
    log = run(a.root, a.out, a.fixtures)
    print(json.dumps({k: log[k] for k in ("scheduled", "complete", "refused", "failed")}))
    return 0 if log["failed"] == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
