# 听雪 App（Web UI 核心 + 安卓 APK 已打包）

Capacitor 包装 Web UI，安卓（小米 12S APK）/ iOS（iPhone 13 Mini iOS 16.6 巨魔 IPA）
共用同一套 Web 代码。**安卓 release APK 已构建（见文末「安卓」章节），
真机后台/锁屏播放未验证**；iOS 见 `docs/ios-build.md`。

## 构建

```bash
cd ~/workspace/tingxue-app
npm install
npm run dev     # Web 调试 http://127.0.0.1:5173（vite 代理绕 CORS）
npm run build   # 产出 dist/（Capacitor webDir）
```

技术选型：Vite 6 + 原生 JS（无框架，构建快、依赖少）；运行时依赖仅
`@capacitor/core`、`@capacitor/preferences`、`qrcode`（本地生成二维码）。

## 工程结构

```
index.html            页面骨架（首页/搜索/歌单/每日/歌词/队列/登录弹窗/播放栏）
capacitor.config.json appId com.tingxue.app，webDir=dist，CapacitorHttp 已启用
vite.config.js        dev 代理（/px163 /pxkugou /pxkuwo /pxbili /pxqq …）
public/icon.svg       雪花 + 玫红播放三角图标
src/main.js           UI 装配：视图/搜索筛选/歌单/红心/主题/节日
src/style.css         封面主导 + 单玫红强调，深浅双主题
src/api.js            多源公开接口（搜索/播放地址/歌词/扫码/歌单/红心）
src/player.js         混源队列、播放模式、进度/音量、MediaSession 桥接调用
src/lyrics.js         yrc 逐字解析 + 逐行兜底；平滑居中/手动不抢/点行跳转
src/auth.js           网易云扫码登录（二维码本地生成，登录态只存本机）
src/native.js         原生接口预留：CapacitorHttp 直连、Preferences 存储、
                      mediaBridge（浏览器 MediaSession 降级，原生插件同名接管）
src/snow.js           飘雪 canvas（可关，prefers-reduced-motion 降级）+ 节日文案
```

## 接口实测（2026-12-20，VM curl 真实请求，免登录）

| 源 | 搜索 | 播放 | 歌词/其他 | 结论 |
|---|---|---|---|---|
| 网易云 | `api/cloudsearch/pc` ✅（`search/get/web` 返回加密串不用） | `song/media/outer/url?id=` 302 ✅（fee=1 VIP 标灰） | `api/song/lyric/v1` 含 yrc 逐字 ✅；扫码 `unikey` ✅、假 key 返回 800 ✅；每日推荐未登录为空数组 | 接上 |
| 酷狗 | `mobilecdn…/api/v3/search/song`（http）✅，https 空响应 | `wwwapi getdata` 返回 err 30020、tracker 返回 pkg 失败 ❌（付费/风控） | — | 搜索接上，播放代码路径保留、失败如实报错标灰 |
| 酷我 | `search.kuwo.cn/r.s` ✅（单引号伪 JSON，已处理） | `antiserver…/anti.s` 返回 mp3 直链 ✅；`playUrl` 空响应不用 | — | 接上 |
| B站 | `search/all/v2`（带 buvid3 cookie）✅；`search/type` 返回错误页不用 | `view` 取 cid + `playurl fnval=16` dash 音频 ✅（流需 Referer，见已知问题） | — | 接上 |
| QQ | `client_search_cp` 空、`search_for_qq_cp` 500、musicu 空列表 ❌；smartbox 仅歌手/MV | 需 vkey，未接 | — | 代码路径保留，失败只标该源 |

dev 代理实测：`/px163`、`/pxkuwo` 转发搜索均返回真实数据。
二维码本地生成实测：`qrcode` 包生成 dataURL 成功，unikey 不发第三方。
**未用真实账号登录测试**（用户账号）；歌单/红心/每日推荐只验证了接口形状与未登录态。

## 功能状态（本步）

- ✅ 多源搜索 + 来源徽章 + 按源筛选 + 单源失败只标该源
- ✅ 播放/暂停/切歌/进度拖动/混源队列（增删）/音量/顺序·随机·单曲循环；不可播标灰说明
- ✅ 歌词 yrc 逐字优先、逐行兜底、平滑居中、手动滚动不抢（停手 2.5s 回位）、点行跳转、无歌词空状态
- ✅ 网易云扫码登录流程 + 我的歌单/喜欢的音乐（specialType=5）/红心/每日推荐（待用户真机扫码验收）
- ✅ 深浅主题切换并记住；黑胶转/停；飘雪可关 + reduced-motion 降级；冬至/平安夜/圣诞倒计时文案
- ✅ 封面不用 `loading=lazy`，直连 + `referrerpolicy=no-referrer` + onerror 占位

