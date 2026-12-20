import SwiftUI

@MainActor
final class AppState: ObservableObject {
    @Published var theme: AppTheme {
        didSet { UserDefaults.standard.set(theme.rawValue, forKey: "tx-theme") }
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
        theme = AppTheme(rawValue: d.string(forKey: "tx-theme") ?? "") ?? .system
        snowOn = d.object(forKey: "tx-snow") as? Bool ?? true
        vinylOn = d.object(forKey: "tx-vinyl") as? Bool ?? true
    }

    // nonisolated：任何上下文都能叫，内部跳回主线程更新 UI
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

enum Tab: String, CaseIterable {
    case home, search, library, downloads, mine
    var title: String {
        switch self {
        case .home: return "首页"
        case .search: return "搜索"
        case .library: return "歌单"
        case .downloads: return "下载"
        case .mine: return "我的"
        }
    }
    var icon: String {
        switch self {
        case .home: return "house.fill"
        case .search: return "magnifyingglass"
        case .library: return "music.note.list"
        case .downloads: return "arrow.down.circle.fill"
        case .mine: return "person.crop.circle.fill"
        }
    }
}

// 根视图：与网页版同一套视觉（style.css 色板/单玫红/封面主导），SwiftUI 原生实现
struct RootView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    @State private var tab: Tab = .home
    @State private var showNowPlaying = false
    @State private var searchSeed = ""

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ZStack {
            pal.bg.ignoresSafeArea()
            VStack(spacing: 0) {
                Group {
                    switch tab {
                    case .home:
                        HomeView(onSearch: { kw in
                            searchSeed = kw
                            tab = .search
                        })
                    case .search: SearchView(seed: $searchSeed)
                    case .library: LibraryView()
                    case .downloads: DownloadsView()
                    case .mine: MineView()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                if player.current != nil {
                    MiniPlayerBar { showNowPlaying = true }
                }
                tabBar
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
                        .background(pal.surface2)
                        .foregroundColor(pal.text)
                        .overlay(Capsule().stroke(Color.rose, lineWidth: 1))
                        .clipShape(Capsule())
                        .padding(.horizontal, 24)
                        .padding(.bottom, player.current == nil ? 90 : 170)
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: app.toastMessage)
        .sheet(isPresented: $showNowPlaying) {
            NowPlayingView()
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
        }
    }

    // 底部 tab：网页版 nav 胶囊按钮（选中玫红底白字）的移动端形态
    private var tabBar: some View {
        HStack(spacing: 4) {
            ForEach(Tab.allCases, id: \.self) { t in
                Button {
                    tab = t
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: t.icon).font(.system(size: 19))
                        Text(t.title).font(.caption2)
                    }
                    .foregroundColor(tab == t ? .white : pal.muted)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                    .background(tab == t ? Color.rose : Color.clear)
                    .cornerRadius(999)
                }
            }
        }
        .padding(.horizontal, 10).padding(.vertical, 6)
        .background(pal.surface.opacity(0.92))
        .overlay(Rectangle().fill(pal.border).frame(height: 1), alignment: .top)
    }
}

