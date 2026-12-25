import SwiftUI
import UIKit
import Photos

// 1.0.17 新增：年度报告页（个人主页横幅 + 听歌报告页入口）。
// 数据口径（只用真实数据，不编造）：
// - Top 歌曲 / Top 歌手 / 时长估算：登录后用账号听歌排行
//   userRecord(type: 0)（全部时间累计口径，页面与海报都写明，
//   不冒充「今年」）；时长 = 排行内每首播放次数 × 歌曲时长求和，
//   是估算不是账号真实累计时长，标注「估算」。
// - 12 个月热力 / 活跃天数 / 时段关键词：本机听歌足迹 playLog
//   里今年的记录（1.0.16 起才有带时间的足迹，上线前月份无记录，
//   显示「—」并写明，不回填）。
// - 未登录或账号排行为空：Top 榜回退本机今年足迹计数，来源写明；
//   两边都没有数据时如实空状态，不造假歌、不造假数字。
// - 年度关键词全部由上面真实数据派生（时段分布 / 歌名意象词频 /
//   陪伴最久歌手 / 单曲循环或探索广度），每条附依据数字。
// - 分享海报 1080×1440 本地绘制（寒蝉圆黑 TXFont.uiFont），
//   昵称取登录资料、没有就不写，文案不写死任何人的名字；
//   可系统分享，也可存相册（Info.plist 已声明相册添加用途）。

struct AnnualKeyword: Identifiable {
    var word: String
    var evidence: String
    var id: String { word }
}

struct AnnualPosterItem: Identifiable {
    var id = UUID()
    var image: UIImage
}

// MARK: - 入口横幅（个人主页 / 听歌报告页共用）

