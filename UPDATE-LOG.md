# 听雪 · 更新日志

## 1.0.25（2027-01-02）

每日自动更新一轮：队列后面剩余时长、队列行单曲时长、当前歌状态标识（双端）。双端 1.0.25/125。

- 后面剩余时长：队列操作行左侧「后面还有 X 首」后加还要播多久（如「· 约 48 分」），只累加已知时长、有未知标「约」，全未知只显示首数；文案单行省略、操作按钮内边距收紧，窄屏不挤按钮。双端抽 fmtDuration 共用口径（安卓 Model.kt、iOS Models.swift），fmtQueueDuration 改为其前缀版、显示不变。
- 队列行单曲时长：每行歌手后带时长（如「歌手 · 3:45」），未知时长不显示、不编造。双端 QueueSheet/QueueView。
- 当前歌状态标识：当前行加「正在播放 / 已暂停 / 加载中」小胶囊，暂停或加载时不用只靠高亮猜状态；iOS 保留播放律动条。双端 QueueSheet/QueueView。
- Android 本地构建成功：release/tingxue-native-1.0.25.apk 17,713,912 字节，sha256 dddf7bff2a4b4fef5676f0fcf5eb8c860efa091d07d813a7855d32e3283548ee，aapt 核对 125/1.0.25、minSdk 26，apksigner 证书 SHA-256 与 1.0.24 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.25/125；推送后云构建结果随下一轮补记。

真机未验：后面剩余时长与窄屏省略、队列行时长、当前歌状态胶囊观感、iOS 云构建与真机安装。

## 1.0.24（2027-01-01）

每日自动更新一轮：队列清后续、队列后面剩余首数（双端）。双端 1.0.24/124。

- 清后续：当前歌之后有曲目时队列操作行出现「清后续」，移除当前歌之后的全部曲目、只留已播与当前歌，播放不中断；iOS 清后提示清掉首数。安卓新增 CLEAR_UPCOMING 自定义命令（Playback/PlaybackService/PlayerScreen），iOS Player.clearUpcoming + QueueView。与 1.0.23「清已播」对称。
- 后面剩余首数：队列操作行左侧显示「后面还有 X 首」（当前歌之后的首数），当前歌是末首时不显示，操作按钮仍右对齐。双端 QueueSheet/QueueView。
- Android 本地构建成功：release/tingxue-native-1.0.24.apk 17,713,088 字节，sha256 db01b637cc4786a3d4b91b8a65502ed8f25e2970913abae5779490f68ba37757，aapt 核对 124/1.0.24、minSdk 26，apksigner 证书 SHA-256 与 1.0.23 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.24/124；已推送仓库（aa02488），iOS 云构建成功（run 53111558293，ipa-output status.json sha 一致）；本句补记随下一轮入库。

真机未验：清后续手感与当前曲保留、后面剩余首数显示、iOS 云构建与真机安装。

## 1.0.23（2026-12-31）

每日自动更新一轮：队列打乱、清已播、收藏总时长，队列整理操作单独一行（双端）。双端 1.0.23/123。

- 队列打乱：播放队列新增「打乱」（队列多于两首才显示），当前正在播的那首留在原位、其余打乱，播放不中断；iOS 打乱后 toast 提示。安卓新增 SHUFFLE_QUEUE 自定义命令（Playback/PlaybackService/PlayerScreen），iOS Player.shuffleQueue + QueueView。
- 清已播：当前歌之前有已播曲目时队列头部出现「清已播」，移除当前歌之前的曲目、当前歌变队首，播放不中断；iOS 清后提示清掉首数。安卓新增 CLEAR_PLAYED 自定义命令，iOS Player.clearPlayed。
- 队列操作行：倒序/打乱/去重/清已播挪到队列头部第二行右对齐，不再和标题信息胶囊挤同一行，窄屏不压按钮；清空留在第一行（空队列不显示）。
- 收藏总时长：收藏页本地收藏注脚后加总时长，未知时长标「约」不冒充全量，与最近播放/离线下载口径一致。安卓收藏页副标题、iOS CollectionView/FavoritesView 共用 collectionSubtitle。
- Android 本地构建成功：release/tingxue-native-1.0.23.apk 17,712,680 字节，sha256 57a28da37d9d300fbb87400227b0ee2b629e21df6e6b15385b1162d84c8dbe0b，aapt 核对 123/1.0.23、minSdk 26，apksigner 证书 SHA-256 与 1.0.22 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.23/123；首推云构建失败（collectionSubtitle 与 1.0.21 的 downloadsNote 缺 @MainActor，Xcode 26 严格并发报错；ipa-output status.json 显示 1.0.22 那轮实际也是 failure，1.0.22 日志里「云构建成功」记错，特此更正），两处补 @MainActor 后同版本修复重推（604c745），iOS 云构建成功（run 52931438687，ipa-output status.json sha 一致）；本句补记随下一轮入库。

真机未验：队列打乱/清已播手感与当前曲保留、队列操作行窄屏观感、收藏总时长显示、iOS 云构建与真机安装。

## 1.0.22（2026-12-30）

每日自动更新一轮：队列倒序、最近播放首数与总时长、iOS 最近播放口径对齐安卓（双端）。双端 1.0.22/122。

