#!/usr/bin/env bash
# Outgoing-content audit (Q16): inspects every blob added or changed by every commit in a range,
# not only the final tree, plus the packaged jars. Prints findings as commit:path:reason, never the
# matched text. Exit 0 when nothing is found, 1 otherwise.
#
#   scripts/privacy-audit.sh [base] [head]      default: v0.1.0 HEAD
#
# Private markers are taken from the environment at run time ($HOME, the login name, the git
# author e-mail), so this script holds no personal values itself.
set -euo pipefail
base="${1:-v0.1.0}"
head="${2:-HEAD}"
root="$(git rev-parse --show-toplevel)"
cd "$root"

markers=()
[ -n "${HOME:-}" ] && markers+=("$HOME")
user="$(id -un 2>/dev/null || true)"
[ -n "$user" ] && [ "${#user}" -ge 4 ] && markers+=("/$user/" "/$user\"")
mail="$(git config user.email 2>/dev/null || true)"
# The public noreply address used in commit metadata is not private; a personal address is.
case "$mail" in *noreply*|"") ;; *) markers+=("$mail") ;; esac

secret_re='(BEGIN [A-Z ]*PRIVATE KEY|AKIA[0-9A-Z]{16}|sk-[A-Za-z0-9_-]{20,}|ghp_[A-Za-z0-9]{30,}|xox[abp]-[A-Za-z0-9-]{10,}|api[_-]?key[[:space:]]*[:=][[:space:]]*["'"'"'][A-Za-z0-9]{16,})'
private_re='(WritingWork|/workfiles/|\.claude/projects|/private/tmp/claude|/var/folders/)'
banned_ext='\.(jfr|hprof|log|onnx|gguf|safetensors|bin|pt|npy|jar|zip|class)$'

found=0
report() { echo "FINDING $1"; found=1; }

commits=$(git rev-list --reverse "$base..$head")
ncommits=0
nblobs=0
for c in $commits; do
    ncommits=$((ncommits + 1))
    msg="$(git log -1 --format=%B "$c")"
    for m in "${markers[@]}"; do
        if grep -qF -- "$m" <<<"$msg"; then report "$c:<message>:private marker"; fi
    done
    while IFS=$'\t' read -r meta path; do
        [ -z "$path" ] && continue
        status="${meta##* }"
        [ "$status" = "D" ] && continue
        blob="$(echo "$meta" | awk '{print $4}')"
        nblobs=$((nblobs + 1))
        if [[ "$path" =~ $banned_ext ]]; then report "$c:$path:binary or generated artifact type"; fi
        size="$(git cat-file -s "$blob")"
        if [ "$size" -gt 2000000 ]; then report "$c:$path:larger than 2 MB ($size bytes)"; fi
        content="$(git cat-file -p "$blob" | LC_ALL=C tr -d '\000')"
        for m in "${markers[@]}"; do
            if grep -qF -- "$m" <<<"$content"; then report "$c:$path:private marker"; fi
        done
        if grep -qE -- "$secret_re" <<<"$content"; then report "$c:$path:credential pattern"; fi
        if grep -qE -- "$private_re" <<<"$content" && [ "$path" != "scripts/privacy-audit.sh" ]; then
            report "$c:$path:private location"
        fi
    done < <(git diff-tree -r --no-commit-id --root -M "$c")
done

njars=0
for jar in literarynlp-*/target/*.jar; do
    [ -f "$jar" ] || continue
    njars=$((njars + 1))
    if unzip -l "$jar" | awk '{print $4}' | grep -qE '\.(jfr|hprof|log|onnx|gguf)$'; then
        report "$jar:contains a banned file type"
    fi
    tmpd="$(mktemp -d)"
    unzip -qq "$jar" -d "$tmpd"
    for m in "${markers[@]}"; do
        if grep -rqF -- "$m" "$tmpd"; then report "$jar:private marker inside"; fi
    done
    rm -rf "$tmpd"
done

echo "audited $ncommits commits, $nblobs added or changed blobs, $njars jars in $base..$head"
if [ "$found" -eq 0 ]; then
    echo "privacy audit: no findings"
fi
exit "$found"