struct AnnualReportBanner: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var year: Int { Calendar.current.component(.year, from: Date()) }

    var body: some View {
        Button { app.go(.annual) } label: {
            HStack(spacing: 14) {
                ZStack {
                    Circle().fill(Color.white.opacity(0.22))
                        .frame(width: 44, height: 44)
                    Image(systemName: "sparkles")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(.white)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text("\(year) 年度报告")
                        .font(TXFont.font(size: 17, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text("听歌时长 · Top 歌曲歌手 · 年度关键词")
                        .font(TXFont.font(size: 12))
                        .foregroundColor(Color.white.opacity(0.85))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(Color.white.opacity(0.85))
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(LinearGradient(colors: [pal.accent, pal.warm],
                                       startPoint: .leading,
                                       endPoint: .trailing))
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
            .shadow(color: pal.accent.opacity(0.28), radius: 10, y: 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel("\(year) 年度报告，查看详情")
    }
}

// MARK: - 年度报告页

struct AnnualReportView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    @State private var recordRows: [(Track, Int, Int)] = []
    @State private var stats: MusicAPI.UserStats?
    @State private var loading = false
    @State private var loadError: String?
    @State private var posterItem: AnnualPosterItem?
    @State private var posterBusy = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var year: Int { Calendar.current.component(.year, from: Date()) }
    private var currentMonth: Int {
        Calendar.current.component(.month, from: Date())
    }

    // 本机今年足迹
    private var yearLog: [PlayLogEntry] {
        app.playLog.filter {
            Calendar.current.component(.year, from: $0.at) == year
        }
    }
    private var useAccount: Bool { auth.isLoggedIn && !recordRows.isEmpty }
    private var hasAnyData: Bool { useAccount || !yearLog.isEmpty }

    private var localTopSongs: [(Track, Int)] {
        var counts: [String: (Track, Int)] = [:]
        for entry in yearLog {
            if var hit = counts[entry.track.id] {
                hit.1 += 1
                counts[entry.track.id] = hit
            } else {
                counts[entry.track.id] = (entry.track, 1)
            }
        }
        return counts.values
            .sorted { $0.1 != $1.1 ? $0.1 > $1.1 : $0.0.title < $1.0.title }
            .prefix(10).map { $0 }
    }

    private var topSongs: [(Track, Int)] {
        if useAccount {
            return recordRows.prefix(10).map { ($0.0, $0.1) }
        }
        return localTopSongs
    }

    private var topArtists: [(String, Int)] {
        var counts: [String: Int] = [:]
        if useAccount {
            for row in recordRows {
                for name in splitArtists(row.0.artist) {
                    counts[name, default: 0] += row.1
                }
            }
        } else {
            for entry in yearLog {
                for name in splitArtists(entry.track.artist) {
                    counts[name, default: 0] += 1
                }
            }
        }
        return counts
            .sorted { $0.value != $1.value ? $0.value > $1.value
                                           : $0.key < $1.key }
            .prefix(8).map { ($0.key, $0.value) }
    }

    /// 时长估算（秒）：账号口径 = 排行内播放次数 × 时长；
    /// 本机口径 = 今年足迹每次开播按整首时长计。时长未知的歌不计。
    private var durationSecs: Double {
        if useAccount {
            return recordRows.reduce(0) {
                $0 + Double(max(0, $1.1)) * max(0, $1.0.duration)
            }
        }
        return yearLog.reduce(0) { $0 + max(0, $1.track.duration) }
    }

    private var durationSourceText: String {
        useAccount
            ? "按账号听歌排行估算：排行内歌曲的播放次数 × 时长"
            : "按本机今年足迹估算：每次开播按整首时长计"
    }

    static func durationText(_ secs: Double) -> String {
        if secs <= 0 { return "—" }
        let mins = Int(secs / 60)
        if mins < 1 { return "不到 1 分钟" }
        if mins < 60 { return "\(mins) 分钟" }
        return "\(mins / 60) 小时 \(mins % 60) 分"
    }

    private var monthCounts: [Int] {
        var counts = [Int](repeating: 0, count: 12)
        for entry in yearLog {
            let m = Calendar.current.component(.month, from: entry.at)
            if m >= 1 && m <= 12 { counts[m - 1] += 1 }
        }
        return counts
    }

    private var activeDays: Int {
        Set(yearLog.map { Calendar.current.startOfDay(for: $0.at) }).count
    }

    // MARK: 年度关键词（真实数据派生，每条带依据）

    private var keywords: [AnnualKeyword] {
        var out: [AnnualKeyword] = []

        // 时段：本机今年足迹的开播小时分布
        if yearLog.count >= 5 {
            let buckets: [(String, String, [Int])] = [
                ("夜猫子", "深夜", [23, 0, 1, 2, 3, 4, 5]),
                ("清晨派", "清晨", Array(6...10)),
                ("午间小憩", "午间", Array(11...13)),
                ("午后派", "午后", Array(14...17)),
                ("晚间档", "晚间", Array(18...22)),
            ]
            var best: (word: String, label: String, count: Int)?
            for bucket in buckets {
                let count = yearLog.filter {
                    bucket.2.contains(
                        Calendar.current.component(.hour, from: $0.at))
                }.count
                if count > (best?.count ?? 0) {
                    best = (bucket.0, bucket.1, count)
                }
            }
            if let best = best, best.count > 0 {
                let pct = Int((Double(best.count) / Double(yearLog.count)
                               * 100).rounded())
                out.append(AnnualKeyword(
                    word: best.word,
                    evidence: "本机足迹 \(pct)% 的开播在\(best.label)时段（\(best.count) 次）"))
            }
        }

        // 歌名意象：常听歌名里的词频
        let titlePool: [String] = useAccount
            ? recordRows.prefix(50).map { $0.0.title }
            : Array(Set(yearLog.map { $0.track.title }))
        let motifs: [(String, String)] = [
            ("夜", "夜色"), ("雪", "雪落"), ("梦", "梦境"), ("爱", "爱意"),
            ("海", "海边"), ("风", "晚风"), ("星", "星辰"), ("月", "月光"),
            ("雨", "雨天"), ("心", "心事"), ("光", "微光"), ("远方", "远方"),
            ("青春", "青春"), ("自由", "自由"), ("孤独", "独处"),
            ("夏天", "夏日"), ("冬天", "冬日"), ("花", "花开"),
            ("酒", "微醺"), ("路", "在路上"),
        ]
        var bestMotif: (word: String, raw: String, count: Int)?
        for motif in motifs {
            let count = titlePool.filter { $0.contains(motif.0) }.count
            if count > (bestMotif?.count ?? 0) {
                bestMotif = (motif.1, motif.0, count)
            }
        }
        if let motif = bestMotif, motif.count >= 2 {
            out.append(AnnualKeyword(
                word: motif.word,
                evidence: "常听歌名里「\(motif.raw)」出现了 \(motif.count) 次"))
        }

        // 陪伴最久的歌手
        if let top = topArtists.first {
            out.append(AnnualKeyword(
                word: top.0,
                evidence: useAccount
                    ? "陪你最久的歌手，账号排行累计 \(top.1) 次"
                    : "陪你最久的歌手，本机足迹 \(top.1) 次"))
        }

        // 单曲循环 / 探索广度
        if let topSong = topSongs.first, topSong.1 >= 30 {
            out.append(AnnualKeyword(
                word: "单曲循环",
                evidence: "《\(topSong.0.title)》听了 \(topSong.1) 次"))
        } else if topArtists.count >= 8 {
            let distinct = useAccount
                ? Set(recordRows.flatMap { splitArtists($0.0.artist) }).count
                : Set(yearLog.flatMap { splitArtists($0.track.artist) }).count
            if distinct >= 12 {
                out.append(AnnualKeyword(
                    word: "探索派",
                    evidence: "常听里有 \(distinct) 位不同歌手"))
            }
        }
        return Array(out.prefix(4))
    }

    // MARK: 页面

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(
                    title: "\(year) 年度报告",
                    subtitle: auth.isLoggedIn
                        ? "账号排行是累计口径，月份热力来自本机今年足迹；时长为估算。"
                        : "未登录只用本机今年足迹；登录后加上账号听歌排行。",
                    showBack: true)
                if loading && !hasAnyData {
                    SkeletonRows(n: 8)
                } else if !hasAnyData {
                    emptySection
                } else {
                    if let err = loadError, auth.isLoggedIn {
                        GlassCard(corner: TX.radiusCard) {
                            HStack(spacing: 12) {
                                Text("账号排行没拉下来（\(err)），下面先看本机足迹。")
                                    .font(TXFont.font(size: 13))
                                    .foregroundColor(pal.dim)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                Button("重试") { Task { await load() } }
                                    .font(TXFont.font(size: 14, weight: .semibold))
                                    .foregroundColor(pal.accent)
                            }
                            .padding(16)
                        }
                    }
                    heroSection
                    if !keywords.isEmpty { keywordsSection }
                    if !topSongs.isEmpty { topSongsSection }
                    if !topArtists.isEmpty { topArtistsSection }
                    heatmapSection
                    posterSection
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await load() }
        .sheet(item: $posterItem) { item in
            AnnualPosterSheet(image: item.image)
                .font(TXFont.body)
                .environmentObject(app)
        }
    }

    private var emptySection: some View {
        VStack(spacing: 16) {
            if let err = loadError, auth.isLoggedIn {
                ErrorRetryView(message: "年度报告数据没拉下来：\(err)") {
                    Task { await load() }
                }
            } else {
                TXEmptyView(
                    text: auth.isLoggedIn
                        ? "还没有能生成年度报告的数据，听几首歌再回来看看"
                        : "还没有本机听歌足迹。登录后能看账号排行，或先听几首歌留下足迹",
                    actionTitle: auth.isLoggedIn ? "去搜歌" : "扫码登录") {
                    if auth.isLoggedIn { app.openSearch() }
                    else { app.openSettings() }
                }
            }
        }
    }

    private var heroSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("听歌时长 · 估算")
                .font(TXFont.font(size: 13, weight: .semibold))
                .foregroundColor(Color.white.opacity(0.85))
            Text(Self.durationText(durationSecs))
                .font(TXFont.font(size: 40, weight: .heavy))
                .foregroundColor(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .padding(.top, 6)
            Text(durationSourceText)
                .font(TXFont.font(size: 12))
                .foregroundColor(Color.white.opacity(0.8))
                .padding(.top, 4)
            Rectangle().fill(Color.white.opacity(0.25)).frame(height: 1)
                .padding(.vertical, 16)
            HStack(spacing: 4) {
                heroStat(label: useAccount ? "排行播放" : "本机开播",
                         value: useAccount
                            ? "\(fmtCount(recordRows.reduce(0) { $0 + max(0, $1.1) })) 次"
                            : "\(yearLog.count) 次")
                heroStat(label: stats != nil ? "累计听歌" : "本地收藏",
                         value: stats.map { "\(fmtCount($0.listenSongs)) 首" }
                            ?? "\(app.collection.count) 首")
                heroStat(label: "活跃天数 · 本机",
                         value: "\(activeDays) 天")
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LinearGradient(colors: [pal.accent, pal.warm],
                                   startPoint: .topLeading,
                                   endPoint: .bottomTrailing))
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
        .shadow(color: pal.accent.opacity(0.28), radius: 12, y: 5)
    }

    private func heroStat(label: String, value: String) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(TXFont.font(size: 19, weight: .bold))
                .monospacedDigit()
                .foregroundColor(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(label)
                .font(TXFont.font(size: 11))
                .foregroundColor(Color.white.opacity(0.85))
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
    }

    private var keywordsSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "年度关键词", note: "由真实数据派生")
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10),
                                GridItem(.flexible(), spacing: 10)],
                      spacing: 10) {
                ForEach(keywords) { keyword in
                    GlassCard(corner: TX.radiusCard) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(keyword.word)
                                .font(TXFont.font(size: 20, weight: .heavy))
                                .foregroundColor(pal.accent)
                                .lineLimit(1)
                                .minimumScaleFactor(0.7)
                            Text(keyword.evidence)
                                .font(TXFont.font(size: 12))
                                .foregroundColor(pal.dim)
                                .lineSpacing(2)
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity,
                               alignment: .topLeading)
                        .padding(16)
                    }
                }
            }
        }
    }

    private var topSongsSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "Top 歌曲",
                        note: useAccount ? "账号累计排行" : "本机今年足迹")
            LazyVStack(spacing: 0) {
                ForEach(Array(topSongs.enumerated()), id: \.offset) { i, row in
                    HStack(spacing: 4) {
                        Text("\(i + 1)")
                            .font(TXFont.font(size: 15, weight: .heavy))
                            .foregroundColor(i < 3 ? pal.accent : pal.faint)
                            .frame(width: 24)
                        TrackRow(track: row.0,
                                 list: topSongs.map { $0.0 },
                                 meta: "\(row.1) 次")
                    }
                }
            }
        }
    }

    private var topArtistsSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "Top 歌手",
                        note: useAccount ? "账号累计次数" : "本机今年次数")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    ForEach(Array(topArtists.enumerated()), id: \.offset) { i, row in
                        artistBarRow(rank: i + 1, label: row.0, count: row.1,
                                     maxCount: topArtists.first?.1 ?? 1)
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

    private func artistBarRow(rank: Int, label: String, count: Int,
                              maxCount: Int) -> some View {
        HStack(spacing: 12) {
            Text("\(rank)")
                .font(TXFont.font(size: 15, weight: .heavy))
                .foregroundColor(rank <= 3 ? pal.accent : pal.faint)
                .frame(width: 22)
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(label).font(TXFont.font(size: 15, weight: .medium))
                        .foregroundColor(pal.text).lineLimit(1)
                    Spacer()
                    Text("\(count) 次")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(pal.fill)
                        Capsule()
                            .fill(rank <= 3 ? pal.accent : pal.warm)
                            .frame(width: max(10, geo.size.width
                                              * CGFloat(count)
                                              / CGFloat(max(1, maxCount))))
                    }
                }
                .frame(height: 7)
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
    }

    private var heatmapSection: some View {
        let counts = monthCounts
        let maxCount = max(1, counts.max() ?? 1)
        let busiest = counts.enumerated().max(by: { $0.element < $1.element })
        return VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "\(year) 年 12 个月",
                        note: "本机足迹开播次数")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 14) {
                    LazyVGrid(columns: Array(
                        repeating: GridItem(.flexible(), spacing: 8),
                        count: 4), spacing: 8) {
                        ForEach(0..<12, id: \.self) { i in
                            monthCell(month: i + 1, count: counts[i],
                                      ratio: Double(counts[i]) / Double(maxCount))
                        }
                    }
                    Text(heatmapNote(busiest: busiest))
                        .font(TXFont.font(size: 12))
                        .foregroundColor(pal.dim)
                        .lineSpacing(3)
                }
                .padding(16)
            }
        }
    }

    private func heatmapNote(busiest: (offset: Int, element: Int)?) -> String {
        var parts: [String] = []
        if let busiest = busiest, busiest.element > 0 {
            parts.append("最热闹的是 \(busiest.offset + 1) 月，开播 \(busiest.element) 次。")
        } else {
            parts.append("今年本机还没有足迹记录。")
        }
        parts.append("足迹从 1.0.16 起才开始记录，上线前的月份没有数据，显示「—」，不代表没听歌。")
        return parts.joined()
    }

    private func monthCell(month: Int, count: Int, ratio: Double) -> some View {
        let future = month > currentMonth
        let filled = count > 0
        let bg: Color = filled
            ? pal.accent.opacity(0.18 + 0.72 * ratio)
            : pal.fill
        let fg: Color = filled && ratio > 0.55 ? .white : pal.text
        return VStack(spacing: 2) {
            Text("\(month)月")
                .font(TXFont.font(size: 12, weight: .semibold))
                .foregroundColor(filled ? fg : pal.faint)
            Text(future ? "未到" : (filled ? "\(count) 次" : "—"))
                .font(TXFont.font(size: 13, weight: .bold))
                .monospacedDigit()
                .foregroundColor(filled ? fg : pal.faint)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 52)
        .background(bg)
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
        .opacity(future ? 0.55 : 1)
        .accessibilityLabel(future
            ? "\(month)月还没到"
            : "\(month)月本机开播 \(count) 次")
    }

    private var posterSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "分享海报")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 14) {
                    Text("把今年的时长、Top 歌曲歌手和关键词生成一张图，分享或存到相册。")
                        .font(TXFont.font(size: 13))
                        .foregroundColor(pal.dim)
                        .lineSpacing(3)
                    PillButton(title: posterBusy ? "生成中…" : "生成分享海报",
                               icon: "photo", primary: true,
                               disabled: posterBusy) {
                        Task { await makePoster() }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    // MARK: 数据加载

    @MainActor private func load() async {
        guard auth.isLoggedIn else {
            recordRows = []
            stats = nil
            loadError = nil
            return
        }
        loading = recordRows.isEmpty
        defer { loading = false }
        do {
            async let rowsTask = MusicAPI.userRecord(type: 0)
            async let statsTask = MusicAPI.userStats()
            recordRows = try await rowsTask
            stats = try? await statsTask
            loadError = nil
        } catch {
            loadError = error.localizedDescription.isEmpty
                ? "网络请求失败" : error.localizedDescription
        }
    }

    // MARK: 海报绘制 1080×1440

    @MainActor private func makePoster() async {
        posterBusy = true
        defer { posterBusy = false }
        var coverImage: UIImage?
        if let top = topSongs.first, !top.0.cover.isEmpty,
           let url = URL(string: coverURL(top.0.cover, size: 800)),
           let (data, _) = try? await URLSession.shared.data(from: url) {
            coverImage = UIImage(data: data)
        }
        let nickname = auth.profile?.nickname ?? ""
        let duration = Self.durationText(durationSecs)
        let source = durationSourceText
        let topSong = topSongs.first
        let topArtist = topArtists.first
        let words = keywords.map { $0.word }
        let counts = monthCounts
        let yearText = "\(year)"
        let size = CGSize(width: 1080, height: 1440)
        let renderer = UIGraphicsImageRenderer(size: size)
        let image = renderer.image { ctx in
            let cg = ctx.cgContext
            UIColor(red: 0x0F / 255, green: 0x10 / 255,
                    blue: 0x13 / 255, alpha: 1).setFill()
            cg.fill(CGRect(origin: .zero, size: size))
            // 玫红→暖橙斜向氛围渐变（低透明度，不盖文字）
            if let gradient = CGGradient(
                colorsSpace: CGColorSpaceCreateDeviceRGB(),
                colors: [UIColor(red: 0xF4 / 255, green: 0x3F / 255,
                                 blue: 0x5E / 255, alpha: 0.55).cgColor,
                         UIColor(red: 0xF2 / 255, green: 0xB1 / 255,
                                 blue: 0x5C / 255, alpha: 0.35).cgColor]
                    as CFArray,
                locations: [0, 1]) {
                cg.drawLinearGradient(
                    gradient,
                    start: CGPoint(x: 0, y: 0),
                    end: CGPoint(x: size.width, y: size.height * 0.62),
                    options: [])
            }
            // 确定性雪点
            var seed: UInt64 = 20261225
            func rand() -> Double {
                seed = seed &* 6364136223846793005 &+ 1442695040888963407
                return Double((seed >> 33) % 10000) / 10000.0
            }
            for _ in 0..<90 {
                let x = rand() * size.width
                let y = rand() * size.height
                let r = 1.5 + rand() * 3.5
                UIColor.white.withAlphaComponent(0.12 + rand() * 0.4).setFill()
                cg.fillEllipse(in: CGRect(x: x, y: y, width: r * 2, height: r * 2))
            }

            let white = UIColor.white
            let dim = UIColor.white.withAlphaComponent(0.72)
            func drawText(_ text: String, y: CGFloat, font: UIFont,
                          color: UIColor, alignment: NSTextAlignment = .left) {
                let style = NSMutableParagraphStyle()
                style.alignment = alignment
                style.lineBreakMode = .byTruncatingTail
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: font, .foregroundColor: color,
                    .paragraphStyle: style,
                ]
                (text as NSString).draw(
                    in: CGRect(x: 90, y: y, width: 900, height: 170),
                    withAttributes: attrs)
            }

            drawText("听雪 · \(yearText) 年度报告", y: 92,
                     font: TXFont.uiFont(size: 40, weight: .semibold),
                     color: dim)
            if !nickname.isEmpty {
                drawText(nickname, y: 152,
                         font: TXFont.uiFont(size: 64, weight: .heavy),
                         color: white)
            }
            drawText("听歌时长 · 估算", y: nickname.isEmpty ? 190 : 262,
                     font: TXFont.uiFont(size: 34, weight: .semibold),
                     color: dim)
            drawText(duration, y: nickname.isEmpty ? 238 : 310,
                     font: TXFont.uiFont(size: 96, weight: .heavy),
                     color: white)
            drawText(source, y: nickname.isEmpty ? 368 : 440,
                     font: TXFont.uiFont(size: 28), color: dim)

            var cursor: CGFloat = nickname.isEmpty ? 470 : 542
            if let topSong = topSong {
                if let coverImage = coverImage {
                    let coverRect = CGRect(x: 90, y: cursor,
                                           width: 220, height: 220)
                    let path = UIBezierPath(roundedRect: coverRect,
                                            cornerRadius: 24)
                    cg.saveGState()
                    path.addClip()
                    coverImage.draw(in: coverRect)
                    cg.restoreGState()
                }
                let textX: CGFloat = coverImage == nil ? 90 : 344
                func drawSide(_ text: String, y: CGFloat, font: UIFont,
                              color: UIColor) {
                    let style = NSMutableParagraphStyle()
                    style.alignment = .left
                    style.lineBreakMode = .byTruncatingTail
                    let attrs: [NSAttributedString.Key: Any] = [
                        .font: font, .foregroundColor: color,
                        .paragraphStyle: style,
                    ]
                    (text as NSString).draw(
                        in: CGRect(x: textX, y: y,
                                   width: 990 - textX, height: 110),
                        withAttributes: attrs)
                }
                drawSide("Top 歌曲 · \(topSong.1) 次", y: cursor + 6,
                         font: TXFont.uiFont(size: 32, weight: .semibold),
                         color: dim)
                drawSide(topSong.0.title, y: cursor + 56,
                         font: TXFont.uiFont(size: 52, weight: .bold),
                         color: white)
                drawSide(topSong.0.artist, y: cursor + 128,
                         font: TXFont.uiFont(size: 36), color: dim)
                cursor += 272
            }
            if let topArtist = topArtist {
                drawText("Top 歌手", y: cursor,
                         font: TXFont.uiFont(size: 32, weight: .semibold),
                         color: dim)
                drawText("\(topArtist.0) · \(topArtist.1) 次", y: cursor + 48,
                         font: TXFont.uiFont(size: 52, weight: .bold),
                         color: white)
                cursor += 150
            }
            if !words.isEmpty {
                drawText("年度关键词", y: cursor,
                         font: TXFont.uiFont(size: 32, weight: .semibold),
                         color: dim)
                drawText(words.joined(separator: " · "), y: cursor + 48,
                         font: TXFont.uiFont(size: 46, weight: .heavy),
                         color: UIColor(red: 0xF2 / 255, green: 0xB1 / 255,
                                        blue: 0x5C / 255, alpha: 1))
                cursor += 150
            }

            // 12 个月热力条（本机足迹）
            let maxCount = max(1, counts.max() ?? 1)
            let barAreaY = size.height - 300
            drawText("\(yearText) 年 12 个月 · 本机足迹", y: barAreaY - 58,
                     font: TXFont.uiFont(size: 30, weight: .semibold),
                     color: dim)
            let barW: CGFloat = 56
            let gap: CGFloat = (900 - barW * 12) / 11
            for i in 0..<12 {
                let ratio = CGFloat(counts[i]) / CGFloat(maxCount)
                let h = counts[i] > 0 ? 24 + ratio * 110 : 10
                let x = 90 + CGFloat(i) * (barW + gap)
                let rect = CGRect(x: x, y: barAreaY + 134 - h,
                                  width: barW, height: h)
                let color = counts[i] > 0
                    ? UIColor(red: 0xF4 / 255, green: 0x3F / 255,
                              blue: 0x5E / 255,
                              alpha: 0.35 + 0.65 * Double(ratio))
                    : UIColor.white.withAlphaComponent(0.14)
                color.setFill()
                UIBezierPath(roundedRect: rect, cornerRadius: 8).fill()
                let style = NSMutableParagraphStyle()
                style.alignment = .center
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: TXFont.uiFont(size: 22),
                    .foregroundColor: dim,
                    .paragraphStyle: style,
                ]
                ("\(i + 1)月" as NSString).draw(
                    in: CGRect(x: x - 8, y: barAreaY + 146,
                               width: barW + 16, height: 34),
                    withAttributes: attrs)
            }
            drawText("数据来自账号听歌排行与本机足迹 · 听雪",
                     y: size.height - 82,
                     font: TXFont.uiFont(size: 26), color: dim,
                     alignment: .center)
        }
        posterItem = AnnualPosterItem(image: image)
    }
}

