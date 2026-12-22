#!/usr/bin/env bash
# Makes the staged BurrToken 1.1.0 release candidate resolvable for the optional literarynlp-burrtoken module.
#
# What it does, offline and idempotently:
#   1. checks burrtoken-1.1.0.jar, burrtoken-1.1.0-conformance.jar and burrtoken-1.1.0-maven.zip
#      against the staging's SHA256SUMS (and stage.json's coordinates);
#   2. unpacks the Maven layout from the zip into .work/burrtoken-repo and checks that the jars inside the
#      zip are byte-identical to the separately staged jars;
#   3. copies org/dynamisengine/burrtoken/1.1.0 into the isolated local repository .work/m2, so that
#      `mvn -Dmaven.repo.local=$PWD/.work/m2 -Pburrtoken ...` resolves org.dynamisengine:burrtoken:1.1.0.
#
# Nothing is downloaded, nothing is written to ~/.m2, and the staging directory is only read.
#
# Usage:  scripts/setup-burrtoken.sh [STAGING_ARTIFACTS_DIR]
#   STAGING_ARTIFACTS_DIR defaults to $BURRTOKEN_STAGING: the "artifacts" folder of the reviewed
#   BurrToken 1.1.0 release-candidate staging (in the BurrToken repository, .release-staging/BurrToken-1.1.0-RC-review/artifacts).
set -euo pipefail

VERSION=1.1.0
GROUP_PATH=org/dynamisengine/burrtoken/${VERSION}
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
STAGING="${1:-${BURRTOKEN_STAGING:-}}"
[[ -n "$STAGING" ]] || { printf 'usage: scripts/setup-burrtoken.sh STAGING_ARTIFACTS_DIR (or set BURRTOKEN_STAGING)\n' >&2; exit 2; }
REPO="$ROOT/.work/burrtoken-repo"
M2="$ROOT/.work/m2"

say() { printf '%s\n' "$*"; }
fail() { printf 'setup-burrtoken: %s\n' "$*" >&2; exit 1; }
# Prints a path with $HOME abbreviated, so logs do not carry personal absolute paths.
show() { local p="$1"; printf '%s' "${p/#$HOME/\$HOME}"; }
sha() { shasum -a 256 "$1" | awk '{print $1}'; }

[[ -d "$STAGING" ]] || fail "staging directory not found: $(show "$STAGING")"
for f in SHA256SUMS stage.json "burrtoken-${VERSION}.jar" "burrtoken-${VERSION}-conformance.jar" "burrtoken-${VERSION}-maven.zip"; do
    [[ -f "$STAGING/$f" ]] || fail "missing $f in $(show "$STAGING")"
done

say "Staging: $(show "$STAGING")"

# 1. Hashes against SHA256SUMS. Every listed file must be present and match; the three we use must be listed.
for f in "burrtoken-${VERSION}.jar" "burrtoken-${VERSION}-conformance.jar" "burrtoken-${VERSION}-maven.zip"; do
    awk -v f="$f" '$2 == f && $1 ~ /^[0-9a-f]+$/ && length($1) == 64 {found = 1} END {exit !found}' \
        "$STAGING/SHA256SUMS" || fail "$f is not listed in SHA256SUMS"
done
(cd "$STAGING" && shasum -a 256 -c SHA256SUMS) || fail "SHA256SUMS check failed"
grep -q '"coordinates": "org.dynamisengine:burrtoken:1.1.0"' "$STAGING/stage.json" \
    || fail "stage.json does not name org.dynamisengine:burrtoken:${VERSION}"
for f in "burrtoken-${VERSION}.jar" "burrtoken-${VERSION}-conformance.jar" "burrtoken-${VERSION}-maven.zip"; do
    want=$(awk -v f="$f" '$2 == f {print $1}' "$STAGING/SHA256SUMS")
    grep -q "\"$f\": \"$want\"" "$STAGING/stage.json" || fail "stage.json disagrees with SHA256SUMS for $f"
done

# 2. Unpack the Maven layout into a fresh temporary folder, then compare the jars with the staged ones.
mkdir -p "$ROOT/.work"
TMP="$(mktemp -d "$ROOT/.work/burrtoken-unzip.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT
unzip -q "$STAGING/burrtoken-${VERSION}-maven.zip" -d "$TMP"
LAYOUT="$TMP/burrtoken-${VERSION}/repository"
[[ -d "$LAYOUT/$GROUP_PATH" ]] || fail "maven zip has no $GROUP_PATH"
EXPECTED_FILES="burrtoken-${VERSION}-conformance.jar burrtoken-${VERSION}.jar burrtoken-${VERSION}.pom"
ACTUAL_FILES=$(cd "$LAYOUT/$GROUP_PATH" && ls | sort | tr '\n' ' ' | sed 's/ $//')
[[ "$ACTUAL_FILES" == "$EXPECTED_FILES" ]] || fail "unexpected files in the zip: $ACTUAL_FILES"
for f in "burrtoken-${VERSION}.jar" "burrtoken-${VERSION}-conformance.jar"; do
    cmp -s "$LAYOUT/$GROUP_PATH/$f" "$STAGING/$f" || fail "$f inside the zip differs from the staged $f"
done
grep -q '<artifactId>burrtoken</artifactId>' "$LAYOUT/$GROUP_PATH/burrtoken-${VERSION}.pom" || fail "zip POM is not burrtoken"
grep -q "<version>${VERSION}</version>" "$LAYOUT/$GROUP_PATH/burrtoken-${VERSION}.pom" || fail "zip POM is not ${VERSION}"

# 3. Install by copying into both repositories. A destination that already holds different bytes is an error:
#    remove it by hand if that is intended.
install_into() {
    local dest="$1/$GROUP_PATH" label="$2" f copied=0
    mkdir -p "$dest"
    for f in $EXPECTED_FILES; do
        if [[ -f "$dest/$f" ]]; then
            cmp -s "$dest/$f" "$LAYOUT/$GROUP_PATH/$f" \
                || fail "$label already holds a different $f; remove $label/$GROUP_PATH to reinstall"
        else
            cp "$LAYOUT/$GROUP_PATH/$f" "$dest/$f"
            copied=$((copied + 1))
        fi
    done
    if (( copied > 0 )); then
        say "Installed $copied file(s) into $label/$GROUP_PATH"
    else
        say "Already installed, identical: $label/$GROUP_PATH"
    fi
}
install_into "$REPO" ".work/burrtoken-repo"
install_into "$M2" ".work/m2"

say ""
say "org.dynamisengine:burrtoken:${VERSION} verified:"
for f in "burrtoken-${VERSION}.jar" "burrtoken-${VERSION}-conformance.jar" "burrtoken-${VERSION}.pom"; do
    say "  $(sha "$M2/$GROUP_PATH/$f")  $f"
done
say "  $(sha "$STAGING/burrtoken-${VERSION}-maven.zip")  burrtoken-${VERSION}-maven.zip (staged archive)"
say ""
say "Build and test the module with:"
say "  mvn -q -Dmaven.repo.local=\$PWD/.work/m2 -Dmaven.repo.local.tail=\$HOME/.m2/repository -Pburrtoken -pl literarynlp-burrtoken test"
