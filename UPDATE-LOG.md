# 听雪 · 更新日志

## 1.0.6（2026-12-21）

双端版本号统一升至 1.0.6（Android versionCode 106；iOS MARKETING_VERSION 1.0.6 / CURRENT_PROJECT_VERSION 106）。本轮只在私有仓库 `mrwmxi/tingxue-app` 更新代码与构建校验，安装包不外发。

### Android（`native-android/`，本轮首次入库）

- 版本升至 versionName 1.0.6 / versionCode 106，沿用原签名证书（可覆盖升级）。
- 本轮改动文件：`app/build.gradle`、`build-apk.sh`、`MainActivity.kt`、`UiCommon.kt`、`Downloads.kt`、`Lyrics.kt`、启动图标前景 `ic_launcher_foreground.xml`；其余源码（Kotlin + Compose + Media3：多源搜索、后台播放/通知栏控制、离线下载、逐字歌词、扫码登录、封面主导视觉等）随本轮一并首次入库。
- 排除入库：`keystore/` 签名密钥、`local.properties`、`build/` 与 `.gradle/` 构建缓存、release 安装包；`gradle-wrapper.jar` 为二进制，快照推送不支持，未入库（本地构建用工具链 Gradle，见 `build-apk.sh`）。

### iOS（`native-ios/`）

- 版本升至 MARKETING_VERSION 1.0.6 / CURRENT_PROJECT_VERSION 106（`project.pbxproj`）。
- 首页问候行右侧新增小头像：登录后显示真实头像，未登录/加载失败用粉底雪花标（不用单字占位）；顶部中间小头像与设置页头像统一为同一组件。
- 节日文案完善（按北京时间、冬至日期逐年计算，2026 年冬至为 12 月 22 日）：冬至前「葡萄成熟时还有 X 天」、冬至当天「今天冬至，葡萄成熟时」、平安夜/圣诞当天各自文案、圣诞后回日常；橙色倒计时行只列还没到的节日，离双节太远时整行隐藏；圣诞歌单卡标题随日期动态变化。
- 修复 6 个 bug（涉及 `API.swift`、`Auth.swift`、`Downloads.swift`、`Lyrics.swift`、`Player.swift`、`NowPlayingView.swift`、`Views.swift`、`TingxueApp.swift` 等文件）。
- 构建脚本 `scripts/ios-native-build.sh` 新增包内版本校验输出（CFBundleShortVersionString / CFBundleVersion），与工程版本对照。
- `AppIcon-1024.png` 为二进制，未入库，云端构建时由 `generate-icon.py` 现场生成（与此前一致）。

### 构建校验

- Android：本地构建成功，`release/tingxue-native-1.0.6.apk`，13,579,226 字节，versionCode 106 / versionName 1.0.6，与此前版本同证书。
- iOS：推送（提交 `0ccb6ce7ac7dd2eb4b15fe2907b3e03c96cbf356`）触发 GitHub Actions 云端构建成功（run 50755142065，`ipa-output` 分支 status.json 的 sha 与本轮推送一致）；分片取回拼装为 `release/tingxue-native-1.0.6.ipa`（1,127,701 字节，sha256 `0a7feea529e5810229a42e9ec851f12f0777f7e52adc762d889218e7bea95f45`，与云端 `tingxue.ipa.sha256` 一致）；包内校验：显示名「听雪」、CFBundleShortVersionString 1.0.6、CFBundleVersion 106、UIBackgroundModes 含 audio、最低 iOS 15.0。

### 未验证项

- 双端真机实测：后台/锁屏播放与控制、扫码登录全流程、红心写操作、各音源在真机网络下的可播性、离线下载播放、飘雪/黑胶帧率。
- iOS 问候行小头像与节日文案的真机显示效果。