// 底部播放条 = 网页版 #playerbar：毛玻璃 surface、封面 52、红心/上一首/玫红圆播放键/下一首，
// 顶部一条玫红进度线（网页版 progress 的移动端形态，拖动在播放页）
struct MiniPlayerBar: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var onTap: () -> Void

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        if let track = player.current {
            VStack(spacing: 0) {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(pal.border).frame(height: 2)
                        Rectangle().fill(Color.rose)
                            .frame(width: geo.size.width * progressFraction, height: 2)
                    }
                }
                .frame(height: 2)
                HStack(spacing: 10) {
                    CoverImage(url: track.cover, size: 52, corner: 10)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(track.title)
                            .font(.subheadline.weight(.bold))
                            .foregroundColor(pal.text).lineLimit(1)
                        Text(track.artist)
                            .font(.caption).foregroundColor(pal.muted).lineLimit(1)
                    }
                    .frame(minWidth: 60, alignment: .leading)
                    Spacer()
                    Button { toggleLike(track) } label: {
                        let liked = track.source == "netease" && auth.likedIds.contains(track.sid)
                        Image(systemName: liked ? "heart.fill" : "heart")
                            .foregroundColor(liked ? .rose : pal.muted)
                    }
                    Button { player.prev() } label: {
                        Image(systemName: "backward.fill").foregroundColor(pal.text)
                    }
                    Button { player.toggle() } label: {
                        ZStack {
                            Circle().fill(Color.rose)
                                .shadow(color: Color.rose.opacity(0.45), radius: 10, y: 4)
                            if player.isLoading {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                                    .font(.system(size: 20)).foregroundColor(.white)
                                    .offset(x: player.isPlaying ? 0 : 2)
                            }
                        }
                        .frame(width: 52, height: 52)
                    }
                    Button { player.next() } label: {
                        Image(systemName: "forward.fill").foregroundColor(pal.text)
                    }
                }
                .padding(.horizontal, 14).padding(.vertical, 8)
            }
            .background(.ultraThinMaterial)
            .background(pal.surface.opacity(0.55))
            .overlay(Rectangle().fill(pal.border).frame(height: 1), alignment: .top)
            .contentShape(Rectangle())
            .onTapGesture { onTap() }
        }
    }

    private var progressFraction: CGFloat {
        guard player.duration > 0 else { return 0 }
        return CGFloat(min(max(player.currentTime / player.duration, 0), 1))
    }

    private func toggleLike(_ track: Track) {
        Task {
            do {
                try await auth.toggleLike(track)
                app.toast(auth.likedIds.contains(track.sid) ? "已红心 ♥" : "已取消红心")
            } catch {
                app.toast(error.localizedDescription)
            }
        }
    }
}

// 封面图：封面主导视觉；失败时雪花+玫红播放占位（不用单字占位，与网页版 icon.svg 同意象）
struct CoverImage: View {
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
        ZStack {
            Color(hex: 0x191219)
            Image(systemName: "snowflake")
                .font(.system(size: size * 0.42))
                .foregroundColor(.white.opacity(0.85))
            Image(systemName: "play.fill")
                .font(.system(size: size * 0.22))
                .foregroundColor(.rose)
        }
    }
}

// 黑胶唱片（首页 hero 与播放页共用）：沟槽纹理 + 中心封面 46% + 玫红边唱片孔，
// 播放时旋转、暂停停住（网页版 .vinyl 14s 一圈；原生 10s 一圈手感更活），
// 呼吸光晕（玫红，播放时呼吸）+ 唱针（播放落针、暂停抬起）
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
            // 呼吸光晕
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
                // 沟槽：同心细环（网页版 repeating-radial-gradient 的原生形态）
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

    // 唱针：右上转轴，播放时落到唱片外圈，暂停时抬起外摆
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
        return baseAngle + date.timeIntervalSince(start) * 36  // 36°/s，10 秒一圈
    }
}

// 飘雪氛围：Canvas 粒子，可在「我的」里关；浅色主题自动变淡（网页版 invert+opacity 的原生形态）
struct SnowOverlay: View {
    @Environment(\.colorScheme) var scheme
    private struct Flake {
        var x: Double; var speed: Double; var radius: Double; var phase: Double; var offset: Double
    }
    private let flakes: [Flake] = (0..<80).map { i in
        var seed = UInt64(i &* 2654435761 &+ 97)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return Flake(x: rand(), speed: 22 + rand() * 45, radius: 1 + rand() * 2.4,
                     phase: rand() * 6.28, offset: rand())
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSinceReferenceDate
                let baseOpacity = scheme == .dark ? 0.65 : 0.35
                for f in flakes {
                    let y = (f.offset * size.height + t * f.speed)
                        .truncatingRemainder(dividingBy: size.height + 12) - 6
                    let x = f.x * size.width + sin(t * 0.7 + f.phase) * 14
                    let rect = CGRect(x: x, y: y, width: f.radius * 2, height: f.radius * 2)
                    ctx.fill(Path(ellipseIn: rect),
                             with: .color((scheme == .dark ? Color.white : Color(hex: 0xB8A8B5))
                                            .opacity(baseOpacity)))
                }
            }
        }
    }
}
