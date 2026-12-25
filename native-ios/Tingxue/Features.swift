import SwiftUI
import UIKit

// 1.0.16 新增：听歌报告 / 歌单导入导出 / 均衡器预设 / 大字歌词 /
// 歌曲信息 / 雪夜电台 / 心情选歌 / 听歌足迹 + 播放页视觉增强。
// 原创功能口径（与安卓对齐，改口径两边一起改）：
// - 雪夜电台：本地池（最近+收藏+离线下载+本机文件，去重）按夜晚关键词
//   与慢歌时长加权洗牌组 30 首队列；池子不足 10 首时用网易云搜索
//   「雪夜」「夜晚」补齐，补不到如实提示，不造假歌。
// - 心情选歌：六种心情（开心/难过/治愈/热血/专注/睡前），先在本地池
//   按关键词匹配，再用对应搜索词补齐到约 20 首；关键词匹配不是 AI 分析，
//   页面上写明。
// - 听歌足迹：1.0.16 起每次真正开播记一条带时间的本地记录（上限 500 条），
//   按天分组；旧版最近播放没有时间，不回填、不编造。
// 均衡器：AVPlayer 在线流没有现成 EQ 节点，真 EQ 要接音频处理 tap 并在
// 真机验证；本版只保存预设选择并明确标注未生效，不假装有效果。
// 频谱条同理是视觉律动，不是真实 FFT，设置里写明。

// MARK: - 均衡器预设（五段：60 / 230 / 910 / 3.6k / 14k Hz，增益 dB）

enum EqPreset: String, CaseIterable, Identifiable {
    case flat, pop, bass, vocal, classical, night
    var id: String { rawValue }
    var label: String {
        switch self {
        case .flat: return "原声"
        case .pop: return "流行"
        case .bass: return "低音"
        case .vocal: return "人声"
        case .classical: return "古典"
        case .night: return "夜间"
        }
    }
    var desc: String {
        switch self {
        case .flat: return "不加不减，原汁原味"
        case .pop: return "中频往前推，副歌更抓耳"
        case .bass: return "低频拉满，鼓点更沉"
        case .vocal: return "人声突出，歌词更清楚"
        case .classical: return "两头舒展，弦乐有空气感"
        case .night: return "压低两头，深夜不刺耳"
        }
    }
    var gains: [Double] {
        switch self {
        case .flat: return [0, 0, 0, 0, 0]
        case .pop: return [-1, 2, 3, 2, -1]
        case .bass: return [6, 4, 0, -1, -2]
        case .vocal: return [-2, 0, 4, 4, 1]
        case .classical: return [3, 2, 0, 2, 4]
        case .night: return [-3, -1, 2, 1, -3]
        }
    }
    static let bandLabels = ["60", "230", "910", "3.6k", "14k"]
}

// MARK: - 听歌足迹记录

struct PlayLogEntry: Codable, Identifiable {
    var track: Track
    var at: Date
    var id: String { "\(track.id)-\(at.timeIntervalSince1970)" }
}

// MARK: - 歌单导入导出

struct PlaylistExport: Codable {
    var app: String = "听雪"
    var version: Int = 1
    var name: String
    var exportedAt: String
    var tracks: [Track]
}

struct ImportLine: Identifiable {
    var title: String
    var artist: String
    var id: String { "\(title)-\(artist)" }
}

struct ParsedImport {
    var tracks: [Track] = []      // JSON 全量解析出的歌（可直接入收藏）
    var lines: [ImportLine] = []  // 纯文本歌名/歌手（需搜索匹配）
    var note: String = ""
}

struct ExportItem: Identifiable {
    var id = UUID()
    var url: URL
}

enum PlaylistTransfer {
    static func jsonText(name: String, tracks: [Track]) -> String? {
        let fmt = ISO8601DateFormatter()
        let payload = PlaylistExport(name: name,
                                     exportedAt: fmt.string(from: Date()),
                                     tracks: tracks)
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(payload) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func txtText(name: String, tracks: [Track]) -> String {
        var lines = ["# 听雪歌单「\(name)」共 \(tracks.count) 首",
                     "# 格式：歌名 - 歌手，粘贴回听雪导入页即可匹配"]
        for t in tracks {
            lines.append(t.artist.isEmpty ? t.title : "\(t.title) - \(t.artist)")
        }
        return lines.joined(separator: "\n")
    }

    /// 写临时文件给系统分享；失败返回 nil，调用方显形提示。
    static func makeFile(name: String, tracks: [Track],
                         format: String) -> URL? {
        let text = format == "json" ? jsonText(name: name, tracks: tracks)
                                    : txtText(name: name, tracks: tracks)
        guard let text = text else { return nil }
        let safe = name.components(separatedBy: CharacterSet(charactersIn: "/\\:?*\"<>|"))
            .joined(separator: "_")
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("听雪-\(safe.isEmpty ? "歌单" : safe).\(format)")
        do {
            try text.write(to: url, atomically: true, encoding: .utf8)
            return url
        } catch {
            return nil
        }
    }

    static func parse(_ raw: String) -> ParsedImport {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        var out = ParsedImport()
        guard !text.isEmpty else {
            out.note = "先粘贴点内容进来"
            return out
        }
        if text.hasPrefix("{") || text.hasPrefix("["),
           let data = text.data(using: .utf8) {
            if let payload = try? JSONDecoder().decode(PlaylistExport.self, from: data),
               !payload.tracks.isEmpty {
                out.tracks = payload.tracks
                out.note = "识别为听雪 JSON 歌单「\(payload.name)」，共 \(payload.tracks.count) 首"
                return out
            }
            if let tracks = try? JSONDecoder().decode([Track].self, from: data),
               !tracks.isEmpty {
                out.tracks = tracks
                out.note = "识别为 JSON 歌曲列表，共 \(tracks.count) 首"
                return out
            }
            // 通用 JSON：数组里每项带 title/name + artist/singer
            if let obj = try? JSONSerialization.jsonObject(with: data),
               let arr = obj as? [[String: Any]] {
                for item in arr {
                    let title = (item["title"] as? String)
                        ?? (item["name"] as? String) ?? ""
                    let artist = (item["artist"] as? String)
                        ?? (item["singer"] as? String) ?? ""
                    let clean = title.trimmingCharacters(in: .whitespaces)
                    if !clean.isEmpty {
                        out.lines.append(ImportLine(
                            title: clean,
                            artist: artist.trimmingCharacters(in: .whitespaces)))
                    }
                }
                if !out.lines.isEmpty {
                    out.note = "识别为通用 JSON，共 \(out.lines.count) 首，匹配后加入收藏"
                    return out
                }
            }
            out.note = "这段 JSON 没认出来，换听雪导出的 JSON 或纯文本歌单试试"
            return out
        }
        // 纯文本：每行「歌名 - 歌手」，兼容编号/制表符/竖线分隔
        for rawLine in text.components(separatedBy: "\n") {
            var line = rawLine.trimmingCharacters(in: .whitespaces)
            if line.isEmpty || line.hasPrefix("#") { continue }
            if let range = line.range(of: #"^\d+\s*[.、)]\s*"#,
                                      options: .regularExpression) {
                line = String(line[range.upperBound...])
            }
            var title = line
            var artist = ""
            for sep in [" - ", " — ", " – ", "\t", " | "] {
                if let r = line.range(of: sep) {
                    title = String(line[..<r.lowerBound])
                    artist = String(line[r.upperBound...])
                    break
                }
            }
            title = title.trimmingCharacters(in: .whitespaces)
            artist = artist.trimmingCharacters(in: .whitespaces)
            if !title.isEmpty {
                out.lines.append(ImportLine(title: title, artist: artist))
            }
        }
        out.note = out.lines.isEmpty
            ? "没解析出歌曲，每行一首「歌名 - 歌手」试试"
            : "解析出 \(out.lines.count) 首，匹配后加入收藏"
        return out
    }
}

// MARK: - 本地歌曲池（电台/心情/报告共用口径）

@MainActor
func localTrackPool(app: AppState, downloads: DownloadStore) -> [Track] {
    var seen = Set<String>()
    var pool: [Track] = []
    let all = app.recent + app.collection
        + downloads.items.map { $0.track } + downloads.localTracks
    for t in all where !seen.contains(t.id) {
        seen.insert(t.id)
        pool.append(t)
    }
    return pool
}

func splitArtists(_ artist: String) -> [String] {
    artist.replacingOccurrences(of: "、", with: "/")
        .replacingOccurrences(of: "&", with: "/")
        .components(separatedBy: "/")
        .map { $0.trimmingCharacters(in: .whitespaces) }
        .filter { !$0.isEmpty && $0 != "未知歌手" }
}

// MARK: - 封面取色流动背景（取色失败回退 accent/暖光，不假装）

struct CoverFlowBackground: View {
    var cover: String
    @State private var colors: [Color] = []
    @State private var drift = false

