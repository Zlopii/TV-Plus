#!/bin/bash
# TV-Plus · Built by Zlopii
# Brings the branch "data" up to date: always one single commit, so the repository does not grow. Usage: data.sh <repository address> [older guide files]
set -e -o pipefail
cd "$(dirname "$0")/.."; at=${1:?}; shift; d=$(mktemp -d)
if git ls-remote --exit-code --heads "$at" data > /dev/null; then git clone -q --depth 1 -b data "$at" "$d"; rm -rf "$d/.git"; fi
python3 scripts/data.py "$d" "$@" > "$d.out"; cat "$d.out"
grep -q '^ready=true' "$d.out"   # without all its files there is nothing to publish
cd "$d"; git init -q -b data; git config core.autocrlf false
git config user.name 'github-actions[bot]'; git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git add -A; git commit -q -m "Channels and guide"; git push -q -f "$at" data
