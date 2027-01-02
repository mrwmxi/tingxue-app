import Foundation
import SwiftUI
import UIKit

// 数据模型与视觉数值对齐空间源码（client/src/App.tsx + theme.css，
// server/src/actions.ts 的 trackSchema/playlistSchema）。
// 冬至日期以任务口径为准：2026 年冬至为 12 月 22 日（空间源码写 21 日，不抄）。

// MARK: - 数据模型

struct Track: Identifiable, Codable, Hashable {
    var id: String            // "\(source):\(sid)"，本地为 local:<相对路径>
    var source: String        // netease / qq / bilibili / kugou / kuwo / migu / bodian / qishui / local
    var sid: String           // 网易云为歌曲 id，其余源为 mid/bvid/hash/rid；咪咕为 contentId|copyrightId
    var title: String
    var artist: String
    var album: String
    var cover: String
    var duration: Double      // 秒，0 = 未知
    var playable: Bool
    var reason: String
    var albumId: String?      // 酷狗播放解析用（空间版走 m.kugou playInfo，不再必需，保留兼容）
    var albumAudioId: String? // 同上
    var localFile: String?    // 本地文件名（下载/导入），相对 Documents
    // 以下对齐 actions.ts trackSchema；Optional 保证旧版下载索引仍可解码
    var artistId: Int64?
    var neteaseAlbumId: Int64?
    var mvId: Int64?
    var fee: Int?
    // 汽水/波点会员歌未登录只给试听片段：preview=true 时行内标「试听」，
    // previewStart 为片段在全曲中的起始秒（歌词对齐用）；Optional 兼容旧索引
    var preview: Bool?
    var previewStart: Double?
    // 标灰但可点重试（如 YT Music 未登录被登录验证拦下）；Optional 兼容旧索引
    var greyed: Bool?

    var sourceName: String { SourceInfo.name(source) }
    var isLocal: Bool { localFile != nil || source == "local" }
    var isExternal: Bool { source != "netease" && source != "local" }
    var isPreview: Bool { preview == true }
    var isGreyed: Bool { greyed == true }
    var neteaseId: Int64 { Int64(sid) ?? 0 }
}

struct SourceItem: Identifiable {
    var id: String
    var name: String
    var desc: String
}

struct SourceInfo {
    // 顺序与文案照 App.tsx SOURCE_ORDER / SOURCE_LABELS / 设置页音乐源说明
    static let all: [SourceItem] = [
        SourceItem(id: "netease", name: "网易云", desc: "歌单、红心、每日推荐都在这里"),
        SourceItem(id: "qq", name: "QQ音乐", desc: "搜歌和歌词；播放地址由手机直连取"),
        SourceItem(id: "bilibili", name: "B站", desc: "视频音轨，翻唱/现场/游戏 BGM"),
        SourceItem(id: "kugou", name: "酷狗", desc: "搜歌、播放、歌词；付费歌如实标灰"),
        SourceItem(id: "kuwo", name: "酷我", desc: "搜歌、播放；暂无歌词"),
        SourceItem(id: "migu", name: "咪咕", desc: "搜歌、播放、歌词；部分歌需登录/VIP，境外网络可能搜空"),
        SourceItem(id: "bodian", name: "波点", desc: "波点音乐：搜歌、播放、歌词；会员歌只给试听片段并标注"),
        SourceItem(id: "qishui", name: "汽水", desc: "汽水音乐：搜歌、播放、歌词；会员歌只给试听片段并标注"),
        SourceItem(id: "apple", name: "Apple Music", desc: "Apple Music：官方 30 秒试听（台区曲库），完整版需订阅"),
        SourceItem(id: "ytmusic", name: "YT Music", desc: "YouTube Music 搜歌；未登录播放常被登录验证拦下，标灰如实说明"),
    ]
    static func name(_ id: String) -> String {
        if id == "local" { return "本地" }
        return all.first(where: { $0.id == id })?.name ?? id
    }
}

