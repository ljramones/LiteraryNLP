#!/usr/bin/env bash
# LIT-002A performance campaign (commission §4, P1 and P3). Measurement runs strictly one after another;
# profiling is a separate, unmeasured run. Results stay in the output directory, which must be ignored
# storage (never committed): they hold machine details.
#
#   scripts/lit002a/perf-campaign.sh <label> <classes-dir> <out-dir> [phases]
#
# The classes are copied into <out-dir>/classes first, so a rebuild during the campaign cannot change
# what is measured. Phases (default: all, in this order):
#   cold100k  5 cold launches: 100k words, 20 chapters, seed 42, -Xmx4g (the LIT-002 workload)
#   warm100k  30 warm observations in one JVM, alternating base and edited revision, same workload,
#             -Xmx4g, plus the first reading at every boundary (as in LIT-002)
#   warm1m    30 warm observations: 1M words, 50 chapters, seed 42, -Xmx24g, no first reading at every boundary
#   scaling   stress (20 edits, then 20 decisions) at 10k, 50k, 100k, 250k, 500k and 1M words, for the
#             12 recurring names and for a 1,000-person varied cast
#   warm1m8g  as warm1m with -Xmx8g (peak RSS at a bounded heap; reported apart from the matched runs)
#   jfr       JFR profile of 1M warm (3 observations), separate and not measured
# Every measured launch runs under /usr/bin/time -l (macOS) or -v (GNU) for peak RSS. The run order,
# with UTC times and exit codes, is appended to <out-dir>/run-order.log.
set -u
label="$1"; classes="$2"; out="$3"
phases="${4:-cold100k warm100k warm1m scaling jfr}"
here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
mkdir -p "$out"
if [ ! -d "$out/classes" ]; then
  cp -R "$classes" "$out/classes"
fi
cd "$out"
M=org.dynamisengine.literarynlp.bench.Lit002Benchmark
if /usr/bin/time -l true 2>/dev/null; then TIME=(/usr/bin/time -l); else TIME=(/usr/bin/time -v); fi
{
  echo "label $label"
  echo "commit $(git -C "$repo" rev-parse HEAD)"
  echo "dirty $(git -C "$repo" status --porcelain | wc -l | tr -d ' ')"
  echo "classes $(cd classes && find . -name '*.class' -type f | LC_ALL=C sort | xargs shasum -a 256 | shasum -a 256 | cut -c1-16)"
  java -version 2>&1 | head -1
} >> campaign.log
log() { echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) $label $*" >> run-order.log; }
measure() {
  local name="$1"; shift
  log "start $name"
  "${TIME[@]}" java "$@" > "$name.out" 2> "$name.time"
  local rc=$?
  log "end $name exit $rc"
}
chapters_for() { case "$1" in 10000) echo 5;; 50000) echo 10;; 100000) echo 20;; 250000) echo 30;; 500000) echo 40;; *) echo 50;; esac; }
heap_for() { case "$1" in 10000|50000|100000) echo 4g;; 250000) echo 8g;; 500000) echo 16g;; *) echo 24g;; esac; }

for phase in $phases; do
  case "$phase" in
    cold100k)
      for i in 1 2 3 4 5; do
        measure "cold100k-$i" -Xmx4g -cp classes $M cold 100000 20 42 "cold100k-$i.json"
      done ;;
    warm100k)
      measure warm100k -Xmx4g -cp classes $M warm 100000 20 42 30 warm100k.json ;;
    warm1m)
      measure warm1m -Xmx24g -cp classes $M warm 1000000 50 42 30 --no-first-reading warm1m.json ;;
    warm1m8g)
      measure warm1m8g -Xmx8g -cp classes $M warm 1000000 50 42 30 --no-first-reading warm1m8g.json ;;
    scaling)
      for cast in 12 1000; do
        for words in 10000 50000 100000 250000 500000 1000000; do
          measure "stress-$words-cast$cast" "-Xmx$(heap_for $words)" -cp classes $M stress "$words" \
            "$(chapters_for $words)" 42 20 20 --cast "$cast" "stress-$words-cast$cast.json"
        done
      done ;;
    jfr)
      log "start jfr (unmeasured)"
      java -Xmx24g -XX:StartFlightRecording=filename=warm1m-profile.jfr,settings=profile -cp classes $M warm 1000000 50 42 3 \
        --no-first-reading warm1m-jfr.json > warm1m-jfr.out 2> warm1m-jfr.err
      log "end jfr exit $?" ;;
    *) echo "unknown phase $phase" >&2; exit 2 ;;
  esac
done
log "campaign complete"
