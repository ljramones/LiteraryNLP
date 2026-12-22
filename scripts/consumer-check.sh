#!/usr/bin/env bash
# Builds LiteraryNLP from clean, installs it into an isolated Maven repository, then builds and tests
# the separate consumer project (examples/consumer) against that repository only. The developer's
# ~/.m2 is used read-only as a tail for Maven plugins and JUnit; LiteraryNLP itself is never installed
# there, so the consumer can only resolve the jar built here. Offline after Maven plugins are cached.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="$ROOT/.work/consumer-repo"
TAIL="${HOME}/.m2/repository"
MVN=(mvn -q -o "-Dmaven.repo.local=$REPO" "-Dmaven.repo.local.tail=$TAIL")

rm -rf "$REPO"
cd "$ROOT"
"${MVN[@]}" -pl literarynlp-core -am clean install
built="$ROOT/literarynlp-core/target/literarynlp-0.1.0.jar"
installed="$REPO/org/dynamisengine/literarynlp/0.1.0/literarynlp-0.1.0.jar"
if [ -e "$TAIL/org/dynamisengine/literarynlp" ]; then
  echo "refusing: a LiteraryNLP artifact exists in the tail repository; the check would not be isolated" >&2
  exit 3
fi
cmp -s "$built" "$installed" || { echo "installed jar differs from the built jar" >&2; exit 4; }
echo "library jar: $(shasum -a 256 "$installed" | cut -d' ' -f1)"

cd "$ROOT/examples/consumer"
"${MVN[@]}" clean test
"${MVN[@]}" dependency:build-classpath -Dmdep.outputFile=target/classpath.txt >/dev/null 2>&1 || true
java -cp "target/classes:$installed" com.example.novelist.ReadingSession \
  "$ROOT/fixtures/dev/lantern-ferry.book.json" "$ROOT/fixtures/dev/lantern-ferry.setting.json"
echo "consumer: tests passed against the isolated repository"
