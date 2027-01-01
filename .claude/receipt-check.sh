#!/usr/bin/env bash
# Checks a finished change; `quick` compiles production and test sources without running the tests.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
if [[ -f .tools/env.sh ]]; then
    . .tools/env.sh
fi
if [[ "${1:-}" == quick ]]; then
    mvn test-compile
else
    scripts/ktlint.sh
    mvn verify
fi
