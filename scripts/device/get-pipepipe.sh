#!/usr/bin/env bash
# Downloads PipePipe for the emulator and checks it.
#
#     scripts/device/get-pipepipe.sh <file.apk> [<version>|latest]
#
# Without a version: the one the plugin is made for. Its checksum is kept here, the one of other
# versions comes from GitHub.
set -euo pipefail

supported=5.7.1
sha256=a941b8d249344c6a8c2bec6aac07985505b559571312b615f8e670bba112c0c2
file=$1
version=${2:-$supported}
repo=InfinityLoop1308/PipePipe

if [ "$version" = latest ]; then
  version=$(gh api "repos/$repo/releases/latest" -q .tag_name)
  version=${version#v}
fi
name=PipePipe_$version-x86_64-release.apk
if [ "$version" != "$supported" ]; then
  sha256=$(gh api "repos/$repo/releases/tags/v$version" -q ".assets[] | select(.name == \"$name\") | .digest")
  sha256=${sha256#sha256:}
fi
curl -sSfL --retry 3 -o "$file" "https://github.com/$repo/releases/download/v$version/$name"
echo "$sha256  $file" | sha256sum -c
echo "PipePipe $version, made for $supported"
