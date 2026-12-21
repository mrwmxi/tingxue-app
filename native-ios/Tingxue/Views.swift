import SwiftUI
import UniformTypeIdentifiers
import UIKit

// 空间版 1:1 复刻的 SwiftUI 原生实现（原创代码，不用 WebView）：
// 浅色 #FAF6F8 默认 / 深色可切换，单玫红 #e8325a，细雪+暖光，白卡大圆角。

// MARK: - 通用组件

struct PageHeader: View {
    @Environment(\.colorScheme) var scheme
    var title: String
    var subtitle: String = ""
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.system(size: 30, weight: .heavy)).foregroundColor(pal.text)
            if !subtitle.isEmpty {
                Text(subtitle).font(.subheadline).foregroundColor(pal.muted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// 歌曲行：白卡、封面 52、歌名歌手、来源徽章（按源配色）、时长
struct TrackRow: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var track: Track
    var list: [Track]
    var onTap: (() -> Void)? = nil  // 队列页传入 jump，避免重建/过滤现有队列

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var isCurrent: Bool { player.current?.id == track.id }

    var body: some View {
        HStack(spacing: 12) {
            CoverImage(url: track.cover, size: 52, corner: 12)
            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(.system(size: 16, weight: isCurrent ? .bold : .semibold))
                    .foregroundColor(isCurrent ? .rose : pal.text)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.system(size: 13)).foregroundColor(pal.muted).lineLimit(1)
            }
            Spacer()
            if downloads.isDownloaded(track) {
                Image(systemName: "arrow.down.circle.fill")
                    .foregroundColor(.rose).font(.footnote)
            }
            Text(track.sourceName)
                .font(.system(size: 11, weight: .medium))
                .padding(.horizontal, 8).padding(.vertical, 3)
                .background(pal.surface2)
                .foregroundColor(Color.badge(track.source))
                .clipShape(Capsule())
            if track.duration > 0 {
                Text(fmtTime(track.duration)).font(.caption).foregroundColor(pal.muted)
            }
        }
        .padding(10)
        .background(pal.surface)
        .overlay(RoundedRectangle(cornerRadius: 18)
                    .stroke(isCurrent ? Color.rose : pal.border.opacity(0.55),
                            lineWidth: isCurrent ? 1.2 : 1))
        .cornerRadius(18)
        .shadow(color: pal.cardShadow.opacity(0.55), radius: 8, y: 2)
        .opacity(track.playable || downloads.isDownloaded(track) ? 1 : 0.45)
        .contentShape(Rectangle())
        .onTapGesture {
            if let onTap = onTap {
                onTap()
            } else if track.playable || downloads.isDownloaded(track) {
                player.play(track: track, in: list)
            } else {
                app.toast(track.reason.isEmpty ? "不可播" : track.reason)
            }
        }
        .contextMenu {
            Button {
                player.appendToQueue(track)
                app.toast("已加入播放队列")
            } label: { Label("加入队列", systemImage: "text.append") }
            if track.source != "local", !downloads.isDownloaded(track) {
                Button {
                    Task {
                        do {
                            try await downloads.download(track)
                            app.toast("已下载，没网也能听")
                        } catch {
                            app.toast("下载失败：\(error.localizedDescription)")
                        }
                    }
                } label: { Label("下载离线听", systemImage: "arrow.down.circle") }
            }
        }
    }

    private var subtitle: String {
        var parts = [track.artist]
        if !track.album.isEmpty { parts.append(track.album) }
        if !track.reason.isEmpty { parts.append(track.reason) }
        return parts.filter { !$0.isEmpty }.joined(separator: " · ")
    }
}

struct TrackList: View {
    @Environment(\.colorScheme) var scheme
    var tracks: [Track]
    var emptyText: String = "没有结果"

    var body: some View {
        if tracks.isEmpty {
            Text(emptyText).foregroundColor(TXPalette.resolve(scheme).muted)
                .frame(maxWidth: .infinity).padding(.vertical, 28)
        } else {
            LazyVStack(spacing: 8) {
                ForEach(tracks) { track in
                    TrackRow(track: track, list: tracks)
                }
            }
        }
    }
}

struct PillButton: View {
    @Environment(\.colorScheme) var scheme
    var title: String
    var primary: Bool = false
    var action: () -> Void

    var body: some View {
        let pal = TXPalette.resolve(scheme)
        Button(action: action) {
            Text(title)
                .font(.subheadline.weight(primary ? .bold : .semibold))
                .padding(.horizontal, 18).padding(.vertical, 10)
                .background(primary ? Color.rose : pal.surface)
                .foregroundColor(primary ? .white : pal.text)
                .overlay(Capsule().stroke(primary ? Color.rose : pal.border, lineWidth: 1))
                .clipShape(Capsule())
                .shadow(color: primary ? Color.rose.opacity(0.30) : pal.cardShadow,
                        radius: 8, y: 3)
        }
        .buttonStyle(.plain)
    }
}

