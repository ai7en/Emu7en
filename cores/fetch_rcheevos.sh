#!/usr/bin/env bash
# rcheevos (MIT) — клиентская библиотека RetroAchievements; собирается вместе с хостом.
set -euo pipefail

COMMIT=5af87f64e4ed649d6dca2bd7a51caf79b379a0da
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DIR="$ROOT/third_party/rcheevos"

if [ ! -f "$DIR/include/rc_client.h" ]; then
    rm -rf "$DIR"
    mkdir -p "$DIR"
    git -C "$DIR" init -q
    git -C "$DIR" fetch -q --depth 1 https://github.com/RetroAchievements/rcheevos "$COMMIT"
    git -C "$DIR" checkout -q FETCH_HEAD
fi
mkdir -p "$ROOT/app/src/main/assets/licenses"
cp "$DIR/LICENSE" "$ROOT/app/src/main/assets/licenses/rcheevos-MIT.txt"
