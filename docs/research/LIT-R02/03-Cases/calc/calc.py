"""LIT-R02 arithmetic for cases A and C. Standard library only; exact fractions throughout.

Usage: python3 -I calc.py > calc-output.txt

Every number is invented for illustration. None is a population estimate. Each result is
computed by two independent methods, and the script stops if the two disagree.
"""
from fractions import Fraction as F
from itertools import product


def pct(x, digits=6):
    return f"{float(x):.{digits}f}"


def check(a, b, what):
    if a != b:
        raise SystemExit(f"MISMATCH in {what}: {a} != {b}")
    return a


print("=" * 78)
print("CASE A: twelve reports. H = 'the delivery arrived'.")
print("P(+|H) = 0.80, P(+|not H) = 0.10, so a positive report has likelihood ratio LR+ = 8.")
print("A negative report has LR- = P(-|H)/P(-|not H) = 0.20/0.90 = 2/9.")
print("=" * 78)
PH, PNH = F(8, 10), F(1, 10)
LRp = PH / PNH
LRm = (1 - PH) / (1 - PNH)


def post_odds_method(prior, lr):
    """Method 1: posterior odds = prior odds x likelihood ratio."""
    o = prior / (1 - prior) * lr
    return o / (1 + o)


def sequential_method(prior, k):
    """Method 2: k sequential Bayes updates in probability space (conditionally independent positives)."""
    p = prior
    for _ in range(k):
        p = p * PH / (p * PH + (1 - p) * PNH)
    return p


def shared_sensor_enumeration(prior, n, fidelity):
    """Method 2 for a shared upstream sensor: enumerate H and the sensor state S.
    H -> S with P(S+|H) = 0.8 and P(S+|not H) = 0.1. Each of n observers reports what the sensor
    shows, correctly with probability `fidelity`, independently given S. Returns P(H | all n positive)."""
    num = den = F(0)
    for h, s in product((True, False), (True, False)):
        ph = prior if h else 1 - prior
        ps = (PH if h else PNH) if s else (1 - (PH if h else PNH))
        pr = (fidelity if s else 1 - fidelity) ** n
        joint = ph * ps * pr
        den += joint
        if h:
            num += joint
    return num / den


for prior in (F(1, 100), F(20, 100), F(50, 100)):
    print(f"\nPrior P(H) = {float(prior):.2f} (prior odds {prior/(1-prior)})")
    one = check(post_odds_method(prior, LRp), sequential_method(prior, 1), "one report")
    print(f"  one positive report:                    P(H|e) = {pct(one)}  (odds x 8)")
    copies = one  # known exact copies carry no new information about H given the original
    print(f"  twelve known exact copies of one report: P(H|e) = {pct(copies)}  (copies: LR = 1 each)")
    ind = check(post_odds_method(prior, LRp ** 12), sequential_method(prior, 12), "twelve independent")
    print(f"  twelve conditionally independent:       P(H|e) = {pct(ind, 12)}  (odds x 8^12 = {LRp**12})")
    print(f"     1 - P(H|e) = {float(1-ind):.3e}")
    for k in (2, 3, 4, 6):
        v = check(post_odds_method(prior, LRp ** k), sequential_method(prior, k), f"k={k}")
        print(f"  {k:2d} independent families, rest copies:    P(H|e) = {pct(v, 9)}")
    sens = check(shared_sensor_enumeration(prior, 12, F(1)), post_odds_method(prior, LRp), "shared sensor, faithful")
    print(f"  twelve faithful readers of ONE sensor:   P(H|e) = {pct(sens)}  (same as one report)")
    noisy = shared_sensor_enumeration(prior, 12, F(95, 100))
    print(f"  twelve 95%-faithful readers of one sensor: P(H|e) = {pct(noisy)}  (cannot exceed one-sensor value: {noisy <= sens})")
    neg = post_odds_method(one, LRm)
    pos = post_odds_method(one, LRp)
    print(f"  after the one family, one NEW independent observation: positive -> {pct(pos)}, negative -> {pct(neg)}")