// 大圆角搜索框（首页/搜索页共用）
struct BigSearchField: View {
    @Environment(\.colorScheme) var scheme
    @Binding var text: String
    var placeholder: String = "搜歌曲、歌单、歌手、专辑…"
    var onSubmit: () -> Void

    var body: some View {
        let pal = TXPalette.resolve(scheme)
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 18, weight: .medium))
                .foregroundColor(pal.muted)
            TextField(placeholder, text: $text)
                .font(.system(size: 16))
                .submitLabel(.search)
                .onSubmit { onSubmit() }
                .foregroundColor(pal.text)
            if !text.isEmpty {
                Button { text = "" } label: {
                    Image(systemName: "xmark.circle.fill").foregroundColor(pal.muted)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 20)
        .frame(height: 56)
        .background(pal.surface)
        .clipShape(Capsule())
        .overlay(Capsule().stroke(pal.border.opacity(0.6), lineWidth: 1))
        .shadow(color: pal.cardShadow, radius: 14, y: 5)
    }
}

// 圣诞树图标（原创绘制，不依赖高版本 SF Symbol）
struct ChristmasTreeIcon: View {
    var body: some View {
        Canvas { ctx, size in
            let gold = Color(hex: 0xF5C97B)
            func tri(_ cx: CGFloat, _ top: CGFloat, _ half: CGFloat, _ bottom: CGFloat) {
                var path = Path()
                path.move(to: CGPoint(x: cx, y: top))
                path.addLine(to: CGPoint(x: cx - half, y: bottom))
                path.addLine(to: CGPoint(x: cx + half, y: bottom))
                path.closeSubpath()
                ctx.stroke(path, with: .color(gold),
                           style: StrokeStyle(lineWidth: 2.2, lineJoin: .round))
            }
            let cx = size.width / 2
            tri(cx, 1, size.width * 0.26, size.height * 0.42)
            tri(cx, size.height * 0.30, size.width * 0.38, size.height * 0.66)
            tri(cx, size.height * 0.55, size.width * 0.48, size.height * 0.88)
            var trunk = Path()
            trunk.move(to: CGPoint(x: cx, y: size.height * 0.88))
            trunk.addLine(to: CGPoint(x: cx, y: size.height - 1))
            ctx.stroke(trunk, with: .color(gold), lineWidth: 2.4)
        }
    }
}

// MARK: - 首页（空间版复刻）

