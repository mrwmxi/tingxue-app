# 听雪 iOS IPA 构建说明（巨魔 TrollStore 路线）

目标机：iPhone 13 Mini，iOS 16.6，已装巨魔 TrollStore。无 Mac、无开发者账号，
所以走 GitHub Actions macOS runner 云编译**未签名 IPA**，巨魔安装时自动伪签名。

## 当前卡点（2026-12-20 实测）

Muse 的 GitHub 连接器已连接（账号 `mrwmxi`），但**不能创建仓库**：
`create_repository` 返回 `403 Resource not accessible by integration`
（GitHub App 集成权限不含建仓）。连接器也没有 Actions/artifact 工具，
所以 workflow 触发靠 push 自动触发、结果靠 `ipa-output` 分支回写（见下）。
账号下现有唯一仓库 `mrwmxi/mrwmxi` 是公开的个人主页仓库，**不能**往里推代码。

解除卡点只需用户手动两步（约 1 分钟，不花钱不绑卡）：

1. github.com 右上角 + → New repository，名字 `tingxue-app`，
   选 **Private**，不要勾 README/.gitignore/license（保持空仓库），Create。
2. 打开 Muse GitHub App 安装设置
   （https://github.com/apps/meta-muse-ai/installations/new ），
   把 `tingxue-app` 加入 Muse 可访问的仓库列表。

之后 agent 用连接器 snapshot push 推送工程（文件清单：`.gitignore`、
`.github/workflows/ios.yml`、`README.md`、`capacitor.config.json`、
`docs/ios-build.md`、`index.html`、`package.json`、`package-lock.json`、
`public/icon.svg`、`scripts/ios-build.sh`、`src/*`、`vite.config.js`；
排除 `node_modules/`、`dist/`、`.toolchain/`、`release/`、`android/`），
push 到 `main` 即自动触发构建，再从 `ipa-output` 分支取回 IPA 分片拼装校验。

## 一键构建

- 仓库（私有）：`mrwmxi/tingxue-app`（待用户按上一步创建），workflow：`.github/workflows/ios.yml`
- 触发：push 到 `main`（改 docs/README 除外）自动触发；或 GitHub 网页
  Actions 页手动 Run workflow（workflow_dispatch）。
- 构建脚本：`scripts/ios-build.sh`，流程：
  1. `npm ci` → `npm run build`（Vite 产出 `dist/`）
  2. CI 内临时装 `@capacitor/ios@^6.2.0`（不写仓库 package.json，避免与安卓线冲突）
  3. `npx cap add ios` 生成原生工程，部署目标抬到 iOS 15.0，`npx cap sync ios`（含 pod install）
  4. 注入 Info.plist：`UIBackgroundModes = [audio]`（后台播放）、
     `CFBundleDisplayName = 听雪`、ATS 整体放行（酷狗/酷我等源有 http 接口与音频流，
     侧载无审核；若以后上架必须收紧为域名例外）
  5. 图标：`public/icon.svg` 经 sharp 转 1024 PNG，按 AppIcon.appiconset 的
     Contents.json 生成各尺寸
  6. `xcodebuild ... CODE_SIGNING_ALLOWED=NO` 未签名构建，
     打包 `Payload/Tingxue.app` 成 `release/tingxue.ipa`（bundleId `com.tingxue.app`）
- 产物两条取回路线：
  1. Actions artifact `tingxue-ipa`（网页下载，保留 30 天）；
  2. 孤儿分支 `ipa-output`：成功时 IPA 的 base64 分片在 `chunks/part-*`
     （每片 700KB，可经 Muse GitHub 连接器 get_file_contents 取回，
     `cat part-* | base64 -d > tingxue.ipa`，用 `tingxue.ipa.sha256` 校验），
     失败时 `build-log-tail.txt` 是日志尾部；`status.json` 记状态/run/sha。
     这条是因为连接器没有 Actions/artifact 工具。取回后该分支可删。
- 费用：私有仓库 Actions 免费额度内 macOS 分钟按 10 倍扣，一次构建约
  5–15 分钟 ≈ 50–150 额度分钟；不绑卡、超额只会停跑不会扣钱（以 GitHub 账单设置为准，
  建议确认 spending limit 为 0）。