    var body: some View {
        ZStack {
            blob(color: colors.first ?? Color.rose,
                 size: 420, x: drift ? -120 : -190, y: drift ? -260 : -180)
            blob(color: colors.count > 1 ? colors[1] : Color(hex: 0xF2B15C),
                 size: 380, x: drift ? 170 : 110, y: drift ? 240 : 310)
            if colors.count > 2 {
                blob(color: colors[2], size: 300,
                     x: drift ? 60 : -40, y: drift ? -40 : 60)
            }
        }
        .allowsHitTesting(false)
        .onAppear {
            withAnimation(.easeInOut(duration: 9).repeatForever(autoreverses: true)) {
                drift = true
            }
        }
        .task(id: cover) { await loadColors() }
    }

    private func blob(color: Color, size: CGFloat,
                      x: CGFloat, y: CGFloat) -> some View {
        Circle()
            .fill(RadialGradient(colors: [color.opacity(0.55), color.opacity(0)],
                                 center: .center, startRadius: 0,
                                 endRadius: size / 2))
            .frame(width: size, height: size)
            .blur(radius: 30)
            .offset(x: x, y: y)
    }

    @MainActor private func loadColors() async {
        guard !cover.isEmpty, let url = URL(string: coverURL(cover, size: 200)),
              let (data, _) = try? await URLSession.shared.data(from: url),
              let image = UIImage(data: data) else {
            colors = []
            return
        }
        colors = Self.extractColors(from: image)
    }

    /// 缩到 24×24 后按色相分桶取最饱和的三个代表色；纯灰封面返回空走回退色。
    static func extractColors(from image: UIImage) -> [Color] {
        let side = 24
        guard let cg = image.cgImage else { return [] }
        var pixels = [UInt8](repeating: 0, count: side * side * 4)
        guard let ctx = CGContext(
            data: &pixels, width: side, height: side, bitsPerComponent: 8,
            bytesPerRow: side * 4, space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
        else { return [] }
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: side, height: side))
        // 12 个色相桶：累计饱和度加权的 RGB
        var buckets = [(r: Double, g: Double, b: Double, w: Double)](
            repeating: (0, 0, 0, 0), count: 12)
        for i in 0..<(side * side) {
            let r = Double(pixels[i * 4]) / 255
            let g = Double(pixels[i * 4 + 1]) / 255
            let b = Double(pixels[i * 4 + 2]) / 255
            let mx = max(r, g, b), mn = min(r, g, b)
            let sat = mx <= 0 ? 0 : (mx - mn) / mx
            guard sat > 0.18, mx > 0.12 else { continue }
            var hue: Double
            if mx == r { hue = (g - b) / (mx - mn) }
            else if mx == g { hue = 2 + (b - r) / (mx - mn) }
            else { hue = 4 + (r - g) / (mx - mn) }
            hue = hue * 60
            if hue < 0 { hue += 360 }
            let idx = min(11, Int(hue / 30))
            let w = sat * (0.4 + mx)
            buckets[idx].r += r * w
            buckets[idx].g += g * w
            buckets[idx].b += b * w
            buckets[idx].w += w
        }
        return buckets.filter { $0.w > 0 }
            .sorted { $0.w > $1.w }
            .prefix(3)
            .map { Color(red: $0.r / $0.w, green: $0.g / $0.w,
                         blue: $0.b / $0.w) }
    }
}

// MARK: - 频谱律动条（视觉律动，非真实 FFT；暂停时静止省电）

struct SpectrumBars: View {
    @Environment(\.colorScheme) var scheme
    var playing: Bool
    var barCount: Int = 28
    var height: CGFloat = 30

    var body: some View {
        let pal = TXPalette.resolve(scheme)
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !playing)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSinceReferenceDate
                let gap: CGFloat = 3
                let barW = (size.width - gap * CGFloat(barCount - 1)) / CGFloat(barCount)
                for i in 0..<barCount {
                    let level: Double
                    if playing {
                        let a = sin(t * 3.1 + Double(i) * 0.55)
                        let b = sin(t * 5.7 + Double(i) * 1.31)
                        let c = sin(t * 1.9 + Double(i) * 0.23)
                        level = 0.18 + 0.82 * abs(a * 0.5 + b * 0.32 + c * 0.18)
                    } else {
                        level = 0.12
                    }
                    let h = max(3, size.height * CGFloat(level))
                    let rect = CGRect(x: CGFloat(i) * (barW + gap),
                                      y: size.height - h, width: barW, height: h)
                    let color = i % 5 == 4 ? pal.warm : pal.accent
                    ctx.fill(Path(roundedRect: rect, cornerRadius: barW / 2),
                             with: .color(color.opacity(playing ? 0.85 : 0.35)))
                }
            }
        }
        .frame(height: height)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