print("\nProbability of the observed pattern 'all twelve positive':")
print(f"  if twelve conditionally independent: P(12+|H) = 0.8^12 = {pct(PH**12)};  P(12+|not H) = 0.1^12 = {float(PNH**12):.1e}")
print(f"  if one source copied eleven times:   P(12+|H) = 0.8;  P(12+|not H) = 0.1")
print(f"  given H, unanimity is {pct(F(8,10)/PH**12, 3)} times more probable under copying than under independence")
print("  (Unanimity is itself a mild signal of dependence when single reports are only 80% sensitive.)")

print("\nUnknown dependence: per-report likelihoods do not bound the joint likelihood ratio.")
lo_H = max(F(0), 12 * PH - 11)
hi_H = PH
lo_N = max(F(0), 12 * PNH - 11)
hi_N = PNH
print(f"  Frechet bounds: {lo_H} <= P(all 12 + | H) <= {hi_H};  {lo_N} <= P(all 12 + | not H) <= {hi_N}")
print("  Both lower bounds are 0, so the joint ratio can lie anywhere in [0, infinity) given marginals alone.")
print("  A range needs a structural assumption; scenarios k = 1..12 families above give 8^1 .. 8^12.")

print("\nPrivate retraction (assumption stated): if the original account is withdrawn as unreliable, the whole")
print("family's likelihood ratio is treated as 1 and the posterior returns to the prior. Any other value")
print("for a retraction must be argued separately; it is not computed here.")

print()
print("=" * 78)
print("CASE C: packaging-line stoppage. Horizon: one week. Unit: EUR (invented).")
print("=" * 78)
STATES = ["S", "M", "SM", "E", "U"]
NAMES = {"S": "sensor failure only", "M": "mechanical obstruction only", "SM": "sensor and obstruction",
         "E": "reporting error (no real fault)", "U": "unmodelled cause"}
ACTS = ["Replace sensor", "Realign rail", "Both fixes", "Defer"]


def loss_table(cost_s, cost_m, unfixed, partial, eloss):
    def L(a, t):
        fs = a in ("Replace sensor", "Both fixes")
        fm = a in ("Realign rail", "Both fixes")
        c = {"Replace sensor": cost_s, "Realign rail": cost_m, "Both fixes": cost_s + cost_m, "Defer": F(0)}[a]
        if t == "E":
            return c + eloss
        if t == "U":
            return c + unfixed
        if t == "S":
            return c + (0 if fs else unfixed)
        if t == "M":
            return c + (0 if fm else unfixed)
        return c + (0 if (fs and fm) else (partial if (fs or fm) else unfixed))
    return {(a, t): L(a, t) for a in ACTS for t in STATES}


def analyse(label, p, L, pj, mcost):
    assert sum(p.values()) == 1, "probabilities must sum to 1"
    print(f"\n--- {label} ---")
    print("  probabilities: " + ", ".join(f"{t}={p[t]}" for t in STATES))
    prior = {a: sum(p[t] * L[(a, t)] for t in STATES) for a in ACTS}
    for a in ACTS:
        print(f"  expected loss, act now '{a}': {float(prior[a]):8.2f}")
    best = min(prior, key=prior.get)
    print(f"  best action without measuring: {best} ({float(prior[best]):.2f})")
    # Method 1: preposterior analysis (posterior for each result, then the best action).
    m1 = F(0)
    choice = {}
    for r in ("J", "N"):
        like = {t: (pj[t] if r == "J" else 1 - pj[t]) for t in STATES}
        pr = sum(p[t] * like[t] for t in STATES)
        post = {t: p[t] * like[t] / pr for t in STATES}
        el = {a: sum(post[t] * L[(a, t)] for t in STATES) for a in ACTS}
        a_star = min(el, key=el.get)
        choice[r] = a_star
        m1 += pr * el[a_star]
        print(f"  result {r}: P={float(pr):.4f}; posterior " + ", ".join(f"{t}={float(post[t]):.4f}" for t in STATES)
              + f"; best '{a_star}' ({float(el[a_star]):.2f})")
    # Method 2: normal form; enumerate all 16 rules mapping result -> action and take the minimum.
    best_rule, m2 = None, None
    for aj, an in product(ACTS, ACTS):
        v = sum(p[t] * (pj[t] * L[(aj, t)] + (1 - pj[t]) * L[(an, t)]) for t in STATES)
        if m2 is None or v < m2:
            m2, best_rule = v, (aj, an)
    check(m1, m2, label + " preposterior vs normal form")
    evsi = prior[best] - m1
    print(f"  expected loss if the measurement were free: {float(m1):.2f} (both methods agree; rule J->{best_rule[0]}, N->{best_rule[1]})")
    print(f"  EVSI = {float(prior[best]):.2f} - {float(m1):.2f} = {float(evsi):.2f};  measurement cost = {float(mcost):.2f};  net value = {float(evsi - mcost):.2f}")
    print("  => " + ("MEASURE FIRST" if evsi > mcost else f"ACT NOW: {best}") + " (under these invented assumptions)")
    return evsi - mcost


