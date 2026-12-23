#!/usr/bin/env bash
# Builds LiteraryNLP from clean, installs it into an isolated Maven repository, then builds and tests
# the separate consumer project (examples/consumer) against that repository. The developer's ~/.m2 is
# used read-only as a tail for Maven plugins and JUnit. Maven resolves the isolated repository first,
# and the script checks the consumer's test class path to prove that the jar it ran against is the one
# built here, even when a LiteraryNLP release is also installed in ~/.m2. Offline after plugins are cached.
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
cmp -s "$built" "$installed" || { echo "installed jar differs from the built jar" >&2; exit 4; }
echo "library jar: $(shasum -a 256 "$installed" | cut -d' ' -f1)"

cd "$ROOT/examples/consumer"
"${MVN[@]}" clean test
# The class path Surefire used, from its report: LiteraryNLP must come from the isolated repository.
used=$(grep -ho 'name="surefire.test.class.path" value="[^"]*"' target/surefire-reports/TEST-*.xml | head -1 \
  | tr ':' '\n' | grep 'literarynlp-0.1.0.jar' || true)
[ "$used" = "$installed" ] || { echo "consumer resolved LiteraryNLP from somewhere else: ${used:-nothing}" >&2; exit 5; }
echo "consumer class path uses the isolated jar"
java -cp "target/classes:$installed" com.example.novelist.ReadingSession \
  "$ROOT/fixtures/dev/lantern-ferry.book.json" "$ROOT/fixtures/dev/lantern-ferry.setting.json"
echo "consumer: tests passed against the isolated repository"