struct HomeView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var onSearch: (String) -> Void
    var onOpenTab: (Tab) -> Void
    @State private var quickKeyword = ""
    @State private var daily: [Track] = []
    @State private var dailyError: String?
    @State private var christmas: [Track] = []
    @State private var christmasError: String?
    @State private var showAllDaily = false
    @State private var showLogin = false
    @State private var busyCard: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var recommend: [Track] { daily.isEmpty ? christmas : daily }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    topBar
                    greetingBlock
                    BigSearchField(text: $quickKeyword) { submitQuick() }
                    christmasCard
                    quickCards(proxy)
                    dailySection
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await loadDaily() }
        .task { await loadChristmas() }
        .sheet(isPresented: $showLogin) {
            LoginView().environmentObject(auth).environmentObject(app)
        }
    }

    // 顶部：左圆形汉堡、中间小头像、右圆形「…」
    private var topBar: some View {
        HStack {
            Menu {
                Button { onOpenTab(.library) } label: { Label("我的歌单", systemImage: "record.circle") }
                Button { onOpenTab(.favorites) } label: { Label("收藏与下载", systemImage: "heart") }
                Button { onOpenTab(.settings) } label: { Label("设置", systemImage: "sun.max") }
                if auth.isLoggedIn {
                    Button { onOpenTab(.settings) } label: {
                        Label(auth.profile?.nickname ?? "已登录", systemImage: "person.crop.circle")
                    }
                } else {
                    Button { showLogin = true } label: { Label("扫码登录网易云", systemImage: "qrcode") }
                }
            } label: {
                VStack(spacing: 6) {
                    Capsule().fill(pal.text).frame(width: 20, height: 2.4)
                    Capsule().fill(pal.text).frame(width: 20, height: 2.4)
                }
                .frame(width: 52, height: 52)
                .background(pal.surface)
                .clipShape(Circle())
                .overlay(Circle().stroke(pal.border.opacity(0.7), lineWidth: 1))
                .shadow(color: pal.cardShadow, radius: 10, y: 3)
            }
            Spacer()
            Button { onOpenTab(.settings) } label: {
                AvatarImage(url: auth.profile?.avatarUrl ?? "", size: 54)
            }
            .buttonStyle(.plain)
            Spacer()
            Menu {
                Button {
                    app.theme = (scheme == .dark) ? .light : .dark
                } label: {
                    Label(scheme == .dark ? "切换浅色" : "切换深色",
                          systemImage: scheme == .dark ? "sun.max" : "moon")
                }
                Button { app.snowOn.toggle() } label: {
                    Label(app.snowOn ? "关飘雪" : "开飘雪", systemImage: "snowflake")
                }
                Button { onOpenTab(.settings) } label: { Label("网络自检", systemImage: "wifi") }
                if !auth.isLoggedIn {
                    Button { showLogin = true } label: { Label("扫码登录网易云", systemImage: "qrcode") }
                }
            } label: {
                HStack(spacing: 4) {
                    ForEach(0..<3, id: \.self) { _ in
                        Circle().fill(pal.text).frame(width: 4.5, height: 4.5)
                    }
                }
                .frame(width: 52, height: 52)
                .background(pal.surface)
                .clipShape(Circle())
                .overlay(Circle().stroke(pal.border.opacity(0.7), lineWidth: 1))
                .shadow(color: pal.cardShadow, radius: 10, y: 3)
            }
        }
    }

    // ❄ Hi，晚上好 / 日期星期·昵称 / 橙色双倒计时 / 播放状态 / 葡萄副文案
    private var greetingBlock: some View {
        let fest = festivalBanner()
        return VStack(alignment: .leading, spacing: 7) {
            HStack(spacing: 8) {
                ZStack {
                    Image(systemName: "snowflake")
                        .font(.system(size: 24, weight: .medium))
                        .foregroundColor(pal.muted)
                    Circle().fill(Color.rose).frame(width: 5, height: 5)
                }
                Text("Hi，\(fest.greeting)")
                    .font(.system(size: 36, weight: .heavy))
                    .foregroundColor(pal.text)
                    .lineLimit(1).minimumScaleFactor(0.7)
                Spacer(minLength: 8)
                // 问候行右侧小头像（照空间版）：登录后真实头像，未登录雪花标；
                // 点按：已登录去设置，未登录打开扫码登录
                Button {
                    if auth.isLoggedIn { onOpenTab(.settings) } else { showLogin = true }
                } label: {
                    AvatarImage(url: auth.profile?.avatarUrl ?? "", size: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(auth.isLoggedIn
                                    ? "\(auth.profile?.nickname ?? "已登录")的头像，去设置"
                                    : "未登录，点按扫码登录")
            }
            Text("\(fest.dateLine) · \(auth.profile?.nickname ?? "还没登录")")
                .font(.system(size: 15)).foregroundColor(pal.muted)
            if !fest.countdownLine.isEmpty {
                HStack(spacing: 7) {
                    Circle().fill(pal.orange).frame(width: 7, height: 7)
                    Text(fest.countdownLine)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(pal.orange)
                        .lineLimit(1).minimumScaleFactor(0.8)
                }
            }
            playingLine
            Text(fest.grapeLine)
                .font(.system(size: 13)).foregroundColor(pal.muted)
        }
        .padding(.top, 6)
    }

    @ViewBuilder
    private var playingLine: some View {
        if let track = player.current {
            (Text(player.isPlaying ? "正在播放 · " : "已暂停 · ")
                .foregroundColor(pal.muted)
             + Text(track.title).foregroundColor(.rose).fontWeight(.bold)
             + Text(" — \(track.artist)").foregroundColor(pal.muted))
                .font(.system(size: 16))
                .lineLimit(1)
        } else {
            (Text("还没开始播放 · ").foregroundColor(pal.muted)
             + Text("点首歌开始听").foregroundColor(.rose).fontWeight(.bold))
                .font(.system(size: 16))
                .lineLimit(1)
        }
    }

    private func submitQuick() {
        onSearch(quickKeyword.trimmingCharacters(in: .whitespaces))
    }

    // 圣诞歌单深绿大卡：点击搜圣诞歌播放
    private var christmasCard: some View {
        let fest = festivalBanner()
        return Button { playChristmas() } label: {
            HStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 18)
                        .fill(Color.white.opacity(0.13))
                        .frame(width: 62, height: 62)
                    ChristmasTreeIcon()
                        .frame(width: 30, height: 34)
                }
                VStack(alignment: .leading, spacing: 5) {
                    Text(fest.christmasCardTitle)
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1).minimumScaleFactor(0.75)
                    Text("汤圆 · 苹果 · 圣诞的歌")
                        .font(.system(size: 14))
                        .foregroundColor(.white.opacity(0.82))
                        .lineLimit(1)
                }
                Spacer()
                HStack(spacing: 5) {
                    if busyCard == "christmas" {
                        ProgressView().tint(.white)
                    } else {
                        Image(systemName: "play.fill").font(.system(size: 13))
                    }
                    Text("去听").font(.system(size: 16, weight: .semibold))
                }
                .foregroundColor(.white)
                .padding(.horizontal, 18).padding(.vertical, 11)
                .background(Color.white.opacity(0.20))
                .clipShape(Capsule())
            }
            .padding(.horizontal, 18).padding(.vertical, 20)
            .background(
                ZStack {
                    LinearGradient(colors: [Color(hex: 0x0B3D2E), Color(hex: 0x14532D),
                                            Color(hex: 0x3A2A1A)],
                                   startPoint: .leading, endPoint: .trailing)
                    // 暖光小点
                    ForEach(Array([(36, 18), (120, 78), (210, 22), (300, 70), (160, 44)].enumerated()),
                            id: \.offset) { i, pos in
                        Circle()
                            .fill(i % 2 == 0 ? Color(hex: 0xF5B26B) : Color(hex: 0xE85D4D))
                            .frame(width: 7, height: 7)
                            .opacity(0.85)
                            .position(x: CGFloat(pos.0), y: CGFloat(pos.1))
                    }
                }
            )
            .clipShape(RoundedRectangle(cornerRadius: 28))
            .shadow(color: Color(hex: 0x0B3D2E).opacity(0.35), radius: 18, y: 8)
        }
        .buttonStyle(.plain)
    }

    // 四白卡：每日推荐 / 私人 FM / 心动模式 / 听歌排行
    private func quickCards(_ proxy: ScrollViewProxy) -> some View {
        HStack(spacing: 12) {
            quickCard(icon: "calendar", title: "每日推荐") {
                Task { await loadDaily() }
                withAnimation(.easeInOut(duration: 0.45)) {
                    proxy.scrollTo("daily", anchor: .top)
                }
            }
            quickCard(icon: "dot.radiowaves.left.and.right", title: "私人 FM") {
                playRadio(heart: false)
            }
            quickCard(icon: "heart", title: "心动模式") {
                playRadio(heart: true)
            }
            quickCard(icon: "chart.bar", title: "听歌排行") {
                onSearch("热歌榜")
            }
        }
    }

    private func quickCard(icon: String, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 10) {
                ZStack {
                    Circle().fill(pal.pinkSoft).frame(width: 54, height: 54)
                    if busyCard == title {
                        ProgressView().tint(.rose)
                    } else {
                        Image(systemName: icon)
                            .font(.system(size: 23, weight: .medium))
                            .foregroundColor(.rose)
                    }
                }
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(pal.text)
                    .lineLimit(1).minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 16)
            .background(pal.surface)
            .clipShape(RoundedRectangle(cornerRadius: 22))
            .overlay(RoundedRectangle(cornerRadius: 22)
                        .stroke(pal.border.opacity(0.55), lineWidth: 1))
            .shadow(color: pal.cardShadow, radius: 12, y: 4)
        }
        .buttonStyle(.plain)
    }

    // 今日推荐 每天更新 + 查看全部 + 推荐列表
    private var dailySection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                Text("今日推荐")
                    .font(.system(size: 24, weight: .heavy)).foregroundColor(pal.text)
                Text("每天更新")
                    .font(.system(size: 14)).foregroundColor(pal.muted)
                Spacer()
                Button {
                    withAnimation(.easeInOut(duration: 0.3)) { showAllDaily.toggle() }
                } label: {
                    HStack(spacing: 2) {
                        Text(showAllDaily ? "收起" : "查看全部")
                        Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold))
                    }
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(.rose)
                }
                .buttonStyle(.plain)
            }
            if !auth.isLoggedIn {
                HStack(spacing: 8) {
                    Text("扫码登录后换成你的每日推荐")
                        .font(.system(size: 13)).foregroundColor(pal.muted)
                    Button("扫码登录") { showLogin = true }
                        .font(.system(size: 13, weight: .bold)).foregroundColor(.rose)
                        .buttonStyle(.plain)
                }
            } else if let err = dailyError {
                Text("每日推荐加载失败：\(err)")
                    .font(.system(size: 13)).foregroundColor(pal.muted)
            }
            if recommend.isEmpty {
                if let err = christmasError, !auth.isLoggedIn {
                    Text("推荐加载失败：\(err)（检查网络自检）")
                        .font(.subheadline).foregroundColor(pal.muted)
                        .padding(.vertical, 16)
                } else {
                    ProgressView().tint(.rose)
                        .frame(maxWidth: .infinity).padding(.vertical, 24)
                }
            } else {
                TrackList(tracks: showAllDaily ? recommend : Array(recommend.prefix(6)))
            }
        }
        .id("daily")
    }

    // MARK: 首页动作（接现有逻辑）

    private func playChristmas() {
        let pool = christmas.filter { $0.playable }
        if !pool.isEmpty {
            player.playQueue(pool, start: 0)
            app.toast("圣诞歌单，开始听")
            return
        }
        busyCard = "christmas"
        Task {
            await loadChristmas()
            busyCard = nil
            let loaded = christmas.filter { $0.playable }
            if !loaded.isEmpty {
                player.playQueue(loaded, start: 0)
            } else {
                onSearch("圣诞快乐")
            }
        }
    }

    // 私人 FM / 心动模式：优先每日推荐池随机播，没有就多源搜了播
    private func playRadio(heart: Bool) {
        let name = heart ? "心动模式" : "私人 FM"
        busyCard = name
        Task {
            var pool = daily.filter { $0.playable }
            if pool.isEmpty {
                let kw = heart ? (player.current?.artist ?? "心动") : "热门歌曲"
                pool = ((try? await MusicAPI.search(source: "netease", keyword: kw)) ?? [])
                    .filter { $0.playable }
            }
            if pool.isEmpty { pool = christmas.filter { $0.playable } }
            busyCard = nil
            guard !pool.isEmpty else {
                app.toast("\(name)暂时没找到可播的歌，检查网络自检")
                return
            }
            if heart { player.mode = .shuffle }
            player.playQueue(pool.shuffled(), start: 0)
            app.toast(heart ? "心动模式，随机心动" : "私人 FM，开始听")
        }
    }

    @MainActor private func loadDaily() async {
        guard auth.isLoggedIn else { daily = []; return }
        do {
            daily = try await MusicAPI.fetchDailyRecommend()
            dailyError = nil
        } catch {
            dailyError = error.localizedDescription
        }
    }

    @MainActor private func loadChristmas() async {
        do {
            let tracks = try await MusicAPI.search(source: "netease", keyword: "圣诞快乐")
            christmas = Array(tracks.prefix(12))
            christmasError = christmas.isEmpty ? "暂时没搜到" : nil
        } catch {
            christmasError = error.localizedDescription
        }
    }
}