struct PlaylistInfo: Identifiable, Hashable {
    var id: Int64
    var name: String
    var cover: String
    var trackCount: Int
    var isLiked: Bool  // specialType == 5，我喜欢的音乐
    // 对齐 actions.ts playlistSchema
    var playCount: Int = 0
    var creator: String = ""
    var description: String = ""
    var mine: Bool = false
    var creatorId: Int64 = 0
    var subscribed: Bool = false
}

struct AlbumInfo: Identifiable, Hashable {
    var id: Int64
    var name: String
    var cover: String
    var artist: String
    var artistId: Int64
    var publishTime: Double  // 毫秒
    var trackCount: Int
    var description: String
}

struct ArtistInfo: Identifiable {
    var id: Int64
    var name: String
    var cover: String
    var brief: String
    var musicSize: Int
    var albumSize: Int
    var mvSize: Int
    var fans: Int
    var followed: Bool
}

struct SongComment: Identifiable {
    var id: Int64
    var content: String
    var time: Double  // 毫秒
    var likedCount: Int
    var liked: Bool
    var nickname: String
    var avatarUrl: String
    var userId: Int64
    var beReplied: String
}

struct NeteaseProfile: Codable, Equatable {
    var userId: Int64
    var nickname: String
    var avatarUrl: String
}

// MARK: - 歌词模型

struct LyricWord: Equatable {
    var t: Double   // 开始秒
    var d: Double   // 时长秒
    var text: String
}

struct LyricLine: Identifiable, Equatable {
    var id: Int { Int(t * 1000) }
    var t: Double
    var text: String
    var words: [LyricWord]?  // nil = 逐行歌词
    var trans: String?       // 翻译行（对齐 App.tsx line.trans）
}

// MARK: - 主题与节日

