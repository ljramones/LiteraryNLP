#!/usr/bin/env bash
# 0.2.0 compatibility and consumer check. Builds LiteraryNLP from clean and installs it into an isolated
# Maven repository (.work/consumer-repo); the developer's ~/.m2 is only a read-only tail for plugins,
# JUnit and the released 0.1.0 jar, and is never written. Then:
#   1. examples/consumer (pinned to 0.1.0) runs against the RELEASED 0.1.0 jar from the tail;
#   2. an unmodified copy of that consumer's sources runs against 0.2.0 (source compatibility);
#   3. examples/consumer-v2 (a named module) compiles and tests against the isolated 0.2.0 jar;
#   4. the v2 session runs on the module path, and the packaged CLI runs the acceptance demo;
#   5. the demo runs again under macOS sandbox-exec with all networking denied, after a positive
#      control shows the profile really blocks sockets. Offline after plugins are cached.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION=0.2.0
REPO="$ROOT/.work/consumer-repo"
TAIL="${HOME}/.m2/repository"
MVN=(mvn -q -o "-Dmaven.repo.local=$REPO" "-Dmaven.repo.local.tail=$TAIL")
RELEASED="$TAIL/org/dynamisengine/literarynlp/0.1.0/literarynlp-0.1.0.jar"

surefire_jar() { # the LiteraryNLP jar on the class path Surefire used
  grep -ho 'name="surefire.test.class.path" value="[^"]*"' target/surefire-reports/TEST-*.xml | head -1 \
    | tr ':' '\n' | grep "literarynlp-$1.jar" || true
}

rm -rf "$REPO"
cd "$ROOT"
"${MVN[@]}" -pl literarynlp-core -am clean install
built="$ROOT/literarynlp-core/target/literarynlp-$VERSION.jar"
installed="$REPO/org/dynamisengine/literarynlp/$VERSION/literarynlp-$VERSION.jar"
cmp -s "$built" "$installed" || { echo "installed jar differs from the built jar" >&2; exit 4; }
echo "library jar $VERSION: $(shasum -a 256 "$installed" | cut -d' ' -f1)"

echo "== 1. released consumer against released 0.1.0"
if [ -f "$RELEASED" ]; then
  cd "$ROOT/examples/consumer"
  "${MVN[@]}" clean test
  [ "$(surefire_jar 0.1.0)" = "$RELEASED" ] || { echo "0.1.0 consumer did not use the released jar" >&2; exit 5; }
  echo "0.1.0 consumer passed against the released jar $(shasum -a 256 "$RELEASED" | cut -c1-16)…"
else
  echo "SKIPPED: no released 0.1.0 jar in the local repository"
fi

echo "== 2. 0.1.0 consumer sources against $VERSION"
COMPAT="$ROOT/.work/compat-consumer"
rm -rf "$COMPAT" && mkdir -p "$COMPAT"
cp -R "$ROOT/examples/consumer/src" "$COMPAT/src"
sed "s#<version>0.1.0</version>#<version>$VERSION</version>#" "$ROOT/examples/consumer/pom.xml" > "$COMPAT/pom.xml"
cd "$COMPAT"
# The sources must compile unchanged. One test is expected to fail, and only for the documented F3
# difference (LIT-002A): it answers the "Mr. Hale" question by position ("x2"), and because a title no
# longer rules a candidate out, the second explanation now names another person. Any other failure, or
# that test passing, stops the check. Recorded decisions keep their meaning (step 2b).
"${MVN[@]}" clean test -Dmaven.test.failure.ignore=true
[ "$(surefire_jar $VERSION)" = "$installed" ] || { echo "compat consumer did not use the isolated jar" >&2; exit 5; }
python3 -I - target/surefire-reports <<'PY' || exit 5
import glob, re, sys
total = failed = 0
unexpected = []
for f in glob.glob(sys.argv[1] + '/TEST-*.xml'):
    x = open(f, encoding='utf-8').read()
    for case in re.finditer(r'<testcase name="([^"]*)" classname="([^"]*)"[^>]*?(/>|>(.*?)</testcase>)', x, re.S):
        total += 1
        body = case.group(4) or ''
        if '<failure' in body or '<error' in body:
            failed += 1
            name = case.group(2).rsplit('.', 1)[-1] + '.' + case.group(1)
            if not (name == 'ReadingSessionTest.questionPassagesCorrectionAndIntactJournals'
                    and "&apos;Mr. Hale&apos; is Tomas Hale" in body):
                unexpected.append(name)
