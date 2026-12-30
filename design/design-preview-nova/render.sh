#!/usr/bin/env bash
# 用 headless Chrome 把各设计板的 board.html 渲染为 png/
# 用法: ./render.sh [chrome路径] [板名过滤]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
CHROME="${1:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
FILTER="${2:-}"
BOARDS=$(find "$ROOT" -mindepth 2 -maxdepth 2 -name board.html | sort)
for f in $BOARDS; do
  dir="$(dirname "$f")"
  name="$(basename "$dir")"
  if [ -n "$FILTER" ] && [[ "$name" != *"$FILTER"* ]]; then continue; fi
  mkdir -p "$dir/png"
  url="file:///$(cygpath -m "$f")"
  dom="$("$CHROME" --headless=new --disable-gpu --hide-scrollbars --virtual-time-budget=3000 --dump-dom "$url" 2>/dev/null)"
  dims="$(printf '%s' "$dom" | grep -o 'id="__size"[^>]*>[0-9]*,[0-9]*' | grep -o '[0-9]*,[0-9]*' | head -1 || true)"
  if [ -z "$dims" ]; then echo "[fail] $name: cannot read size marker"; continue; fi
  w="${dims%,*}"; h="${dims#*,}"
  out="$dir/png/board.png"
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --window-size="${w},$((h + 16))" --virtual-time-budget=3000 \
    --screenshot="$(cygpath -w "$out")" "$url" >/dev/null 2>&1
  echo "[ok] $name -> png/board.png (${w}x${h})"
done