enum AppTheme: String, CaseIterable {
    case system, light, dark
    var label: String {
        switch self {
        case .system: return "跟随系统"
        case .light: return "浅色"
        case .dark: return "深色"
        }
    }
    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

struct Festival {
    var greeting: String        // 夜深了/早上好/上午好/中午好/下午好/晚上好，或节日问候
    var todayGreeting: String?  // 冬至安康 / 平安夜快乐 / 圣诞快乐 / 跨年夜快乐 / 元旦快乐
    var todaySub: String?
    var countdown: String?      // 距冬至还有 X 天 · 距圣诞还有 X 天；12/26 起距新年还有 X 天（当天为 nil）
    var showChristmasCard: Bool // 12 月 1–25 日
    var daysToChristmas: Int
    var dateLine: String        // 12月22日 星期二
}

// 冬至逐年不同。2026 年为 12 月 22 日（任务口径；空间源码写 21 日是错的，不抄）。
// 其余年份沿用空间源码 WINTER_SOLSTICE 表，临近时以当年历法为准。
private let winterSolsticeDay: [Int: Int] = [
    2024: 21, 2025: 21, 2026: 22, 2027: 22, 2028: 21, 2029: 21, 2030: 21,
]

// 正月初一逐年不同（农历），只列已查证年份（中国时区口径）；
// 表外年份不猜、不显示春节文案（1.0.18）
private let springFestivalDay: [Int: (month: Int, day: Int)] = [
    2027: (2, 6), 2028: (1, 26), 2029: (2, 13), 2030: (2, 3),
]

// 对齐 App.tsx festivalInfo + HomeView greeting（按北京时间 Asia/Shanghai 算，
// 与设备时区无关；空间版用设备本地时间，原生版保留北京时间口径）。
func festivalBanner(now: Date = Date()) -> Festival {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
    let y = cal.component(.year, from: now)
    let m = cal.component(.month, from: now)
    let d = cal.component(.day, from: now)
    let hour = cal.component(.hour, from: now)
    let solsticeDay = winterSolsticeDay[y] ?? 21
    func daysUntil(month: Int, day: Int) -> Int {
        guard let date = cal.date(from: DateComponents(year: y, month: month, day: day))
        else { return -999 }
        return cal.dateComponents([.day], from: cal.startOfDay(for: now),
                                  to: cal.startOfDay(for: date)).day ?? -999
    }
    let toSolstice = daysUntil(month: 12, day: solsticeDay)
    let toChristmas = daysUntil(month: 12, day: 25)

    var todayGreeting: String?
    var todaySub: String?
    if m == 12 && d == solsticeDay {
        todayGreeting = "冬至安康"
        todaySub = "冬至大过年，记得吃汤圆，今晚听点暖的"
    } else if m == 12 && d == 24 {
        todayGreeting = "平安夜快乐"
        todaySub = "苹果和歌都备好了，今晚慢慢听"
    } else if m == 12 && d == 25 {
        todayGreeting = "圣诞快乐"
        todaySub = "Merry Christmas，今天的歌单全是圣诞味"
    } else if m == 12 && d == 31 {
        todayGreeting = "跨年夜快乐"
        todaySub = "旧年最后一晚，陪你把歌听到新年"
    } else if m == 1 && d == 1 {
        todayGreeting = "元旦快乐"
        todaySub = "新年第一天，从一首好歌开始"
    } else if let spring = springFestivalDay[y],
              let springDate = cal.date(from: DateComponents(year: y, month: spring.month, day: spring.day)) {
        // 春节三件（1.0.18）：除夕/正月初一/元宵（初一+14 天）
        let todayStart = cal.startOfDay(for: now)
        func isDay(_ offset: Int) -> Bool {
            guard let target = cal.date(byAdding: .day, value: offset, to: springDate)
            else { return false }
            return cal.isDate(todayStart, inSameDayAs: target)
        }
        if isDay(-1) {
            todayGreeting = "除夕快乐"
            todaySub = "年夜饭吃好，守岁有歌陪你"
        } else if isDay(0) {
            todayGreeting = "新春快乐"
            todaySub = "大年初一，听首喜庆的开个好头"
        } else if isDay(14) {
            todayGreeting = "元宵快乐"
            todaySub = "汤圆配好歌，年味收个圆满尾"
        }
    }
    var parts: [String] = []
    if toSolstice > 0 && toSolstice <= 31 { parts.append("距冬至还有 \(toSolstice) 天") }
    if toChristmas > 0 && toChristmas <= 31 { parts.append("距圣诞还有 \(toChristmas) 天") }
    // 圣诞过后才接新年倒计时（1.0.14，12/26–30 显示，12/31 当天
    // 问候优先）；12 月上旬不加，避免三段挤一行
    if m == 12 && d >= 26,
       let newYear = cal.date(from: DateComponents(year: y + 1, month: 1, day: 1)) {
        let toNewYear = cal.dateComponents([.day], from: cal.startOfDay(for: now),
                                           to: cal.startOfDay(for: newYear)).day ?? -999
        if toNewYear > 0 && toNewYear <= 31 {
            parts.append("距新年还有 \(toNewYear) 天")
        }
    }
    // 春节倒计时（1.0.18）：元旦过后才接（1/2 起），31 天内显示；
    // 12 月不加，避免与新年倒计时挤一行
    if m != 12 && !(m == 1 && d == 1), let spring = springFestivalDay[y] {
        let toSpring = daysUntil(month: spring.month, day: spring.day)
        if toSpring > 0 && toSpring <= 31 {
            parts.append("距春节还有 \(toSpring) 天")
        }
    }
    let countdown: String? = todayGreeting != nil ? nil
        : (parts.isEmpty ? nil : parts.joined(separator: " · "))

    let greeting: String
    if let tg = todayGreeting {
        greeting = tg
    } else if hour >= 23 || hour < 5 {
        greeting = "夜深了"
    } else if hour < 9 {
        greeting = "早上好"
    } else if hour < 12 {
        greeting = "上午好"
    } else if hour < 14 {
        greeting = "中午好"
    } else if hour < 18 {
        greeting = "下午好"
    } else {
        greeting = "晚上好"
    }
    let weekdayNames = ["星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"]
    let wd = cal.component(.weekday, from: now)
    let dateLine = "\(m)月\(d)日 \(weekdayNames[max(0, min(6, wd - 1))])"
    return Festival(greeting: greeting, todayGreeting: todayGreeting,
                    todaySub: todaySub, countdown: countdown,
                    showChristmasCard: m == 12 && d <= 25,
                    daysToChristmas: toChristmas, dateLine: dateLine)
}

// MARK: - 工具

func fmtTime(_ s: Double) -> String {
    guard s.isFinite, s >= 0 else { return "0:00" }
    let total = Int(s)
    return "\(total / 60):\(String(format: "%02d", total % 60))"
}

// 时长正文（1.0.25 抽出）：只累加已知时长，有未知时 approx=true 显示「约」
func fmtDuration(_ sec: Double, approx: Bool) -> String {
    let total = Int(sec)
    guard total > 0 else { return "" }
    let h = total / 3600, m = (total % 3600) / 60, s = total % 60
    let body: String
    if h > 0 && m > 0 { body = "\(h) 小时 \(m) 分" }
    else if h > 0 { body = "\(h) 小时" }
    else if m > 0 && s > 0 { body = "\(m) 分 \(s) 秒" }
    else if m > 0 { body = "\(m) 分" }
    else { body = "\(s) 秒" }
    return (approx ? "约 " : "") + body
}

// 队列总时长（1.0.19）：口径同 fmtDuration，前缀「总时长」
func fmtQueueDuration(_ sec: Double, approx: Bool) -> String {
    let body = fmtDuration(sec, approx: approx)
    if body.isEmpty { return "" }
    return approx ? "总时长\(body)" : "总时长 \(body)"
}

// 文件大小（1.0.21，对齐安卓 fmtSize 口径）
func fmtSize(_ bytes: Int64) -> String {
    if bytes >= 1024 * 1024 {
        return String(format: "%.1f MB", Double(bytes) / 1024 / 1024)
    }
    if bytes >= 1024 { return String(format: "%.0f KB", Double(bytes) / 1024) }
    return "\(bytes) B"
}

// 对齐 App.tsx fmtCount
func fmtCount(_ n: Int) -> String {
    if n >= 100_000_000 { return String(format: "%.1f亿", Double(n) / 100_000_000) }
    if n >= 10_000 { return String(format: "%.1f万", Double(n) / 10_000) }
    return String(n)
}

func stripTags(_ s: String) -> String {
    var out = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
    out = out.replacingOccurrences(of: "&nbsp;", with: " ")
    out = out.replacingOccurrences(of: "&amp;", with: "&")
    out = out.replacingOccurrences(of: "&quot;", with: "\"")
    out = out.replacingOccurrences(of: "&#39;", with: "'")
    return out.trimmingCharacters(in: .whitespacesAndNewlines)
}

// MARK: - 色板（逐值照 theme.css）

extension Color {
    init(hex: UInt) {
        self.init(red: Double((hex >> 16) & 0xFF) / 255,
                  green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255)
    }
    // --accent：深色 #f43f5e / 浅色 #e11d48，随系统外观自动切换
    static let rose = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark
            ? UIColor(red: 0xF4 / 255, green: 0x3F / 255, blue: 0x5E / 255, alpha: 1)
            : UIColor(red: 0xE1 / 255, green: 0x1D / 255, blue: 0x48 / 255, alpha: 1)
    })
}