if unexpected or failed != 1:
    print('unexpected compat result: failed=%d unexpected=%s' % (failed, unexpected), file=sys.stderr)
    sys.exit(1)
print('0.1.0 consumer sources compile unchanged against 0.2.0: %d of %d tests pass; 1 fails by the documented '
      'F3 difference (an answer chosen by position, x2, names another explanation)' % (total - failed, total))
PY

echo "== 2b. a decision recorded by 0.1.0 replays to the same entity under $VERSION"
DEC="$ROOT/.work/compat-decisions"
rm -rf "$DEC" && mkdir -p "$DEC"
if [ -f "$RELEASED" ]; then
  java -jar "$RELEASED" decide "$ROOT/fixtures/dev/lantern-ferry.book.json" --question 'Q:mention:m:ch3.p3:1-9' \
    --type CORRECT --answer x2 --decisions "$DEC/log.jsonl" --setting "$ROOT/fixtures/dev/lantern-ferry.setting.json" > /dev/null
  cp "$DEC/log.jsonl" "$DEC/log.recorded"
  java -jar "$installed" retrospective "$ROOT/fixtures/dev/lantern-ferry.book.json" --decisions "$DEC/log.jsonl" \
    --setting "$ROOT/fixtures/dev/lantern-ferry.setting.json" --out "$DEC/retrospective.json" > /dev/null
  grep -q "'Mr. Hale' is Arthur Hale" "$DEC/retrospective.json" || { echo "a 0.1.0 decision changed meaning" >&2; exit 5; }
  cmp -s "$DEC/log.recorded" "$DEC/log.jsonl" || { echo "the 0.1.0 decision log was rewritten" >&2; exit 5; }
  echo "the 0.1.0 decision (x2 = Arthur Hale, by entity) replays as 'Mr. Hale' is Arthur Hale; the log is unchanged"
else
  echo "SKIPPED: no released 0.1.0 jar in the local repository"
fi

echo "== 3. consumer-v2 (named module) against $VERSION"
cd "$ROOT/examples/consumer-v2"
"${MVN[@]}" clean test
[ "$(surefire_jar $VERSION)" = "$installed" ] || { echo "consumer-v2 did not use the isolated jar" >&2; exit 5; }
echo "consumer-v2 tests passed"

echo "== 4. module path session and packaged CLI"
java --module-path "target/classes:$installed" -m com.example.novelist.v2/com.example.novelist.v2.Session \
  "$ROOT/fixtures/lit002"
java -jar "$installed" demo > "$ROOT/.work/demo-output.txt"
tail -1 "$ROOT/.work/demo-output.txt" | grep -q 'disposable directory removed'
grep -q '^PASSED ' "$ROOT/.work/demo-output.txt"
grep '^PASSED ' "$ROOT/.work/demo-output.txt"

echo "== 5. network denial"
if command -v sandbox-exec > /dev/null; then
  DENY='(version 1)(allow default)(deny network*)'
  if sandbox-exec -p "$DENY" python3 -I -c "import socket; s=socket.socket(); s.bind(('127.0.0.1', 0)); s.listen()" \
      2> /dev/null; then
    echo "the sandbox profile did not block sockets; network denial NOT demonstrated" >&2; exit 6
  fi
  echo "positive control: sockets are refused inside the profile"
  sandbox-exec -p "$DENY" java -jar "$installed" demo > "$ROOT/.work/demo-sandboxed.txt"
  grep '^PASSED ' "$ROOT/.work/demo-sandboxed.txt"
  echo "the demo passed with all networking denied (sandbox-exec, profile: $DENY)"
  cd "$ROOT/examples/consumer-v2"
  sandbox-exec -p "$DENY" java --module-path "target/classes:$installed" \
    -m com.example.novelist.v2/com.example.novelist.v2.Session "$ROOT/fixtures/lit002" > /dev/null
  echo "the named-module session ran with all networking denied"
  sandbox-exec -p "$DENY" "${MVN[@]}" test
  [ "$(surefire_jar $VERSION)" = "$installed" ] || { echo "sandboxed consumer-v2 did not use the isolated jar" >&2; exit 5; }
  echo "consumer-v2 tests ($(grep -ho 'tests="[0-9]*"' target/surefire-reports/TEST-*.xml | tr -dc '0-9\n' | paste -sd+ - | bc) cases) passed with all networking denied"
else
  echo "LIMITATION: sandbox-exec is unavailable; network denial was not demonstrated"
fi
echo "consumer check complete"
