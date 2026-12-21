#!/usr/bin/env bash
# 听雪原生版构建脚本：复用 tingxue-app 的本地工具链（JDK17 + Android SDK34 + Gradle 8.2.1）
# 本 VM 实测坑：① 代理只能以 -DsystemProp.* 传给 Gradle，不能给客户端 JVM
# 传 -Dhttps.proxy*（daemon 本地连接失败）；② Java 默认 IPv6 回环在此环境
# 挂死，客户端（GRADLE_OPTS）与 daemon（gradle.properties jvmargs）都要
# -Djava.net.preferIPv4Stack=true，否则 "first result from the daemon was empty"。
export GRADLE_OPTS="-Djava.net.preferIPv4Stack=true ${GRADLE_OPTS:-}"
set -euo pipefail
cd "$(dirname "$0")"

TOOLCHAIN="${TINGXUE_TOOLCHAIN:-$HOME/workspace/tingxue-app/.toolchain}"
export JAVA_HOME="$TOOLCHAIN/jdk17"
export ANDROID_HOME="$TOOLCHAIN/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$TOOLCHAIN/gradle-home}"
GRADLE="$TOOLCHAIN/gradle-8.2.1/bin/gradle"

if [ ! -f local.properties ]; then
  echo "sdk.dir=$ANDROID_HOME" > local.properties
fi

# 透传环境代理给 Gradle（值取自环境变量，不写进工程文件、不打印）
PROXY_ARGS=()
if [ -n "${https_proxy:-${HTTPS_PROXY:-}}" ]; then
  mapfile -t PROXY_ARGS < <(python3 - <<'PY'
import os
from urllib.parse import urlparse, unquote
u = urlparse(os.environ.get("https_proxy") or os.environ.get("HTTPS_PROXY") or "")
for scheme in ("http", "https"):
    print(f"-DsystemProp.{scheme}.proxyHost={u.hostname}")
    print(f"-DsystemProp.{scheme}.proxyPort={u.port}")
    if u.username:
        print(f"-DsystemProp.{scheme}.proxyUser={unquote(u.username)}")
    if u.password:
        print(f"-DsystemProp.{scheme}.proxyPassword={unquote(u.password)}")
    print(f"-DsystemProp.{scheme}.nonProxyHosts=localhost|127.0.0.1")
PY
)
fi

"$GRADLE" assembleRelease --no-daemon --console=plain "${PROXY_ARGS[@]}" "$@"

# 产物名从 build.gradle 的 versionName 派生，避免版本号与文件名不一致
VERSION="$(sed -n "s/.*versionName[[:space:]]*'\([^']*\)'.*/\1/p" app/build.gradle | head -n1)"
mkdir -p ../release
cp app/build/outputs/apk/release/app-release.apk "../release/tingxue-native-${VERSION}.apk"
echo "APK: $(cd ../release && pwd)/tingxue-native-${VERSION}.apk"
ls -lh "../release/tingxue-native-${VERSION}.apk"
