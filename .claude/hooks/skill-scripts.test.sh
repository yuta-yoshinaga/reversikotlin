#!/usr/bin/env bash
# Tests of the skill scripts and of scripts/verify-deploy.sh, with stand-ins for Maven, gh and curl.
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
PASS=0; FAIL=0
ok() { echo "ok - $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL - $1"; cat "$TMP/out"; FAIL=$((FAIL+1)); }
check() { # name, exit code, command
  local label=$1 expected=$2 rc=0; shift 2
  "$@" >"$TMP/out" 2>&1 || rc=$?
  if [[ $rc == "$expected" ]]; then ok "$label"; else bad "$label: expected exit $expected, got $rc"; fi
}
last() { if [[ $(tail -n 1 "$TMP/out") == "$1" ]]; then ok "verdict $1"; else bad "expected the last line $1"; fi; }
says() { if grep -Fq -- "$1" "$TMP/out"; then ok "says $1"; else bad "expected '$1' in the output"; fi; }

# mutate.sh: the stand-in prints what `mvn test` prints, once for each test binary.
mutate=$ROOT/.claude/skills/mutation-proof/scripts/mutate.sh
sample=$TMP/crlf.kt
printf 'OLD\r\nKEEP\r\n' > "$sample"
cat > "$TMP/mvn-test" <<'CASE'
#!/usr/bin/env bash
passed() { echo "[INFO] Tests run: $1, Failures: 0, Errors: 0, Skipped: 0"; }
failed() {
  echo "[ERROR] Tests run: $(( $1 + $2 )), Failures: $2, Errors: 0, Skipped: 0, Time elapsed: 0.021 s <<< FAILURE!"
  echo "[ERROR] Tests run: $(( $1 + $2 )), Failures: $2, Errors: 0, Skipped: 0"
}
if grep -q NEW "$1"; then
  case $2 in
    # A binary without tests after the failure must not hide it.
    proven) passed 3; failed 2 1; passed 0; exit 101 ;;
    many) failed 0 9; exit 101 ;;
    passing) passed 3; exit 0 ;;
    compile) echo '[ERROR] COMPILATION ERROR'; echo '[ERROR] Failed to execute goal kotlin-maven-plugin:test-compile'; exit 1 ;;
    zero) passed 0; passed 0; exit 101 ;;
    # Every test passed, but the command failed for another reason.
    other) passed 3; exit 1 ;;
    filtered) passed 0; exit 0 ;;
    broken) failed 2 1; exit 101 ;;
  esac
fi
[[ $2 == broken ]] && { failed 2 1; exit 101; }
[[ $2 == filtered ]] && { passed 0; exit 0; }
passed 3
CASE
chmod +x "$TMP/mvn-test"
mutation() { check "mutation $1" "$2" bash "$mutate" "$sample" OLD NEW -- "$TMP/mvn-test" "$sample" "$1"; last "$3"; }
mutation proven 0 PROVEN
mutation many 0 PROVEN; says 'WARNING'
mutation passing 1 'NOT PROVEN'
mutation compile 1 INCONCLUSIVE
mutation zero 1 INCONCLUSIVE
mutation other 1 INCONCLUSIVE
mutation filtered 1 INCONCLUSIVE
mutation broken 1 'BROKEN BASELINE'
if [[ $(od -An -c "$sample" | tr -d ' \n') == 'OLD\r\nKEEP\r\n' ]]; then ok 'bytes restored'; else bad 'bytes not restored'; fi
printf 'OLD OLD\r\n' > "$TMP/twice.kt"
check 'mutation refuses a literal that occurs twice' 3 bash "$mutate" "$TMP/twice.kt" OLD NEW -- true
check 'mutation refuses a literal that does not occur' 3 bash "$mutate" "$TMP/twice.kt" ABSENT NEW -- true
check 'mutation needs a command' 2 bash "$mutate" "$TMP/twice.kt" OLD NEW --
mkdir "$TMP/parent"; printf 'OLD\n' > "$TMP/parent/item.kt"
check 'mutation exits 4 when it cannot restore' 4 bash "$mutate" "$TMP/parent/item.kt" OLD NEW -- bash -c 'rm -rf "$1"; printf blocked > "$1"' _ "$TMP/parent"
backup=$(sed -n 's/.*backup kept at //p' "$TMP/out" | head -n 1)
if [[ -f $backup && $(cat "$backup") == OLD ]]; then ok 'the backup is kept'; rm -f "$backup"; else bad 'the backup is missing'; fi

