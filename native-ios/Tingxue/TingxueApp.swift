import SwiftUI

@MainActor
final class AppState: ObservableObject {
    @Published var theme: AppTheme {
        didSet { UserDefaults.standard.set(theme.rawValue, forKey: "tx-theme-v2") }
    }
    @Published var snowOn: Bool {
        didSet { UserDefaults.standard.set(snowOn, forKey: "tx-snow") }
    }
    @Published var vinylOn: Bool {
        didSet { UserDefaults.standard.set(vinylOn, forKey: "tx-vinyl") }
    }
    @Published var toastMessage: String? = nil
    private var toastTask: Task<Void, Never>?

    init() {
        let d = UserDefaults.standard
        // 空间版复刻：默认浅色（新键，老的跟随系统/深色不带过来），设置里可切深色/跟随系统
        theme = AppTheme(rawValue: d.string(forKey: "tx-theme-v2") ?? "") ?? .light
        snowOn = d.object(forKey: "tx-snow") as? Bool ?? true
        vinylOn = d.object(forKey: "tx-vinyl") as? Bool ?? true
    }

    nonisolated func toast(_ message: String) {
        Task { @MainActor [weak self] in self?.showToast(message) }
    }

    private func showToast(_ message: String) {
        toastMessage = message
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            if !Task.isCancelled { toastMessage = nil }
        }
    }
}

@main
struct TingxueApp: App {
    @StateObject private var app = AppState()
    @StateObject private var player = Player()
    @StateObject private var downloads = DownloadStore()
    @StateObject private var auth = AuthStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
                .preferredColorScheme(app.theme.colorScheme)
                .tint(.rose)
                .onAppear {
                    player.downloads = downloads
                    player.onError = { [weak app] msg in app?.toast(msg) }
                }
        }
    }
}

// 底部 Tab（空间版）：首页/搜索/歌单/收藏/设置
// 旧「下载」并入收藏，旧「我的」（登录/自检/主题）并入设置，功能不丢
enum Tab: String, CaseIterable {
    case home, search, library, favorites, settings
    var title: String {
        switch self {
        case .home: return "首页"
        case .search: return "搜索"
        case .library: return "歌单"
        case .favorites: return "收藏"
        case .settings: return "设置"
        }
    }
    var icon: String {
        switch self {
        case .home: return "house"
        case .search: return "magnifyingglass"
        case .library: return "record.circle"
        case .favorites: return "heart"
        case .settings: return "sun.max"
        }
    }
}

