#!/usr/bin/env bash
set -uo pipefail
usage() { echo 'Usage: mutate.sh <file> <old-literal> <new-literal> -- <test command...>' >&2; exit 2; }
[[ $# -ge 5 ]] || usage
file=$1 old=$2 new=$3; shift 3
[[ ${1:-} == -- ]] || usage
shift
[[ $# -gt 0 && -f $file ]] || usage
backup=$(mktemp) || exit 2
cp -- "$file" "$backup" || { rm -f "$backup"; exit 2; }
restore() {
  if ! cp -- "$backup" "$file"; then
    printf 'mutate.sh: could not restore %s; backup kept at %s\n' "$file" "$backup" >&2
    return 4
  fi
  rm -f -- "$backup" "${backup}".*
}
trap restore EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
python3 -I - "$file" "$old" "$new" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1]); data=p.read_bytes(); old=sys.argv[2].encode(); new=sys.argv[3].encode(); n=data.count(old)
if n != 1:
 print(f'mutate.sh: expected old literal exactly once, found {n}; aborting', file=sys.stderr); sys.exit(3)
p.write_bytes(data.replace(old,new,1))
PY
rc=$?; (( rc == 0 )) || exit "$rc"
set +e
"$@" >"${backup}.mutated-output" 2>&1; mutated_rc=$?
cat "${backup}.mutated-output"
summary=$(python3 -I - "${backup}.mutated-output" <<'PY'
import re,sys
runs=failures=errors=0
for line in open(sys.argv[1],encoding='utf-8',errors='replace'):
 if not re.search(r'\[(?:INFO|ERROR|WARNING)\]',line): continue
 m=re.search(r'Tests run:\s*(\d+),\s*Failures:\s*(\d+),\s*Errors:\s*(\d+),\s*Skipped:\s*(\d+)',line)
 if m and not re.search(r'Time elapsed:',line):
  r,f,e,_=map(int,m.groups()); runs+=r; failures+=f; errors+=e
compile_failed=any(re.search(r'COMPILATION ERROR|Failed to execute goal .*:kotlin-maven-plugin:[^:]+:(?:compile|test-compile)',line,re.I) for line in open(sys.argv[1],encoding='utf-8',errors='replace'))
print(runs,failures+errors,int(compile_failed))
PY
)
read -r mutated_runs mutated_failed compile_failed <<<"$summary"
threshold=${MUTATION_MAX_FAILURES:-3}
if (( mutated_failed > threshold )); then echo "WARNING: mutation caused $mutated_failed failures (limit $threshold); it may have broken more than the target." >&2; fi
restore || exit 4; trap - EXIT INT TERM
"$@" >"${backup}.restored-output" 2>&1; restored_rc=$?; cat "${backup}.restored-output"
restored_summary=$(python3 -I - "${backup}.restored-output" <<'PY'
import re,sys
runs=failures=errors=0
for line in open(sys.argv[1],encoding='utf-8',errors='replace'):
 m=re.search(r'Tests run:\s*(\d+),\s*Failures:\s*(\d+),\s*Errors:\s*(\d+),\s*Skipped:\s*(\d+)',line)
 if m and not re.search(r'Time elapsed:',line):
  r,f,e,_=map(int,m.groups()); runs+=r; failures+=f; errors+=e
print(runs,failures+errors)
PY
)
read -r restored_runs restored_failed <<<"$restored_summary"
rm -f "${backup}.mutated-output" "${backup}.restored-output"
if (( restored_rc != 0 )); then echo 'BROKEN BASELINE'; exit 1
elif (( restored_runs == 0 )); then echo 'INCONCLUSIVE'; exit 1
elif (( compile_failed )); then echo 'INCONCLUSIVE'; exit 1
elif (( mutated_runs == 0 )); then echo 'INCONCLUSIVE'; exit 1
elif (( mutated_rc == 0 )); then echo 'NOT PROVEN'; exit 1
elif (( mutated_failed == 0 )); then echo 'INCONCLUSIVE'; exit 1
else echo 'PROVEN'; exit 0; fi