// MARK: - 歌词页粒子飘雪（比全局雪更密一点，带少量暖色微光）

struct LyricSnowView: View {
    @Environment(\.colorScheme) var scheme
    private struct Flake {
        var x: Double; var speed: Double; var radius: Double
        var phase: Double; var offset: Double; var alpha: Double; var warm: Bool
    }
    private let flakes: [Flake] = (0..<52).map { i in
        var seed = UInt64(i &* 2246822519 &+ 3266489917)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return Flake(x: rand(), speed: 18 + rand() * 42,
                     radius: 0.9 + rand() * 2.6, phase: rand() * 6.28,
                     offset: rand(), alpha: 0.3 + rand() * 0.6,
                     warm: i % 7 == 0)
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSinceReferenceDate
                let dark = scheme == .dark
                for f in flakes {
                    let y = (f.offset * size.height + t * f.speed)
                        .truncatingRemainder(dividingBy: size.height + 10) - 5
                    let x = f.x * size.width + sin(t * 1.1 + f.phase) * 10
                    let tw = 0.6 + 0.4 * sin(t * 2.2 + f.phase * 2)
                    let rect = CGRect(x: x, y: y,
                                      width: f.radius * 2, height: f.radius * 2)
                    let color = f.warm ? Color(hex: 0xF2B15C)
                        : (dark ? Color.white : Color(hex: 0x9FB2C9))
                    ctx.fill(Path(ellipseIn: rect),
                             with: .color(color.opacity(
                                f.alpha * tw * (dark ? 0.9 : 0.65))))
                }
            }
        }
        .allowsHitTesting(false)
    }
}

// MARK: - 节日彩蛋彩带（点节日徽章触发，一次 1.6 秒）

struct ConfettiView: View {
    var start: Date
    private struct Piece {
        var x: Double; var vx: Double; var vy: Double
        var size: Double; var spin: Double; var colorIdx: Int
    }
    private let pieces: [Piece] = (0..<70).map { i in
        var seed = UInt64(i &* 2654435761 &+ 97)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return Piece(x: 0.15 + rand() * 0.7, vx: (rand() - 0.5) * 90,
                     vy: 60 + rand() * 160, size: 4 + rand() * 5,
                     spin: rand() * 6.28, colorIdx: i % 5)
    }
    private let palette: [Color] = [
        Color(hex: 0xE0483E), Color(hex: 0x2E9E6B), Color(hex: 0xF2B15C),
        Color(hex: 0xF43F5E), Color.white,
    ]

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSince(start)
                guard t >= 0, t < 1.8 else { return }
                for p in pieces {
                    let x = p.x * size.width + p.vx * t
                    let y = -20 + p.vy * t + 260 * t * t
                    let alpha = max(0, 1 - t / 1.8)
                    var c = ctx
                    c.translateBy(x: x, y: y)
                    c.rotate(by: .radians(p.spin + t * 5))
                    let rect = CGRect(x: -p.size / 2, y: -p.size / 4,
                                      width: p.size, height: p.size / 2)
                    c.fill(Path(roundedRect: rect, cornerRadius: 1.5),
                           with: .color(palette[p.colorIdx].opacity(alpha)))
                }
            }
        }
        .allowsHitTesting(false)
    }
}

// MARK: - 听歌报告（本地口径：最近+收藏+离线下载，不含账号累计）

struct ListeningReportView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    private var pool: [Track] { localTrackPool(app: app, downloads: downloads) }
    private var occurrences: [Track] {
        app.recent + app.collection + downloads.items.map { $0.track }
    }
    private var topArtists: [(String, Int)] {
        var counts: [String: Int] = [:]
        for t in occurrences {
            for name in splitArtists(t.artist) { counts[name, default: 0] += 1 }
        }
        return counts.sorted { $0.value > $1.value }.prefix(8).map { ($0.key, $0.value) }
    }
    private var sourceRows: [(String, Int)] {
        var counts: [String: Int] = [:]
        for t in pool { counts[t.sourceName, default: 0] += 1 }
        return counts.sorted { $0.value > $1.value }.map { ($0.key, $0.value) }
    }
    private var totalDurationText: String {
        let secs = pool.reduce(0) { $0 + max(0, $1.duration) }
        if secs < 60 { return "—" }
        let mins = Int(secs / 60)
        return mins >= 60 ? "\(mins / 60) 小时 \(mins % 60) 分" : "\(mins) 分钟"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "听歌报告",
                           subtitle: "按这台设备上的最近播放、本地收藏和离线下载统计，不含网易云账号累计数据。",
                           showBack: true)
                AnnualReportBanner()
                if pool.isEmpty {
                    TXEmptyView(text: "还没有本地听歌数据，听几首、收藏几首再来看报告",
                                actionTitle: "去搜歌") { app.openSearch() }
                } else {
                    overviewSection
                    if !topArtists.isEmpty { artistsSection }
                    if !sourceRows.isEmpty { sourcesSection }
                    if !app.recent.isEmpty {
                        VStack(alignment: .leading, spacing: 0) {
                            SectionHead(title: "最近在听", actionLabel: "查看全部") {
                                app.go(.recent)
                            }
                            TrackList(tracks: Array(app.recent.prefix(5)))
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
    }

    private var overviewSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "概览")
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10),
                                GridItem(.flexible(), spacing: 10)],
                      spacing: 10) {
                statCard(label: "最近播放", value: "\(app.recent.count) 首",
                         icon: "clock")
                statCard(label: "本地收藏", value: "\(app.collection.count) 首",
                         icon: "heart")
                statCard(label: "离线下载", value: "\(downloads.items.count) 首",
                         icon: "arrow.down.circle")
                statCard(label: "歌曲总时长", value: totalDurationText,
                         icon: "timer")
            }
            if let top = topArtists.first {
                Text("这阵子最常陪你的是 \(top.0)，本地记录里出现了 \(top.1) 次。")
                    .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                    .padding(.top, 14)
            }
        }
    }

    private func statCard(label: String, value: String, icon: String) -> some View {
        GlassCard(corner: TX.radiusCard) {
            VStack(alignment: .leading, spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 18, weight: .medium))
                    .foregroundColor(pal.accent)
                Text(value).font(TXFont.font(size: 20, weight: .bold))
                    .foregroundColor(pal.text).lineLimit(1)
                    .minimumScaleFactor(0.7)
                Text(label).font(TXFont.font(size: 12)).foregroundColor(pal.dim)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
        }
    }

    private var artistsSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "常听歌手", note: "本地记录次数")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    ForEach(Array(topArtists.enumerated()), id: \.offset) { i, row in
                        barRow(rank: i + 1, label: row.0, count: row.1,
                               maxCount: topArtists.first?.1 ?? 1,
                               unit: "次")
                        if i < topArtists.count - 1 {
                            Rectangle().fill(pal.hairline).frame(height: 1)
                                .padding(.horizontal, 20)
                        }
                    }
                }
                .padding(.vertical, 8)
            }
        }
    }

    private var sourcesSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "来源分布", note: "共 \(pool.count) 首")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    ForEach(Array(sourceRows.enumerated()), id: \.offset) { i, row in
                        barRow(rank: 0, label: row.0, count: row.1,
                               maxCount: sourceRows.first?.1 ?? 1,
                               unit: "首")
                        if i < sourceRows.count - 1 {
                            Rectangle().fill(pal.hairline).frame(height: 1)
                                .padding(.horizontal, 20)
                        }
                    }
                }
                .padding(.vertical, 8)
            }
        }
    }

    private func barRow(rank: Int, label: String, count: Int,
                        maxCount: Int, unit: String) -> some View {
        HStack(spacing: 12) {
            if rank > 0 {
                Text("\(rank)")
                    .font(TXFont.font(size: 15, weight: .heavy))
                    .foregroundColor(rank <= 3 ? pal.accent : pal.faint)
                    .frame(width: 22)
            }
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(label).font(TXFont.font(size: 15, weight: .medium))
                        .foregroundColor(pal.text).lineLimit(1)
                    Spacer()
                    Text("\(count) \(unit)")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(pal.fill)
                        Capsule().fill(rank > 0 && rank <= 3 ? pal.accent : pal.warm)
                            .frame(width: max(10, geo.size.width
                                              * CGFloat(count) / CGFloat(max(1, maxCount))))
                    }
                }
                .frame(height: 7)
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
    }
}

