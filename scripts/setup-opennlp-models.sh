#!/usr/bin/env bash
# Fetch the Apache OpenNLP English UD-EWT sentence-detector and tokenizer models (model family
# ud-models-1.3, trained with OpenNLP 2.5.4 on UD 2.16) for the literarynlp-eval comparison tests.
#
#   LITNLP_ALLOW_DOWNLOADS=1 scripts/setup-opennlp-models.sh
#
# Source: the Maven Central release artifacts org.apache.opennlp:opennlp-models-{sentdetect,tokenizer}-en
# (ordinary jars that wrap the .bin model files). Nothing is installed into any Maven repository.
# Output (git-ignored): .work/opennlp-models/
#   opennlp-models-sentdetect-en-<v>.jar, opennlp-models-tokenizer-en-<v>.jar   the jars as published
#   opennlp-en-ud-ewt-{sentence,tokens}-1.3-2.5.4.bin                           the models, extracted
#   MODELS.json                                                                URL, version, size, sha256, licence
#
# Verification, all mandatory:
#   1. jar SHA-1 against the .sha1 Maven Central publishes next to it;
#   2. jar SHA-256 against the value pinned below;
#   3. extracted .bin SHA-256 against model.sha256 declared in the artifact's own POM;
#   4. extracted .bin SHA-512 against the .sha512 the ASF publishes for the same file
#      (downloads.apache.org, falling back to archive.apache.org).
# Licences (checked 2026-12-22): the models are Apache-2.0 (ud-models-1.3 README); the UD English EWT
# training annotations are CC BY-SA 4.0 (UD_English-EWT LICENSE.txt / README "License: CC BY-SA 4.0").
#
# The download is opt-in: without LITNLP_ALLOW_DOWNLOADS=1 the script only reports what it would fetch.
# Re-running is idempotent: verified files already present are kept.
set -euo pipefail

VERSION=1.3.0
CENTRAL=https://repo1.maven.org/maven2/org/apache/opennlp
ASF_PRIMARY=https://downloads.apache.org/opennlp/models/ud-models-1.3
ASF_ARCHIVE=https://archive.apache.org/dist/opennlp/models/ud-models-1.3
ARTIFACTS="opennlp-models-sentdetect-en opennlp-models-tokenizer-en"

# Pinned SHA-256 of the Maven Central jars (recorded on first verified fetch, 2026-12-22).
pinned_jar_sha256() {
    case "$1" in
        opennlp-models-sentdetect-en) echo "df415d97fc05b67e60c153fd401d6e9241d59674318a13a71453bc10d7824aa6" ;;
        opennlp-models-tokenizer-en) echo "da6f43749f37162917b30f95c4eebfbbb24952ba590c12ae314c99d84ac540b2" ;;
        *) echo "" ;;
    esac
}

die() { printf '[opennlp-models] ERROR: %s\n' "$*" >&2; exit 1; }
log() { printf '[opennlp-models] %s\n' "$*"; }

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
DEST="$ROOT/.work/opennlp-models"

if [ "${LITNLP_ALLOW_DOWNLOADS:-0}" != "1" ]; then
    log "downloads are off. Set LITNLP_ALLOW_DOWNLOADS=1 to fetch into .work/opennlp-models:"
    for a in $ARTIFACTS; do
        log "  $CENTRAL/$a/$VERSION/$a-$VERSION.jar"
    done
    exit 2
fi

for tool in curl shasum unzip; do
    command -v "$tool" >/dev/null 2>&1 || die "$tool is required"
done

sha256_of() { shasum -a 256 "$1" | awk '{print $1}'; }
sha1_of() { shasum -a 1 "$1" | awk '{print $1}'; }
sha512_of() { shasum -a 512 "$1" | awk '{print $1}'; }
size_of() { wc -c < "$1" | tr -d ' '; }
fetch() { curl -fsSL --retry 3 --max-time 300 -o "$2" "$1"; }

mkdir -p "$DEST"
PARTIAL="$DEST/.partial"
rm -rf "$PARTIAL"
mkdir -p "$PARTIAL"
trap 'rm -rf "$PARTIAL"' EXIT