struct RootView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    @State private var tab: Tab = .home
    @State private var showNowPlaying = false
    @State private var nowPlayingLyrics = false
    @State private var showQueue = false
    @State private var searchSeed = ""

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ZStack {
            pal.bg.ignoresSafeArea()
            Group {
                switch tab {
                case .home:
                    HomeView(onSearch: { kw in
                        searchSeed = kw
                        tab = .search
                    }, onOpenTab: { tab = $0 })
                case .search: SearchView(seed: $searchSeed)
                case .library: LibraryView()
                case .favorites: FavoritesView(onOpenTab: { tab = $0 })
                case .settings: SettingsView(onOpenTab: { tab = $0 })
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            // 悬浮迷你条 + 胶囊 Tab 占位，列表内容不被挡住
            .safeAreaInset(edge: .bottom) {
                VStack(spacing: 10) {
                    if player.current != nil {
                        MiniPlayerBar(
                            onTap: { nowPlayingLyrics = false; showNowPlaying = true },
                            onLyrics: { nowPlayingLyrics = true; showNowPlaying = true },
                            onQueue: { showQueue = true })
                    }
                    tabBar
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 6)
                .padding(.top, 4)
            }

            if app.snowOn {
                SnowOverlay()
                    .allowsHitTesting(false)
                    .ignoresSafeArea()
            }
            if let msg = app.toastMessage {
                VStack {
                    Spacer()
                    Text(msg)
                        .font(.subheadline)
                        .padding(.horizontal, 18).padding(.vertical, 10)
                        .background(pal.surface)
                        .foregroundColor(pal.text)
                        .overlay(Capsule().stroke(Color.rose, lineWidth: 1))
                        .clipShape(Capsule())
                        .shadow(color: pal.cardShadow, radius: 14, y: 4)
                        .padding(.horizontal, 24)
                        .padding(.bottom, player.current == nil ? 96 : 182)
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: app.toastMessage)
        .sheet(isPresented: $showNowPlaying) {
            NowPlayingView(startLyrics: nowPlayingLyrics)
                .id(nowPlayingLyrics)
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
        }
        .sheet(isPresented: $showQueue) {
            QueueView()
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(app)
        }
    }

    // 底部悬浮白胶囊 Tab：选中玫红 + 红点
    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(Tab.allCases, id: \.self) { t in
                Button {
                    tab = t
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: t.icon)
                            .font(.system(size: 21, weight: tab == t ? .semibold : .regular))
                        Text(t.title)
                            .font(.system(size: 12, weight: tab == t ? .semibold : .regular))
                        Circle()
                            .fill(tab == t ? Color.rose : Color.clear)
                            .frame(width: 5, height: 5)
                    }
                    .foregroundColor(tab == t ? .rose : pal.muted)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 8)
        .background(pal.surface.opacity(scheme == .dark ? 0.94 : 0.96))
        .clipShape(Capsule())
        .overlay(Capsule().stroke(pal.border, lineWidth: 1))
        .shadow(color: pal.cardShadow, radius: 18, y: 6)
    }
}

// 底部悬浮迷你播放条（空间版）：白毛玻璃大圆角、封面、歌名歌手、玫红大圆播放键、
// 下一首、「词」按钮、队列按钮带数量角标、底部进度线
struct MiniPlayerBar: View {
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var onTap: () -> Void
    var onLyrics: () -> Void
    var onQueue: () -> Void

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        if let track = player.current {
            HStack(spacing: 12) {
                HStack(spacing: 12) {
                    CoverImage(url: track.cover, size: 54, corner: 12)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(track.title)
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(pal.text).lineLimit(1)
                        Text(track.artist)
                            .font(.system(size: 13)).foregroundColor(pal.muted).lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
                .onTapGesture { onTap() }

                Button { player.toggle() } label: {
                    ZStack {
                        Circle().fill(Color.rose)
                            .shadow(color: Color.rose.opacity(0.45), radius: 12, y: 4)
                        if player.isLoading {
                            ProgressView().tint(.white)
                        } else {
                            Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                                .font(.system(size: 22)).foregroundColor(.white)
                                .offset(x: player.isPlaying ? 0 : 2)
                        }
                    }
                    .frame(width: 56, height: 56)
                }
                .buttonStyle(.plain)

                Button { player.next() } label: {
                    Image(systemName: "forward.end.fill")
                        .font(.system(size: 19)).foregroundColor(pal.text)
                        .frame(width: 34, height: 44)
                }
                .buttonStyle(.plain)

                Button { onLyrics() } label: {
                    VStack(spacing: 1) {
                        Image(systemName: "text.alignleft")
                            .font(.system(size: 17, weight: .medium))
                        Text("词").font(.system(size: 11))
                    }
                    .foregroundColor(pal.text)
                    .frame(width: 32, height: 44)
                }
                .buttonStyle(.plain)

                Button { onQueue() } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: "list.bullet")
                            .font(.system(size: 19, weight: .medium))
                            .foregroundColor(pal.text)
                            .frame(width: 36, height: 44)
                        if !player.queue.isEmpty {
                            Text("\(player.queue.count)")
                                .font(.system(size: 10, weight: .bold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 5).padding(.vertical, 1)
                                .background(Color.rose)
                                .clipShape(Capsule())
                                .offset(x: 4, y: -2)
                        }
                    }
                }
                .buttonStyle(.plain)
            }
            .padding(.leading, 12).padding(.trailing, 14)
            .padding(.vertical, 10)
            .background(.ultraThinMaterial)
            .background(pal.surface.opacity(scheme == .dark ? 0.72 : 0.82))
            .clipShape(RoundedRectangle(cornerRadius: 28))
            .overlay(RoundedRectangle(cornerRadius: 28).stroke(pal.border, lineWidth: 1))
            .overlay {
                // 底部进度线
                VStack {
                    Spacer()
                    GeometryReader { geo in
                        Capsule().fill(Color.rose)
                            .frame(width: max(10, geo.size.width * progressFraction), height: 3)
                    }
                    .frame(height: 3)
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 3)
                .allowsHitTesting(false)
            }
            .shadow(color: pal.cardShadow, radius: 20, y: 8)
        }
    }

    private var progressFraction: CGFloat {
        guard player.duration > 0 else { return 0 }
        return CGFloat(min(max(player.currentTime / player.duration, 0), 1))
    }
}