- 队列倒序：播放队列头部新增「倒序」（队列多于一首才显示），整队反转、当前正在播的那首位置同步换算、播放不中断；iOS 倒序后 toast 提示。安卓新增 REVERSE_QUEUE 自定义命令（Playback/PlaybackService/PlayerScreen，队列头部信息胶囊改可收缩防窄屏挤压按钮），iOS Player.reverseQueue + QueueView。
- 最近播放注脚：最近播放页副标题后加「X 首 · 总时长」，未知时长标「约」不冒充全量，随账号数据回来刷新。双端复用 fmtQueueDuration（安卓集合页 kind=recent、iOS RecentView recentSubtitle）。
- iOS 口径对齐安卓：本机最近播放上限 30→50 首（安卓本就 50），首页「最近听过」4→5 首（安卓本就 5）。
- Android 本地构建成功：release/tingxue-native-1.0.22.apk 17,711,108 字节，sha256 b44cfed0ae705cd8ed1cbc393832b233c1441390955574586518f3bf1fc16cff，aapt 核对 122/1.0.22、minSdk 26，apksigner 证书 SHA-256 与 1.0.21 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.22/122；已推送仓库（2edd586），iOS 云构建成功（ipa-output status.json sha 一致）；本句补记随下一轮入库。
- 1.0.21 iOS 云构建核查（2026-12-30）：ipa-output status.json 仍为 1.0.19 的 abc2a1d success，1.0.20/1.0.21 构建均未回写（疑 runner 未抢到），无 1.0.20/1.0.21 IPA；本轮 1.0.22 推送一并重触发云构建，不再单独补旧版。

真机未验：队列倒序手感与当前曲保留、最近播放注脚显示、iOS 云构建与真机安装。

## 1.0.21（2026-12-29）

每日自动更新补做一轮：队列去重、离线下载总时长、本地音乐首数与总时长（双端）。双端 1.0.21/121。

- 队列去重：播放队列有重复歌曲时头部出现「去重」，同曲只留一首，当前正在播的那首必留、播放不中断；iOS 去重后提示移除首数。安卓新增 DEDUPE_QUEUE 自定义命令（Playback/PlaybackService/PlayerScreen），iOS Player.dedupeQueue + QueueView。
- 离线下载注脚：双端统一「X 首 · 大小 · 总时长」，未知时长标「约」不冒充全量；iOS 此前只有首数，现补大小（新增 fmtSize 对齐安卓口径）与总时长，收藏页与本地页两处一致。
- 本地音乐注脚：安卓「本地音乐」标题旁补首数与总时长，iOS「本机文件」注脚补总时长，双端一致。
- Android 本地构建成功：release/tingxue-native-1.0.21.apk 17,710,428 字节，sha256 4c28c01656f92512972be44b2a25c13d44b5f874aba20d4432b9e9bed7087829，aapt 核对 121/1.0.21、minSdk 26，apksigner 证书 SHA-256 与 1.0.20 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.21/121；已分三批推送（27fe4ea/6aa2b2a/be9a82a），云构建排队逾 25 分钟未回写（疑 runner 未抢到），本补记重触发后仍逾 15 分钟未回写，再次补记重触发，成功后随下一轮确认。
- 1.0.20 iOS 云构建核查（2026-12-29）：ipa-output status.json 仍为 1.0.19 的 abc2a1d success，1.0.20 提交 b358e40 的构建未回写（疑 runner 未抢到被取消），无 1.0.20 IPA；本轮 1.0.21 推送一并重触发云构建，不再单独补 1.0.20。

真机未验：队列去重手感与当前曲保留、下载/本地注脚显示、iOS 云构建与真机安装。

## 1.0.20（2026-12-28）

每日自动更新一轮：队列打开定位当前歌、歌单详情总时长、睡眠定时剩余时间（双端）。双端 1.0.20/120。

- 队列定位当前歌：打开播放队列直接滚到正在播的那首，不用在大队列里从头翻。安卓 LazyColumn 初始下标定位（remember 无条件前置、下标钳制）；iOS 先把显示条数扩到包含当前下标再 ScrollViewReader 滚到居中（此前当前歌在 100 首之后根本不在列表里）。
- 歌单详情总时长：头部「X 首」后加总时长，已加载曲目累加，未加载完或有时长未知标「约」，不冒充全量。双端复用 fmtQueueDuration（安卓歌单详情、iOS subtitle）。
- 睡眠定时剩余：安卓「更多」里睡眠定时标题旁加剩余时间胶囊（每秒刷新，「播完这首」如实显示），并修掉定时档位 chip 全部无描边的歧义（此前 15/30/45/60 全算选中）；iOS 睡眠菜单顶部加当前状态行（还剩分:秒 / 播完这首就停）。
- Android 本地构建成功：release/tingxue-native-1.0.20.apk 17,709,316 字节，sha256 8d7ee77b9a6c601dccaaaec1c85207bc0ffea291fb10011d6ff9772fbec5f58f，aapt 核对 120/1.0.20、minSdk 26，apksigner 证书 SHA-256 与 1.0.19 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.20/120；补推成功（提交 b358e40，2026-12-28），云构建排队逾 17 分钟未回写（疑 runner 未抢到），本补记重触发后仍逾 15 分钟未回写，再次补记重触发，成功后随下一轮确认。

真机未验：队列定位滚动手感（尤其 iOS 大队列）、歌单总时长显示、睡眠剩余刷新、iOS 云构建与真机安装。

## 1.0.19（2026-12-27）

每日自动更新一轮：安卓倍速跨重启记忆、队列总时长、搜索历史单条删除（双端）。双端 1.0.19/119。

