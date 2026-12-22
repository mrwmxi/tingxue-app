# 听雪 · 更新日志

## 1.0.7（2026-12-22）

慕容导出空间版源码（23 文件）发回，本轮原生双端对照空间源码（App.tsx/theme.css/actions.ts，留存 `tingxue-space-source/`）逐项对齐移植，不再照截图猜。安卓优先完成，iOS 随后跟上同一版本。双端升 1.0.7（Android versionCode 107 同证书；iOS MARKETING_VERSION 1.0.7 / 107）。冬至按真实日期 2026-12-22（空间源码表写 21 日，未抄错）。

### Android（先行）

- 主题照 theme.css 精确色值（深 #0f1013 / 浅 #f4f4f6、强调深 #f43f5e / 浅 #e11d48），默认跟随系统；字号阶梯、歌曲行 h60/封面44、迷你条 h64、Tab h56、歌单网格 3 列、播放页封面 min(80vw,342) r28/播放钮64、黑胶16s、飘雪暖光，数值照源码。
- 首页：问候/节日暖线/圣诞卡/四捷径/每日 hero（日期轮换，《maybe》永不做门面）/未登录卡/红心与歌单入口/推荐歌单/最近/慕容的收藏/粘贴链接加歌。
- 搜索六源分组（网易云/QQ/B站/酷狗/酷我/咪咕）、四类 tab、热搜/历史/建议、来源筛选、失败源横幅。
- 歌单新建/改名/删除/收藏/内搜/分页、心动模式；收藏页「慕容的收藏」本地模型+离线下载保留；设置六源开关/音质四档/氛围三开关/外观/账号统计。
- 播放页歌词预览卡/译文/逐字、评论/相似/MV、倍速/睡眠定时/音质/下载、队列上移下移清空；新增歌手/专辑/相似/最近/排行/圣诞/歌曲菜单/评论/MV。
- 接口以 actions.ts 为准：weapi 双层 AES+RSA、PC 客户端 cookie、稳定 deviceId、QR 双路提取（803 无凭证转 805）、写操作错误显形、不可播原因/VIP 徽章、只播公开内容不解锁 VIP。
- 构建校验：APK 13,717,770 字节，sha256 4fb5c48e4a352c79ce52c7ef8db5ac88568356407cac8a1db90321d20124ca43，包名 com.tingxue.app，107/1.0.7，apksigner v2 通过，证书与 1.0.6 一致可覆盖升级；包内无密钥与个人信息。

### iOS（随后跟上）

- 同上对照对齐：TXPalette/TXFont 逐值照 theme.css、weapi（CommonCrypto AES + 纯 Swift RSA）、PC cookie、QR 双路提取、六源、四类搜索、歌单管理、评论/排行/FM/心动/相似/MV/圣诞/慕容的收藏、氛围三开关、音质/倍速/睡眠定时、歌词翻译对齐、队列上移下移、歌词海报；Views/NowPlayingView 重写，数值照源码。
- 静态校验：引用一致性、旧粉色值/旧版本号清零、pbxproj 版本 grep 确认。本地无 Mac 未编译，云端构建成功（run 50965815099）。

### 仍存在的差异

- 空间版服务端图片/音频代理、设置→导出源码 ZIP：原生无等价（图片直连、B站无代理兜底、未做导出入口）。
- 安卓海报分享未做（iOS 已做）；毛玻璃为半透明近似非真背景模糊；队列上/下按钮非拖拽；歌单分页按钮非无限滚动。
- 桌面侧边栏/键盘快捷键不适用移动端。

### 未验证项

- 双端真机未验：安装覆盖、扫码登录、后台/锁屏、六源真机可播性（QQ vkey/B站 DASH/咪咕）、红心/收藏/评论等写操作（未用慕容主账号测试）、离线下载、飘雪/黑胶帧率、MV、海报。
- iOS 云端构建成功（run 50965815099，提交 bdaea225；首轮两处类型错误已修复重推）。IPA 未取回本地校验包内版本。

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
