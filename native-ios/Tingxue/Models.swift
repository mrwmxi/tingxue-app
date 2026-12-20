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
    var title: String
    var text: String
}

// 2026 冬至 12/21、平安夜 12/24、圣诞 12/25（按当年日期通用）
func festivalBanner(now: Date = Date()) -> Festival {
    let cal = Calendar.current
    let y = cal.component(.year, from: now)
    let events: [(String, Int, Int, String)] = [
        ("冬至", 12, 21, "冬至大如年，听首暖的"),
        ("平安夜", 12, 24, "平安夜，愿你平安"),
        ("圣诞节", 12, 25, "圣诞快乐，雪落有声"),
    ]
    let today = cal.startOfDay(for: now)
    for (name, m, d, text) in events {
        guard let date = cal.date(from: DateComponents(year: y, month: m, day: d)) else { continue }
        let diff = cal.dateComponents([.day], from: today, to: cal.startOfDay(for: date)).day ?? -1
        if diff == 0 { return Festival(title: "今天\(name)", text: text) }
        if diff > 0 && diff <= 14 { return Festival(title: "距\(name)还有 \(diff) 天", text: text) }
    }
    return Festival(title: "听雪", text: "雪落的时候，歌声最清楚")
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
    static let rose = Color(red: 0.91, green: 0.20, blue: 0.35)  // #e8325a 单玫红强调
}