- 倍速记忆：安卓此前重启回 1x（iOS 早已记忆），现存本机并在服务启动恢复、初始状态同步；双端统一只接受 0.75–2 档位范围，脏值回 1x。安卓 `Store.playRate` + `PlaybackService`，iOS `Player.swift` 恢复时钳制。
- 队列总时长：播放队列头部在「X 首 · 模式」后加总时长（如「总时长 1 小时 23 分」），只累加已知时长，有未知时长时标「约」，全未知不显示。双端 `fmtQueueDuration`（安卓 `Model.kt`、iOS `Models.swift`）+ 队列页。
- 搜索历史单条删除：历史词 chip 右侧加小 ×，点删一条并落盘，不必整表清空；点词本身仍直接搜索。双端搜索页 + FlowChips。
- Android 本地构建成功：release/tingxue-native-1.0.19.apk 17,708,044 字节，sha256 905d43138da02717c11edd67dda1f50b9bfcabd9c5a9953ebb462cd5a907c52a，aapt 核对 119/1.0.19、minSdk 26，apksigner 证书 SHA-256 与 1.0.18 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：改动文件括号平衡自查、pbxproj 两处配置均 1.0.19/119；首推云构建 run 52105584465 被取消（runner 未抢到），本补记重触发（run 52109203285 亦未回写，再次补记重触发，run 52113943170 亦未抢到 runner，再补记 abc2a1d 后云构建 run 52122057515 成功，IPA 已拼装校验 1.0.19/119 并上国内直连 tingxue-1.0.19.ipa；本句随下一轮入库）。安卓包已上国内直连 http://8.138.120.54/tingxue/tingxue-1.0.19.apk（curl 200，sha256 一致）。

真机未验：倍速重启恢复、队列总时长显示（尤其大队列/未知时长）、历史单删手感、iOS 云构建与真机安装。

## 1.0.18（2026-12-26）

每日自动更新一轮：春节节日文案（双端）、安卓关于页版本号改读包内、仓库 README 更新。双端 1.0.18/118。

- 春节文案（双端一致）：除夕「除夕快乐」、正月初一「新春快乐」、元宵「元宵快乐」当日问候；元旦过后（1/2 起）31 天内首页倒计时「距春节还有 X 天」，12 月不加避免与新年倒计时挤一行。正月初一只列已查证年份（2027-02-06 / 2028-01-26 / 2029-02-13 / 2030-02-03，中国时区口径），表外年份不猜不显示。安卓 `UiCommon.kt` festivalCards、iOS `Models.swift` festivalBanner 同步改，冬至/圣诞/跨年逻辑不动。
- 安卓设置→关于版本号改读包内 versionName，不再写死（此前每版手改、易过期）；iOS 本就读 Bundle 版本。
- 仓库 README：下载链接更新到 1.0.17 双端直连（curl 200 核对）、功能列表补十音源/锁屏歌词/听歌与年度报告/导入导出等现功能。
- Android 本地构建成功：release/tingxue-native-1.0.18.apk 17,705,964 字节，sha256 efd879ee8b4bab0b3d4cdc760283b2acf3b577f633c984fd96ed3ac8726ee1ab，aapt 核对 118/1.0.18、minSdk 26，apksigner 证书 SHA-256 与 1.0.17 一致可覆盖；包内无密钥类文件。每日轮次不发包，APK 只留本地 release/。
- iOS 本地无 Xcode 未编译：Models.swift 括号平衡自查、pbxproj 两处配置均 1.0.18/118；已推送仓库（160dc5c），iOS 云构建成功（run 51929893090，ipa-output status.json sha 一致）；本句补记随下一轮一并入库。

真机未验：春节文案在 1/2–2/20 的实际显示、关于页版本号显示、iOS 云构建与真机安装。

## 1.0.17（2026-12-25）

年度报告。双端 1.0.17/117。

- 新增年度报告（个人主页/听歌报告/设置入口）：听歌时长、Top 歌曲与歌手、12 个月热力、年度关键词、分享海报（1080×1440，可分享/存相册）。
- 数据口径如实标注、不编造：账号侧用网易云累计听歌排行（全部时间口径，不冒充「今年」），时长为播放次数×歌曲时长的估算值并写明「估算」；12 个月热力用本机听歌足迹（1.0.16 起记录），无记录月份显示为空并注明不代表没听歌；关键词全部由真实数字派生并附依据，无数据时空状态、不造数字。昵称取账号真实昵称，文案不写死任何人名字。
- Android APK：release/tingxue-native-1.0.17.apk，17,705,368 字节，sha256 fb4b1823a83f898b0d52b16c9a954a4bd32adb0a5500c7aefd6c6f8cfb55a3b0。
- 含 1.0.16 全部功能与 1.0.15 锁屏歌词、十音源。

真机未验：年度报告数据观感、海报分享/存相册、iOS 云构建与真机安装。

## 1.0.16（2026-12-25）

功能加多+花里胡哨+原创。双端 1.0.16/116。

- 听歌报告、歌单导入导出（JSON/TXT）、均衡器预设（安卓真挂系统EQ；iOS如实标注未生效）、大字歌词、歌曲信息。
- 炫彩（设置可关）：封面取色流动、频谱律动条、歌词粒子飘雪、黑胶唱针增强、节日彩蛋。
- 原创：雪夜电台、心情选歌、听歌足迹（本地真实记录，不编造旧数据）。
- 含 1.0.15 锁屏歌词与十音源。

真机未验：特效观感帧率、EQ听感、导入匹配、iOS云构建。

补记：修复提交 012ba8e 云构建排队逾 25 分钟未回写（疑 runner 未抢到），日志补记重触发。

## 1.0.15（2026-12-25）

锁屏歌词 + 音源大扩充。双端 1.0.15/115。