// MARK: - 搜索（多源并行，逐源状态；同色板大圆角）

struct SearchView: View {
    @Binding var seed: String
    @Environment(\.colorScheme) var scheme
    @State private var keyword: String = ""
    @State private var results: [String: [Track]] = [:]
    @State private var errors: [String: String] = [:]
    @State private var searching: Set<String> = []
    @State private var filter: String = "all"
    @State private var searched: Bool = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            PageHeader(title: "搜索", subtitle: "五个源一起搜，哪个能播听哪个")
            BigSearchField(text: $keyword) { Task { await search() } }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    filterChip(id: "all", name: "全部")
                    ForEach(SourceInfo.all, id: \.id) { s in
                        filterChip(id: s.id, name: s.name)
                    }
                }
                .padding(.vertical, 2)
            }
            if searched {
                Text(statusLine)
                    .font(.caption).foregroundColor(pal.muted)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            ScrollView(showsIndicators: false) {
                TrackList(tracks: visibleTracks,
                          emptyText: searched ? "没有结果，换个关键词试试"
                                              : "输入关键词，五个源一起搜")
                    .padding(.bottom, 20)
            }
        }
        .padding(.horizontal, 20).padding(.top, 8)
        .background(pal.bg)
        .onAppear { consumeSeed() }
        .onChange(of: seed) { _ in consumeSeed() }
    }

    private func consumeSeed() {
        let kw = seed.trimmingCharacters(in: .whitespaces)
        guard !kw.isEmpty else { return }
        seed = ""
        keyword = kw
        Task { await search() }
    }

    private func filterChip(id: String, name: String) -> some View {
        Button { filter = id } label: {
            Text(name)
                .font(.subheadline.weight(filter == id ? .bold : .semibold))
                .padding(.horizontal, 16).padding(.vertical, 8)
                .background(filter == id ? Color.rose : pal.surface)
                .foregroundColor(filter == id ? .white : pal.text)
                .overlay(Capsule().stroke(filter == id ? Color.rose : pal.border, lineWidth: 1))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var visibleTracks: [Track] {
        SourceInfo.all.flatMap { s in
            (filter == "all" || filter == s.id) ? (results[s.id] ?? []) : []
        }
    }

    private var statusLine: String {
        SourceInfo.all.map { s in
            if searching.contains(s.id) { return "\(s.name)…" }
            if let err = errors[s.id] { return "\(s.name) 失败（\(err)）" }
            if let list = results[s.id] { return "\(s.name) \(list.count) 首" }
            return s.name
        }.joined(separator: " · ")
    }

    @MainActor private func search() async {
        let kw = keyword.trimmingCharacters(in: .whitespaces)
        guard !kw.isEmpty else { return }
        searched = true
        results = [:]
        errors = [:]
        searching = Set(SourceInfo.all.map { $0.id })
        await withTaskGroup(of: (String, Result<[Track], Error>).self) { group in
            for s in SourceInfo.all {
                group.addTask {
                    do {
                        return (s.id, .success(try await MusicAPI.search(source: s.id, keyword: kw)))
                    } catch {
                        return (s.id, .failure(error))
                    }
                }
            }
            for await (id, result) in group {
                searching.remove(id)
                switch result {
                case .success(let tracks): results[id] = tracks
                case .failure(let error): errors[id] = error.localizedDescription
                }
            }
        }
    }
}

// MARK: - 歌单（白卡网格 + 详情播放全部）

struct LibraryView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var playlists: [PlaylistInfo] = []
    @State private var selected: PlaylistInfo?
    @State private var tracks: [Track] = []
    @State private var loadingTracks = false
    @State private var errorText: String?
    @State private var showLogin = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 16) {
                PageHeader(title: "歌单",
                           subtitle: auth.isLoggedIn ? "\(playlists.count) 个歌单 · 点开就能听"
                                                     : "登录后同步你的歌单")
                if !auth.isLoggedIn {
                    VStack(spacing: 12) {
                        ZStack {
                            Circle().fill(pal.pinkSoft).frame(width: 72, height: 72)
                            Image(systemName: "record.circle")
                                .font(.system(size: 32)).foregroundColor(.rose)
                        }
                        Text("还没登录网易云").font(.headline).foregroundColor(pal.text)
                        Text("扫码登录后同步你的歌单、红心和每日推荐。")
                            .font(.subheadline).foregroundColor(pal.muted)
                        PillButton(title: "扫码登录", primary: true) { showLogin = true }
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 36)
                    .background(pal.surface)
                    .clipShape(RoundedRectangle(cornerRadius: 24))
                    .shadow(color: pal.cardShadow, radius: 14, y: 5)
                } else {
                    if let err = errorText {
                        Text(err).font(.subheadline).foregroundColor(pal.muted)
                    }
                    if playlists.isEmpty, errorText == nil {
                        ProgressView().tint(.rose)
                            .frame(maxWidth: .infinity).padding(.vertical, 30)
                    }
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 14),
                                        GridItem(.flexible(), spacing: 14)],
                              spacing: 14) {
                        ForEach(playlists) { p in
                            Button { Task { await open(p) } } label: {
                                VStack(alignment: .leading, spacing: 7) {
                                    CoverImage(url: p.cover, size: 140, corner: 16)
                                        .frame(maxWidth: .infinity)
                                    Text((p.isLiked ? "♥ " : "") + p.name)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundColor(pal.text).lineLimit(1)
                                    Text("\(p.trackCount) 首")
                                        .font(.caption).foregroundColor(pal.muted)
                                }
                                .padding(10)
                                .background(pal.surface)
                                .overlay(RoundedRectangle(cornerRadius: 20)
                                            .stroke(selected?.id == p.id ? Color.rose
                                                    : pal.border.opacity(0.55),
                                                    lineWidth: selected?.id == p.id ? 1.4 : 1))
                                .cornerRadius(20)
                                .shadow(color: pal.cardShadow, radius: 10, y: 4)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    if let selected = selected {
                        HStack(spacing: 10) {
                            Text(selected.name)
                                .font(.system(size: 20, weight: .heavy))
                                .foregroundColor(pal.text).lineLimit(1)
                            Spacer()
                            if loadingTracks { ProgressView().tint(.rose) }
                            PillButton(title: "▶ 播放全部", primary: true) {
                                player.playQueue(tracks, start: 0)
                            }
                        }
                        .padding(.top, 6)
                        TrackList(tracks: tracks,
                                  emptyText: loadingTracks ? "加载中…" : "这个歌单是空的")
                    }
                }
            }
            .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 24)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await loadPlaylists() }
        .sheet(isPresented: $showLogin) {
            LoginView().environmentObject(auth).environmentObject(app)
        }
    }

    @MainActor private func loadPlaylists() async {
        guard let uid = auth.profile?.userId else { playlists = []; return }
        do {
            playlists = try await MusicAPI.fetchUserPlaylists(uid: uid)
            errorText = nil
            await auth.refreshLiked()
        } catch {
            errorText = "歌单同步失败：\(error.localizedDescription)"
        }
    }

    @MainActor private func open(_ playlist: PlaylistInfo) async {
        selected = playlist
        loadingTracks = true
        tracks = []
        do {
            tracks = try await MusicAPI.fetchPlaylistTracks(id: playlist.id)
        } catch {
            app.toast("歌单加载失败：\(error.localizedDescription)")
        }
        loadingTracks = false
    }
}

