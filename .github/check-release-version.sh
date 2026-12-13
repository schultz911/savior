#!/usr/bin/env bash
set -euo pipefail
tag=${1:?Supply the release tag}
metadata=app/build/outputs/apk/release/output-metadata.json
name=$(jq -er '.elements | select(length == 1) | .[0].versionName' "$metadata")
code=$(jq -er '.elements[0].versionCode' "$metadata")
[[ "$tag" == "v$name" && "$code" =~ ^[0-9]+$ ]] || {
  echo "Tag $tag does not match APK version $name ($code)" >&2
  exit 1
}
previous=$(git tag --sort=-v:refname --list 'v[0-9]*' | awk -v current="$tag" '$0 != current && !found {print; found=1}')
if [[ -n "$previous" ]]; then
  prior=$(git show "refs/tags/$previous:app/build.gradle.kts" | awk '$1 == "versionCode" {print $3}')
  [[ "$prior" =~ ^[0-9]+$ && "$code" -gt "$prior" ]] || {
    echo "Version code $code must exceed $previous ($prior)" >&2
    exit 1
  }
fi