// 封面图：失败时粉底雪花+玫红播放占位（不用单字占位）
struct CoverImage: View {
    @Environment(\.colorScheme) var scheme
    var url: String
    var size: CGFloat
    var corner: CGFloat = 10

    var body: some View {
        Group {
            if !url.isEmpty, let u = URL(string: secureCoverURL(url)) {
                AsyncImage(url: u) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        placeholder
                    }
                }
            } else {
                placeholder
            }
        }
        .frame(width: size, height: size)
        .clipped()
        .cornerRadius(corner)
    }

    private var placeholder: some View {
        let pal = TXPalette.resolve(scheme)
        return ZStack {
            pal.pinkSoft
            Image(systemName: "snowflake")
                .font(.system(size: size * 0.42))
                .foregroundColor(Color.rose.opacity(0.55))
            Image(systemName: "play.fill")
                .font(.system(size: size * 0.20))
                .foregroundColor(.rose)
        }
    }
}

// 圆形头像（问候行右侧/顶部中间/设置）：登录后显示真实头像；
// 未登录或头像加载失败时用粉底雪花标（不用单字占位，也不用封面占位的播放三角）
struct AvatarImage: View {
    @Environment(\.colorScheme) var scheme
    var url: String
    var size: CGFloat

    var body: some View {
        Group {
            if !url.isEmpty, let u = URL(string: secureCoverURL(url)) {
                AsyncImage(url: u) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        snowflakeMark
                    }
                }
            } else {
                snowflakeMark
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(Color.white.opacity(0.7), lineWidth: 1))
        .shadow(color: Color.black.opacity(0.10), radius: 8, y: 3)
    }

    private var snowflakeMark: some View {
        ZStack {
            TXPalette.resolve(scheme).pinkSoft
            Image(systemName: "snowflake")
                .font(.system(size: size * 0.46, weight: .medium))
                .foregroundColor(.rose)
        }
    }
}

// 黑胶唱片（只在播放页）：沟槽 + 中心封面 + 玫红唱片孔，播放旋转、
// 呼吸光晕、唱针落/抬。首页不再放大黑胶（空间版首页是问候+卡片）
struct VinylView: View {
    var track: Track?
    var playing: Bool
    var size: CGFloat = 300
    var showTonearm: Bool = true
    @State private var baseAngle: Double = 0
    @State private var spinStart: Date? = nil
    @State private var breathe = false

    var body: some View {
        ZStack {
            Circle()
                .fill(Color.rose.opacity(playing ? 0.30 : 0.16))
                .frame(width: size * 1.06, height: size * 1.06)
                .blur(radius: 42)
                .scaleEffect(breathe && playing ? 1.07 : 0.97)
                .animation(playing
                           ? .easeInOut(duration: 2.2).repeatForever(autoreverses: true)
                           : .easeOut(duration: 0.4),
                           value: breathe)
            disc
            if showTonearm { tonearm }
        }
        .frame(width: size * 1.14, height: size * 1.06)
        .onAppear {
            breathe = true
            if playing { spinStart = Date() }
        }
        .onChange(of: playing) { isPlaying in
            if isPlaying {
                spinStart = Date()
            } else {
                baseAngle = currentAngle(at: Date())
                spinStart = nil
            }
        }
        .onChange(of: track?.id) { _ in
            baseAngle = 0
            spinStart = playing ? Date() : nil
        }
    }

