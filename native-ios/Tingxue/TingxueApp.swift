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

struct RootView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var auth: AuthStore
    @State private var tab: Tab = .home
    @State private var showNowPlaying = false

    var body: some View {
        ZStack {
            VStack(spacing: 0) {
                Group {
                    switch tab {
                    case .home: HomeView(goSearch: { tab = .search })
                    case .search: SearchView()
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
                        .padding(.horizontal, 16).padding(.vertical, 10)
                        .background(Color.black.opacity(0.82))
                        .foregroundColor(.white)
                        .cornerRadius(12)
                        .padding(.horizontal, 24)
                        .padding(.bottom, player.current == nil ? 90 : 160)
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

    private var tabBar: some View {
        HStack {
            ForEach(Tab.allCases, id: \.self) { t in
                Button {
                    tab = t
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: t.icon).font(.system(size: 20))
                        Text(t.title).font(.caption2)
                    }
                    .foregroundColor(tab == t ? .rose : .secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                }
            }
        }
        .background(.ultraThinMaterial)
        .overlay(Divider(), alignment: .top)
    }
}

struct MiniPlayerBar: View {
    @EnvironmentObject var player: Player
    var onTap: () -> Void

    var body: some View {
        if let track = player.current {
            HStack(spacing: 12) {
                CoverImage(url: track.cover, size: 46, corner: 8)
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title).font(.subheadline.weight(.semibold)).lineLimit(1)
                    Text(track.artist).font(.caption).foregroundColor(.secondary).lineLimit(1)
                }
                Spacer()
                if player.isLoading {
                    ProgressView()
                }
                Button { player.toggle() } label: {
                    Image(systemName: player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                        .font(.system(size: 38))
                        .foregroundColor(.rose)
                }
                Button { player.next() } label: {
                    Image(systemName: "forward.fill").font(.title3)
                }
            }
            .padding(.horizontal, 14).padding(.vertical, 8)
            .background(.ultraThinMaterial)
            .overlay(Divider(), alignment: .top)
            .contentShape(Rectangle())
            .onTapGesture { onTap() }
        }
    }
}

// 封面图：封面主导视觉；失败时雪花占位（不用单字占位）
struct CoverImage: View {
    var url: String
    var size: CGFloat
    var corner: CGFloat = 10

    var body: some View {
        Group {
            if !url.isEmpty, let u = URL(string: url) {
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
            Color(red: 0.08, green: 0.06, blue: 0.09)
            Image(systemName: "snowflake")
                .font(.system(size: size * 0.42))
                .foregroundColor(.white.opacity(0.85))
            Image(systemName: "play.fill")
                .font(.system(size: size * 0.22))
                .foregroundColor(.rose)
        }
    }
}

// 飘雪氛围：Canvas 粒子，可在「我的」里关
struct SnowOverlay: View {
    private struct Flake {
        var x: Double; var speed: Double; var radius: Double; var phase: Double; var offset: Double
    }
    private let flakes: [Flake] = (0..<70).map { i in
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
                for f in flakes {
                    let y = (f.offset * size.height + t * f.speed)
                        .truncatingRemainder(dividingBy: size.height + 12) - 6
                    let x = f.x * size.width + sin(t * 0.7 + f.phase) * 14
                    let rect = CGRect(x: x, y: y, width: f.radius * 2, height: f.radius * 2)
                    ctx.fill(Path(ellipseIn: rect), with: .color(.white.opacity(0.55)))
                }
            }
        }
    }
}
