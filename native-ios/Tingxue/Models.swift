import Foundation
import SwiftUI

// MARK: - 数据模型

struct Track: Identifiable, Codable, Hashable {
    var id: String            // "\(source):\(sid)"
    var source: String        // netease / kugou / kuwo / bilibili / qq / local
    var sid: String
    var title: String
    var artist: String
    var album: String
    var cover: String
    var duration: Double      // 秒，0 = 未知
    var playable: Bool
    var reason: String
    var albumId: String?      // 酷狗播放解析用
    var albumAudioId: String? // 酷狗播放解析用
    var localFile: String?    // 本地文件名（下载/导入），相对 Documents

    var sourceName: String { SourceInfo.name(source) }
    var isLocal: Bool { localFile != nil }
}

struct SourceItem: Identifiable {
    var id: String
    var name: String
}

struct SourceInfo {
    static let all: [SourceItem] = [
        SourceItem(id: "netease", name: "网易云"),
        SourceItem(id: "kugou", name: "酷狗"),
        SourceItem(id: "kuwo", name: "酷我"),
        SourceItem(id: "bilibili", name: "B站"),
        SourceItem(id: "qq", name: "QQ"),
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
    var title: String        // 旧主标题（保留兼容，不再作首页大标题）
    var text: String         // 副文案
    var greeting: String     // 按北京时间时段的问候（Hi，晚上好）
    var winterLine: String
    var christmasLine: String
    var dateLine: String = ""       // 12月20日 星期日
    var countdownLine: String = ""  // 橙色行：距冬至还有 X 天 · 距圣诞还有 X 天（动态）
    var grapeLine: String = ""      // 葡萄成熟时副文案（不作大标题）
    var christmasCardTitle: String = "" // 圣诞歌单 · 还有 X 天（动态）
    var toWinter: Int = 0
    var toChristmas: Int = 0
}

// 冬至日期逐年不同，不能写死 12/21：2026 年冬至为北京时间 12 月 22 日 04:50
// （此前误写 12/21，用户 2026-12-20 纠正）。其余年份为常见日期，临近时以当年历法为准。
private let winterSolsticeDay: [Int: Int] = [2024: 21, 2025: 21, 2026: 22, 2027: 22, 2028: 21]

// 双节倒计时（北京时间 Asia/Shanghai 计算，与设备时区无关）：
// 冬至前以「葡萄成熟时还有 X 天」为主标题；冬至当天「今天冬至，葡萄成熟时」；
// 冬至之后切换圣诞倒计时为主；平安夜/圣诞当天各自文案；圣诞后回日常。
func festivalBanner(now: Date = Date()) -> Festival {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
    let y = cal.component(.year, from: now)
    let hour = cal.component(.hour, from: now)
    let greeting: String
    switch hour {
    case 5..<9: greeting = "早上好"
    case 9..<12: greeting = "上午好"
    case 12..<14: greeting = "中午好"
    case 14..<18: greeting = "下午好"
    case 18..<23: greeting = "晚上好"
    default: greeting = "夜里好，歌声最清楚"
    }
    let winterDay = winterSolsticeDay[y] ?? 21
    func daysUntil(month: Int, day: Int) -> Int {
        guard let date = cal.date(from: DateComponents(year: y, month: month, day: day)) else { return -999 }
        return cal.dateComponents([.day], from: cal.startOfDay(for: now),
                                  to: cal.startOfDay(for: date)).day ?? -999
    }
    let toWinter = daysUntil(month: 12, day: winterDay)
    let toEve = daysUntil(month: 12, day: 24)
    let toChristmas = daysUntil(month: 12, day: 25)

    let winterLine: String
    if toWinter > 0 {
        winterLine = "葡萄成熟时还有 \(toWinter) 天 · 冬至 12 月 \(winterDay) 日"
    } else if toWinter == 0 {
        winterLine = "今天冬至，葡萄成熟时"
    } else {
        winterLine = "冬至已过，葡萄成熟时"
    }
    let christmasLine: String
    if toChristmas > 1 {
        christmasLine = "距圣诞还有 \(toChristmas) 天 · 12 月 25 日"
    } else if toEve == 0 {
        christmasLine = "今天平安夜，明天圣诞"
    } else if toChristmas == 0 {
        christmasLine = "今天圣诞节，圣诞快乐"
    } else if toChristmas == 1 {
        christmasLine = "明天圣诞节"
    } else {
        christmasLine = "圣诞已过，雪还在下"
    }

    // 首页新版文案（空间版复刻）：日期行 + 橙色双倒计时 + 葡萄副文案，全部动态算
    let weekdayNames = ["星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"]
    let wd = cal.component(.weekday, from: now)
    let dateLine = "\(cal.component(.month, from: now))月\(cal.component(.day, from: now))日 \(weekdayNames[max(0, min(6, wd - 1))])"
    // 橙色倒计时行：只列还没到的节日（已过的冬至不再占行），当天写全节日文案。
    // 2026 年核对：12/21 距冬至 1 天·距圣诞 4 天；12/22「今天冬至，葡萄成熟时」；
    // 12/24「今天平安夜，明天圣诞」；12/25「今天圣诞节，圣诞快乐」。
    // 离双节还远（冬至前 30 天以外，如年初）不显示几百天的倒计时，整行留空由首页隐藏。
    var countdownParts: [String] = []
    if toWinter > 0, toWinter <= 30 {
        countdownParts.append("距冬至还有 \(toWinter) 天")
    } else if toWinter == 0 {
        countdownParts.append("今天冬至，葡萄成熟时")
    }
    if toEve == 0 {
        countdownParts.append("今天平安夜，明天圣诞")
    } else if toChristmas == 0 {
        countdownParts.append("今天圣诞节，圣诞快乐")
    } else if toChristmas > 1, toWinter <= 30 {
        countdownParts.append("距圣诞还有 \(toChristmas) 天")
    }
    let countdownLine: String
    if !countdownParts.isEmpty {
        countdownLine = countdownParts.joined(separator: " · ")
    } else if toChristmas < 0 {
        countdownLine = "圣诞已过，雪还在下"  // 12/26–12/31
    } else {
        countdownLine = ""  // 双节还远，首页隐藏橙色行
    }
    let grapeLine: String
    if toWinter > 0, toWinter <= 30 {
        grapeLine = "葡萄成熟时还有 \(toWinter) 天 · 冬至大如年，听首暖的"
    } else if toWinter == 0 {
        grapeLine = "冬至大如年，听首暖的"  // 「今天冬至，葡萄成熟时」已在橙色行，不重复
    } else {
        grapeLine = "葡萄成熟时 · 雪落的时候，歌声最清楚"
    }
    let christmasCardTitle: String
    if toEve == 0 { christmasCardTitle = "圣诞歌单 · 平安夜" }
    else if toChristmas == 0 { christmasCardTitle = "圣诞歌单 · 圣诞快乐" }
    else if toChristmas == 1 { christmasCardTitle = "圣诞歌单 · 明天圣诞" }
    else if toChristmas > 1, toWinter <= 30 {
        christmasCardTitle = "圣诞歌单 · 还有 \(toChristmas) 天"
    }
    else if toChristmas < 0 { christmasCardTitle = "圣诞歌单 · 雪还在下" }
    else { christmasCardTitle = "圣诞歌单" }  // 离圣诞还远，不报几百天
    func fest(_ title: String, _ text: String) -> Festival {
        Festival(title: title, text: text, greeting: greeting,
                 winterLine: winterLine, christmasLine: christmasLine,
                 dateLine: dateLine, countdownLine: countdownLine,
                 grapeLine: grapeLine, christmasCardTitle: christmasCardTitle,
                 toWinter: toWinter, toChristmas: toChristmas)
    }

    // 主标题阶段：冬至前（含当天）冬至为主，之后圣诞为主
    if toWinter > 0, toWinter <= 14 {
        return fest("葡萄成熟时还有 \(toWinter) 天", "冬至大如年（12 月 \(winterDay) 日），听首暖的")
    }
    if toWinter == 0 {
        return fest("今天冬至，葡萄成熟时", "冬至大如年，听首暖的")
    }
    if toWinter < 0, toEve > 0 {  // 冬至已过（同年）才切圣诞为主，年初不误报
        return fest("距圣诞还有 \(toChristmas) 天", "冬至已过，圣诞在路上")
    }
    if toEve == 0 {
        return fest("今天平安夜", "平安夜，愿你平安")
    }
    if toChristmas == 0 {
        return fest("圣诞快乐", "雪落有声，歌声最清楚")
    }
    return fest("听雪", "雪落的时候，歌声最清楚")
}

// MARK: - 工具

func fmtTime(_ s: Double) -> String {
    guard s.isFinite, s >= 0 else { return "0:00" }
    let total = Int(s)
    return "\(total / 60):\(String(format: "%02d", total % 60))"
}

func stripTags(_ s: String) -> String {
    var out = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
    out = out.replacingOccurrences(of: "&nbsp;", with: " ")
    out = out.replacingOccurrences(of: "&amp;", with: "&")
    out = out.replacingOccurrences(of: "&quot;", with: "\"")
    out = out.replacingOccurrences(of: "&#39;", with: "'")
    return out.trimmingCharacters(in: .whitespacesAndNewlines)
}

extension Color {
    static let rose = Color(red: 0.91, green: 0.20, blue: 0.35)  // #e8325a 单玫红强调（与网页版 --accent 一致）
    init(hex: UInt) {
        self.init(red: Double((hex >> 16) & 0xFF) / 255,
                  green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255)
    }
    // 来源徽章色（与网页版 .badge.* 一致）
    static func badge(_ source: String) -> Color {
        switch source {
        case "netease": return Color(hex: 0xFF5C7A)
        case "kugou": return Color(hex: 0x4DA3FF)
        case "kuwo": return Color(hex: 0xFFB84D)
        case "bilibili": return Color(hex: 0xFB7299)
        case "qq": return Color(hex: 0x31C27C)
        default: return .rose
        }
    }
}

// 与网页版 style.css 完全一致的深浅色板：封面主导 + 单玫红强调
struct TXPalette {
    var bg: Color
    var surface: Color
    var surface2: Color
    var text: Color
    var muted: Color
    var border: Color
    var pinkSoft: Color   // 四卡粉圆底
    var orange: Color     // 倒计时橙
    var cardShadow: Color

    static func resolve(_ scheme: ColorScheme) -> TXPalette {
        if scheme == .dark {
            return TXPalette(bg: Color(hex: 0x141017), surface: Color(hex: 0x1F1822),
                             surface2: Color(hex: 0x2A2030), text: Color(hex: 0xF5F0F4),
                             muted: Color(hex: 0xB8A8B5), border: Color(hex: 0x3A2C3D),
                             pinkSoft: Color(hex: 0x3A1E2A), orange: Color(hex: 0xF0A13C),
                             cardShadow: Color.black.opacity(0.45))
        }
        return TXPalette(bg: Color(hex: 0xFAF6F8), surface: Color(hex: 0xFFFFFF),
                         surface2: Color(hex: 0xF3E9EE), text: Color(hex: 0x241A20),
                         muted: Color(hex: 0x7D6A74), border: Color(hex: 0xEADBE2),
                         pinkSoft: Color(hex: 0xFDE7EE), orange: Color(hex: 0xE8890C),
                         cardShadow: Color(hex: 0xC75A78).opacity(0.14))
    }
}