## 安装到手机

1. IPA 传到 iPhone（隔空投送/文件 App/网盘均可）。
2. 用巨魔 TrollStore 打开 IPA 安装（巨魔会自动 ldid 伪签名；未签名包可装）。
3. 首次打开在 App 内重新扫码登录网易云（登录态不跨设备同步）。
4. 真机必验：后台/锁屏继续播放、锁屏控制、封面加载、http 源（酷我）播放、
   B站流 Referer 问题（见 README 已知问题）、扫码 803 cookie 提取。

## iOS 媒体控制（Now Playing / 远程控制）

现状（第一版 IPA）：

- 已注入 `UIBackgroundModes: audio`，这是后台继续播放的必要条件。
- JS 侧 `src/native.js` 的 `mediaBridge` 已用浏览器 MediaSession API
  （setMetadata/setHandlers/setPlaybackState），player.js 调用点不变。
- WKWebView（iOS 15+）对 `<audio>` 播放有系统级 Now Playing 支持，
  MediaSession 元数据可能直接映射到锁屏/控制中心。**未真机验证**，
  先装第一版看锁屏表现再决定是否加原生插件。

若锁屏无控制或切歌键不灵，升级路线（二选一）：

1. **自写极简本地插件（推荐，免费无依赖）**：在 `ios/App/App/` 加一个
   Capacitor Swift 插件，JS 侧 mediaBridge 改调插件同名方法：
   - `AVAudioSession.sharedInstance().setCategory(.playback)` + `setActive(true)`
   - `MPNowPlayingInfoCenter.default().nowPlayingInfo` 写标题/歌手/专辑/封面
     （MPMediaItemArtwork）/时长/已播/速率，`playbackState` 同步
   - `MPRemoteCommandCenter.shared()` 注册 play/pause/nextTrack/previousTrack/
     changePlaybackPosition，事件回传 JS 调 player
   - 注入方式：CI 里把 Swift 文件拷进 `ios/App/App/` 并 patch
     `project.pbxproj` 加入 App target（或改用 Capacitor 本地插件目录结构
     `plugins/tingxue-media/` + podspec，cap sync 自动接入，后者更稳）。
   - 骨架未写、未验证；做时需一轮 CI 构建 + 真机锁屏验收。
2. **现成插件**：`@capgo/capacitor-media-session` 功能对口
   （setMetadata/setActionHandler/setPositionState，iOS 走 MPNowPlayingInfoCenter），
   但 2026-12 查到是 14 天试用后付费，且大版本跟 Capacitor 大版本走
   （本工程 Capacitor 6 需找对应旧版），与「不花钱」冲突，不推荐。
   `@capgo/capacitor-native-audio` 免费但换掉整个播放引擎（AVPlayer），
   改动面大、混源队列要重接，作为备选记录，不先用。

## 备选云 Mac 路线（GitHub 不可用时，均未注册/未绑卡）

- GitHub Actions 是当前首选：已连接账号、私有仓库、免费额度够用。
- 其他免费 macOS CI（Codemagic 免费档、Bitrise 免费档、CircleCI macOS 等）
  多数需要新注册账号、绑 GitHub 授权或有分钟/并发限制；按约束不自行注册，
  需要时由用户决定并亲自授权。workflow 脚本 `scripts/ios-build.sh` 与 CI 平台无关，
  迁移只需把 yaml 换成对应平台配置、macOS 镜像上跑同一脚本。

## 已知风险

- Capacitor 6 + 最新 Xcode（macos-latest）的兼容性未经验证，构建失败先看
  `ipa-output` 分支的 `build-log-tail.txt`。
- CocoaPods 在新 runner 镜像上若被移除，脚本会自动 `brew install cocoapods`（慢）。
- 未签名 IPA 只能巨魔装；普通侧载（AltStore 等）需另行签名，不在本路线内。
- 启动图仍是 Capacitor 模板默认，未做深色 #141017 定制（后续迭代）。