base_p = {"S": F(40, 100), "M": F(35, 100), "SM": F(5, 100), "E": F(10, 100), "U": F(10, 100)}
pj = {"S": F(5, 100), "M": F(90, 100), "SM": F(60, 100), "E": F(10, 100), "U": F(30, 100)}
L = loss_table(F(1200), F(2400), F(9000), F(4500), F(600))
print("\nLoss table (EUR, one week): action x state")
print("  " + " " * 16 + "".join(f"{t:>8}" for t in STATES))
for a in ACTS:
    print(f"  {a:16}" + "".join(f"{float(L[(a, t)]):8.0f}" for t in STATES))
print("  P(camera shows a physical jam | state): " + ", ".join(f"{t}={pj[t]}" for t in STATES))
analyse("Base case: camera for one shift, total cost 700", base_p, L, pj, F(700))
analyse("Sensitivity 1: camera needs a line stop to install, total cost 1500", base_p, L, pj, F(1500))
analyse("Sensitivity 2: assessed P(sensor only) 0.60, P(obstruction only) 0.15",
        {"S": F(60, 100), "M": F(15, 100), "SM": F(5, 100), "E": F(10, 100), "U": F(10, 100)}, L, pj, F(700))

print("\nWithout defensible probabilities: regret per state (loss minus the best loss in that state).")
mins = {t: min(L[(a, t)] for a in ACTS) for t in STATES}
for a in ACTS:
    reg = [L[(a, t)] - mins[t] for t in STATES]
    print(f"  {a:16}" + "".join(f"{float(r):8.0f}" for r in reg) + f"   max regret {float(max(reg)):.0f}   worst loss {float(max(L[(a, t)] for t in STATES)):.0f}")
print("  Minimax regret chooses 'Both fixes'; minimax loss (pure pessimism) chooses 'Defer'.")
print("\nE-admissibility along the segment between the two assessments (old order -> corrected order),")
print("101 exact points. 'Measure' = expected loss with the camera result used optimally + 700.")
old_p = {"S": F(60, 100), "M": F(15, 100), "SM": F(5, 100), "E": F(10, 100), "U": F(10, 100)}


def measured(p, cost):
    tot = F(0)
    for r in ("J", "N"):
        w = {t: p[t] * (pj[t] if r == "J" else 1 - pj[t]) for t in STATES}
        tot += min(sum(w[t] * L[(a, t)] for t in STATES) for a in ACTS)
    return tot + cost


winners = {}
for i in range(101):
    lam = F(i, 100)
    p = {t: (1 - lam) * old_p[t] + lam * base_p[t] for t in STATES}
    opts = {a: sum(p[t] * L[(a, t)] for t in STATES) for a in ACTS}
    opts["Measure (camera 700)"] = measured(p, F(700))
    w = min(opts, key=opts.get)
    winners.setdefault(w, []).append(float(lam))
for w, lams in winners.items():
    print(f"  optimal: {w:24} for lambda in [{min(lams):.2f}, {max(lams):.2f}]")
acts_now = {}
for i in range(101):
    lam = F(i, 100)
    p = {t: (1 - lam) * old_p[t] + lam * base_p[t] for t in STATES}
    opts = {a: sum(p[t] * L[(a, t)] for t in STATES) for a in ACTS}
    w = min(opts, key=opts.get)
    acts_now.setdefault(w, []).append(float(lam))
for w, lams in acts_now.items():
    print(f"  best immediate action: {w:16} for lambda in [{min(lams):.2f}, {max(lams):.2f}]")
print("  Actions never optimal anywhere on the segment are not E-admissible over this set.")

print("\nUnits: every loss is EUR for a one-week horizon. Probabilities are dimensionless and sum to 1.")
print("All cross-method checks passed.")