ENTRIES=""
for a in $ARTIFACTS; do
    jar="$a-$VERSION.jar"
    url="$CENTRAL/$a/$VERSION/$jar"
    pom_url="$CENTRAL/$a/$VERSION/$a-$VERSION.pom"

    fetch "$pom_url" "$PARTIAL/$a.pom"
    bin_name="$(sed -n 's:.*<model.name>\(.*\)</model.name>.*:\1:p' "$PARTIAL/$a.pom" | head -1)"
    bin_sha256_pom="$(sed -n 's:.*<model.sha256>\(.*\)</model.sha256>.*:\1:p' "$PARTIAL/$a.pom" | head -1)"
    model_family="$(sed -n 's:.*<model.family>\(.*\)</model.family>.*:\1:p' "$PARTIAL/$a.pom" | head -1)"
    trained_with="$(sed -n 's:.*<model.version>\(.*\)</model.version>.*:\1:p' "$PARTIAL/$a.pom" | head -1)"
    [ -n "$bin_name" ] && [ -n "$bin_sha256_pom" ] || die "$a POM does not declare model.name and model.sha256"

    if [ -f "$DEST/$jar" ]; then
        log "$jar already present; re-verifying"
        cp "$DEST/$jar" "$PARTIAL/$jar"
    else
        log "fetching $url"
        fetch "$url" "$PARTIAL/$jar"
    fi
    fetch "$url.sha1" "$PARTIAL/$jar.sha1"
    want_sha1="$(tr -d ' \r\n' < "$PARTIAL/$jar.sha1" | cut -c1-40)"
    got_sha1="$(sha1_of "$PARTIAL/$jar")"
    [ "$want_sha1" = "$got_sha1" ] || die "$jar SHA-1 $got_sha1 does not match Central's $want_sha1"

    jar_sha256="$(sha256_of "$PARTIAL/$jar")"
    pin="$(pinned_jar_sha256 "$a")"
    case "$pin" in
        ""|@*@) log "WARNING: no pinned SHA-256 for $jar; observed $jar_sha256" ;;
        *) [ "$pin" = "$jar_sha256" ] || die "$jar SHA-256 $jar_sha256 does not match pinned $pin" ;;
    esac

    unzip -l "$PARTIAL/$jar" > "$PARTIAL/$a.list"
    entry="$(awk '{print $4}' "$PARTIAL/$a.list" | grep -E "(^|/)$bin_name\$" | head -1 || true)"
    [ -n "$entry" ] || die "$jar does not contain $bin_name"
    unzip -p "$PARTIAL/$jar" "$entry" > "$PARTIAL/$bin_name"
    bin_sha256="$(sha256_of "$PARTIAL/$bin_name")"
    [ "$bin_sha256" = "$bin_sha256_pom" ] || die "$bin_name SHA-256 $bin_sha256 does not match POM $bin_sha256_pom"

    if fetch "$ASF_PRIMARY/$bin_name.sha512" "$PARTIAL/$bin_name.sha512" 2>/dev/null; then
        asf_url="$ASF_PRIMARY/$bin_name.sha512"
    else
        fetch "$ASF_ARCHIVE/$bin_name.sha512" "$PARTIAL/$bin_name.sha512" || die "cannot fetch ASF .sha512 for $bin_name"
        asf_url="$ASF_ARCHIVE/$bin_name.sha512"
    fi
    want_sha512="$(tr -s ' \t\r\n' ' ' < "$PARTIAL/$bin_name.sha512" | grep -oE '[0-9a-fA-F]{128}' | head -1 | tr 'A-F' 'a-f')"
    got_sha512="$(sha512_of "$PARTIAL/$bin_name")"
    [ "$want_sha512" = "$got_sha512" ] || die "$bin_name SHA-512 does not match $asf_url"

    mv "$PARTIAL/$jar" "$DEST/$jar"
    mv "$PARTIAL/$bin_name" "$DEST/$bin_name"
    log "verified $jar ($(size_of "$DEST/$jar") bytes) and $bin_name ($(size_of "$DEST/$bin_name") bytes)"

    [ -z "$ENTRIES" ] || ENTRIES="$ENTRIES,"
    ENTRIES="$ENTRIES
    {
      \"artifact\": \"org.apache.opennlp:$a:$VERSION\",
      \"url\": \"$url\",
      \"version\": \"$VERSION\",
      \"modelFamily\": \"$model_family\",
      \"trainedWithOpenNlp\": \"$trained_with\",
      \"jar\": \"$jar\",
      \"jarSize\": $(size_of "$DEST/$jar"),
      \"jarSha256\": \"$jar_sha256\",
      \"jarSha1VerifiedAgainst\": \"$url.sha1\",
      \"model\": \"$bin_name\",
      \"modelSize\": $(size_of "$DEST/$bin_name"),
      \"modelSha256\": \"$bin_sha256\",
      \"modelSha256VerifiedAgainst\": \"$pom_url (model.sha256)\",
      \"modelSha512VerifiedAgainst\": \"$asf_url\"
    }"
done

cat > "$DEST/MODELS.json" <<EOF
{
  "schema": "literarynlp.opennlp-models.v1",
  "fetched": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "licence": "Apache-2.0 (models; ud-models-1.3 README at $ASF_PRIMARY/README)",
  "trainingData": "Universal Dependencies English EWT (UD 2.16), CC BY-SA 4.0 (UD_English-EWT LICENSE.txt and README)",
  "models": [$ENTRIES
  ]
}
EOF
log "wrote .work/opennlp-models/MODELS.json"
