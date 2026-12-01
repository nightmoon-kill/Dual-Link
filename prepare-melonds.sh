#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -e melonDS ]]; then
    printf 'melonDS already exists. Use a clean checkout to prepare it again.\n' >&2
    exit 1
fi
stage="$(mktemp -d .melonds.XXXXXXXX)"
trap 'rm -rf -- "$stage"' EXIT
git clone --quiet --depth 1 --branch 1.1 https://github.com/melonDS-emu/melonDS.git "$stage"
expected=b86390e4428bf38ce4c1ce0e9ca446d6d25955e8
if [[ "$(git -C "$stage" rev-parse HEAD)" != "$expected" ]]; then
    printf 'Unexpected melonDS revision.\n' >&2
    exit 1
fi
mv -- "$stage" melonDS
trap - EXIT