## 已知问题

1. 酷狗播放当前被风控/付费拦截（err 30020）；QQ 搜索/播放公开接口不通。均如实标灰，不解锁 VIP。
2. B站音频流需 Referer，浏览器 `<audio>` 无法设头可能 403；App 内需原生层处理（见交接）。
3. 浏览器环境无法设 Referer/Cookie，网易云写操作（红心）Web 调试可能被风控；
   Capacitor 环境走 CapacitorHttp 带 PC 客户端 cookie 字段（`native.js: neteasePcCookie`）。
4. 歌单大列表（数千首）未做虚拟滚动，真机卡顿再加。

## 交接：下一步（安卓打包 / iOS）

1. `npx cap add android` / `npx cap add ios` 生成原生工程（依赖已声明：core/preferences/cli 6.x）。
2. 后台播放：Android 前台服务 + MediaSession、iOS `UIBackgroundModes: audio` + AVAudioSession；
   JS 侧已预留 `src/native.js` 的 `mediaBridge`，插件实现同名方法即可，不要改 UI 调用点。
3. B站流 Referer：原生层用 CapacitorHttp 校验或本地代理转发音频流。
4. 图标：`public/icon.svg` 生成各尺寸（雪花 + 玫红三角）；启动图深色底 #141017。
5. 安卓注意 http 明文源（酷狗/酷我搜索为 http）：`android:usesCleartextTraffic` 或网络安全配置放行对应域名。
6. iOS 巨魔侧载：确认签名/包名与 TrollStore 要求；WebView 封面已避开 lazy 坑，真机再验。
7. 登录态在 Preferences（原生）/localStorage（Web），不上传；扫码 803 的 cookie 提取
   在 `api.js: qrCheck`（header/body 双路），真机扫码若失败先看这里。

## 安卓（第 2 步：已打包，未真机验证）

产物：`release/tingxue-1.0.0.apk`（3,051,248 字节，包名 `com.tingxue.app`，
versionName 1.0.0 / versionCode 1，minSdk 22 / targetSdk 34，应用名「听雪」，
自签名 v1+v2 校验通过，证书 DN `CN=Tingxue, OU=Personal, O=Tingxue, L=Meizhou,
ST=Guangdong, C=CN`）。小米可直接安装（侧载，系统会提示未知来源/风险，确认继续）。

### 原生实现

- 媒体会话：评估过现成插件——`@capgo/capacitor-media-session` 最新版要求
  Capacitor 9（无 6.x 版）、`capacitor-music-controls-plugin` 最新版要求
  Capacitor ≥8（6.x 版老旧且不保证 Android 14 前台服务类型），故自写最小
  原生插件，零额外依赖：
  - `android/app/src/main/java/com/tingxue/app/MediaPlaybackService.java`
    前台服务（`foregroundServiceType=mediaPlayback`）+ 平台 `MediaSession`
    + 通知栏控制（上一首/播放暂停/下一首/停止、封面、进度）、音频焦点
    （来电等临时占用暂停、恢复续播）、耳机拔出暂停、播放时 WakeLock。
  - `MediaPlaybackPlugin.java` Capacitor 插件 `MediaPlayback`，方法名与
    `src/native.js` 的 `mediaBridge` 同名（setMetadata/setPlaybackState/
    setPosition/stop），控制事件以 `mediaControl` 回传 JS 操作 `<audio>`。
    音频本体仍由 WebView 播放，服务负责保活与锁屏/通知栏控制。
  - JS 侧：`mediaBridge` 在 Android 自动接管（iOS/Web 降级 WebView
    MediaSession，不报错）；`player.js` 播放/暂停上报位置、每 5 秒上报进度。
- 明文 http：`res/xml/network_security_config.xml` 默认禁止明文，仅放行
  `kugou.com`、`kuwo.cn`（含子域名，酷狗/酷我搜索为 http、音频 CDN 可能
  为 http）；`MainActivity` 放行 WebView 混合内容（页面源 https://localhost）。