- 锁屏显示歌词（默认开，设置→后台播放可关）：iOS 锁屏副行逐行显示当前歌词（歌手·专辑挪到专辑行）；安卓通知栏/锁屏媒体副行同步。
- 新增汽水音乐：搜索/播放/逐字歌词，免费歌完整、会员歌官方试听片段明确标注、不可下载冒充完整。
- 新增波点音乐：搜索/播放/歌词，会员歌试听标注。
- 咪咕接口修复（新 H5 路由+播放解码），境外网络可能搜空，需大陆真机验。
- 新增 Apple Music（官方 30 秒试听标注）、YT Music（可搜、未登录不可播标灰说明，点播真试）。
- Spotify 无未登录搜索路线，未接入（将来开发者应用/OAuth 可再接）。
- 每源设置开关，新源老用户默认开一次。

真机未验：锁屏逐行观感、各新源真机播放、咪咕大陆网络。

## 1.0.14（2026-12-24）

每日自动更新一轮：跨年节日文案（双端）、安卓歌词海报（补齐 iOS 已有）、安卓歌单详情自动加载更多（对齐 iOS）。双端升 1.0.14（Android versionCode 114 同证书可覆盖；iOS MARKETING_VERSION 1.0.14 / 114）。已推送仓库（e76e03b）；iOS 云构建首推 run 51566641947 因 runner 未抢到被取消，补记重新触发（run 51571663416 再次因 runner 未抢到取消，再次补记重触发（run 51574308556 第三次 runner 未抢到取消，第四次重触发））；APK 已上传广州服务器 http://8.138.120.54/tingxue/tingxue-1.0.14.apk（curl 200，sha256 一致）。

### 跨年节日文案（双端）

- 新增当日问候：12/31「跨年夜快乐」（副文案「旧年最后一晚，陪你把歌听到新年」）、1/1「元旦快乐」（副文案「新年第一天，从一首好歌开始」），双端文案一致；安卓 `UiCommon.kt` festivalCards、iOS `Models.swift` festivalBanner 同步改，冬至/平安夜/圣诞逻辑不动。
- 圣诞过后（12/26 起）倒计时显示「距新年还有 X 天」（到次年 1/1，12/26–30 显示，12/31 当天问候优先、倒计时为空）；12 月上旬不加新年段，仍只有冬至/圣诞两段，不三段挤一行。安卓 showDual/countdown 由 parts/todayGreeting 派生，12/26–1/1 自动为真、1/2 起恢复无节日态（逻辑逐日核对过）。

### 安卓歌词海报（新增 Poster.kt，补 1.0.7 未做项）

- 播放页底部动作区新增常驻「海报」入口（评论/相似/MV/海报/更多最多五等分，非网易云歌曲同样显示，同 iOS）；生成中标签变「生成中」并禁用防重复点击。
- 1080×1440 Canvas 绘制，版式对齐 iOS makePoster：深底 #0F1013、封面放大氛围底（alpha .45 + 黑 .45 压暗）、800×800 圆角主封面（无描边）、底部玫红「听雪」；安卓多带当前歌词行前后各一行（翻译紧跟当前行），拿不到歌词时只放大显示歌名/歌手。字体用寒蝉圆黑两字重，子集外字形系统回退。
- 封面异步下载（Coil，本地下载封面优先），失败/无封面用玫红→墨色渐变 + 同心圆兜底，不崩。绘制/保存全在 IO 线程，结果 toast。
- 保存不新增危险权限：API 29+ 走 MediaStore 写 Pictures/听雪（免权限，IS_PENDING 两段提交，失败删残留行）；API 26–28 不申请 WRITE_EXTERNAL_STORAGE，存应用专属外部 Pictures/听雪 并发媒体扫描广播让相册收录。文件名「听雪-歌名-时间戳.jpg」，JPEG 92。

### 安卓歌单详情自动加载更多

- 歌单详情 footer 滑入组合区即自动触发 onLoadMore（对齐 iOS onAppear），不再必须手点；加载中 footer 显示转圈 +「已加载 X / Y」。
- 防重复：loading 中不触发、已加载完 footer 不出现、搜索过滤态 footer 不存在故不触发；同一已加载数只自动触发一次，加载失败/去重后数量未涨时不连环重试。底部「继续加载更多」按钮保留作手动兜底（自动触发失败时可点重试，成功后自动加载恢复）。

### 构建校验

- Android：本地构建成功（`cd android && ./build-apk.sh`，产物名由 versionName 派生），release/tingxue-native-1.0.14.apk 17,589,980 字节，sha256 33f55acbfe36e8398344d5f5245eac0bb3397f8e1a7ffbc9471c08cde71dbc4c，aapt 核对 114/1.0.14、minSdk 26，apksigner v2 验证通过、证书 SHA-256 与 1.0.13 一致可覆盖安装；包内无密钥与个人信息（仅 gradle app-metadata.properties）。
- iOS：本地无 Xcode 未编译；括号平衡自查（9 个 Swift 文件 {}()/[] 全部配平）、引用一致性核对（festivalBanner 改动只用既有 cal/y/m/d 变量），pbxproj 两处配置均 1.0.14/114，工程内旧版本号 grep 清零（仅剩历史注释里的版本号与 UPDATE-LOG 旧条目）。

### 未验证项

- 真机未验：跨年文案在 12/26–1/1 的实际显示、海报生成/保存到相册的观感与各 API 版本路径（尤其 API 26–28 应用专属目录进相册效果）、五等分底部动作区窄屏观感、歌单自动加载的滚动手感与触发时机。未用主账号测任何写操作。

## 1.0.13（2026-12-23）