// MARK: - 歌单导入导出页

struct PlaylistTransferView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @State private var exportSource = "collection"
    @State private var exportFormat = "json"
    @State private var shareItem: ExportItem?
    @State private var importText = ""
    @State private var parsed: ParsedImport?
    @State private var matching = false
    @State private var matchDone = 0
    @State private var matched: [Track] = []
    @State private var failedLines: [ImportLine] = []
    @State private var resultNote = ""

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var exportTracks: [Track] {
        switch exportSource {
        case "recent": return app.recent
        case "queue": return player.queue
        case "downloads": return downloads.items.map { $0.track }
        default: return app.collection
        }
    }
    private var exportName: String {
        switch exportSource {
        case "recent": return "最近播放"
        case "queue": return "当前队列"
        case "downloads": return "离线下载"
        default: return app.collectionTitle
        }
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "歌单导入导出",
                           subtitle: "导出 JSON 能原样导回来，TXT 是歌名清单，粘贴别人的歌单也能匹配导入。",
                           showBack: true)
                exportSection
                importSection
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .sheet(item: $shareItem) { item in
            ShareSheet(items: [item.url])
        }
    }

    private var exportSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "导出", note: "\(exportTracks.count) 首")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 14) {
                    chipRow(options: [("collection", "我的收藏"),
                                      ("recent", "最近播放"),
                                      ("queue", "当前队列"),
                                      ("downloads", "离线下载")],
                            selection: $exportSource)
                    chipRow(options: [("json", "JSON（可导回）"),
                                      ("txt", "TXT（歌名清单）")],
                            selection: $exportFormat)
                    HStack(spacing: 10) {
                        PillButton(title: "分享文件", icon: "square.and.arrow.up",
                                   primary: true, disabled: exportTracks.isEmpty) {
                            if let url = PlaylistTransfer.makeFile(
                                name: exportName, tracks: exportTracks,
                                format: exportFormat) {
                                shareItem = ExportItem(url: url)
                            } else {
                                app.toast("导出文件生成失败，换个格式试试")
                            }
                        }
                        PillButton(title: "复制文本", icon: "doc.on.doc",
                                   disabled: exportTracks.isEmpty) {
                            let text = exportFormat == "json"
                                ? PlaylistTransfer.jsonText(name: exportName,
                                                            tracks: exportTracks)
                                : PlaylistTransfer.txtText(name: exportName,
                                                           tracks: exportTracks)
                            if let text = text {
                                UIPasteboard.general.string = text
                                app.toast("已复制 \(exportTracks.count) 首到剪贴板")
                            } else {
                                app.toast("复制失败，换分享文件试试")
                            }
                        }
                    }
                    if exportTracks.isEmpty {
                        Text("这个列表还是空的，先听几首或收藏几首。")
                            .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    private func chipRow(options: [(String, String)],
                         selection: Binding<String>) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 96), spacing: 8)],
                  alignment: .leading, spacing: 8) {
            ForEach(options, id: \.0) { option in
                Button { selection.wrappedValue = option.0 } label: {
                    Text(option.1)
                        .font(TXFont.font(size: 13, weight: .medium))
                        .foregroundColor(selection.wrappedValue == option.0
                                         ? pal.text : pal.dim)
                        .lineLimit(1).minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity).frame(height: 36)
                        .background(selection.wrappedValue == option.0
                                    ? pal.accentSoft : pal.fill)
                        .clipShape(Capsule())
                }
                .buttonStyle(TXPressStyle())
            }
        }
    }

    private var importSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "导入")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 14) {
                    Text("粘贴听雪导出的 JSON，或每行一首「歌名 - 歌手」的清单。纯文本会逐首去网易云搜索匹配（最多 50 首），匹配上的加入\(app.collectionTitle)。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .lineSpacing(3)
                    TextEditor(text: $importText)
                        .font(TXFont.font(size: 14))
                        .foregroundColor(pal.text)
                        .frame(height: 130)
                        .padding(10)
                        .background(pal.fill)
                        .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                    HStack(spacing: 10) {
                        PillButton(title: "从剪贴板粘贴", icon: "doc.on.doc") {
                            if let text = UIPasteboard.general.string,
                               !text.isEmpty {
                                importText = text
                                app.toast("已粘贴，点解析看看")
                            } else {
                                app.toast("剪贴板里没有文字")
                            }
                        }
                        PillButton(title: "解析", icon: "magnifyingglass",
                                   primary: true,
                                   disabled: importText.trimmingCharacters(
                                       in: .whitespacesAndNewlines).isEmpty) {
                            parsed = PlaylistTransfer.parse(importText)
                            matched = []
                            failedLines = []
                            resultNote = ""
                        }
                    }
                    if let parsed = parsed {
                        Text(parsed.note)
                            .font(TXFont.font(size: 14, weight: .medium))
                            .foregroundColor(pal.text)
                        if !parsed.tracks.isEmpty {
                            HStack(spacing: 10) {
                                PillButton(title: "加入\(app.collectionTitle)",
                                           icon: "heart", primary: true) {
                                    let result = app.importToCollection(parsed.tracks)
                                    resultNote = "已加入 \(result.added) 首"
                                        + (result.skipped > 0
                                           ? "，跳过 \(result.skipped) 首（已收藏或本地文件）"
                                           : "")
                                    app.toast(resultNote)
                                }
                                PillButton(title: "直接播放", icon: "play.fill") {
                                    let playable = parsed.tracks.filter { !$0.isLocal }
                                    if playable.isEmpty {
                                        app.toast("这些歌都是本地文件，没法直接播")
                                    } else {
                                        player.playQueue(playable, start: 0)
                                        app.toast("开始播放导入的 \(playable.count) 首")
                                    }
                                }
                            }
                            TrackList(tracks: Array(parsed.tracks.prefix(8)))
                        }
                        if !parsed.lines.isEmpty {
                            VStack(alignment: .leading, spacing: 4) {
                                ForEach(Array(parsed.lines.prefix(8))) { line in
                                    Text(line.artist.isEmpty
                                         ? line.title
                                         : "\(line.title) - \(line.artist)")
                                        .font(TXFont.font(size: 14))
                                        .foregroundColor(pal.dim).lineLimit(1)
                                }
                                if parsed.lines.count > 8 {
                                    Text("……共 \(parsed.lines.count) 首")
                                        .font(TXFont.font(size: 13))
                                        .foregroundColor(pal.faint)
                                }
                            }
                            PillButton(
                                title: matching
                                    ? "匹配中 \(matchDone)/\(min(50, parsed.lines.count))"
                                    : "匹配并加入\(app.collectionTitle)",
                                icon: "wand.and.stars", primary: true,
                                disabled: matching) {
                                Task { await matchLines(parsed.lines) }
                            }
                        }
                    }
                    if !resultNote.isEmpty {
                        Text(resultNote)
                            .font(TXFont.font(size: 14)).foregroundColor(pal.accent)
                    }
                    if !matched.isEmpty {
                        HStack(spacing: 10) {
                            PillButton(title: "播放匹配到的 \(matched.count) 首",
                                       icon: "play.fill") {
                                player.playQueue(matched, start: 0)
                            }
                        }
                        TrackList(tracks: Array(matched.prefix(8)))
                    }
                    if !failedLines.isEmpty {
                        Text("没匹配上 \(failedLines.count) 首："
                             + failedLines.prefix(5)
                                .map { $0.title }.joined(separator: "、")
                             + (failedLines.count > 5 ? " 等" : ""))
                            .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    @MainActor private func matchLines(_ lines: [ImportLine]) async {
        matching = true
        matchDone = 0
        matched = []
        failedLines = []
        resultNote = ""
        let batch = Array(lines.prefix(50))
        for line in batch {
            let keyword = line.artist.isEmpty
                ? line.title : "\(line.title) \(line.artist)"
            let results = (try? await MusicAPI.search(
                source: "netease", keyword: keyword)) ?? []
            if let best = Self.bestMatch(for: line, in: results) {
                if !matched.contains(where: { $0.id == best.id }) {
                    matched.append(best)
                }
            } else {
                failedLines.append(line)
            }
            matchDone += 1
        }
        matching = false
        let result = app.importToCollection(matched)
        resultNote = "匹配上 \(matched.count) 首，已加入 \(result.added) 首"
            + (result.skipped > 0 ? "，跳过 \(result.skipped) 首（已收藏）" : "")
            + (lines.count > 50 ? "；超过 50 首的部分这次没处理" : "")
        app.toast(resultNote)
    }

    /// 歌名/歌手对得上才算匹配上，搜到一堆不相干的不硬凑。
    static func bestMatch(for line: ImportLine, in results: [Track]) -> Track? {
        func norm(_ s: String) -> String {
            s.lowercased().replacingOccurrences(of: " ", with: "")
        }
        let wantTitle = norm(line.title)
        let wantArtist = norm(line.artist)
        var best: Track?
        var bestScore = 1  // 至少歌名沾边（2 分）才收
        for track in results {
            var score = 0
            let title = norm(track.title)
            if title == wantTitle { score += 4 }
            else if title.contains(wantTitle) || wantTitle.contains(title) {
                score += 2
            }
            if !wantArtist.isEmpty {
                let artist = norm(track.artist)
                if artist.contains(wantArtist) || wantArtist.contains(artist) {
                    score += 2
                }
            }
            if score > bestScore {
                bestScore = score
                best = track
            }
        }
        return best
    }
}

// MARK: - 歌曲信息弹窗

struct SongInfoSheet: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @Environment(\.dismiss) var dismiss
    var track: Track
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    private var statusText: String {
        if track.isLocal { return "本地文件" }
        if track.isPreview { return "试听片段" }
        if track.isGreyed { return "暂时播不了，可点开重试" }
        if !track.playable {
            return track.reason.isEmpty ? "不可播" : track.reason
        }
        return "可播放"
    }
    private var feeText: String? {
        switch track.fee {
        case 1: return "VIP 歌曲"
        case 4: return "数字专辑"
        case 8: return "低音质免费 / 高音质 VIP"
        default: return nil
        }
    }

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    HStack(spacing: 16) {
                        CoverImage(url: track.cover, size: 88,
                                   corner: TX.radiusCard)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(track.title)
                                .font(TXFont.font(size: 19, weight: .bold))
                                .foregroundColor(pal.text).lineLimit(2)
                            Text(track.artist)
                                .font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                                .lineLimit(1)
                            Text(track.sourceName)
                                .font(TXFont.font(size: 12, weight: .bold))
                                .foregroundColor(pal.accent)
                                .padding(.horizontal, 8).frame(height: 20)
                                .background(pal.accentSoft)
                                .clipShape(Capsule())
                        }
                        Spacer(minLength: 0)
                    }
                    GlassCard(corner: TX.radiusLarge) {
                        VStack(spacing: 0) {
                            infoRow("歌手", track.artist.isEmpty ? "未知" : track.artist)
                            infoRow("专辑", track.album.isEmpty ? "未知" : track.album)
                            infoRow("时长", track.duration > 0
                                    ? fmtTime(track.duration) : "未知")
                            infoRow("来源", track.sourceName)
                            infoRow("状态", statusText)
                            if let fee = feeText { infoRow("付费类型", fee) }
                            if downloads.isDownloaded(track) {
                                infoRow("离线下载", "已下载到本机")
                            }
                            if let file = track.localFile {
                                infoRow("本地文件", file)
                            }
                            infoRow("收藏状态", app.hearted(track)
                                    ? "已红心 / 已收藏" : "未收藏")
                            infoRow("歌曲 ID", track.sid, last: true)
                        }
                        .padding(.vertical, 8)
                    }
                    HStack(spacing: 10) {
                        PillButton(title: "复制歌曲信息", icon: "doc.on.doc") {
                            UIPasteboard.general.string =
                                "\(track.title) - \(track.artist)"
                                + (track.album.isEmpty ? "" : "《\(track.album)》")
                                + "（\(track.sourceName) \(track.sid)）"
                            app.toast("已复制歌曲信息")
                        }
                        if let artistId = track.artistId, artistId != 0,
                           !track.isExternal {
                            PillButton(title: "查看歌手", icon: "person") {
                                dismiss()
                                app.go(.artist(id: artistId, name: track.artist))
                            }
                        }
                        if let albumId = track.neteaseAlbumId, albumId != 0,
                           !track.isExternal {
                            PillButton(title: "查看专辑", icon: "opticaldisc") {
                                dismiss()
                                app.go(.album(id: albumId, name: track.album))
                            }
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 20)
                .padding(.bottom, 40)
            }
            .background(pal.bg)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { dismiss() }.foregroundColor(pal.accent)
                }
            }
        }
        .navigationViewStyle(.stack)
    }

    private func infoRow(_ label: String, _ value: String,
                         last: Bool = false) -> some View {
        VStack(spacing: 0) {
            HStack(alignment: .top, spacing: 16) {
                Text(label).font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                    .frame(width: 72, alignment: .leading)
                Text(value).font(TXFont.font(size: 14, weight: .medium))
                    .foregroundColor(pal.text)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .textSelection(.enabled)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 11)
            if !last {
                Rectangle().fill(pal.hairline).frame(height: 1)
                    .padding(.horizontal, 20)
            }
        }
    }
}

