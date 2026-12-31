#!/usr/bin/env sh
# 快速预览：编译 debug 变体并直接安装到模拟器/真机，然后启动应用。
# 跳过 release 的 R8 混淆与资源压缩，适合日常改 UI 后的快速验证。
#
# 用法：
#   tools/preview.sh                                  # 编译 + 安装 + 启动
#   ANDROID_SERIAL=emulator-5554 tools/preview.sh     # 多设备时指定目标
#   tools/preview.sh --offline                        # 额外参数透传给 Gradle
#
# 代理：自动读取环境变量（PREVIEW_PROXY / HTTPS_PROXY / http_proxy …）或
# Windows 系统代理并同步到设备（adb reverse + settings put global http_proxy）；
# 宿主机无代理时会清除设备上的 http_proxy。
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
APP_ID="com.emaki.app.debug"
MAIN_ACTIVITY="$APP_ID/com.emaki.app.MainActivity"

# Gradle 9 需要 JDK 21+；优先使用 JAVA_HOME_21，否则沿用当前 JAVA_HOME
if [ -n "${JAVA_HOME_21:-}" ] && [ -d "$JAVA_HOME_21" ]; then
    JAVA_HOME="$JAVA_HOME_21"
    export JAVA_HOME
fi

find_adb() {
    if command -v adb >/dev/null 2>&1; then
        command -v adb
        return
    fi
    for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}"; do
        if [ -n "$sdk" ]; then
            if [ -f "$sdk/platform-tools/adb.exe" ]; then
                printf '%s\n' "$sdk/platform-tools/adb.exe"
                return
            elif [ -x "$sdk/platform-tools/adb" ]; then
                printf '%s\n' "$sdk/platform-tools/adb"
                return
            fi
        fi
    done
    if [ -f "$ROOT/local.properties" ]; then
        sdk=$(sed -n 's/^sdk\.dir=//p' "$ROOT/local.properties" | tr -d '\r' | head -n 1 | sed 's/\\:/:/g; s/\\\\/\\/g')
        if [ -n "$sdk" ]; then
            if command -v cygpath >/dev/null 2>&1; then
                sdk=$(cygpath -u "$sdk")
            fi
            if [ -f "$sdk/platform-tools/adb.exe" ]; then
                printf '%s\n' "$sdk/platform-tools/adb.exe"
                return
            elif [ -x "$sdk/platform-tools/adb" ]; then
                printf '%s\n' "$sdk/platform-tools/adb"
                return
            fi
        fi
    fi
    echo "未找到 adb：请安装 platform-tools 或在 PATH / ANDROID_HOME / local.properties 中配置 SDK" >&2
    exit 1
}

ADB=$(find_adb)

DEVICES=$("$ADB" devices | awk 'NR > 1 && $2 == "device" { print $1 }')
if [ -n "${ANDROID_SERIAL:-}" ]; then
    :
elif [ -z "$DEVICES" ]; then
    echo "未发现在线的模拟器/真机，请先启动模拟器或连接设备（adb devices 可查看）" >&2
    exit 1
elif [ "$(printf '%s\n' "$DEVICES" | wc -l)" -gt 1 ]; then
    SERIAL=$(printf '%s\n' "$DEVICES" | head -n 1)
    echo "发现多个设备：$(printf '%s' "$DEVICES" | tr '\n' ' ')-> 使用 $SERIAL（可用 ANDROID_SERIAL=... 指定）"
    ANDROID_SERIAL="$SERIAL"
fi
if [ -n "${ANDROID_SERIAL:-}" ]; then
    export ANDROID_SERIAL
    ADB_TARGET="-s $ANDROID_SERIAL"
else
    ADB_TARGET=""
fi

cd "$ROOT"
./gradlew :app:installDebug "$@"

detect_proxy() {
    for var in PREVIEW_PROXY https_proxy HTTPS_PROXY http_proxy HTTP_PROXY all_proxy ALL_PROXY; do
        eval "value=\${$var:-}"
        if [ -n "$value" ]; then
            value=${value#http://}
            value=${value#https://}
            value=${value#socks5h://}
            value=${value#socks5://}
            value=${value#socks4://}
            printf '%s\n' "${value%%/*}"
            return 0
        fi
    done
    if command -v reg >/dev/null 2>&1; then
        key="HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings"
        enabled=$(reg query "$key" //v ProxyEnable 2>/dev/null | tr -d '\r' | awk 'tolower($1) == "proxyenable" { print $NF }')
        if [ "$enabled" = "0x1" ] || [ "$enabled" = "1" ]; then
            server=$(reg query "$key" //v ProxyServer 2>/dev/null | tr -d '\r' | awk 'tolower($1) == "proxyserver" { print $3 }')
            case "$server" in
                *http=*) server=$(printf '%s' "$server" | sed -n 's/.*http=\([^;]*\).*/\1/p') ;;
            esac
            if [ -n "$server" ]; then
                printf '%s\n' "$server"
                return 0
            fi
        fi
    fi
}

sync_proxy_to_device() {
    proxy=$(detect_proxy)
    if [ -z "$proxy" ]; then
        "$ADB" $ADB_TARGET shell settings put global http_proxy :0 >/dev/null
        echo "未检测到宿主机代理，已清除设备 http_proxy"
        return 0
    fi
    case "$proxy" in
        *:*)
            host=${proxy%:*}
            port=${proxy##*:}
            ;;
        *)
            echo "代理格式无法识别（需 host:port）：$proxy，跳过设备代理设置" >&2
            return 0
            ;;
    esac
    case "$host" in
        127.0.0.1|localhost|::1)
            # 设备里的 127.0.0.1 指向设备自身，用 adb reverse 映射回宿主机代理端口
            "$ADB" $ADB_TARGET reverse tcp:"$port" tcp:"$port" >/dev/null
            device_proxy="127.0.0.1:$port"
            ;;
        *)
            device_proxy="$host:$port"
            ;;
    esac
    "$ADB" $ADB_TARGET shell settings put global http_proxy "$device_proxy" >/dev/null
    echo "已同步代理到设备：$device_proxy"
}

sync_proxy_to_device

# shellcheck disable=SC2086
"$ADB" $ADB_TARGET shell am start -n "$MAIN_ACTIVITY"
echo "已启动 $MAIN_ACTIVITY"
