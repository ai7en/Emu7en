#!/usr/bin/env bash
# Год, жанр и число игроков из libretro-database (CC BY-SA 4.0) -> assets/meta/<КОНСОЛЬ>.tsv
set -euo pipefail

COMMIT=2e90a30e1d9c97d254d4a8cf1a73c0c92a33c6d8
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/assets/meta"
WORK="$(mktemp -d)"

git -C "$WORK" init -q
git -C "$WORK" remote add origin https://github.com/libretro/libretro-database
git -C "$WORK" fetch -q --depth 1 origin "$COMMIT"
git -C "$WORK" checkout -q FETCH_HEAD -- metadat/genre metadat/maxusers metadat/releaseyear LICENSE

mkdir -p "$OUT" "$ROOT/app/src/main/assets/licenses"
python3 -I - "$WORK" "$OUT" <<'PY'
import re, sys
work, out = sys.argv[1:3]
systems = {
    "GB": "Nintendo - Game Boy", "GBC": "Nintendo - Game Boy Color", "GBA": "Nintendo - Game Boy Advance",
    "NES": "Nintendo - Nintendo Entertainment System", "SNES": "Nintendo - Super Nintendo Entertainment System",
    "MD": "Sega - Mega Drive - Genesis", "SMS": "Sega - Master System - Mark III", "GG": "Sega - Game Gear",
    "PCE": "NEC - PC Engine - TurboGrafx 16",
}
kinds = (("genre", "genre"), ("maxusers", "users"), ("releaseyear", "releaseyear"))
for key, system in systems.items():
    rec = {}
    for kind, field in kinds:
        text = open(f"{work}/metadat/{kind}/{system}.dat", encoding="utf-8", errors="replace").read()
        for m in re.finditer(r"game \((.*?)\n\)", text, re.S):
            body = m.group(1)
            crc = re.search(r"crc ([0-9A-Fa-f]{8})", body)
            val = re.search(field + r' "?([^"\n]+)"?', body)
            name = re.search(r'comment "(.*)"', body)
            if not (crc and val):
                continue
            r = rec.setdefault(crc.group(1).upper(), {"name": name.group(1) if name else ""})
            r[kind] = val.group(1).strip()
    with open(f"{out}/{key}.tsv", "w", encoding="utf-8") as f:
        for crc, r in sorted(rec.items()):
            f.write("\t".join([crc, r.get("releaseyear", ""), r.get("genre", ""), r.get("maxusers", ""), r["name"].replace("\t", " ")]) + "\n")
PY
cp "$WORK/LICENSE" "$ROOT/app/src/main/assets/licenses/libretro-database-CC-BY-SA-4.0.txt"
rm -rf "$WORK"