// MARK: - 设置：均衡器预设 + 视觉效果开关

struct EqualizerSection: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                Text("均衡器").font(TXFont.section).foregroundColor(pal.text)
                Text("预设未生效")
                    .font(TXFont.font(size: 11, weight: .bold))
                    .foregroundColor(pal.warm)
                    .padding(.horizontal, 8).frame(height: 20)
                    .background(pal.fill).clipShape(Capsule())
            }
            .padding(.bottom, 8)
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 16) {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 76), spacing: 8)],
                              alignment: .leading, spacing: 8) {
                        ForEach(EqPreset.allCases) { preset in
                            Button { app.eqPreset = preset } label: {
                                Text(preset.label)
                                    .font(TXFont.font(size: 14, weight: .medium))
                                    .foregroundColor(app.eqPreset == preset
                                                     ? pal.text : pal.dim)
                                    .frame(maxWidth: .infinity).frame(height: 38)
                                    .background(app.eqPreset == preset
                                                ? pal.accentSoft : pal.fill)
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(TXPressStyle())
                        }
                    }
                    bandChart
                    Text("\(app.eqPreset.label)：\(app.eqPreset.desc)。")
                        .font(TXFont.font(size: 14)).foregroundColor(pal.text)
                    Text("先说清：预设会保存，但当前版本还没真正改变声音。听雪用系统播放器播在线流，没有现成的均衡器节点；真均衡器要接音频处理并在真机上验过才敢打开，所以这里不假装已生效。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .lineSpacing(3)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    private var bandChart: some View {
        HStack(alignment: .top, spacing: 0) {
            ForEach(Array(app.eqPreset.gains.enumerated()), id: \.offset) { i, gain in
                VStack(spacing: 6) {
                    ZStack {
                        Rectangle().fill(pal.hairline).frame(height: 1)
                        Capsule()
                            .fill(gain == 0 ? pal.faint : pal.accent)
                            .frame(width: 14,
                                   height: max(4, abs(gain) / 6 * 30))
                            .offset(y: gain >= 0
                                    ? -max(4, abs(gain) / 6 * 30) / 2
                                    : max(4, abs(gain) / 6 * 30) / 2)
                    }
                    .frame(height: 64)
                    Text(gain == 0 ? "0" : String(format: "%+.0f", gain))
                        .font(TXFont.font(size: 11, weight: .semibold))
                        .foregroundColor(pal.dim)
                    Text(EqPreset.bandLabels[i])
                        .font(TXFont.font(size: 11)).foregroundColor(pal.faint)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .animation(.easeInOut(duration: 0.3), value: app.eqPreset)
        .accessibilityLabel("均衡器五段增益图")
    }
}

struct EffectsSection: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("播放页效果").font(TXFont.section).foregroundColor(pal.text)
                .padding(.bottom, 8)
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    fxRow("封面取色流动背景", "从封面提取颜色，在播放页慢慢流动",
                          $app.flowBgOn)
                    divider
                    fxRow("频谱律动条", "跟着播放律动的视觉条（不是真实频谱）",
                          $app.spectrumOn)
                    divider
                    fxRow("歌词页粒子飘雪", "歌词页飘雪粒子，带一点暖光",
                          $app.lyricSnowOn)
                    divider
                    fxRow("节日彩蛋", "节日当天播放页有徽章，点它撒彩带",
                          $app.festivalFxOn)
                    divider
                    fxRow("大字歌词", "歌词页字号放大，看着不费劲",
                          $app.bigLyricsOn)
                    Text("效果都做了省电处理：暂停时律动条静止，流动背景用系统动画，不持续烧 CPU。觉得晃眼随时关。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20).padding(.vertical, 14)
                }
            }
        }
    }

    private var divider: some View {
        Rectangle().fill(pal.hairline).frame(height: 1)
            .padding(.horizontal, 20)
    }

    private func fxRow(_ title: String, _ note: String,
                       _ isOn: Binding<Bool>) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(TXFont.font(size: 15, weight: .medium))
                    .foregroundColor(pal.text)
                Text(note).font(TXFont.font(size: 13)).foregroundColor(pal.dim)
            }
            Spacer()
            TXSwitch(isOn: isOn, label: title)
        }
        .padding(.horizontal, 20)
        .frame(height: 56)
    }
}

