#!/usr/bin/env bash
# Cuts a release from main: sets the version in plugin.json, commits, tags vX.Y.Z and pushes. The tag does the rest:
# release.yml builds and signs the package, writes the GitHub Release and offers it to PipePipe.
#
#   scripts/release.sh          next version from the commit types (cliff.toml)
#   scripts/release.sh 1.0.0    exact version
#
# Needs uv (git-cliff runs through uvx) and an authenticated gh.
set -euo pipefail

die() { echo "release: $*" >&2; exit 1; }
cliff() { uvx -q git-cliff@2.14.2 "$@"; }

cd "$(git rev-parse --show-toplevel)"
[ "$(git branch --show-current)" = main ] || die "releases are cut from main"
[ -z "$(git status --porcelain)" ] || die "working tree isn't clean"
git fetch -q origin main --tags
sha=$(git rev-parse HEAD)
[ "$sha" = "$(git rev-parse origin/main)" ] || die "main isn't in sync with origin/main, pull or push first"

tag=${1:-$(cliff --bumped-version)}
tag=v${tag#v}
git rev-parse -q --verify "refs/tags/$tag" > /dev/null && die "$tag already exists"

# a commit that only touched docs or pictures has no run of its own: start one with `gh workflow run ci.yml`
ci=$(gh run list --workflow ci.yml --commit "$sha" --json conclusion -q '.[0].conclusion')
[ "$ci" = success ] || die "CI on ${sha:0:7} is '${ci:-missing}', not success"

echo "Releasing $tag"
echo
cliff --tag "$tag" --unreleased
echo
read -rp "Push $tag? [y/N] " answer
[ "$answer" = y ] || die "aborted, nothing changed"

manifest=src/main/resources/plugin.json
code=$(sed -n 's/.*"versionCode": \([0-9]*\).*/\1/p' $manifest)
published=$(sed -n 's/.*"versionCode": \([0-9]*\).*/\1/p' packages/index.json)
[ "$code" -gt "$published" ] || code=$((published + 1))
sed -i -e "s/\"versionCode\": [0-9]*/\"versionCode\": $code/" -e "s/\"versionName\": \"[^\"]*\"/\"versionName\": \"${tag#v}\"/" $manifest
scripts/check-release.sh "$tag" --local || die "the release check failed, nothing pushed (git checkout $manifest to undo)"
git diff --quiet || git commit -q -m "release: ${tag#v}" $manifest
git tag -a "$tag" -m "$tag"
# atomic, so a rejected push doesn't leave a tag on GitHub for a commit that never landed
git push -q --atomic origin main "$tag"
echo "Pushed $tag"
