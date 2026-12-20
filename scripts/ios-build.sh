#!/usr/bin/env bash
# 听雪 iOS 未签名 IPA 构建（在 GitHub Actions macOS runner 上执行，见 .github/workflows/ios.yml）
# 产物：release/tingxue.ipa（Payload/Tingxue.app，未签名，巨魔 TrollStore 伪签名安装）
set -euo pipefail
cd "$(dirname "$0")/.."

echo "== toolchain =="
node -v; npm -v; xcodebuild -version
command -v pod >/dev/null || brew install cocoapods
pod --version

echo "== web build =="
npm ci
npm run build

echo "== capacitor ios =="
# @capacitor/ios 不写进仓库 package.json（与安卓线共用，避免冲突），CI 里临时装与 core 同大版本
npm install -D "@capacitor/ios@^6.2.0"
npx cap add ios

# 部署目标抬到 15.0：新版 Xcode 可能不再接受 Capacitor 6 模板的 13.0；目标机 iOS 16.6 无影响
sed -i '' "s/platform :ios, '13.0'/platform :ios, '15.0'/" ios/App/Podfile || true
sed -i '' 's/IPHONEOS_DEPLOYMENT_TARGET = 13.0/IPHONEOS_DEPLOYMENT_TARGET = 15.0/g' \
  ios/App/App.xcodeproj/project.pbxproj || true
npx cap sync ios

echo "== Info.plist: 后台音频 / 应用名 / ATS 放行 http 源 =="
PLIST=ios/App/App/Info.plist
PB=/usr/libexec/PlistBuddy
$PB -c "Delete :UIBackgroundModes" "$PLIST" 2>/dev/null || true
$PB -c "Add :UIBackgroundModes array" "$PLIST"
$PB -c "Add :UIBackgroundModes:0 string audio" "$PLIST"
$PB -c "Set :CFBundleDisplayName 听雪" "$PLIST" 2>/dev/null \
  || $PB -c "Add :CFBundleDisplayName string 听雪" "$PLIST"
# 酷狗/酷我等公开接口与音频流有 http，巨魔侧载无审核，整体放行（见 docs/ios-build.md）
$PB -c "Delete :NSAppTransportSecurity" "$PLIST" 2>/dev/null || true
$PB -c "Add :NSAppTransportSecurity dict" "$PLIST"
$PB -c "Add :NSAppTransportSecurity:NSAllowsArbitraryLoads bool true" "$PLIST"
$PB -c "Add :NSAppTransportSecurity:NSAllowsArbitraryLoadsInWebContent bool true" "$PLIST"
$PB -c "Add :NSAppTransportSecurity:NSAllowsArbitraryLoadsInMedia bool true" "$PLIST"
$PB -c "Print" "$PLIST"

echo "== icon: public/icon.svg -> AppIcon =="
npm install -D sharp
node -e "require('sharp')('public/icon.svg',{density:288}).resize(1024,1024).png().toFile('/tmp/icon-1024.png').then(()=>console.log('icon ok'))"
python3 - <<'PY'
import json, os, subprocess
d = 'ios/App/App/Assets.xcassets/AppIcon.appiconset'
cj = os.path.join(d, 'Contents.json')
data = json.load(open(cj))
done = 0
for img in data.get('images', []):
    fn = img.get('filename')
    if not fn:
        continue
    size = float(img.get('size', '1024x1024').split('x')[0])
    scale = float(img.get('scale', '1x').rstrip('x'))
    px = int(size * scale)
    subprocess.run(['sips', '-z', str(px), str(px), '/tmp/icon-1024.png',
                    '--out', os.path.join(d, fn)], check=True, capture_output=True)
    print('icon', fn, px)
    done += 1
if done == 0:  # 模板无 filename 时写单尺寸 1024（Xcode 14+ 格式）
    subprocess.run(['cp', '/tmp/icon-1024.png', os.path.join(d, 'AppIcon-1024.png')], check=True)
    json.dump({'images': [{'idiom': 'universal', 'platform': 'ios',
                           'size': '1024x1024', 'filename': 'AppIcon-1024.png'}],
               'info': {'author': 'xcode', 'version': 1}}, open(cj, 'w'))
    print('icon single-size written')
PY

echo "== xcodebuild (unsigned) =="
xcodebuild -workspace ios/App/App.xcworkspace -scheme App \
  -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
  -derivedDataPath "$PWD/build-ios" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= \
  build

APP=build-ios/Build/Products/Release-iphoneos/App.app
test -d "$APP"
echo "-- built Info.plist --"
/usr/libexec/PlistBuddy -c "Print :CFBundleDisplayName" "$APP/Info.plist"
/usr/libexec/PlistBuddy -c "Print :CFBundleIdentifier" "$APP/Info.plist"
/usr/libexec/PlistBuddy -c "Print :UIBackgroundModes" "$APP/Info.plist"

echo "== package IPA =="
rm -rf Payload release
mkdir -p Payload release
cp -R "$APP" Payload/Tingxue.app
zip -qry release/tingxue.ipa Payload
rm -rf Payload
ls -lh release/tingxue.ipa
shasum -a 256 release/tingxue.ipa | tee release/tingxue.ipa.sha256
unzip -l release/tingxue.ipa | head -40