// MARK: - 海报预览（分享 / 存相册）

struct AnnualPosterSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @Environment(\.dismiss) var dismiss
    var image: UIImage
    @State private var showShare = false
    @State private var saving = false
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 20) {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFit()
                        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
                        .shadow(color: pal.cardShadow, radius: 10, y: 4)
                    HStack(spacing: 10) {
                        PillButton(title: "分享海报",
                                   icon: "square.and.arrow.up",
                                   primary: true) {
                            showShare = true
                        }
                        PillButton(title: saving ? "保存中…" : "存相册",
                                   icon: "arrow.down.to.line",
                                   disabled: saving) {
                            saveToPhotos()
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 20)
                .padding(.bottom, 40)
            }
            .background(pal.bg)
            .navigationTitle("年度报告海报")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { dismiss() }.foregroundColor(pal.accent)
                }
            }
        }
        .navigationViewStyle(.stack)
        .sheet(isPresented: $showShare) {
            ShareSheet(items: [image])
        }
    }

    private func saveToPhotos() {
        saving = true
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized || status == .limited else {
                DispatchQueue.main.async {
                    saving = false
                    app.toast("没拿到相册权限，去系统设置里允许听雪添加照片再试")
                }
                return
            }
            PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.creationRequestForAsset(from: image)
            } completionHandler: { ok, _ in
                DispatchQueue.main.async {
                    saving = false
                    app.toast(ok ? "海报已存到相册" : "存相册失败，换分享试试")
                }
            }
        }
    }
}
