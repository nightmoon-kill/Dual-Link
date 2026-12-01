#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -e mgba ]]; then
    printf 'mgba already exists. Use a clean checkout to prepare it again.\n' >&2
    exit 1
fi
stage="$(mktemp -d .mgba.XXXXXXXX)"
trap 'rm -rf -- "$stage"' EXIT
git clone --quiet --depth 1 --branch 0.10.5 https://github.com/mgba-emu/mgba.git "$stage"
expected=26b7884bc25a5933960f3cdcd98bac1ae14d42e2
if [[ "$(git -C "$stage" rev-parse HEAD)" != "$expected" ]]; then
    printf 'Unexpected mGBA revision.\n' >&2
    exit 1
fi
git -C "$stage" apply "$PWD/mgba-0.10.5.patch"
mv -- "$stage" mgba
trap - EXIT