    private var disc: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !playing)) { context in
            ZStack {
                Circle()
                    .fill(Color(hex: 0x191219))
                    .frame(width: size, height: size)
                    .shadow(color: .black.opacity(0.45), radius: 24, y: 10)
                ForEach(0..<9, id: \.self) { i in
                    Circle()
                        .stroke(Color.white.opacity(i % 2 == 0 ? 0.07 : 0.035), lineWidth: 1)
                        .frame(width: size * (0.98 - Double(i) * 0.055),
                               height: size * (0.98 - Double(i) * 0.055))
                }
                CoverImage(url: track?.cover ?? "", size: size * 0.46, corner: size * 0.23)
                Circle()
                    .fill(Color(hex: 0x141017))
                    .frame(width: size * 0.075, height: size * 0.075)
                Circle()
                    .stroke(Color.rose, lineWidth: 2)
                    .frame(width: size * 0.075, height: size * 0.075)
            }
            .rotationEffect(.degrees(currentAngle(at: context.date)))
        }
    }

    private var tonearm: some View {
        ZStack {
            Capsule()
                .fill(LinearGradient(colors: [Color(hex: 0xD8CCD4), Color(hex: 0x8E7E8A)],
                                     startPoint: .top, endPoint: .bottom))
                .frame(width: 7, height: size * 0.46)
                .offset(y: size * 0.20)
            Circle()
                .fill(Color(hex: 0x2A2030))
                .overlay(Circle().stroke(Color.rose, lineWidth: 2))
                .frame(width: 30, height: 30)
            Circle()
                .fill(Color.rose)
                .frame(width: 8, height: 8)
                .offset(y: size * 0.43)
        }
        .rotationEffect(.degrees(playing ? 24 : 2), anchor: .center)
        .offset(x: size * 0.40, y: -size * 0.34)
        .animation(.easeInOut(duration: 0.7), value: playing)
        .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
    }

    private func currentAngle(at date: Date) -> Double {
        guard playing, let start = spinStart else { return baseAngle }
        return baseAngle + date.timeIntervalSince(start) * 36
    }
}

// 细雪 + 暖光点缀：小雪粒慢落，少量暖橙光点；浅色更淡
struct SnowOverlay: View {
    @Environment(\.colorScheme) var scheme
    private struct Flake {
        var x: Double; var speed: Double; var radius: Double; var phase: Double; var offset: Double; var warm: Bool
    }
    private let flakes: [Flake] = (0..<70).map { i in
        var seed = UInt64(i &* 2654435761 &+ 97)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return Flake(x: rand(), speed: 14 + rand() * 34, radius: 0.8 + rand() * 1.9,
                     phase: rand() * 6.28, offset: rand(), warm: i % 7 == 0)
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSinceReferenceDate
                for f in flakes {
                    let y = (f.offset * size.height + t * f.speed)
                        .truncatingRemainder(dividingBy: size.height + 12) - 6
                    let x = f.x * size.width + sin(t * 0.6 + f.phase) * 12
                    let r = f.warm ? f.radius * 1.7 : f.radius
                    let rect = CGRect(x: x, y: y, width: r * 2, height: r * 2)
                    let color: Color
                    if f.warm {
                        color = Color(hex: 0xF5B26B).opacity(scheme == .dark ? 0.50 : 0.42)
                    } else {
                        color = (scheme == .dark ? Color.white : Color(hex: 0xB9A6B4))
                            .opacity(scheme == .dark ? 0.60 : 0.38)
                    }
                    ctx.fill(Path(ellipseIn: rect), with: .color(color))
                }
            }
        }
    }
}
