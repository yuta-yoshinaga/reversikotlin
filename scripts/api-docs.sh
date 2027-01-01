#!/usr/bin/env bash
# Build the Kotlin API documentation in _site/. Public undocumented declarations and Dokka warnings fail the build.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
rm -rf _site
# First build checks public KDoc; the second renders all four visibility levels without gating on undocumented declarations.
mvn -B -ntp dokka:dokka -Ddokka.documentedVisibility=PUBLIC -Ddokka.reportUndocumented=true -Ddokka.includeNonPublic=false
tmp_pom=$(mktemp "$PWD/.api-docs.XXXXXX.xml")
trap 'rm -f "$tmp_pom"' EXIT
python3 - "$PWD/pom.xml" "$tmp_pom" <<'PYCONFIG'
from pathlib import Path
import sys
pom=Path(sys.argv[1]).read_text()
old='<documentedVisibilities><visibility>${dokka.documentedVisibility}</visibility></documentedVisibilities>'
new='<documentedVisibilities><visibility>PUBLIC</visibility><visibility>PROTECTED</visibility><visibility>INTERNAL</visibility><visibility>PRIVATE</visibility></documentedVisibilities>'
if old not in pom:
    raise SystemExit('api-docs: could not prepare all-visibility Dokka configuration')
Path(sys.argv[2]).write_text(pom.replace(old, new, 1))
PYCONFIG
mvn -B -ntp -f "$tmp_pom" dokka:dokka -Ddokka.reportUndocumented=false -Ddokka.includeNonPublic=true
rm -f "$tmp_pom"
trap - EXIT
if ! find _site -type f | grep -E -- "-in-flight-requests" >/dev/null; then echo "api-docs: generated site is missing InFlightRequests" >&2; exit 1; fi
if ! find _site -type f | grep -E -- "-game-cookie" >/dev/null; then echo "api-docs: generated site is missing GameCookie" >&2; exit 1; fi
