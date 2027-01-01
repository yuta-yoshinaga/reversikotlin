#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/bin" "$TMP/cache"
cat > "$TMP/bin/curl" <<'CURL'
#!/usr/bin/env bash
[[ ${1:-} == -fSL ]]
output=''; resumed=false
while (($#)); do
  case $1 in
    -C) [[ $2 == - ]] && resumed=true; shift 2 ;;
    -o) output=$2; shift 2 ;;
    *) shift ;;
  esac
done
[[ $resumed == true && -n $output ]]
cp "$KTLINT_FIXTURE" "$output"
printf 'downloaded\n' >> "$KTLINT_LOG"
CURL
cat > "$TMP/bin/java" <<'JAVA'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$KTLINT_LOG"
JAVA
chmod +x "$TMP/bin/curl" "$TMP/bin/java"
export PATH="$TMP/bin:$PATH" XDG_CACHE_HOME="$TMP/cache" KTLINT_FIXTURE="$ROOT/.tools/ktlint.jar" KTLINT_LOG="$TMP/log"
check() { local name=$1; shift; if "$@" >"$TMP/out" 2>&1; then echo "ok - $name"; else echo "FAIL - $name"; cat "$TMP/out"; exit 1; fi; }
check 'downloads the pinned jar and checks Kotlin' bash "$ROOT/scripts/ktlint.sh"
[[ $(grep -c '^downloaded$' "$TMP/log") == 1 ]]
grep -Fq -- '-jar ' "$TMP/log"
grep -Fq -- '--editorconfig .editorconfig src/**/*.kt' "$TMP/log"
check 'format selects ktlint format mode' bash "$ROOT/scripts/ktlint.sh" format
grep -Fq -- '-F --editorconfig .editorconfig src/**/*.kt' "$TMP/log"
printf bad > "$TMP/cache/reversikotlin/ktlint-1.8.0.jar"
check 'replaces a cache file with a bad digest' bash "$ROOT/scripts/ktlint.sh"
[[ $(grep -c '^downloaded$' "$TMP/log") == 2 ]]
if bash "$ROOT/scripts/ktlint.sh" unsupported >"$TMP/out" 2>&1; then echo 'FAIL - rejects unknown arguments'; exit 1; else echo 'ok - rejects unknown arguments'; fi
echo 'ktlint wrapper tests passed'