# merge-gate.sh: every required check must have passed on the expected commit.
mkdir "$TMP/ghbin"
cat > "$TMP/ghbin/gh" <<'GH'
#!/usr/bin/env bash
case "$1 $2" in
  'pr view') [[ $* == *headRefOid* ]] && echo "${GH_HEAD:-abc123}" || echo 0 ;;
  'pr checks') [[ ${GH_FAIL:-} != checks ]] || exit 1; echo "$GH_CHECKS" ;;
  api*) [[ ${GH_FAIL:-} != inline ]] || exit 1 ;;
esac
GH
chmod +x "$TMP/ghbin/gh"
gate=$ROOT/.claude/skills/land-pr/scripts/merge-gate.sh
required=('Hook Tests' 'Kotlin Tests' 'Docker Image' 'Shared Page' 'Browser Tests')
checks() { # name of one check, its bucket (or `absent`), an extra check, its bucket
  local name bucket
  { for name in "${required[@]}"; do
      bucket=pass; [[ $name != "${1:-}" ]] || bucket=$2
      [[ $bucket == absent ]] || jq -nc --arg n "$name" --arg b "$bucket" '{name:$n,bucket:$b}'
    done
    [[ -z ${3:-} ]] || jq -nc --arg n "$3" --arg b "$4" '{name:$n,bucket:$b}'
  } | jq -sc .
}
merge() { # name, exit code, checks, more environment
  local label=$1 expected=$2 json=$3; shift 3
  check "merge gate $label" "$expected" env PATH="$TMP/ghbin:$PATH" GH_CHECKS="$json" "$@" bash "$gate" 1 abc123
  if [[ $expected == 0 ]]; then says 'VERDICT: gate passed'; else says 'VERDICT: BLOCKED'; fi
}
merge 'passes' 0 "$(checks)"
for name in "${required[@]}"; do
  merge "blocks without $name" 1 "$(checks "$name" absent)"
  merge "blocks when $name is skipped" 1 "$(checks "$name" skipping)"
done
merge 'blocks a failed check' 1 "$(checks 'Kotlin Tests' fail)"
merge 'blocks a pending check' 1 "$(checks 'Kotlin Tests' pending)"
merge 'blocks another failed check' 1 "$(checks '' '' CodeQL fail)"
merge 'blocks another pending check' 1 "$(checks '' '' CodeQL pending)"
merge 'allows a waiting Renovate update' 0 "$(checks '' '' renovate/stability-days pending)"
merge 'blocks a failed Renovate check' 1 "$(checks '' '' renovate/stability-days fail)"
merge 'blocks another commit' 1 "$(checks)" GH_HEAD=def456
merge 'blocks when the checks cannot be read' 1 "$(checks)" GH_FAIL=checks
merge 'blocks when the comments cannot be read' 1 "$(checks)" GH_FAIL=inline

# verify-deploy.sh with a fake site, and commits that change the site or only a document.
site=$TMP/site
git init -q "$site"
commit_site() {
  mkdir -p "$site/$(dirname "$1")"
  echo "$2" > "$site/$1"
  git -C "$site" add -- "$1"
  git -C "$site" -c user.name=t -c user.email=t@example.invalid commit -qm "$1"
  git -C "$site" rev-parse HEAD
}
mkdir "$TMP/sitebin"
printf '#!/usr/bin/env bash\n[[ $RUNS != down ]] || exit 7\necho "$RUNS"\n' > "$TMP/sitebin/curl"
chmod +x "$TMP/sitebin/curl"
verify() { # name, exit code, running commit, wanted commit, expected output
  check "verify-deploy $1" "$2" env -C "$site" PATH="$TMP/sitebin:$PATH" RUNS="$3" bash "$ROOT/scripts/verify-deploy.sh" https://site.invalid "$4" 0
  says "$5"
}
old=$(commit_site README.md one)
docs=$(commit_site README.md two)
verify 'accepts the commit itself' 0 "$docs" "$docs" "runs $docs"
verify 'accepts an older commit with the same site' 0 "$old" "$docs" 'no deploy was needed'
# Every path of the build filter of Render that CLAUDE.md lists changes the site.
filter=$(sed -n 's/.*Build Filter is `\([^`]*\)`.*/\1/p' "$ROOT/CLAUDE.md" | tr ',' '\n' | sed 's/^ *//; s|/\*\*$|/file|')
[[ $(wc -l <<<"$filter") -ge 5 ]] || bad 'the build filter is not in CLAUDE.md'
while IFS= read -r path; do
  before=$(git -C "$site" rev-parse HEAD)
  after=$(commit_site "$path" changed)
  verify "refuses the site before a change of $path" 1 "$before" "$after" "want $after"
