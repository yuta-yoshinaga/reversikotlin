#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
version=2.8.1
cyclonedx_version=2.9.3
sha256=57f5f728d1d2e5fe74c38e9e900d3ce707316b206360cfc3a798eb997d183b1f
url="https://github.com/google/osv-scanner/releases/download/v${version}/osv-scanner_linux_amd64"
cache_root=${XDG_CACHE_HOME:-${HOME:?HOME or XDG_CACHE_HOME is required}/.cache}
cache_dir="$cache_root/reversikotlin"
mkdir -p "$cache_dir"
cache="$cache_dir/osv-scanner-$version"
if [[ ! -f $cache ]] || ! printf '%s  %s\n' "$sha256" "$cache" | sha256sum -c --status; then
  tmp="$cache.part"
  curl -fSL -C - --retry 5 --retry-all-errors --retry-delay 2 --max-time 600 "$url" -o "$tmp"
  if ! printf '%s  %s\n' "$sha256" "$tmp" | sha256sum -c --status; then
    rm -f "$tmp"
    echo 'audit: downloaded file SHA-256 mismatch; removed partial download' >&2
    exit 1
  fi
  chmod 0755 "$tmp"; mv -f "$tmp" "$cache"
fi
mvn -B -ntp org.cyclonedx:cyclonedx-maven-plugin:$cyclonedx_version:makeBom \
  -DoutputFormat=json -DoutputName=bom.cdx -DincludeCompileScope=true \
  -DincludeRuntimeScope=true -DincludeTestScope=true
bom=target/bom.cdx.json
[[ -f $bom ]] || { echo "audit: expected BOM at $bom" >&2; exit 1; }
python3 - "$bom" <<'PY'
import json, sys
with open(sys.argv[1], encoding='utf-8') as f:
    bom=json.load(f)
components=bom.get('components', [])
refs={(c.get('group',''), c.get('name','')) for c in components}
required={('io.netty','netty-codec-http'), ('io.ktor','ktor-server-core-jvm')}
missing=required-refs
if missing:
    print('audit: BOM is missing required components: '+', '.join(f'{g}:{a}' for g,a in sorted(missing)), file=sys.stderr)
    sys.exit(1)
if len(components) < 40:
    print(f'audit: BOM has only {len(components)} components; expected at least 40', file=sys.stderr)
    sys.exit(1)
print(f'audit: checking {len(components)} BOM components')
PY
"$cache" scan source -L "$bom"