iOS 云构建首推（f50a012，run 51280001742）因 GitHub macOS runner 未抢到（job was not acquired by Runner / Internal server error）未实际运行，ipa-output 未回写；补记推送 f9b087a 重新触发，run 51285934871 成功回写。IPA 取回拼装校验：9,752,513 字节，sha256 0c53fe8a5e3a8cd71875771762ada4c3775bb7d06fc1811032d1b13dbf304d89 与云端一致，显示名听雪、1.0.13/113、UIBackgroundModes 含 audio、最低 iOS 15.0，寒蝉圆黑四字重 + OFL.txt 进包；已上传广州服务器 http://8.138.120.54/tingxue/tingxue-1.0.13.ipa（curl 200，服务器 sha256 一致）。真机未验。

同步空间版新功能到原生安卓：个人主页「我的」、全局寒蝉圆黑字体、听歌排行修复、二级页单滚动。Android versionCode 113 / 1.0.13，同证书可覆盖安装；未推送仓库、未上传服务器（父级统一处理），iOS 未改。

### 个人主页「我的」

- 底部 Tab 第五格由「设置」改为「我的」，设置收进主页右上角齿轮与主页入口行（二级页，功能不丢）；各页头像点击也进「我的」。
- 登录后显示真实头像、昵称、Lv 等级、签名（user/detail），统计行：累计听歌 / 红心收藏 / 歌单数 / 关注 / 粉丝，均为真实接口数据；下方我的歌单（前 6 + 查看全部）、最近播放（账号同步，本地兜底）、听歌排行 Top 5。
- 未登录显示「你好，请先登录」+ 扫码登录入口，设置入口仍可达。文案不写死任何人名字。

### 全局字体寒蝉圆黑

- 寒蝉圆黑体 ChillRoundGothic Regular/Bold 两字重，官方仓 Warren2060/ChillRoundGothic，SIL OFL 1.1 免费商用，授权全文随包 `assets/fonts/OFL.txt`。
- 子集化：GB2312 全部汉字/符号 + 拉丁/假名/标点 + App 文案用字，约 7,943 字形/字重，`res/font/` 两文件共约 6.6MB（APK 内压缩后约 +3.7MB）；生僻字走系统字体回退。
- Compose Typography 全字阶 + 全局默认 TextStyle 统一字体族：标题、正文、按钮、列表、数字、英文一致。

### 听歌排行修复

- 封面真实显示：曲目封面多字段兜底（al.picUrl/blurPicUrl、album.picUrl、song.picUrl/cover），排行缺封面的用歌曲详情回填；专辑内曲目用专辑封面兜底；封面/头像加载失败落占位图标不留空白。
- 播放次数独立字段（不再拼进专辑名），排行行左侧名次、右侧固定 64dp 次数列，歌名列收缩省略不与次数重叠；去掉粉色横条，分隔线为中性极淡色。排行行红心收进「更多」菜单。

### 二级页单滚动

- 歌单详情、集合页（排行/每日/最近/相似）、歌手、专辑、圣诞、个人主页整页只留一个 LazyColumn 滚动容器，头部/曲目/页脚都是它的 item；歌单列表数百个歌单逐行懒加载。大歌单只组合可见行，不再全量 forEach。
- 其余页面（首页/搜索/收藏/设置/评论）排查为单滚动容器、无嵌套纵滚，未改结构。

### 构建校验

- Android：本地构建成功，release/tingxue-native-1.0.13.apk 17,580,300 字节，sha256 d6b5a023ccf56a418954532a59ee8bc5d8fd6734da1d642db4b99370b7602240，113/1.0.13，apksigner v2 验证通过、证书与 1.0.12 一致可覆盖；包内含两字重字体与 OFL 授权，无密钥与个人信息。

### 未验证项

- 真机未验：「我的」主页真实账号数据观感、寒蝉圆黑全局观感与生僻字回退、排行封面/次数列、二级页滚动手感。未用主账号测任何写操作。

## 1.0.12（2026-12-22）

慕容报告安卓点歌词预览条闪退，堆栈 IndexOutOfBoundsException: Index -1（Compose Stack.pop / ComposerImpl.exitGroup / recompose）；另补充歌词拖动手感奇怪、加反馈联系方式、图标先设计预览待他批准。安卓优先、iOS 同步反馈入口与歌词拖动，双端升 1.0.12（Android versionCode 112 同证书可覆盖；iOS MARKETING_VERSION 1.0.12 / 112）。图标慕容选定音乐方案三（白底玫红播放圆盘压墨色音符、浅粉雪花点缀），双端已换新图标进包。

### 歌词条闪退修复（安卓）

- 根因：多处 @Composable 提前 return 后面跟着 remember，条件翻转时同一组合位置 group/槽位结构突变，旧版 Compose runtime recompose 时栈失衡。触发路径正是点歌词条：LyricsView 歌词为空时提前 return、rememberLazyListState 等只在有歌词时组合，歌词加载完成空→有即翻转。
- 修复：LyricsView remember/effect 全部无条件前置、空/有歌词改 if/else 对称分支；PlayerScreen/MiniPlayer 改外层空判断+内容层（track 非空、remember 无条件）；歌单页 q/showCreate remember 前置到打开歌单分支之前；歌手/专辑页 return@Column 改 if/else；SnowOverlay 去掉提前 return、enabled 只控制动画与绘制。队列 LazyColumn key 改 index+key 防同曲重复 key。
- 代码层修复，真机未验：点歌词条展开、点「歌词」、返回不崩待慕容上机确认，不声称已实测修复。

### 歌词拖动手感（双端）

- 安卓：此前 holdUntil 只在拖动开始设 +2.5s，拖久自动居中动画与手指抢滚动。改 snapshotFlow 持续跟踪拖动，拖动期间绝不自动滚，停手 2.5s 后平滑回位当前行；回位 effect 用 rememberUpdatedState 取最新行。
- iOS：拖动中每帧写 @State 整页重绘发涩，改为节流写入，停手约 2.5s 回位。

