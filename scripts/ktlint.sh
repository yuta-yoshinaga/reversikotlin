#!/usr/bin/env bash
set -euo pipefail

version=1.8.0
sha256=369ad2b789f95a011f807e1fcb690ccef80bd7cd014fd139e73ae82dcc0baeab
cache_root=${XDG_CACHE_HOME:-${HOME:?HOME or XDG_CACHE_HOME is required}/.cache}
cache_dir="$cache_root/reversikotlin"
jar="$cache_dir/ktlint-$version.jar"
url="https://repo.maven.apache.org/maven2/com/pinterest/ktlint/ktlint-cli/$version/ktlint-cli-$version-all.jar"

mkdir -p "$cache_dir"
if [[ ! -f $jar ]] || ! printf '%s  %s\n' "$sha256" "$jar" | sha256sum -c --status; then
  tmp="$jar.part"
  curl -fSL -C - --retry 5 --retry-all-errors --retry-delay 2 --max-time 600 "$url" -o "$tmp"
  if ! printf '%s  %s\n' "$sha256" "$tmp" | sha256sum -c --status; then
    rm -f "$tmp"
    echo 'ktlint: downloaded file SHA-256 mismatch; removed partial download' >&2
    exit 1
  fi
  chmod 0644 "$tmp"
  mv -f "$tmp" "$jar"
fi

case "${1:-}" in
  '') java -jar "$jar" --editorconfig .editorconfig 'src/**/*.kt' ;;
  format) java -jar "$jar" -F --editorconfig .editorconfig 'src/**/*.kt' ;;
  *) echo 'usage: ktlint.sh [format]' >&2; exit 2 ;;
esac