// MARK: - 雪夜电台

struct SnowRadioView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @State private var lineup: [Track] = []
    @State private var building = false
    @State private var note = ""
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    private var pool: [Track] { localTrackPool(app: app, downloads: downloads) }
    private var hourText: String {
        let hour = Calendar.current.component(.hour, from: Date())
        if hour >= 23 || hour < 5 { return "夜深了，电台给你留了盏灯" }
        if hour >= 18 { return "夜幕落下来，慢慢听" }
        return "白天也能开，雪夜电台不挑时间"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "雪夜电台", subtitle: hourText, showBack: true)
                heroCard
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: "今晚歌单",
                                note: lineup.isEmpty ? "" : "\(lineup.count) 首",
                                actionLabel: "换一批") {
                        Task { await buildLineup() }
                    }
                    if building && lineup.isEmpty {
                        SkeletonRows(n: 6)
                    } else if lineup.isEmpty {
                        TXEmptyView(text: note.isEmpty
                                    ? "本地池子还是空的，收藏几首歌再来开电台"
                                    : note,
                                    actionTitle: "去搜歌") { app.openSearch() }
                    } else {
                        if !note.isEmpty {
                            Text(note).font(TXFont.font(size: 13))
                                .foregroundColor(pal.dim).padding(.bottom, 8)
                        }
                        TrackList(tracks: lineup)
                    }
                }
                sleepSection
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task { if lineup.isEmpty { await buildLineup() } }
    }

    private var heroCard: some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 16) {
                HStack(spacing: 16) {
                    ZStack {
                        Circle().fill(LinearGradient(
                            colors: [Color(hex: 0x1E2A4A), Color(hex: 0x0F1013)],
                            startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 76, height: 76)
                        Image(systemName: "moon.stars.fill")
                            .font(.system(size: 32))
                            .foregroundColor(Color(hex: 0xF2D492))
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("从你的歌里挑夜晚的")
                            .font(TXFont.font(size: 17, weight: .bold))
                            .foregroundColor(pal.text)
                        Text("本地池 \(pool.count) 首 · 按夜晚关键词和慢歌加权洗牌，池子不够会去网易云补")
                            .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                            .lineSpacing(3)
                    }
                    Spacer(minLength: 0)
                }
                if app.spectrumOn {
                    SpectrumBars(playing: player.isPlaying, height: 26)
                }
                HStack(spacing: 10) {
                    PillButton(title: building ? "组歌单中…" : "开播电台",
                               icon: "radio", primary: true,
                               disabled: building || lineup.isEmpty) {
                        player.playQueue(lineup, start: 0)
                        app.toast("雪夜电台开播，共 \(lineup.count) 首")
                    }
                    PillButton(title: "换一批", icon: "arrow.triangle.2.circlepath",
                               disabled: building) {
                        Task { await buildLineup() }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(20)
        }
    }

    private var sleepSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "听着睡")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 12) {
                    Text("开播后设个睡眠定时，到了自动停。")
                        .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                    HStack(spacing: 8) {
                        ForEach([30, 45, 60], id: \.self) { mins in
                            PillButton(title: "\(mins) 分钟") {
                                player.setSleep(minutes: mins)
                            }
                        }
                        PillButton(title: "播完这首") {
                            player.setSleep(minutes: -1)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    @MainActor private func buildLineup() async {
        building = true
        defer { building = false }
        var candidates = pool
        note = ""
        if candidates.count < 10 {
            for keyword in ["雪夜", "夜晚"] {
                let found = (try? await MusicAPI.search(
                    source: "netease", keyword: keyword)) ?? []
                let seen = Set(candidates.map { $0.id })
                candidates += found.filter { !seen.contains($0.id) }
                if candidates.count >= 20 { break }
            }
            if candidates.count > pool.count {
                note = "本地池子不够，已用网易云搜索补了 \(candidates.count - pool.count) 首"
            }
        }
        guard !candidates.isEmpty else {
            lineup = []
            note = "本地没有歌，网易云搜索也没补上，检查网络或先收藏几首"
            return
        }
        let nightWords = ["夜", "雪", "月", "星", "梦", "雨", "晚安", "night",
                          "moon", "star", "dream", "rain", "winter", "snow"]
        let scored = candidates.map { track -> (Track, Double) in
            let text = (track.title + track.artist + track.album).lowercased()
            var score = Double.random(in: 0...3)
            for word in nightWords where text.contains(word) { score += 2 }
            if track.duration >= 240 { score += 1 }
            if app.collection.contains(where: { $0.id == track.id }) {
                score += 0.5
            }
            return (track, score)
        }
        lineup = scored.sorted { $0.1 > $1.1 }.prefix(30).map { $0.0 }
    }
}

// MARK: - 心情选歌

enum Mood: String, CaseIterable, Identifiable {
    case happy, sad, heal, fired, focus, sleep
    var id: String { rawValue }
    var label: String {
        switch self {
        case .happy: return "开心"
        case .sad: return "难过"
        case .heal: return "治愈"
        case .fired: return "热血"
        case .focus: return "专注"
        case .sleep: return "睡前"
        }
    }
    var icon: String {
        switch self {
        case .happy: return "sun.max"
        case .sad: return "cloud.rain"
        case .heal: return "leaf"
        case .fired: return "flame"
        case .focus: return "target"
        case .sleep: return "moon"
        }
    }
    var keywords: [String] {
        switch self {
        case .happy: return ["快乐", "开心", "阳光", "夏日", "甜", "happy", "sunshine"]
        case .sad: return ["眼泪", "遗憾", "失去", "孤单", "哭", "sad", "tears"]
        case .heal: return ["治愈", "温暖", "慢慢", "光", "希望", "heal", "warm"]
        case .fired: return ["燃", "战斗", "无敌", "热血", "战", "fire", "power"]
        case .focus: return ["钢琴", "纯音乐", "piano", "lofi", "专注", "轻音乐"]
        case .sleep: return ["晚安", "摇篮", "夜", "梦", "sleep", "lullaby", "安眠"]
        }
    }
    var searchKeyword: String {
        switch self {
        case .happy: return "快乐 阳光"
        case .sad: return "伤感 情歌"
        case .heal: return "治愈 温暖"
        case .fired: return "热血 燃"
        case .focus: return "钢琴 纯音乐"
        case .sleep: return "晚安 助眠"
        }
    }
}

struct MoodPickView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @State private var mood: Mood = .heal
    @State private var results: [Track] = []
    @State private var loading = false
    @State private var note = ""
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "心情选歌",
                           subtitle: "先从你的本地歌里按关键词挑，不够再去网易云补。关键词匹配，不是 AI 读心。",
                           showBack: true)
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 10),
                                    GridItem(.flexible(), spacing: 10),
                                    GridItem(.flexible(), spacing: 10)],
                          spacing: 10) {
                    ForEach(Mood.allCases) { item in
                        Button {
                            mood = item
                            Task { await build(for: item) }
                        } label: {
                            VStack(spacing: 8) {
                                Image(systemName: item.icon)
                                    .font(.system(size: 22, weight: .medium))
                                    .foregroundColor(mood == item
                                                     ? pal.accent : pal.dim)
                                Text(item.label)
                                    .font(TXFont.font(size: 15, weight: .bold))
                                    .foregroundColor(pal.text)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 16)
                            .background(mood == item ? pal.accentSoft : pal.surface)
                            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
                            .shadow(color: pal.cardShadow, radius: 3, y: 1)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(TXPressStyle())
                        .accessibilityLabel("心情：\(item.label)")
                    }
                }
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: "\(mood.label)歌单",
                                note: results.isEmpty ? "" : "\(results.count) 首",
                                actionLabel: "换一批") {
                        Task { await build(for: mood) }
                    }
                    if loading && results.isEmpty {
                        SkeletonRows(n: 6)
                    } else if results.isEmpty {
                        TXEmptyView(text: note.isEmpty
                                    ? "没挑到歌，换个心情或检查网络" : note)
                    } else {
                        if !note.isEmpty {
                            Text(note).font(TXFont.font(size: 13))
                                .foregroundColor(pal.dim).padding(.bottom, 8)
                        }
                        PlayButtons(
                            onPlayAll: { player.playQueue(results, start: 0) },
                            onShuffle: {
                                player.playQueue(results, start: 0, shuffle: true)
                            })
                        .padding(.bottom, 12)
                        TrackList(tracks: results)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task { if results.isEmpty { await build(for: mood) } }
    }

    @MainActor private func build(for mood: Mood) async {
        loading = true
        defer { loading = false }
        let pool = localTrackPool(app: app, downloads: downloads)
        var matched = pool.filter { track in
            let text = (track.title + track.artist + track.album).lowercased()
            return mood.keywords.contains { text.contains($0.lowercased()) }
        }.shuffled()
        let localCount = matched.count
        if matched.count < 20 {
            let found = (try? await MusicAPI.search(
                source: "netease", keyword: mood.searchKeyword)) ?? []
            let seen = Set(matched.map { $0.id })
            matched += found.filter { !seen.contains($0.id) }.shuffled()
        }
        results = Array(matched.prefix(20))
        if results.isEmpty {
            note = "本地没匹配上，网易云搜索也没回来，检查网络再试"
        } else if localCount > 0 {
            note = "本地挑了 \(min(localCount, results.count)) 首"
                + (results.count > localCount
                   ? "，其余是网易云按「\(mood.searchKeyword)」补的" : "")
        } else {
            note = "本地没有对上的，这批是网易云按「\(mood.searchKeyword)」搜的"
        }
    }
}