### 反馈入口（双端）

- 设置→关于新增「反馈联系慕容（酷安）」，点击打开 https://www.coolapk.com/u/33918763 。安卓关于页版本文案由写死 1.0.10 改 1.0.12。

### 图标换新（慕容选定音乐方案三）

- 白底 + 浅粉色块/雪花点缀 + 墨色音符 + 玫红播放圆盘（白播放三角顶点圆点），粗线条小尺寸一眼识别。
- 安卓：adaptive 前景矢量重绘（主体落安全区）+ 背景改白粉、各密度 mipmap 与 round 图标重生成、通知小图标换音符圆盘剪影。
- iOS：AppIcon-1024 重生成，generate-icon.py 同步新几何（纯标准库 CI 现场生成）。

### 构建校验

- Android：本地构建成功，release/tingxue-native-1.0.12.apk 13,832,266 字节，sha256 e0146807a35a8621414d2f6db6540dc85054048986d1c1f6de44345886f8be2f（含新图标重打），112/1.0.12，同证书可覆盖；包内无密钥与个人信息，可公开分发。
- iOS：本地无 Xcode 未编译；首推提交 492e841 云端构建 run 50995875801 成功（status.json sha 一致），换图标后重推再验；IPA 未取回本地校验。mipmap/AppIcon PNG 为二进制未入库，仓库重建靠 adaptive 前景矢量 + generate-icon.py。

### 未验证项

- 双端真机未验：点歌词条/展开/返回是否还闪退、歌词拖动手感、反馈入口跳转、新图标桌面观感。

## 1.0.11（2026-12-22）

慕容装 1.0.10 发截图：首页标题行贴状态栏太靠上（四个主页面都要改）；播放页歌词条太突兀太奇怪；系统媒体控件（桌面通知卡/控制中心）上一首下一首没反应。本轮安卓优先、iOS 同步，双端升 1.0.11（Android versionCode 111 同证书可覆盖；iOS MARKETING_VERSION 1.0.11 / 111）。

### 顶部留白（双端）

- 安卓根因：五页 Spacer 修饰符顺序写反，height(24.dp).statusBarsPadding() 把总高钉死、状态栏 inset 被吞，标题与状态栏同排。抽 TopSafeSpacer，首页/搜索/歌单/收藏/设置统一状态栏 inset + 20dp（空间源码 pt-4 + pt-1）。底部迷你条/Tab 为 navigationBarsPadding + 8dp，检查无误未改。
- iOS：15 个主页容器页顶距改 TX.pageTopPadding=20（安全区外）；底部迷你条/Tab 8pt 叠在 home indicator 安全区上，与空间版 pb-safe + mb-2 一致。

### 歌词预览条重做（双端，照空间源码 lyricPreview/renderWords）

- 去白底实条与硬白块：安卓半透明玻璃（浅白 .30 / 深白 .06）+ 极淡描边无投影；iOS ultraThinMaterial 真毛玻璃 + 渐变染色 + 高光描边。
- 逐字高亮只变文字色（唱完 accent / 正在唱 / 未唱 38%），无底色块；当前行可两行不硬截英文，翻译/下一行省略，展开入口独立柔色块不挤行尾。

### 系统媒体控件上下首没反应（双端各查根因）

- 安卓：QueuePlayer 只覆写 getAvailableCommands 宣称支持上下曲，未覆写 isCommandAvailable，ForwardingPlayer 转发给单曲 timeline 的 ExoPlayer，系统控件走标准命令被判不可用（App 内自定义 SessionCommand 绕过了检查故只有外部坏）。isCommandAvailable 对齐、标准命令 play/pause/seekTo/seekBack/seekForward/stop/seekToNext/seekToPrevious 全部转发服务统一入口，onConnect 放行标准命令、自定义命令只给自家 App，onMediaButtonEvent 接管耳机/蓝牙/系统媒体键。
- iOS：skipForward/skipBackward（±10 秒）顶替锁屏上下首位置，删除并禁用；六个远程命令显式启用；重启恢复队列即发 NowPlaying、切歌即同步锁屏、倍速真实值。

### 构建校验

- Android：本地构建成功，release/tingxue-native-1.0.11.apk 13,875,446 字节，sha256 6fa7ea314d271d8c66d85375d5209123f9726785199adfe8adbfa08a942ae4ed，111/1.0.11，apksigner v2 通过、证书与 1.0.10 一致可覆盖；包内无密钥与个人信息，可公开分发。
- iOS：本地无 Xcode 未编译，括号平衡/引用一致性自查；主提交 33c92c3 推送私有仓库 main，云端构建 run 50992499360 成功（ipa-output status.json 核对 sha 一致）；IPA 未取回本地校验包内版本。

### 未验证项

- 双端真机未验：五页顶部留白观感、歌词条浅/深色融合与逐字节奏、系统媒体卡/控制中心/锁屏/耳机键上下首·暂停·拖动实际响应、底部手势条间距、iOS 毛玻璃与上滑展开手势。
- 其余功能未验证项同 1.0.10。

## 1.0.10（2026-12-22）

慕容装 1.0.9 发两张截图：收藏页「这是一个很明显的错误」（标题副标题与右上角雪花标重叠、副标题截断孤行、入口卡不等高、「我喜欢…」截断、「登录后同步红心」尾字孤行）；播放页上下状态栏没沉浸式（白条）、点暂停没反应、播放器跟布局格格不入。本轮安卓优先、iOS 同步，双端升 1.0.10（Android versionCode 110 同证书可覆盖；iOS MARKETING_VERSION 1.0.10 / 110）。

