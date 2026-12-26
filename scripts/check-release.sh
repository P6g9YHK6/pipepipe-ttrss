#!/usr/bin/env bash
# Checks that the versions agree. CI runs it on every change, release.yml and release.sh with a tag.
#     scripts/check-release.sh [<tag> [--local]]
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
tag=${1:-}
fail=0
check() { if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1"; echo "     expected: $2"; echo "     got:      $3"; fail=$((fail + 1)); fi; }
field() { python3 -c 'import json, sys; d = json.load(open(sys.argv[1])); print(d.get("plugins", [d])[0][sys.argv[2]])' "$1" "$2"; }

manifest=src/main/resources/plugin.json
name=$(field $manifest versionName)
code=$(field $manifest versionCode)
published=$(field packages/index.json versionCode)
supported=$(sed -n 's/^supported=//p' scripts/device/get-pipepipe.sh)
package=packages/$(field packages/index.json package)

check 'the version is X.Y.Z' yes "$([[ "$name" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] && echo yes || echo no)"
check "the version code did not go down from $published" yes "$([ "$code" -ge "$published" ] && echo yes || echo no)"
check 'the published package has the checksum PipePipe is told' "$(field packages/index.json sha256)" "$(sha256sum "$package" | cut -d' ' -f1)"
check 'it is the only one there' 1 "$(find packages -name '*.ppp' | wc -l | tr -d ' ')"
check 'build.gradle names the PipePipe the tests use' 1 "$(grep -c "PipePipe $supported" build.gradle)"
check 'the README too' 1 "$(grep -c "PipePipe-${supported%.*}%2B" README.md)"

if [ -n "$tag" ]; then
  check 'the tag is the version' "v$name" "$tag"
  check "the version code went up from $published" yes "$([ "$code" -gt "$published" ] && echo yes || echo no)"
  previous=$(git tag -l 'v*' | grep -vx "$tag" | sort -V | tail -n1)
  check "the tag went up from ${previous:-nothing}" "$tag" "$(printf '%s\n' "$previous" "$tag" | sort -V | tail -n1)"
  if [ "${2:-}" != --local ]; then
    check 'the tag is on main' yes "$(git merge-base --is-ancestor "$tag^{commit}" origin/main && echo yes || echo no)"
  fi
fi

[ "$fail" = 0 ] && echo "all passed" || echo "$fail failed"
exit $((fail > 0))