// MARK: - 收藏（红心 + 离线下载 + 本地文件，旧「下载」并入这里）

struct FavoritesView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var onOpenTab: (Tab) -> Void
    @State private var showLogin = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 18) {
                PageHeader(title: "收藏", subtitle: "红心、下载和本地歌都在这")

                // 红心卡
                HStack(spacing: 14) {
                    ZStack {
                        Circle().fill(pal.pinkSoft).frame(width: 58, height: 58)
                        Image(systemName: "heart.fill")
                            .font(.system(size: 24)).foregroundColor(.rose)
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        Text("我喜欢的音乐")
                            .font(.system(size: 17, weight: .bold)).foregroundColor(pal.text)
                        Text(auth.isLoggedIn ? "红心 \(auth.likedIds.count) 首 · 在歌单里打开听"
                                             : "登录后同步红心")
                            .font(.system(size: 13)).foregroundColor(pal.muted)
                    }
                    Spacer()
                    if auth.isLoggedIn {
                        PillButton(title: "去听", primary: true) { onOpenTab(.library) }
                    } else {
                        PillButton(title: "扫码登录", primary: true) { showLogin = true }
                    }
                }
                .padding(16)
                .background(pal.surface)
                .clipShape(RoundedRectangle(cornerRadius: 24))
                .overlay(RoundedRectangle(cornerRadius: 24)
                            .stroke(pal.border.opacity(0.55), lineWidth: 1))
                .shadow(color: pal.cardShadow, radius: 14, y: 5)

                DownloadsContent()
            }
            .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 24)
        }
        .background(pal.bg)
        .task { await auth.refreshLiked() }
        .sheet(isPresented: $showLogin) {
            LoginView().environmentObject(auth).environmentObject(app)
        }
    }
}

