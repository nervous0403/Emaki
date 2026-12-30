#!/usr/bin/env sh
# Emaki 发布版本校验（E8-04）。
#
# 用法：tools/release/verify_version.sh [tag]
#   - 无参数：只校验 version.properties 的 versionName / versionCode 规则；
#   - 带 tag：额外要求 tag 恰为 v<versionName>（发布流水线在 tag 触发时使用）。
#
# 规则（与 version.properties、ReleaseVersioningTest 一致）：
#   versionName = MAJOR.MINOR.PATCH 或 MAJOR.MINOR.PATCH-rc.N（N = 1..8）
#   versionCode = MAJOR * 1_000_000 + MINOR * 1_000 + PATCH * 10 + (RC 时 N；正式版 9)
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
FILE="$ROOT/version.properties"

if [ ! -f "$FILE" ]; then
    echo "FAIL: missing $FILE" >&2
    exit 1
fi

get_property() {
    sed -n "s/^$1=//p" "$FILE" | tr -d '\r' | head -n 1
}

NAME=$(get_property versionName)
CODE=$(get_property versionCode)

if [ -z "$NAME" ] || [ -z "$CODE" ]; then
    echo "FAIL: version.properties must define versionName and versionCode" >&2
    exit 1
fi

case "$CODE" in
    ''|*[!0-9]*)
        echo "FAIL: versionCode must be a positive integer, got '$CODE'" >&2
        exit 1
        ;;
esac

if ! printf '%s' "$NAME" | grep -Eq '^([0-9]+)\.([0-9]+)\.([0-9]+)(-rc\.([1-8]))?$'; then
    echo "FAIL: versionName '$NAME' must match MAJOR.MINOR.PATCH or MAJOR.MINOR.PATCH-rc.N (N = 1..8)" >&2
    exit 1
fi

MAJOR=$(printf '%s' "$NAME" | sed -E 's/^([0-9]+)\.([0-9]+)\.([0-9]+)(-rc\.([1-8]))?$/\1/')
MINOR=$(printf '%s' "$NAME" | sed -E 's/^([0-9]+)\.([0-9]+)\.([0-9]+)(-rc\.([1-8]))?$/\2/')
PATCH=$(printf '%s' "$NAME" | sed -E 's/^([0-9]+)\.([0-9]+)\.([0-9]+)(-rc\.([1-8]))?$/\3/')
if printf '%s' "$NAME" | grep -Eq -- '-rc\.[1-8]$'; then
    SUFFIX=$(printf '%s' "$NAME" | sed -E 's/^.*-rc\.([1-8])$/\1/')
else
    SUFFIX=9
fi
EXPECTED=$((MAJOR * 1000000 + MINOR * 1000 + PATCH * 10 + SUFFIX))

if [ "$CODE" -ne "$EXPECTED" ]; then
    echo "FAIL: versionCode $CODE does not match rule for '$NAME' (expected $EXPECTED)" >&2
    exit 1
fi

if [ "$CODE" -lt 1 ] || [ "$CODE" -gt 2100000000 ]; then
    echo "FAIL: versionCode $CODE is outside Android's 1..2100000000 range" >&2
    exit 1
fi

EXPECTED_TAG="v$NAME"
if [ "$#" -ge 1 ] && [ -n "${1:-}" ]; then
    if [ "$1" != "$EXPECTED_TAG" ]; then
        echo "FAIL: tag '$1' does not match versionName '$NAME' (expected '$EXPECTED_TAG')" >&2
        exit 1
    fi
fi

echo "OK: versionName=$NAME versionCode=$CODE (tag $EXPECTED_TAG)"
