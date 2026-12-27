# 听雪 Tingxue

> 网易云太卡，我自己做了一个。

听雪是一个第三方音乐播放器：Android 用 Kotlin + Jetpack Compose 原生开发，iOS 用 Swift + SwiftUI 原生开发，没有 WebView 壳。起因很简单——官方客户端在我的手机上太卡了，于是自己动手写了一个轻快的。

本项目与网易云音乐官方无关，不是官方客户端。听雪只播放你账号有权播放或平台公开可播的内容，不解锁 VIP、不绕过版权限制；不可播的歌曲会如实标灰并说明原因。

## 下载

- 国内直连（广州服务器，不用梯子）：
  - Android APK：http://8.138.120.54/tingxue/tingxue-1.0.17.apk
  - iOS IPA：http://8.138.120.54/tingxue/tingxue-1.0.17.ipa （需自签/巨魔等侧载方式安装，最低 iOS 15）
- GitHub Releases：见本仓库 Releases 页面

Android 最低 Android 8.0（API 26）。升级可直接覆盖安装，登录态保留。

## 功能

- 网易云扫码登录，同步歌单、红心喜欢、每日推荐、私人 FM、心动模式
- 十音源搜索：网易云 / QQ / B站 / 酷狗 / 酷我 / 咪咕 / 汽水 / 波点 / Apple Music / YT Music 分组展示，会员试听片段如实标注
- 个人主页「我的」：等级、累计听歌、红心、歌单、关注/粉丝、最近播放、听歌排行
- 逐字歌词（yrc）+ 翻译，拖动不抢滚动、停手自动回位；锁屏/通知栏逐行显示当前歌词（可关）
- 听歌报告与年度报告：Top 歌曲歌手、听歌足迹、分享海报，数据口径如实标注不编造
- 歌单导入导出（JSON/TXT）、均衡器预设、大字歌词、雪夜电台、心情选歌
- 黑胶唱片播放页、封面取色、飘雪氛围、深浅双主题
- 全局寒蝉圆黑字体（ChillRoundGothic，SIL OFL 1.1）
- 离线下载缓存、本地文件播放，没网也能听已下载
- 后台播放、通知栏/锁屏/控制中心控制、耳机键
- 倍速跨重启记忆、播放队列总时长、搜索历史单条删除
- 歌手/专辑/评论/MV、相似歌曲、歌单新建改名删除收藏

## 截图

<!-- 截图待补：把真机截图放到 docs/screenshots/ 后在此引用 -->

## 反馈

- 酷安：[联系慕容](https://www.coolapk.com/u/33918763)
- 也可以在本仓库提 Issue

## 构建

### Android（`native-android/`）

Kotlin + Compose + Media3。需要 JDK 17 与 Android SDK（compileSdk 34）。

字体子集 ttf 是二进制、不入库，构建前先生成寒蝉圆黑子集放到
`app/src/main/res/font/`（`chill_round_gothic_regular.ttf` /
`chill_round_gothic_bold.ttf`），可参考 `native-ios/scripts/fetch-fonts.py`
的下载与子集化逻辑（官方仓 Warren2060/ChillRoundGothic，OFL 1.1）。

```bash
cd native-android
./gradlew assembleRelease
```

签名密钥不在仓库里，自行配置自己的 keystore。

### iOS（`native-ios/`）

Swift + SwiftUI，最低 iOS 15。云端构建脚本 `scripts/ios-native-build.sh`
会在构建时现场生成图标与字体子集（`native-ios/scripts/fetch-fonts.py`），
产物 IPA 未签名，需自签安装。

## 说明

- 只播放公开/账号有权播放内容，不提供解锁、破解功能
- 登录凭证只保存在你自己的设备上（iOS 钥匙串 / Android 本地存储）
- 字体寒蝉圆黑体 © 其作者，SIL OFL 1.1，随包附授权文本
- 更新记录见 [UPDATE-LOG.md](UPDATE-LOG.md)