struct TXPalette {
    var bg: Color
    var bgSoft: Color
    var surface: Color
    var surfaceElevated: Color
    var text: Color
    var dim: Color
    var faint: Color
    var border: Color
    var hairline: Color
    var hover: Color
    var fill: Color
    var accent: Color
    var accentStrong: Color
    var accentSoft: Color
    var placeholder: Color
    var warm: Color
    var xmasRed: Color
    var xmasGreen: Color
    var barBg: Color
    var cardShadow: Color
    var ambientOpacity: Double
    var playerVeil: Color
    var playerGlass: Color
    var playerGlassBorder: Color

    // 旧字段别名（新代码请用上面的 theme.css 名字）
    var muted: Color { dim }
    var surface2: Color { surfaceElevated }
    var pinkSoft: Color { accentSoft }
    var orange: Color { warm }

    static func resolve(_ scheme: ColorScheme) -> TXPalette {
        if scheme == .dark {
            return TXPalette(
                bg: Color(hex: 0x0F1013), bgSoft: Color(hex: 0x14161A),
                surface: Color(hex: 0x1A1C21), surfaceElevated: Color(hex: 0x22242B),
                text: Color(hex: 0xF2F3F5), dim: Color(hex: 0xA6ABB6),
                faint: Color(hex: 0x6E737F),
                border: Color.white.opacity(0.045), hairline: Color.white.opacity(0.05),
                hover: Color.white.opacity(0.055), fill: Color.white.opacity(0.075),
                accent: Color(hex: 0xF43F5E), accentStrong: Color(hex: 0xFB4D6D),
                accentSoft: Color(hex: 0xF43F5E).opacity(0.15),
                placeholder: Color(hex: 0x24262D), warm: Color(hex: 0xF2B15C),
                xmasRed: Color(hex: 0xE0483E), xmasGreen: Color(hex: 0x2E9E6B),
                barBg: Color(red: 24 / 255, green: 26 / 255, blue: 31 / 255).opacity(0.92),
                cardShadow: Color.black.opacity(0.35), ambientOpacity: 0.52,
                playerVeil: Color(hex: 0x0F1013).opacity(0.34),
                playerGlass: Color.white.opacity(0.07),
                playerGlassBorder: Color.white.opacity(0.06))
        }
        return TXPalette(
            bg: Color(hex: 0xF4F4F6), bgSoft: Color(hex: 0xECECEF),
            surface: Color(hex: 0xFFFFFF), surfaceElevated: Color(hex: 0xFFFFFF),
            text: Color(hex: 0x17181C), dim: Color(hex: 0x5D626E),
            faint: Color(hex: 0x9AA0AB),
            border: Color(hex: 0x17181C).opacity(0.04),
            hairline: Color(hex: 0x17181C).opacity(0.055),
            hover: Color(hex: 0x17181C).opacity(0.045),
            fill: Color(hex: 0x17181C).opacity(0.055),
            accent: Color(hex: 0xE11D48), accentStrong: Color(hex: 0xBE123C),
            accentSoft: Color(hex: 0xE11D48).opacity(0.10),
            placeholder: Color(hex: 0xE6E7EB), warm: Color(hex: 0xD98A2B),
            xmasRed: Color(hex: 0xC93A30), xmasGreen: Color(hex: 0x1F7A4D),
            barBg: Color.white.opacity(0.94),
            cardShadow: Color(hex: 0x17181C).opacity(0.07), ambientOpacity: 0.44,
            playerVeil: Color(hex: 0xF4F4F6).opacity(0.36),
            playerGlass: Color.white.opacity(0.52),
            playerGlassBorder: Color(hex: 0x17181C).opacity(0.04))
    }
}

