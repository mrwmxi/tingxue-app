# 听雪 · 更新日志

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