// MARK: - 听歌足迹

struct FootprintView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var confirmingClear = false
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    private var grouped: [(String, [PlayLogEntry])] {
        let cal = Calendar.current
        var groups: [(Date, [PlayLogEntry])] = []
        for entry in app.playLog {
            let day = cal.startOfDay(for: entry.at)
            if let idx = groups.firstIndex(where: { $0.0 == day }) {
                groups[idx].1.append(entry)
            } else {
                groups.append((day, [entry]))
            }
        }
        return groups.sorted { $0.0 > $1.0 }.map { day, entries in
            (dayLabel(day), entries.sorted { $0.at > $1.at })
        }
    }

    private func dayLabel(_ day: Date) -> String {
        let cal = Calendar.current
        if cal.isDateInToday(day) { return "今天" }
        if cal.isDateInYesterday(day) { return "昨天" }
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "zh_CN")
        fmt.dateFormat = "M月d日 EEEE"
        return fmt.string(from: day)
    }

    private var topHourText: String {
        guard !app.playLog.isEmpty else { return "—" }
        var counts = [Int](repeating: 0, count: 24)
        for entry in app.playLog {
            counts[Calendar.current.component(.hour, from: entry.at)] += 1
        }
        let hour = counts.indices.max(by: { counts[$0] < counts[$1] }) ?? 0
        return "\(hour) 点档"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "听歌足迹",
                           subtitle: "1.0.16 起每次开播都在这台设备记一笔（最多 500 条），旧记录没有时间就不编了。",
                           showBack: true)
                if app.playLog.isEmpty {
                    TXEmptyView(text: "还没有足迹，播一首歌就会出现在这里",
                                actionTitle: "去搜歌") { app.openSearch() }
                } else {
                    GlassCard(corner: TX.radiusLarge) {
                        HStack(spacing: 4) {
                            footprintStat("记录", "\(app.playLog.count) 次")
                            footprintStat("活跃天数", "\(grouped.count) 天")
                            footprintStat("最常听时段", topHourText)
                        }
                        .padding(.vertical, 16)
                    }
                    ForEach(Array(grouped.enumerated()), id: \.offset) { _, group in
                        VStack(alignment: .leading, spacing: 0) {
                            SectionHead(title: group.0,
                                        note: "\(group.1.count) 次")
                            ForEach(group.1) { entry in
                                HStack(spacing: 8) {
                                    Text(timeText(entry.at))
                                        .font(TXFont.font(size: 12, weight: .semibold))
                                        .foregroundColor(pal.faint)
                                        .frame(width: 44)
                                    TrackRow(track: entry.track,
                                             list: group.1.map { $0.track })
                                        .frame(maxWidth: .infinity)
                                }
                            }
                        }
                    }
                    PillButton(title: "清空足迹", icon: "trash") {
                        confirmingClear = true
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .alert("清空听歌足迹？", isPresented: $confirmingClear) {
            Button("清空", role: .destructive) {
                app.clearPlayLog()
                app.toast("足迹已清空")
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("只删这台设备上的足迹记录，不影响收藏和最近播放。")
        }
    }

    private func footprintStat(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(TXFont.font(size: 19, weight: .bold))
                .foregroundColor(pal.text).lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(label).font(TXFont.font(size: 11)).foregroundColor(pal.dim)
        }
        .frame(maxWidth: .infinity)
    }

    private func timeText(_ date: Date) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "HH:mm"
        return fmt.string(from: date)
    }
}
