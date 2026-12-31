#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
if [[ -f .tools/env.sh ]]; then
    . .tools/env.sh
fi
if [[ "${1:-}" == quick ]]; then
    mvn test-compile
else
    mvn verify
fi