// 全局字体：寒蝉圆黑体 ChillRoundGothic（SIL OFL 1.1，免费商用；
// 源 github.com/Warren2060/ChillRoundGothic，与空间版 fonts.ts 同一字体）。
// 四档字重 400/500/700/900 = Regular/Medium/Bold/Heavy，子集 ttf 由
// CI 构建脚本现场下载官方字体子集化后打进包（scripts/fetch-fonts.py，
// Info.plist UIAppFonts 注册，授权见 Tingxue/Fonts/OFL.txt）。
// 标题、正文、按钮、列表、数字、英文统一用它；生僻字由系统字体回退。
// SF Symbol 图标仍用 .system（符号字形不在寒蝉里，换了会丢图标）。
// 字号阶梯照 theme.css .t-page/.t-section/.t-song/.t-sub/.t-caption。
enum TXFont {
    /// 字重映射照空间版：600→700、800→900，细于 400 的档位归 400。
    static func name(for weight: Font.Weight) -> String {
        if weight == .medium { return "ChillRoundGothic_Medium" }
        if weight == .semibold || weight == .bold {
            return "ChillRoundGothic_Bold"
        }
        if weight == .heavy || weight == .black {
            return "ChillRoundGothic_Heavy"
        }
        return "ChillRoundGothic_Regular"
    }