- 图标：`scripts/generate-android-icons.py` 按 `public/icon.svg` 几何生成
  各密度 `ic_launcher`/`ic_launcher_round`/`ic_launcher_foreground`
  （自适应图标底色 #141017）与通知小图标 `ic_stat_snow`。
- 权限：INTERNET、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PLAYBACK、
  WAKE_LOCK、POST_NOTIFICATIONS（Android 13+ 首次播放时运行时申请，
  拒绝不影响播放，只是通知栏不显示控制）。

### 构建命令（本 VM）

工具链在 `.toolchain/`（不入库）：Temurin JDK 17、Android SDK
（platform-34 / build-tools 34.0.0 / platform-tools，官方源直下 zip 手动布局，
因 sdkmanager 不支持本 VM 的带认证代理）、Gradle 8.2.1。

```bash
cd ~/workspace/tingxue-app
npm install
npm run build
npx cap sync android
export JAVA_HOME=$PWD/.toolchain/jdk17
export ANDROID_HOME=$PWD/.toolchain/android-sdk
export GRADLE_USER_HOME=$PWD/.toolchain/gradle-home
cd android
# 本 VM 需经代理下载依赖：把代理以 systemProp 形式传给 Gradle（值取自环境变量 https_proxy，
# 不要把带密码的代理写进工程文件）；普通开发机直连则省略 -DsystemProp.* 参数
../.toolchain/gradle-8.2.1/bin/gradle assembleRelease --no-daemon \
  -DsystemProp.https.proxyHost=<host> -DsystemProp.https.proxyPort=<port> \
  -DsystemProp.https.proxyUser=<user> -DsystemProp.https.proxyPassword=<pass> \
  -DsystemProp.http.proxyHost=<host> -DsystemProp.http.proxyPort=<port> \
  -DsystemProp.http.proxyUser=<user> -DsystemProp.http.proxyPassword=<pass>
cp app/build/outputs/apk/release/app-release.apk ../release/tingxue-1.0.0.apk
```

注意（本 VM 实测坑）：① 不要给 Gradle 客户端 JVM 传代理系统属性
（JAVA_OPTS/JAVA_TOOL_OPTIONS 里的 `-Dhttps.proxy*`），否则 daemon 本地
连接失败；② `android/gradle.properties` 里自定义 `org.gradle.jvmargs`
会导致 daemon 握手失败（"first result from the daemon was empty"），
已注释掉用默认堆，普通开发机可改回 `-Xmx1536m`；③ Gradle wrapper
下载在本 VM 代理下会断，故用 `.toolchain/gradle-8.2.1/bin/gradle` 直跑，
`./gradlew` 在普通网络可用。

校验：

```bash
.toolchain/android-sdk/build-tools/34.0.0/aapt dump badging release/tingxue-1.0.0.apk
.toolchain/android-sdk/build-tools/34.0.0/apksigner verify --verbose --print-certs release/tingxue-1.0.0.apk
unzip -l release/tingxue-1.0.0.apk | grep assets/public   # 确认 dist 已打包
```

### 签名 keystore

自签名（个人侧载，非商店签名）：`android/keystore/tingxue-release.keystore`
（RSA 2048，有效期 10000 天，别名 `tingxue`），密码在同目录
`keystore.properties`（已加入 .gitignore，不入库）。**后续版本必须用同一把
钥匙签名才能覆盖安装升级**，请把 keystore + 密码一起备份；不要公开分享。

### 真机安装与后台播放验收（小米 12S / HyperOS）

1. 把 `release/tingxue-1.0.0.apk` 传到手机安装（未知来源/风险提示确认继续）。
2. 首次播放时允许通知权限（否则通知栏/锁屏无控制按钮）。
3. 小米保活设置：设置 → 应用 → 听雪 → 自启动「开」；省电策略选
   「无限制」；最近任务里把听雪卡片下拉锁定。否则 HyperOS 可能杀后台导致停播。
4. 验收：播一首歌 → 按 Home 回桌面，音乐应继续、通知栏有封面与
   上一首/暂停/下一首；锁屏应显示媒体控制与进度，可暂停/切歌；
   拔耳机应自动暂停；来电时暂停、挂断后应续播；通知栏「停止」应停播并撤通知。
5. 扫码登录、酷我/酷狗 http 源播放、B站流（需 Referer，见已知问题 2）
   一并真机确认；失败时先看 `api.js: qrCheck` 与网络安全配置域名。