### 收藏页与全 App 布局排查（双端）

- 收藏页头部与雪花标留距，副标题显式两行自然断行，不重叠不孤行；入口卡等高、「我喜欢的音乐」完整显示、副文案单行不折行，间距照空间源码。
- 逐页排查截断/重叠/不等高/孤行：首页问候与四捷径、SectionHeader 备注凭空消失（安卓已修）、搜索历史 chip、歌单/歌手/专辑长名省略、下载行长歌名被删除钮盖住、设置行高、菜单评论省略、chip 行超宽横滚、队列空白高等一并修；iOS 同类对应位置修（hero 三按钮、歌单详情按钮行、网格封面错位、音质 chip 等宽等）。

### 沉浸式（安卓 edge-to-edge，iOS fullScreenCover）

- 安卓 enableEdgeToEdge，背景延伸到状态栏/导航栏后，insets 避让交互元素；播放页状态栏图标按顶部背景亮度自动深浅，离开恢复主题。全 App 检查，浅色页配色未改。
- iOS 播放页改 fullScreenCover 氛围底铺满，顶栏下拉收起，状态栏字色随主题；MV 黑底强制深色外观。

### 暂停没反应（双端各查到根因）

- 安卓：toggle 靠 MediaController.isPlaying 判断，而 QueuePlayer 伪造队列下标与 ExoPlayer 实际 timeline 不一致，controller 状态可能恒为未播放，点击只反复 play()。播放/暂停/上下首/拖动改走自定义 SessionCommand 直达服务，toggle 以 playWhenReady 为准，移除伪造下标，controller 断开自动重连。迷你条同链路覆盖。代码链路核对结论，真机未验证。
- iOS：加载解析中点暂停会被解析完成后的无条件 play() 覆盖。加 wantsPlay 意图位，解析完按意图播/停，失败跳歌不在用户已暂停时复活。

### 播放页整体重排（照空间源码数值）

- 黑胶 min(80vw,342) 居中、唱针几何、标题歌手红心、歌词玻璃卡、细轨进度条+剩余时长、控制组居中紧凑、底部评论/相似/MV/更多等分，背景 veil 渐变与状态栏融为一体，间距层级与全 App 一致。

### 构建校验

- Android：本地构建成功，release/tingxue-native-1.0.10.apk 13,872,826 字节，sha256 ec28a2ff0d612ac957bda6edf5550c1733df544ac61c0b6e091a3cc9ed37d17a，110/1.0.10，apksigner v2 通过、证书与 1.0.9 一致可覆盖；包内无密钥与个人信息，可公开分发。
- iOS：本地无 Xcode 未编译，括号平衡/引用一致性自查；主提交 d5ef2a1 推送私有仓库 main，云端构建 run 50988609256 成功（ipa-output status.json 核对 sha 一致）；IPA 未取回本地校验包内版本。

### 未验证项

- 双端真机未验：布局观感（窄屏/大字体）、暂停/上下首/拖动/迷你条实际响应（安卓若仍无反应需 logcat 看 SessionCommand）、沉浸式图标亮度阈值、手势导航栏底部位置、iOS fullScreenCover 弹层时序与下拉手势。
- 其余功能未验证项同 1.0.9。

## 1.0.9（2026-12-22）

慕容发 1.0.7 真机截图对照空间版：圈出区域边框太明显太突兀，空间版没有这种深描边；收藏页「慕容的收藏」写死名字，别人用应该说「你好，请先登录」。本轮安卓优先、iOS 同步，双端升 1.0.9（Android versionCode 109 同证书可覆盖；iOS MARKETING_VERSION 1.0.9 / 109）。

### 去描边、柔影分层（双端）

- 根因：空间版 theme.css 的 --border 是 1 CSS px、alpha .10，截图里几乎看不见，靠白卡与浅底色差+柔影（shadow-card 0 1px 3px rgba(23,24,28,.07)）分层；原生 1.dp 描边在高密度屏更粗，1.0.8 又把描边 alpha 加浓，真机成了深灰一圈。安卓设置卡还叠了两层 shadow。
- 卡片/搜索框/四捷径/登录卡/入口卡/弹窗内卡/chip/按钮全部去掉描边，只留柔影；阴影令牌压低（安卓 card 1dp、float 8/10dp；iOS radius 3 y1）。残留描边仅迷你条/Tab/toast 极淡一圈（空间版 shadow-float 本带 1px ring .06）、播放页玻璃按钮、VIP 徽章、虚线导入框、黑胶纹路；残留 alpha 降到约一半（浅 .04 / 深 .045~.06），安卓线宽 0.5dp。
- 开关照空间版 App.tsx 数值自绘（安卓 46×28/滑块22、开态 accent alpha .88 压艳；iOS 52×32/滑块24、开 accent 关 fill），替换 Material/iOS 系统开关，不再过大过艳。

### 文案通用化（双端）

- 收藏页标题不再写死名字：未登录「你好，请先登录」+ 登录引导，登录后「{昵称}的收藏」，无昵称「我的收藏」。首页收藏分区、菜单、toast、外源提示同步动态化。全工程 grep「慕容」清零（含注释）。

### 构建校验

- Android：本地构建成功，`release/tingxue-native-1.0.9.apk` 13,864,026 字节，sha256 ca629365277377a6d072e21b2b7c401a090625221d358fd44ef524ff94d861e9，包名 com.tingxue.app，109/1.0.9，minSdk 26/targetSdk 34，apksigner 校验通过且证书与 1.0.8 一致（SHA-256 d944c42f…）可覆盖升级；包内无密钥与个人信息，可公开分发。
- iOS：主提交 a318e90 推送私有仓库 main，云端构建 run 50985769816 成功（ipa-output status.json 核对 sha 一致）；IPA 未取回本地校验包内版本。

