#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/bin" "$TMP/cache" "$TMP/work/scripts"
cat > "$TMP/scanner" <<'SCANNER'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$AUDIT_OSV_LOG"
SCANNER
chmod +x "$TMP/scanner"
expected_sha=$(sha256sum "$TMP/scanner" | awk '{print $1}')
awk -v sha="$expected_sha" 'BEGIN { n=0 } /^sha256=/ { sub(/=.*/, "=" sha); n++ } { print } END { print n > "/dev/stderr" }' "$ROOT/scripts/audit.sh" 2>"$TMP/replacements" >"$TMP/work/scripts/audit.sh"
[[ $(cat "$TMP/replacements") == 1 ]]
chmod +x "$TMP/work/scripts/audit.sh"
cat > "$TMP/bin/curl" <<'CURL'
#!/usr/bin/env bash
set -euo pipefail
url=''; output=''; resumed=false
while (($#)); do
  case $1 in
    -C) [[ $2 == - ]] && resumed=true; shift 2 ;;
    -o) output=$2; shift 2 ;;
    http*) url=$1; shift ;;
    *) shift ;;
  esac
done
[[ $resumed == true && -n $output && $url == "$AUDIT_URL" ]]
printf '%s\n' "$url" >> "$AUDIT_DOWNLOAD_LOG"
if [[ ${AUDIT_CURL_FAIL:-0} == 1 ]]; then printf 'partial scanner\n' > "$output"; exit 22; fi
if [[ ${AUDIT_BAD:-0} == 1 ]]; then printf 'wrong scanner\n' > "$output"; else cp "$AUDIT_FIXTURE" "$output"; fi
CURL
cat > "$TMP/bin/mvn" <<'MVN'
#!/usr/bin/env bash
set -euo pipefail
printf 'called\n' >> "$AUDIT_MVN_LOG"
mkdir -p target
case ${AUDIT_BOM_MODE:-valid} in
  valid) python3 - target/bom.cdx.json <<'PY'
import json, sys
components=[{'group':'io.netty','name':'netty-codec-http'},{'group':'io.ktor','name':'ktor-server-core-jvm'}]
components.extend({'group':'fixture','name':str(i)} for i in range(40))
json.dump({'components':components}, open(sys.argv[1], 'w'))
PY
    ;;
  few) python3 - target/bom.cdx.json <<'PY'
import json, sys
json.dump({'components':[{'group':'io.netty','name':'netty-codec-http'},{'group':'io.ktor','name':'ktor-server-core-jvm'}]}, open(sys.argv[1], 'w'))
PY
    ;;
  missing) python3 - target/bom.cdx.json <<'PY'
import json, sys
components=[{'group':'io.netty','name':'netty-codec-http'}]
components.extend({'group':'fixture','name':str(i)} for i in range(40))
json.dump({'components':components}, open(sys.argv[1], 'w'))
PY
    ;;
esac
MVN
cat > "$TMP/bin/osv-scanner" <<'OSV'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$AUDIT_OSV_LOG"
OSV
chmod +x "$TMP/bin/curl" "$TMP/bin/mvn" "$TMP/bin/osv-scanner"
export PATH="$TMP/bin:/usr/bin:/bin" XDG_CACHE_HOME="$TMP/cache" AUDIT_FIXTURE="$TMP/scanner"
export AUDIT_DOWNLOAD_LOG="$TMP/downloads" AUDIT_MVN_LOG="$TMP/mvn.log" AUDIT_OSV_LOG="$TMP/osv.log"
version=$(sed -n 's/^version=//p' "$ROOT/scripts/audit.sh")
export AUDIT_URL="https://github.com/google/osv-scanner/releases/download/v$version/osv-scanner_linux_amd64"
run_fails() {
  local name=$1; shift
  if env "$@" bash "$TMP/work/scripts/audit.sh" >"$TMP/out" 2>&1; then echo "FAIL - $name unexpectedly succeeded"; exit 1; fi
  echo "ok - $name"
}
check() { local name=$1; shift; if "$@" >"$TMP/out" 2>&1; then echo "ok - $name"; else echo "FAIL - $name"; cat "$TMP/out"; exit 1; fi; }
check 'audit runs with fake curl, Maven and scanner' bash "$TMP/work/scripts/audit.sh"
[[ $(wc -l < "$AUDIT_OSV_LOG") == 1 ]]
rm -f "$XDG_CACHE_HOME/reversikotlin/osv-scanner-$version"
export AUDIT_BAD=1
run_fails 'rejects scanner SHA-256 mismatch' AUDIT_BAD=1
[[ ! -e "$XDG_CACHE_HOME/reversikotlin/osv-scanner-$version.part" ]]
grep -Fq 'SHA-256 mismatch' "$TMP/out"
[[ $(wc -l < "$AUDIT_OSV_LOG") == 1 ]]
unset AUDIT_BAD
check 'recovers with correct scanner after digest mismatch' bash "$TMP/work/scripts/audit.sh"
[[ $(wc -l < "$AUDIT_OSV_LOG") == 2 ]]
rm -f "$XDG_CACHE_HOME/reversikotlin/osv-scanner-$version"
run_fails 'keeps partial scanner after interrupted curl' AUDIT_CURL_FAIL=1
[[ -f "$XDG_CACHE_HOME/reversikotlin/osv-scanner-$version.part" ]]
run_fails 'rejects BOM with too few components' AUDIT_BOM_MODE=few
[[ $(wc -l < "$AUDIT_OSV_LOG") == 2 ]]
run_fails 'rejects BOM missing a required component' AUDIT_BOM_MODE=missing
[[ $(wc -l < "$AUDIT_OSV_LOG") == 2 ]]
[[ $(wc -l < "$AUDIT_MVN_LOG") == 4 ]]
echo 'audit wrapper tests passed'