done <<<"$filter"
new=$(git -C "$site" rev-parse HEAD)
check 'verify-deploy compares the whole site from a subdirectory' 1 env -C "$site/public" PATH="$TMP/sitebin:$PATH" RUNS="$old" bash "$ROOT/scripts/verify-deploy.sh" https://site.invalid "$new" 0
verify 'refuses a build without a commit' 1 unknown "$new" "runs 'unknown'"
verify 'refuses a site that does not answer' 1 down "$new" "runs 'no answer'"
verify 'refuses a commit it cannot find' 1 2222222222222222222222222222222222222222 "$new" "want $new"
verify 'refuses a short commit' 2 "$new" "${new:0:7}" 'not a full commit SHA'

# Render's build filter, CLAUDE.md, and verify-deploy must list the same site inputs.
python3 - "$ROOT" <<'PYTEST'
from pathlib import Path
import json, re, shlex, sys
root=Path(sys.argv[1])
claude=re.search(r'Build Filter is `([^`]+)`', (root/'CLAUDE.md').read_text()).group(1).split(', ')
verify=re.search(r'site_files=\(([^)]*)\)', (root/'scripts/verify-deploy.sh').read_text()).group(1)
verify=shlex.split(verify)
render=re.findall(r'^        - (.+)$', (root/'render.yaml').read_text(), re.M)
assert claude == verify == render, (claude, verify, render)
assert not re.search(r'^\s+previews:\s*off\s*$', (root/'render.yaml').read_text(), re.M)
api=(root/'scripts/api-docs.sh').read_text()
pom=(root/'pom.xml').read_text()
assert '-Ddokka.reportUndocumented=true' in api and '-Ddokka.includeNonPublic=false' in api
assert '-Ddokka.reportUndocumented=false' in api and all(f'<visibility>{v}</visibility>' in api for v in ('PUBLIC', 'PROTECTED', 'INTERNAL', 'PRIVATE'))
assert '-Ddokka.includeNonPublic=false' in api
renovate_text=(root/'renovate.json').read_text()
renovate=json.loads(renovate_text)
for field in ('github>yuta-yoshinaga/repo-standards', 'docker:pinDigests', ':semanticCommitTypeAll(chore)', 'baseBranchPatterns', 'develop', 'automerge', 'release actions', 'allowedVersions', '<2.5.0', 'matchPackageNames'):
    assert field in renovate_text, field
assert renovate['extends'] == ['github>yuta-yoshinaga/repo-standards', 'docker:pinDigests', ':semanticCommitTypeAll(chore)']
for field in ('config:recommended', 'helpers:pinGitHubActionDigests', 'timezone', 'schedule', 'minimumReleaseAge', 'internalChecksFilter', 'vulnerabilityAlerts'):
    assert field not in renovate_text, field
assert renovate_text.index('release actions') < renovate_text.index('allowedVersions')
pattern = renovate['packageRules'][-1]['matchPackageNames'][0]
assert pattern.startswith('/') and pattern.endswith('/'), pattern
compiled = re.compile(pattern[1:-1])
assert compiled.search('org.jetbrains.kotlin:kotlin-stdlib')
assert not compiled.search('org.jetbrains.kotlinx:kotlinx-serialization-json')
assert 'org.jetbrains.kotlinx' not in renovate_text
assert '<failOnWarning>true</failOnWarning>' in pom
audit=(root/'scripts/audit.sh').read_text()
for field in ('org.cyclonedx:cyclonedx-maven-plugin:$cyclonedx_version:makeBom', '-DincludeCompileScope=true', '-DincludeRuntimeScope=true', '-DincludeTestScope=true', 'scan source -L', 'netty-codec-http', 'ktor-server-core-jvm', 'len(components) < 40', 'checking {len(components)} BOM components'):
    assert field in audit, field
PYTEST
if [[ $? == 0 ]]; then ok 'Render, verify-deploy, and CLAUDE build filters match'; else bad 'Render build filter differs'; fi

echo "$PASS passed, $FAIL failed"
[[ $FAIL == 0 ]]