### 未验证项

- 双端真机未验：去描边后浅/深色分层观感、开关大小艳度与手感、收藏页未登录/登录两态标题，待 1.0.9 上机对照空间版截图。
- 其余功能未验证项同 1.0.8（扫码、后台/锁屏、六源可播、写操作未用主账号测、离线、帧率）。

## 1.0.8（2026-12-22）

慕容真机装 1.0.7 反馈：图标不好看；功能一样、配色对味，但按钮等元素不对劲、有割裂感。本轮安卓优先打磨，iOS 同步图标与关键视觉一致性。双端升 1.0.8（Android versionCode 108 同证书可覆盖；iOS MARKETING_VERSION 1.0.8 / 108）。未改功能逻辑、文案、接口。

### 图标重做（双端同款，矢量绘制）

- 旧图标雪花超出 adaptive 安全区被桌面遮罩裁切、线条细、枝杈偏蓝、三角旧玫红 #e8325a。
- 新设计：一套几何共用（Android adaptive 前景/legacy 各密度/iOS 1024/通知小图标）——六臂雪花严格对称、双层枝杈、线条加粗，完整落在安全区内（臂尖含线帽半径 32.5/108 视口）；墨底 #0f1013（PNG/iOS 版带极 subtle 玫红径向微光晕），雪花白 #f2f3f5、枝杈同色 80% 不偏蓝，中心墨色圆盘 + 细玫红环 + 圆角播放三角 #f43f5e。
- Android：重写 `ic_launcher_foreground.xml`、`ic_stat_snow.xml`（单色白、evenOdd 镂空三角），`colors.xml` 背景改 #0F1013；新增 mipmap-mdpi~xxxhdpi legacy `ic_launcher.png`/`ic_launcher_round.png`（48/72/96/144/192）。PNG 为二进制未入库（快照推送不支持），本地 APK 内齐全；仓库重建靠 adaptive 前景（minSdk 26）不受影响。
- iOS：`scripts/generate-icon.py` 重写为同款（纯标准库，CI 现场生成），`AppIcon-1024.png` 已重新生成（未入库，与此前一致）。
- 预览图 `release/icon-preview-1.0.8.png`（大图/圆形/圆角方形遮罩/安全区模拟/48·72·96px 实际大小/通知图标）已渲染自查：不裁切、48px 清晰。

### 割裂感治理：统一设计系统（安卓落地，iOS 同步令牌）

- 令牌定死（对照 theme.css + App.tsx）：圆角五档 徽章6/封面10/卡片16/大卡·弹窗·悬浮条24/胶囊全圆（原 28/26/22/20/18/14/12/8/4 全部收档，全工程无圆角字面量）；间距 4/8/12/16/20；图标 16/18/20/22/24 五档；按钮高 44/40、触控 44/40；alpha 照 theme.css（border .10/hairline .065·.07/fill .075·.055/hover .055·.045/accent-soft .15·.10）；阴影 card/float/cover 三层，深色不再清零。
- 关键修复：`colorScheme.outline` 本身已是 --border 值，旧代码到处二次稀释 alpha，描边实际只有一半浓度——已全部去掉。
- 统一组件（`Theme.kt` 的 `Tx` 令牌 + `UiCommon.kt`）：`pressClickable`（.press 缩放 0.95 弹性、无水波纹）、`pressRowClickable`（.press-row hover 底色）、`PillButton`（glow 玫红+辉光影 / ghost fill+border）、`TxTextButton`、`TxIconButton`。Material Button/OutlinedButton/TextButton/IconButton 全工程清零，弹窗/抽屉/输入框/Switch/Checkbox/chip/Segmented/迷你条/Tab/toast 全部同层级同描边同阴影；播放核心辉光影+按压 .93，进度条未播段照空间 seek。
- iOS：`Models.swift` 新增 `TX` 令牌（与安卓同值）+ `TXPressStyle`/`TXPressRowStyle`，75 处 `.buttonStyle(.plain)` 换统一按压样式，圆角字面量收档到令牌。

### 构建校验

- Android：本地构建成功，`release/tingxue-native-1.0.8.apk` 13,862,250 字节，sha256 dc3c60ec09e82a6171c65f259943fb88ccd009b0a91dcf64204995f830c5d7e4，包名 com.tingxue.app，108/1.0.8，minSdk 26/targetSdk 34，apksigner 校验通过且证书与 1.0.7 一致（SHA-256 d944c42f…）可覆盖升级；包内无密钥与个人信息，可公开分发。
- iOS：推送主提交 4a97ca8 首轮云端构建失败（NowPlayingView.swift 引用不存在的 TX.radiusBadge8），修复为 TX.radiusCover 后提交 ca529c7，云端构建成功（run 50974803442）。IPA 未取回本地校验包内版本。

### 仍存在的差异 / 未验证项

- 无模拟器，未真机/截图验证 App 内视觉：按压手感、辉光影强度、深色微阴影层级、ghost 按钮深色对比度、桌面图标真机效果待慕容看。
- 毛玻璃仍是半透明渐变近似（Compose 无真 backdrop 模糊），层级/阴影/描边已与 Tab、toast 统一。
- 字号仍有 17/21 等标题档（与空间版接近，未强行并档）；间距数值已在阶梯上，未逐处改令牌引用。
- 双端真机功能未验项同 1.0.7（扫码、后台/锁屏、六源可播、写操作未用主账号测、离线、帧率）。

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
