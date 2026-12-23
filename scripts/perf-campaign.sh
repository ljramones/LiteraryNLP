#!/usr/bin/env bash
# LIT-002 performance campaign (06 step 6). Measurement and profiling are separate runs.
#
#   scripts/perf-campaign.sh [out-dir]        default: .work/perf
#
# Needs a compiled core (literarynlp-core/target/classes). The classes are copied first so that a
# rebuild during the campaign cannot change what is measured. Runs strictly one after another:
#   5 cold launches       100k words, 20 chapters, seed 42            -Xmx4g
#   30 warmed observations in one JVM, same workload                  -Xmx4g
#   1M-word stress        50 chapters, 20 edits, 20 decision scenarios -Xmx24g
#   JFR profile (separate run, 10 warmed observations; the recording is never committed)
# Each measured launch runs under /usr/bin/time -l (macOS) or -v (GNU) for peak RSS.
# Results stay under the output directory, which is not tracked.
set -u
root="$(cd "$(dirname "$0")/.." && pwd)"
out="${1:-$root/.work/perf}"
mkdir -p "$out"
rm -rf "$out/classes"
cp -R "$root/literarynlp-core/target/classes" "$out/classes"
cd "$out"
M=org.dynamisengine.literarynlp.bench.Lit002Benchmark
if /usr/bin/time -l true 2>/dev/null; then TIME="/usr/bin/time -l"; else TIME="/usr/bin/time -v"; fi
{
    echo "commit $(git -C "$root" rev-parse HEAD)"
    echo "dirty $(git -C "$root" status --porcelain | wc -l | tr -d ' ')"
    java -version 2>&1 | head -1
} > campaign.log
for i in 1 2 3 4 5; do
    $TIME java -Xmx4g -cp classes $M cold 100000 20 42 "cold-$i.json" > "cold-$i.out" 2> "cold-$i.time"
    echo "cold $i exit $?" >> campaign.log
done
$TIME java -Xmx4g -cp classes $M warm 100000 20 42 30 warm.json > warm.out 2> warm.time
echo "warm exit $?" >> campaign.log
$TIME java -Xmx24g -cp classes $M stress 1000000 50 42 20 20 stress.json > stress.out 2> stress.time
echo "stress exit $?" >> campaign.log
java -Xmx4g -XX:StartFlightRecording=filename=warm-profile.jfr,settings=profile -cp classes $M warm 100000 20 42 10 \
    warm-jfr.json > warm-jfr.out 2> warm-jfr.err
echo "jfr exit $?" >> campaign.log
echo done >> campaign.log
