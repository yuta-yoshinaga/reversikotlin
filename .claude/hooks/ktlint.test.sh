#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/bin" "$TMP/cache" "$TMP/work"
printf 'fake ktlint jar\n' > "$TMP/fake-ktlint.jar"
expected_sha=$(sha256sum "$TMP/fake-ktlint.jar" | awk '{print $1}')
awk -v sha="$expected_sha" 'BEGIN { n=0 } /^sha256=/ { sub(/=.*/, "=" sha); n++ } { print } END { print n > "/dev/stderr" }' "$ROOT/scripts/ktlint.sh" 2>"$TMP/replacements" >"$TMP/work/ktlint.sh"
[[ $(cat "$TMP/replacements") == 1 ]]
chmod +x "$TMP/work/ktlint.sh"
cat > "$TMP/bin/curl" <<'CURL'
#!/usr/bin/env bash
set -euo pipefail
[[ ${1:-} == -fSL ]]
url=''; output=''; resumed=false
while (($#)); do
  case $1 in
    -C) [[ $2 == - ]] && resumed=true; shift 2 ;;
    -o) output=$2; shift 2 ;;
    http*) url=$1; shift ;;
    *) shift ;;
  esac
done
[[ $resumed == true && -n $output && $url == "$KTLINT_URL" ]]
if [[ ${KTLINT_BAD:-0} == 1 ]]; then printf 'wrong jar\n' > "$output"; else cp "$KTLINT_FIXTURE" "$output"; fi
printf '%s\n' "$url" >> "$KTLINT_DOWNLOAD_LOG"
CURL
cat > "$TMP/bin/java" <<'JAVA'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$KTLINT_JAVA_LOG"
JAVA
chmod +x "$TMP/bin/curl" "$TMP/bin/java"
export PATH="$TMP/bin:$PATH" XDG_CACHE_HOME="$TMP/cache" KTLINT_FIXTURE="$TMP/fake-ktlint.jar"
export KTLINT_DOWNLOAD_LOG="$TMP/downloads" KTLINT_JAVA_LOG="$TMP/java.log"
version=$(sed -n 's/^version=//p' "$ROOT/scripts/ktlint.sh")
export KTLINT_URL="https://repo.maven.apache.org/maven2/com/pinterest/ktlint/ktlint-cli/$version/ktlint-cli-$version-all.jar"
check() { local name=$1; shift; if "$@" >"$TMP/out" 2>&1; then echo "ok - $name"; else echo "FAIL - $name"; cat "$TMP/out"; exit 1; fi; }
check 'downloads the pinned URL and passes jar and Kotlin target to java' bash "$TMP/work/ktlint.sh"
[[ $(wc -l < "$KTLINT_DOWNLOAD_LOG") == 1 ]]
grep -Fxq -- "-jar $XDG_CACHE_HOME/reversikotlin/ktlint-$version.jar --editorconfig .editorconfig src/**/*.kt" "$KTLINT_JAVA_LOG"
check 'uses cached jar on second run' bash "$TMP/work/ktlint.sh"
[[ $(wc -l < "$KTLINT_DOWNLOAD_LOG") == 1 ]]
check 'format selects ktlint format mode' bash "$TMP/work/ktlint.sh" format
grep -Fxq -- "-jar $XDG_CACHE_HOME/reversikotlin/ktlint-$version.jar -F --editorconfig .editorconfig src/**/*.kt" "$KTLINT_JAVA_LOG"
rm -f "$XDG_CACHE_HOME/reversikotlin/ktlint-$version.jar"
export KTLINT_BAD=1
if bash "$TMP/work/ktlint.sh" >"$TMP/out" 2>&1; then echo 'FAIL - rejects a mismatched jar'; exit 1; else rc=$?; [[ $rc == 1 ]] || { echo "FAIL - digest mismatch exit $rc"; cat "$TMP/out"; exit 1; }; echo 'ok - rejects a mismatched jar'; fi
[[ $(wc -l < "$KTLINT_DOWNLOAD_LOG") == 2 ]]
[[ ! -e "$XDG_CACHE_HOME/reversikotlin/ktlint-$version.jar" ]]
[[ ! -e "$XDG_CACHE_HOME/reversikotlin/ktlint-$version.jar.part" ]]
grep -Fq 'SHA-256 mismatch' "$TMP/out"
[[ $(wc -l < "$KTLINT_JAVA_LOG") == 3 ]]
unset KTLINT_BAD
check 'recovers with a correct jar after digest mismatch' bash "$TMP/work/ktlint.sh"
[[ $(wc -l < "$KTLINT_DOWNLOAD_LOG") == 3 ]]
[[ $(wc -l < "$KTLINT_JAVA_LOG") == 4 ]]
if bash "$TMP/work/ktlint.sh" unsupported >"$TMP/out" 2>&1; then echo 'FAIL - rejects unknown arguments'; exit 1; else rc=$?; [[ $rc == 2 ]] || { echo "FAIL - unknown argument exit $rc"; exit 1; }; echo 'ok - rejects unknown arguments'; fi
[[ $(wc -l < "$KTLINT_DOWNLOAD_LOG") == 3 ]]
[[ $(wc -l < "$KTLINT_JAVA_LOG") == 4 ]]
echo 'ktlint wrapper tests passed'
