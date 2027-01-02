#!/usr/bin/env bash
# Prints tag= and previous= for the next release, or an empty tag when there is nothing new.
# A new feature raises the middle number, anything else the last one. The project stays on 0.x.
set -euo pipefail

requested="${1:-}"
# What this commit already contains; a requested tag may exist and is then rebuilt.
last=$(git tag -l 'v*' --sort=-v:refname | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | grep -vxF -- "${requested:-none}" | head -n 1 || true)

if [ -n "$requested" ]; then
  [[ "$requested" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Tag must look like v0.8.0" >&2; exit 1; }
  tag="$requested"
elif [ -z "$last" ]; then
  tag="v0.1.0"
else
  subjects=$(git log --no-merges --format='%s' "$last..HEAD" -- android backend)
  IFS=. read -r major minor patch <<< "${last#v}"
  if [ -z "$subjects" ]; then
    tag=""
  elif grep -qiE '^(feat(\(.*\))?!?:|add )' <<< "$subjects"; then
    tag="v$major.$((minor + 1)).0"
  else
    tag="v$major.$minor.$((patch + 1))"
  fi
fi
echo "tag=$tag"
echo "previous=$last"