    static func font(size: CGFloat, weight: Font.Weight = .regular) -> Font {
        Font.custom(name(for: weight), size: size)
    }

    /// UIKit 侧（歌词海报绘制）：拿不到子集字体时回退系统字体，不崩。
    static func uiFont(size: CGFloat, weight: Font.Weight = .regular) -> UIFont {
        UIFont(name: name(for: weight), size: size)
            ?? UIFont.systemFont(ofSize: size)
    }

    static let page = font(size: 28, weight: .bold)       // 750→700
    static let section = font(size: 19, weight: .bold)    // 700
    static let song = font(size: 15, weight: .medium)     // 500
    static let body = font(size: 15)                      // 400，未显式设字体的文字
    static let sub = font(size: 13)
    static let caption = font(size: 12)
}

// MARK: - 统一设计令牌（与安卓 Tx / 空间版 theme.css 同一口径）
// 圆角五档：徽章 6 / 封面缩略 10 / 卡片 16 / 大卡·弹窗·悬浮条 24 / 胶囊全圆；
// 按钮高 44（主）/40（次），触控 44/40；图标 16/18/20/22/24；
// 描边 alpha 见 TXPalette：1.0.9 按真机观感回调——theme.css 的
// --border 0.10 在空间版柔影下几乎看不见，原生 1pt 描边却显得深而突兀，
// 故 border/playerGlassBorder 减半以上、卡片类直接去描边靠柔影分层；
// hairline 只作行分隔，略淡于 theme.css。fill/hover/accentSoft 照 theme.css。
// 阴影三层 card/float/cover，深色不清零。

enum TX {
    static let radiusBadge: CGFloat = 6
    static let radiusCover: CGFloat = 10
    static let radiusCard: CGFloat = 16
    static let radiusLarge: CGFloat = 24
    static let buttonH: CGFloat = 44
    static let buttonHSmall: CGFloat = 40
    static let touch: CGFloat = 44
    static let touchSmall: CGFloat = 40
    /// 主页大标题距安全区顶的留白：空间版主滚动区 pt-4（16）+
    /// 页头 pt-1（4）= 20，安全区之外再留这一档，不贴状态栏。
    static let pageTopPadding: CGFloat = 20
    /// 悬浮迷你条/Tab 的底距：空间版 mb-2（8）叠在 pb-safe 之上，
    /// iOS 同理为底部安全区（home indicator）之上再留 8。
    static let floatingBarBottomGap: CGFloat = 8
}

/// 空间版 .press：按压缩放 0.95 + 弹性回弹（cubic-bezier(.34,1.56,.64,1)）。
struct TXPressStyle: ButtonStyle {
    var scale: CGFloat = 0.95
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .animation(.spring(response: 0.28, dampingFraction: 0.55),
                       value: configuration.isPressed)
    }
}

/// 空间版 .press-row：整行按压只变底色（--hover 近似），不缩放。
struct TXPressRowStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background(Color.primary.opacity(configuration.isPressed ? 0.055 : 0))
            .animation(.easeOut(duration: 0.11), value: configuration.isPressed)
    }
}
