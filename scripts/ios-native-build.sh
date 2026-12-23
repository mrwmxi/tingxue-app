#!/usr/bin/env bash
# 听雪 iOS 原生版未签名 IPA 构建（GitHub Actions macOS runner 上执行）
# 产物：release/tingxue.ipa + release/tingxue.ipa.sha256
#   （与 Capacitor 版同名同路径，现有 workflow 的 artifact/ipa-output 回写步骤可原样复用，
#    workflow 只需把 `bash scripts/ios-build.sh` 一行换成本脚本，见 WORKFLOW-CHANGE.md）
# 仓库布局：native-ios/ 为原生工程，scripts/ios-native-build.sh 为本脚本；
# 本地布局：工程根目录直接含 Tingxue.xcodeproj 时也能跑（自动探测）。
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"

if [ -d "$ROOT/native-ios/Tingxue.xcodeproj" ]; then
  PROJ_DIR="$ROOT/native-ios"
elif [ -d "$ROOT/Tingxue.xcodeproj" ]; then
  PROJ_DIR="$ROOT"
else
  echo "找不到 Tingxue.xcodeproj（期望 native-ios/ 或工程根目录）" >&2
  exit 1
fi
echo "== project dir: $PROJ_DIR =="
xcodebuild -version

echo "== icon: generate 1024 PNG (pure python, no PIL) =="
python3 "$PROJ_DIR/scripts/generate-icon.py" \
  "$PROJ_DIR/Tingxue/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"

echo "== fonts: download ChillRoundGothic (OFL) + subset =="
# 子集 ttf 是二进制不入库（同 AppIcon PNG 先例）：现场从官方仓库
# Warren2060/ChillRoundGothic 下载四档字重，子集化到 GB2312+UI 字符
# 后放进 Tingxue/Fonts/，pbxproj Resources 引用 + Info.plist UIAppFonts
# 注册。下载/子集/名称校验任一失败都让构建失败，绝不静默出系统字体包。
FONT_PYLIBS="$ROOT/build-font-pylibs"
rm -rf "$FONT_PYLIBS"
if python3 -c 'import fontTools' 2>/dev/null; then
  python3 "$PROJ_DIR/scripts/fetch-fonts.py" \
    "$PROJ_DIR/Tingxue/Fonts" "$PROJ_DIR/Tingxue"
else
  python3 -m pip install --quiet --target "$FONT_PYLIBS" "fonttools==4.46.0"
  PYTHONPATH="$FONT_PYLIBS" python3 "$PROJ_DIR/scripts/fetch-fonts.py" \
    "$PROJ_DIR/Tingxue/Fonts" "$PROJ_DIR/Tingxue"
fi
for w in Regular Medium Bold Heavy; do
  test -s "$PROJ_DIR/Tingxue/Fonts/ChillRoundGothic_$w.ttf"
done
ls -lh "$PROJ_DIR/Tingxue/Fonts/"

echo "== xcodebuild (unsigned, SwiftUI native) =="
rm -rf "$ROOT/build-native"
xcodebuild -project "$PROJ_DIR/Tingxue.xcodeproj" -scheme Tingxue \
  -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
  -derivedDataPath "$ROOT/build-native" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= \
  build

APP="$ROOT/build-native/Build/Products/Release-iphoneos/Tingxue.app"
test -d "$APP"
echo "-- built Info.plist checks --"
PB=/usr/libexec/PlistBuddy
$PB -c "Print :CFBundleDisplayName" "$APP/Info.plist"
$PB -c "Print :CFBundleIdentifier" "$APP/Info.plist"
echo "-- version checks (包内版本必须与 MARKETING_VERSION/CURRENT_PROJECT_VERSION 一致) --"
$PB -c "Print :CFBundleShortVersionString" "$APP/Info.plist"
$PB -c "Print :CFBundleVersion" "$APP/Info.plist"
$PB -c "Print :UIBackgroundModes" "$APP/Info.plist"
echo "-- ATS checks (酷狗 http 源必须放行，缺了真机连不上) --"
$PB -c "Print :NSAppTransportSecurity" "$APP/Info.plist"
$PB -c "Print :MinimumOSVersion" "$APP/Info.plist" || true
test -f "$APP/Tingxue"
ls -lh "$APP/Tingxue"
echo "-- font checks (寒蝉子集字体 + OFL 授权必须进包) --"
$PB -c "Print :UIAppFonts" "$APP/Info.plist"
for w in Regular Medium Bold Heavy; do
  test -s "$APP/ChillRoundGothic_$w.ttf"
  ls -lh "$APP/ChillRoundGothic_$w.ttf"
done
test -s "$APP/OFL.txt"
ls -lh "$APP/OFL.txt"

echo "== package IPA (TrollStore unsigned) =="
rm -rf "$ROOT/Payload" "$ROOT/release"
mkdir -p "$ROOT/Payload" "$ROOT/release"
cp -R "$APP" "$ROOT/Payload/Tingxue.app"
(cd "$ROOT" && zip -qry release/tingxue.ipa Payload)
rm -rf "$ROOT/Payload"
ls -lh "$ROOT/release/tingxue.ipa"
(cd "$ROOT" && shasum -a 256 release/tingxue.ipa | tee release/tingxue.ipa.sha256)
unzip -l "$ROOT/release/tingxue.ipa" | head -40