// 离线下载 + 本地文件（内容块，收藏页内嵌）
struct DownloadsContent: View {
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var showImporter = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("离线下载")
                        .font(.system(size: 20, weight: .heavy)).foregroundColor(pal.text)
                    Text("已下载 \(downloads.items.count) 首 · 共 \(sizeText(downloads.totalSize)) · 没网也能播")
                        .font(.caption).foregroundColor(pal.muted)
                }
                Spacer()
                PillButton(title: "导入本地音频") { showImporter = true }
            }

            if !downloads.progress.isEmpty {
                ForEach(Array(downloads.progress.keys.sorted()), id: \.self) { id in
                    HStack(spacing: 10) {
                        ProgressView(value: downloads.progress[id] ?? 0).tint(.rose)
                        Text("\(Int((downloads.progress[id] ?? 0) * 100))%")
                            .font(.caption).foregroundColor(pal.muted)
                    }
                }
            }

            if downloads.items.isEmpty {
                Text("还没有下载。搜索结果里长按一首歌，选「下载离线听」。")
                    .font(.subheadline).foregroundColor(pal.muted)
                    .padding(.vertical, 8)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(downloads.items) { item in
                        HStack(spacing: 4) {
                            TrackRow(track: item.track,
                                     list: downloads.items.map { $0.track })
                            Button {
                                downloads.delete(item)
                                app.toast("已删除下载")
                            } label: {
                                Image(systemName: "trash").foregroundColor(pal.muted)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }

            HStack {
                Text("本地文件")
                    .font(.system(size: 20, weight: .heavy)).foregroundColor(pal.text)
                Spacer()
                Button("刷新") { downloads.scanLocalFiles() }
                    .font(.subheadline.weight(.semibold)).foregroundColor(.rose)
                    .buttonStyle(.plain)
            }
            .padding(.top, 6)
            Text("导入的音频，或从「文件」App 放进听雪文件夹的音频，都会出现在这里。")
                .font(.caption).foregroundColor(pal.muted)
            if downloads.localTracks.isEmpty {
                Text("暂无本地文件").font(.subheadline).foregroundColor(pal.muted)
                    .padding(.vertical, 8)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(downloads.localTracks) { track in
                        HStack(spacing: 4) {
                            TrackRow(track: track, list: downloads.localTracks)
                            Button {
                                downloads.deleteLocal(track)
                                app.toast("已删除本地文件")
                            } label: {
                                Image(systemName: "trash").foregroundColor(pal.muted)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.audio],
                      allowsMultipleSelection: true) { result in
            Task { @MainActor in
                switch result {
                case .success(let urls):
                    do {
                        let n = try downloads.importFiles(urls)
                        app.toast("已导入 \(n) 个本地音频")
                    } catch {
                        app.toast("导入失败：\(error.localizedDescription)")
                    }
                case .failure(let error):
                    app.toast("导入失败：\(error.localizedDescription)")
                }
            }
        }
    }

    private func sizeText(_ bytes: Int64) -> String {
        let mb = Double(bytes) / 1024 / 1024
        if mb >= 1024 { return String(format: "%.2f GB", mb / 1024) }
        return String(format: "%.1f MB", mb)
    }
}

// MARK: - 设置（旧「我的」：登录/主题/飘雪黑胶/网络自检/来源说明 + 下载入口）

struct SettingsView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    var onOpenTab: (Tab) -> Void
    @State private var showLogin = false
    @State private var confirmLogout = false
    @State private var selfTest: [(String, Bool, String)] = []
    @State private var testing = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    // 包内版本号：CFBundleShortVersionString（构建号），如 1.0.6（106）
    private var appVersionText: String {
        let info = Bundle.main.infoDictionary
        let short = info?["CFBundleShortVersionString"] as? String ?? ""
        let build = info?["CFBundleVersion"] as? String ?? ""
        if short.isEmpty { return build.isEmpty ? "未知" : build }
        return build.isEmpty ? short : "\(short)（\(build)）"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 18) {
                PageHeader(title: "设置", subtitle: "账号、外观和网络都在这")

                section("网易云账号") {
                    if let profile = auth.profile {
                        HStack(spacing: 12) {
                            AvatarImage(url: profile.avatarUrl, size: 52)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(profile.nickname).font(.headline).foregroundColor(pal.text)
                                Text("红心 \(auth.likedIds.count) 首").font(.caption)
                                    .foregroundColor(pal.muted)
                            }
                            Spacer()
                            PillButton(title: "退出登录") { confirmLogout = true }
                        }
                    } else {
                        VStack(alignment: .leading, spacing: 10) {
                            PillButton(title: "扫码登录网易云", primary: true) { showLogin = true }
                            Text("登录后同步歌单、红心、每日推荐。凭证只存本机钥匙串。")
                                .font(.caption).foregroundColor(pal.muted)
                        }
                    }
                }

                section("外观") {
                    VStack(alignment: .leading, spacing: 12) {
                        Picker("主题", selection: $app.theme) {
                            ForEach(AppTheme.allCases, id: \.self) { t in
                                Text(t.label).tag(t)
                            }
                        }
                        .pickerStyle(.segmented)
                        Toggle("飘雪", isOn: $app.snowOn).foregroundColor(pal.text)
                        Toggle("黑胶唱片（播放页）", isOn: $app.vinylOn).foregroundColor(pal.text)
                    }
                }

                section("离线下载") {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("已下载 \(downloads.items.count) 首")
                                .font(.body).foregroundColor(pal.text)
                            Text("在「收藏」里管理下载和本地文件，没网也能听")
                                .font(.caption).foregroundColor(pal.muted)
                        }
                        Spacer()
                        PillButton(title: "去收藏") { onOpenTab(.favorites) }
                    }
                }

                section("网络") {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("连不上时先自检：逐个实测各源接口。若全部失败，多半是系统没给听雪联网权限——到 iPhone「设置 → 蜂窝网络」里允许「听雪」使用无线局域网与蜂窝数据（巨魔安装的 App 常见默认关闭且不弹窗）。")
                            .font(.caption).foregroundColor(pal.muted)
                        HStack(spacing: 10) {
                            PillButton(title: testing ? "自检中…" : "网络自检", primary: true) {
                                Task { await runSelfTest() }
                            }
                            PillButton(title: "打开系统设置") { openSettings() }
                        }
                        ForEach(Array(selfTest.enumerated()), id: \.offset) { _, row in
                            HStack(alignment: .top, spacing: 8) {
                                Image(systemName: row.1 ? "checkmark.circle.fill" : "xmark.circle.fill")
                                    .foregroundColor(row.1 ? .green : .rose)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(row.0).font(.subheadline).foregroundColor(pal.text)
                                    Text(row.2).font(.caption).foregroundColor(pal.muted)
                                }
                            }
                        }
                    }
                }

                section("音乐来源（实测 2026-12-20）") {
                    VStack(alignment: .leading, spacing: 8) {
                        sourceRow("网易云", "搜索/歌词/歌单通；VIP、无版权曲公开接口不可播")
                        sourceRow("酷我", "搜索和播放通（https）")
                        sourceRow("B站", "视频音频通（带 Referer 播放）")
                        sourceRow("酷狗", "搜索通（接口只有 http，已做 ATS 放行）；播放多被风控/付费拦截（err 30020）")
                        sourceRow("QQ", "公开搜索接口返回 HTTP 500；播放需 vkey，暂不可播")
                        Text("只播公开可播内容，不解锁 VIP。下载的是公开流地址，离线听。")
                            .font(.caption).foregroundColor(pal.muted)
                    }
                }

                section("关于") {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text("听雪").foregroundColor(pal.text)
                            Spacer()
                            // 直接读包内版本（Info.plist ← MARKETING_VERSION），不再写死
                            Text("原生版 \(appVersionText)").foregroundColor(pal.muted)
                        }
                        Text("雪落的时候，歌声最清楚。")
                            .font(.caption).foregroundColor(pal.muted)
                    }
                }
            }
            .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 24)
        }
        .background(pal.bg)
        .sheet(isPresented: $showLogin) {
            LoginView().environmentObject(auth).environmentObject(app)
        }
        .confirmationDialog("退出网易云登录？", isPresented: $confirmLogout,
                            titleVisibility: .visible) {
            Button("退出登录", role: .destructive) { Task { @MainActor in auth.logout() } }
            Button("取消", role: .cancel) {}
        }
    }

    private func section<Content: View>(_ title: String,
                                        @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.system(size: 17, weight: .bold)).foregroundColor(pal.text)
            content()
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(16)
                .background(pal.surface)
                .overlay(RoundedRectangle(cornerRadius: 22)
                            .stroke(pal.border.opacity(0.55), lineWidth: 1))
                .cornerRadius(22)
                .shadow(color: pal.cardShadow, radius: 12, y: 4)
        }
    }

    private func sourceRow(_ name: String, _ desc: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(name).font(.body).foregroundColor(pal.text)
            Text(desc).font(.caption).foregroundColor(pal.muted)
        }
    }

    @MainActor private func runSelfTest() async {
        guard !testing else { return }  // 防重复点按叠两轮自检
        testing = true
        selfTest = await MusicAPI.networkSelfTest()
        testing = false
    }

    private func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }
}
