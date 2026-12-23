# 听雪 iOS 原生版

Swift + SwiftUI 真原生重写（不是 HTML 壳）。目标机 iPhone 13 Mini / iOS 16.6，
最低部署 iOS 15.0，未签名 IPA 用巨魔 TrollStore 安装。应用名「听雪」，
bundle id `com.tingxue.app`，图标雪花 + 玫红播放三角。

## 功能

- **播放**：AVFoundation/AVPlayer，后台音频模式（`UIBackgroundModes: audio`），
  `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter` 锁屏/控制中心控制
  （播放/暂停/上下首/进度拖动/快进快退 15 秒），耳机拔掉自动暂停，来电中断恢复。
- **离线下载**：长按歌曲或播放页下载按钮，音频 + 逐字歌词 + 封面一起缓存到
  `Documents/Downloads`；没网播已下载 + 歌词。「下载」页看列表/占用/删除，
  可导入本地音频，也可从「文件」App 往听雪文件夹放音频自动扫描。
- **多源搜索**：网易云 / 酷狗 / 酷我 / B站 / QQ 并行搜，逐源状态 + 来源徽章 + 按源筛选。
- **队列/模式**：播放队列（查看/跳转/移除/加入队列），顺序/随机/单曲循环。
- **逐字歌词**：网易云 yrc 逐字高亮，lrc 逐行兜底；自动居中滚动、手动滚动不抢、点行跳转。
- **网易云账号**：扫码登录（二维码本地生成，unikey 不发第三方；MUSIC_U 只存本机钥匙串）、
  我的歌单、红心、每日推荐。底栏第五格「我的」个人主页（头像/昵称/Lv/签名/
  累计听歌/红心/歌单数/关注/粉丝、我的歌单、最近播放、听歌排行 Top5），
  设置收进主页入口。注意二维码显示在本机时要用另一台设备的网易云扫，
  或复制登录链接到网易云打开确认（后者未真机验证）。
- **外观**：全局字体寒蝉圆黑体 ChillRoundGothic（OFL 免费商用，CI 现场下载官方
  字体子集化打进包，标题/正文/按钮/列表/数字/英文统一，图标仍 SF Symbol）；
  深/浅/跟随系统主题；黑胶唱片旋转（可关）；飘雪（可关）；
  封面主导 + 单玫红强调（与网页版 style.css 同色板）；首页问候+双节倒计时+圣诞歌单卡；
  2026 冬至为北京时间 12/22 04:50（「葡萄成熟时还有 X 天」，冬至后切圣诞倒计时为主）、平安夜 12/24、圣诞 12/25。

只播公开可播内容，不解锁 VIP；不可播如实标注原因。

## 音乐来源实测（2026-12-20，VM 网络，与 Capacitor 版同接口）

| 来源 | 搜索 | 播放 | 说明 |
|---|---|---|---|
| 网易云 | ✅ https 200 | ⚠️ 公开可播才行 | 外链对 VIP/无版权跳 404 页，预检如实报错；封面 http 已升 https（实测 200） |
| 酷我 | ✅ https 200 | ✅ anti.s 返回 https mp3 | 搜索/播放均已改 https |
| B站 | ✅ https 200（需 buvid3） | ✅ dash 音频流 206 | 流带 Referer（AVURLAsset 设头） |
| 酷狗 | ⚠️ 只有 http 200，https 被远端断开 | ❌ getdata err_code 30020 | 搜索保留 http，ATS 全放行+例外域名；播放风控/付费如实报错 |
| QQ | ❌ 接口 HTTP 500 | ❌ 需 vkey | 保留代码路径，失败只标该源并显形 HTTP 码 |

真机「连不上网络」：ATS 本已全放行、接口同等请求实测全通，最常见真因是国行 iOS
「无线局域网与蜂窝数据」权限对巨魔/侧载 App 默认关闭且不弹窗。App 内「我的 → 网络」
有逐源自检 + 打开系统设置；错误按 NSURLError 码翻译并给出设置路径。

## 工程结构

```
Tingxue.xcodeproj/          手写工程（objectVersion 56，共享 scheme Tingxue）
Tingxue/
  TingxueApp.swift          入口、根视图、自定义 tab、迷你播放条、飘雪、封面组件
  Models.swift              Track/歌单/歌词模型、主题、节日文案
  API.swift                 五源搜索/播放解析/歌词/网易云账号接口
  Auth.swift                扫码登录、钥匙串、二维码本地生成
  Player.swift              AVPlayer、队列模式、锁屏控制、后台音频
  Downloads.swift           离线下载缓存、本地文件导入/扫描
  Lyrics.swift              yrc/lrc 解析、逐字歌词视图
  Views.swift               首页/搜索/歌单/收藏/我的（个人主页）/设置/排行等
  Fonts/OFL.txt             寒蝉圆黑体授权（子集 ttf 由 CI 现场生成，不入库）
  NowPlayingView.swift      正在播放、黑胶、队列
  Info.plist                后台音频、ATS 放行 http 源、文件共享
  Assets.xcassets/          AppIcon（构建时由脚本生成 PNG）、AccentColor
scripts/
  ios-native-build.sh       云端未签名构建打包 IPA（见 WORKFLOW-CHANGE.md）
  generate-icon.py          纯标准库生成 1024 图标 PNG（无 PIL 依赖）
  fetch-fonts.py            现场下载寒蝉圆黑体官方字体（OFL）子集化四档字重
```

## 构建

本机 Linux 无 Xcode，走 GitHub Actions macOS runner：见 `WORKFLOW-CHANGE.md`。
脚本产物 `release/tingxue.ipa`（与 Capacitor 版同名，workflow 回写步骤原样复用）。

## 未验证

真机联网权限放行后各源实际通断（用「我的 → 网络自检」验）、后台/锁屏、扫码 803、http 源播放、B站 Referer 流、
离线下载全流程——都需构建后真机验收，代码侧已按接口实测结果实现并如实标注失败源。
