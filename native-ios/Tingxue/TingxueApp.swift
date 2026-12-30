import SwiftUI

// 导航与外壳对齐 App.tsx：移动端底栏 首页/搜索/歌单/收藏/我的（h56、
// 设置收进「我的」个人主页入口，不占底栏；
// glass-bar 圆角 22、mx12 mb8、图标 22、字 11、选中 accent + 底部圆点），
// PlayerBar 常驻（h64、圆角 22、封面 44/10、播放键 44、进度线 3px）。
// 主题默认跟随系统（xy-theme=auto），氛围三开关，音质，音乐源开关，
// 本地收藏与最近播放持久化（空间版在服务端/localStorage）。

enum Route: Equatable {
    case playlist(PlaylistInfo)
    case artist(id: Int64, name: String)
    case album(id: Int64, name: String)
    case recommend
    case record
    case recent
    case similar(Track)
    case christmas
    case collection
    case local
    case settings
    case report
    case transfer
    case radio
    case mood
    case footprint
    case annual
}

@MainActor
final class AppState: ObservableObject {
    @Published var theme: AppTheme {
        didSet { UserDefaults.standard.set(theme.rawValue, forKey: "xy-theme") }
    }
    @Published var snowOn: Bool {
        didSet { UserDefaults.standard.set(snowOn, forKey: "xy-snow") }
    }
    @Published var vinylOn: Bool {
        didSet { UserDefaults.standard.set(vinylOn, forKey: "xy-vinyl") }
    }
    @Published var glowOn: Bool {
        didSet { UserDefaults.standard.set(glowOn, forKey: "xy-glow") }
    }
    @Published var lockLyricsOn: Bool {
        didSet {
            UserDefaults.standard.set(lockLyricsOn, forKey: "xy-lock-lyrics")
            player?.lockLyricsOn = lockLyricsOn  // 转发给播放器，锁屏立刻生效
        }
    }
    @Published var br: Int {
        didSet {
            UserDefaults.standard.set(br, forKey: "ncm-br")
            player?.br = br
        }
    }
    @Published var enabledSources: [String] {
        didSet { UserDefaults.standard.set(enabledSources, forKey: "xy-sources") }
    }
    // 1.0.16：大字歌词 / 均衡器预设（仅保存，未生效，见 Features.swift）/
    // 播放页视觉效果开关（默认开，设置可关）
    @Published var bigLyricsOn: Bool {
        didSet { UserDefaults.standard.set(bigLyricsOn, forKey: "xy-big-lyrics") }
    }
    @Published var eqPreset: EqPreset {
        didSet { UserDefaults.standard.set(eqPreset.rawValue, forKey: "xy-eq-preset") }
    }
    @Published var flowBgOn: Bool {
        didSet { UserDefaults.standard.set(flowBgOn, forKey: "xy-fx-flow") }
    }
    @Published var spectrumOn: Bool {
        didSet { UserDefaults.standard.set(spectrumOn, forKey: "xy-fx-spectrum") }
    }
    @Published var lyricSnowOn: Bool {
        didSet { UserDefaults.standard.set(lyricSnowOn, forKey: "xy-fx-lyric-snow") }
    }
    @Published var festivalFxOn: Bool {
        didSet { UserDefaults.standard.set(festivalFxOn, forKey: "xy-fx-festival") }
    }
    @Published var collection: [Track] = []
    @Published var recent: [Track] = []
    @Published var tab: Tab = .home
    @Published var route: Route? = nil
    @Published var searchSeed: String = ""
    @Published var menuTrack: Track? = nil
    @Published var menuPlaylistId: Int64? = nil
    @Published var menuPlaylistMine: Bool = false
    @Published var menuOnRemoved: (() -> Void)? = nil
    @Published var commentTrack: Track? = nil
    @Published var infoTrack: Track? = nil
    @Published var playLog: [PlayLogEntry] = []
    @Published var mvTrack: Track? = nil
    @Published var toastMessage: String? = nil
    private var toastTask: Task<Void, Never>?

    weak var auth: AuthStore?
    weak var player: Player?

    init() {
        let d = UserDefaults.standard
        theme = AppTheme(rawValue: d.string(forKey: "xy-theme") ?? "") ?? .system
        snowOn = d.object(forKey: "xy-snow") as? Bool ?? true
        vinylOn = d.object(forKey: "xy-vinyl") as? Bool ?? true
        glowOn = d.object(forKey: "xy-glow") as? Bool ?? true
        lockLyricsOn = d.object(forKey: "xy-lock-lyrics") as? Bool ?? true
        let savedBr = d.integer(forKey: "ncm-br")
        br = savedBr > 0 ? savedBr : 320000
        let savedSources = d.stringArray(forKey: "xy-sources") ?? []
        let valid = SourceInfo.all.map { $0.id }.filter { savedSources.contains($0) }
        // 新源默认开：xy-sources-known 记「已见过的源」；老用户没有这个键，
        // 按加汽水之前的六源算已见，汽水自动启用一次；之后用户关掉不会再被打开
        let legacySources = ["netease", "qq", "bilibili", "kugou", "kuwo", "migu"]
        let knownSources = d.stringArray(forKey: "xy-sources-known") ?? legacySources
        let newSources = SourceInfo.all.map { $0.id }.filter { !knownSources.contains($0) }
        let resolvedSources = valid.isEmpty
            ? SourceInfo.all.map { $0.id }
            : SourceInfo.all.map { $0.id }.filter { valid.contains($0) || newSources.contains($0) }
        enabledSources = resolvedSources
        d.set(resolvedSources, forKey: "xy-sources")
        d.set(SourceInfo.all.map { $0.id }, forKey: "xy-sources-known")
        bigLyricsOn = d.object(forKey: "xy-big-lyrics") as? Bool ?? false
        eqPreset = EqPreset(rawValue: d.string(forKey: "xy-eq-preset") ?? "") ?? .flat
        flowBgOn = d.object(forKey: "xy-fx-flow") as? Bool ?? true
        spectrumOn = d.object(forKey: "xy-fx-spectrum") as? Bool ?? true
        lyricSnowOn = d.object(forKey: "xy-fx-lyric-snow") as? Bool ?? true
        festivalFxOn = d.object(forKey: "xy-fx-festival") as? Bool ?? true
        if let raw = d.data(forKey: "xy-play-log"),
           let saved = try? JSONDecoder().decode([PlayLogEntry].self, from: raw) {
            playLog = saved
        }
        loadCollection()
        if let raw = d.data(forKey: "xy-recent"),
           let saved = try? JSONDecoder().decode([Track].self, from: raw) {
            recent = saved
        }
    }

    func go(_ route: Route?) {
        self.route = route
    }

    func openTab(_ tab: Tab) {
        self.tab = tab
        route = nil
    }

    func openSearch(_ keyword: String = "") {
        searchSeed = keyword
        openTab(.search)
    }

    /// 设置是「我的」下的二级页（照空间版：底栏给个人主页，设置收进主页）。
    /// 扫码登录入口也在设置账号区，未登录引导统一走这里。
    func openSettings() {
        tab = .profile
        route = .settings
    }

    nonisolated func toast(_ message: String) {
        Task { @MainActor [weak self] in self?.showToast(message) }
    }

    private func showToast(_ message: String) {
        toastMessage = message
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 3_600_000_000)
            if !Task.isCancelled { toastMessage = nil }
        }
    }

    // MARK: 本地收藏（首次种子两首，照 actions.ts ensureSeed）

    private func loadCollection() {
        let d = UserDefaults.standard
        if let raw = d.data(forKey: "xy-collection"),
           let saved = try? JSONDecoder().decode([Track].self, from: raw) {
            collection = saved
            return
        }
        if d.bool(forKey: "xy-collection-seeded") { return }
        d.set(true, forKey: "xy-collection-seeded")
        collection = [
            Track(id: "netease:4209157", source: "netease", sid: "4209157",
                  title: "She Is My Sin", artist: "Nightwish",
                  album: "Tales from the Elvenpath", cover: "", duration: 286.209,
                  playable: false, reason: "VIP 歌曲，登录后按你的账号权限播放",
                  artistId: 97516, neteaseAlbumId: 0, mvId: 0, fee: 1),
            Track(id: "netease:27896335", source: "netease", sid: "27896335",
                  title: "流星蝴蝶剑背景音乐", artist: "周志华",
                  album: "", cover: "", duration: 0,
                  playable: true, reason: "",
                  artistId: 6661, neteaseAlbumId: 0, mvId: 0, fee: 0),
        ]
        saveCollection()
        Task { await refreshCollectionSeed() }
    }

    private func refreshCollectionSeed() async {
        guard let tracks = try? await MusicAPI.songDetail(ids: [4209157, 27896335]),
              !tracks.isEmpty else { return }
        collection = tracks
        saveCollection()
    }

    private func saveCollection() {
        if let raw = try? JSONEncoder().encode(collection) {
            UserDefaults.standard.set(raw, forKey: "xy-collection")
        }
    }

    var collectionIds: Set<String> { Set(collection.map { $0.id }) }

    /// 收藏标题通用化：登录后用账号昵称（「昵称的收藏」），
    /// 未登录或拿不到昵称（接口兜底名不算）用「我的收藏」。
    var collectionTitle: String {
        let nick = auth?.profile?.nickname
            .trimmingCharacters(in: .whitespaces) ?? ""
        if nick.isEmpty || nick == "已登录用户" || nick == "网易云用户" {
            return "我的收藏"
        }
        return "\(nick)的收藏"
    }

    /// 收藏页大标题：未登录先引导登录，登录后才是收藏标题。
    var collectionPageTitle: String {
        auth?.isLoggedIn == true ? collectionTitle : "你好，请先登录"
    }

    func toggleCollection(_ track: Track) {
        if collectionIds.contains(track.id) {
            collection.removeAll { $0.id == track.id }
            toast("已移出\(collectionTitle)")
        } else {
            collection.append(track)
            toast("已加入\(collectionTitle)")
        }
        saveCollection()
    }

    /// 歌单导入批量入收藏：跳过已收藏与本地文件（文件不在这台设备上），
    /// 返回实际加入/跳过数，调用方如实汇报。
    @discardableResult
    func importToCollection(_ tracks: [Track]) -> (added: Int, skipped: Int) {
        var added = 0
        var skipped = 0
        var ids = collectionIds
        for track in tracks {
            if track.isLocal || ids.contains(track.id) {
                skipped += 1
            } else {
                collection.append(track)
                ids.insert(track.id)
                added += 1
            }
        }
        if added > 0 { saveCollection() }
        return (added, skipped)
    }

    func clearPlayLog() {
        playLog = []
        UserDefaults.standard.removeObject(forKey: "xy-play-log")
    }

    // MARK: 红心/收藏统一入口（照 App.tsx heartToggle/heartedTrack）

    func hearted(_ track: Track) -> Bool {
        if let auth = auth, auth.isLoggedIn, !track.isExternal, !track.isLocal {
            return auth.likedIds.contains(track.sid)
        }
        return collectionIds.contains(track.id)
    }

    func heartToggle(_ track: Track) {
        if track.isLocal { return }
        if let auth = auth, auth.isLoggedIn, !track.isExternal {
            Task {
                do {
                    toast(try await auth.toggleLike(track))
                } catch {
                    toast(error.localizedDescription)
                }
            }
        } else {
            toggleCollection(track)
        }
    }

    func rememberRecent(_ track: Track) {
        // 听歌足迹：本地歌也记；同歌 30 秒内重复开播不重复记
        let now = Date()
        let duplicate = playLog.first.map {
            $0.track.id == track.id && now.timeIntervalSince($0.at) < 30
        } ?? false
        if !duplicate {
            playLog = Array(([PlayLogEntry(track: track, at: now)] + playLog)
                .prefix(500))
            if let raw = try? JSONEncoder().encode(playLog) {
                UserDefaults.standard.set(raw, forKey: "xy-play-log")
            }
        }
        if track.isLocal { return }
        recent = [track] + recent.filter { $0.id != track.id }
        recent = Array(recent.prefix(50))  // 与安卓一致上限 50（1.0.22，此前 30）
        if let raw = try? JSONEncoder().encode(recent) {
            UserDefaults.standard.set(raw, forKey: "xy-recent")
        }
    }

    func openMenu(_ track: Track, playlistId: Int64? = nil,
                  playlistMine: Bool = false, onRemoved: (() -> Void)? = nil) {
        menuPlaylistId = playlistId
        menuPlaylistMine = playlistMine
        menuOnRemoved = onRemoved
        menuTrack = track
    }

    // MARK: 私人 FM / 心动模式（照 App.tsx startFm/startIntelligence）

    func startFm() {
        guard let auth = auth, auth.isLoggedIn else {
            toast("私人 FM 要先扫码登录")
            openSettings()
            return
        }
        toast("正在打开私人 FM…")
        Task {
            do {
                let tracks = try await MusicAPI.personalFm()
                if tracks.isEmpty {
                    toast("私人 FM 暂时没返回歌曲，稍后再试")
                    return
                }
                player?.playQueue(tracks, start: 0)
                player?.fmMode = true
                toast("私人 FM 已开始，不喜欢的歌在菜单里点「不感兴趣」")
            } catch {
                toast(error.localizedDescription.isEmpty
                      ? "私人 FM 打开失败" : error.localizedDescription)
            }
        }
    }

    func startIntelligence(seed: Track? = nil) {
        guard let auth = auth, auth.isLoggedIn else {
            toast("心动模式要先扫码登录")
            return
        }
        toast("正在生成心动模式…")
        Task {
            do {
                let playlists = try await MusicAPI.myPlaylistsAll()
                guard let likedId = playlists.first?.id, likedId > 0 else {
                    toast("心动模式要先扫码登录")
                    return
                }
                var seedTrack = seed
                if seedTrack == nil {
                    let page = try await MusicAPI.playlistDetail(
                        id: likedId, offset: 0, limit: 1)
                    seedTrack = page.tracks.first
                }
                guard let seed = seedTrack else {
                    toast("我喜欢的音乐是空的，先红心几首歌")
                    return
                }
                let tracks = try await MusicAPI.intelligence(
                    songId: seed.neteaseId, playlistId: likedId)
                player?.playQueue([seed] + tracks.filter { $0.id != seed.id }, start: 0)
                toast("心动模式 · 从《\(seed.title)》出发")
            } catch {
                toast(error.localizedDescription.isEmpty
                      ? "心动模式生成失败" : error.localizedDescription)
            }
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
                // 全局默认字体寒蝉圆黑：没显式设字体的文字也走它，
                // 显式字号/字重走 TXFont.font，图标走 SF Symbol 系统字体。
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
                .preferredColorScheme(app.theme.colorScheme)
                .tint(.rose)
                .onAppear {
                    player.downloads = downloads
                    player.br = app.br
                    // player 是后注入的（app.player 下面才赋值）：注入时同步一次
                    // 锁屏歌词开关，免得注入前 AppState 的值没转发到播放器。
                    player.lockLyricsOn = app.lockLyricsOn
                    player.onError = { [weak app] msg in app?.toast(msg) }
                    player.onPlayed = { [weak app] track in app?.rememberRecent(track) }
                    app.auth = auth
                    app.player = player
                    if player.current != nil,
                       UserDefaults.standard.bool(forKey: "xy-was-playing"),
                       let cur = player.current {
                        UserDefaults.standard.set(false, forKey: "xy-was-playing")
                        app.toast("上次播到《\(cur.title)》，点播放从刚才的地方继续")
                    }
                    Task {
                        if auth.isLoggedIn {
                            if auth.profile == nil {
                                auth.profile = try? await MusicAPI.fetchProfile()
                            }
                            await auth.refreshLiked()
                        }
                    }
                }
        }
    }
}

enum Tab: String, CaseIterable {
    case home, search, library, favorites, profile
    var title: String {
        switch self {
        case .home: return "首页"
        case .search: return "搜索"
        case .library: return "歌单"
        case .favorites: return "收藏"
        case .profile: return "我的"
        }
    }
    var icon: String {
        switch self {
        case .home: return "house"
        case .search: return "magnifyingglass"
        case .library: return "record.circle"
        case .favorites: return "heart"
        case .profile: return "person"
        }
    }
}

struct RootView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    @State private var showNowPlaying = false
    @State private var nowPlayingLyrics = false
    @State private var showQueue = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ZStack {
            pal.bg.ignoresSafeArea()
            // VStack 本身落在安全区内：页顶大标题在状态栏之下再留
            // TX.pageTopPadding；迷你条/Tab 在 home indicator 之上
            // 再留 TX.floatingBarBottomGap（照空间版 pb-safe + mb-2），
            // 背景与飘雪才 ignoresSafeArea 铺满。
            VStack(spacing: 0) {
                content
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                MiniPlayerBar(
                    onTap: { nowPlayingLyrics = false; showNowPlaying = true },
                    onLyrics: { nowPlayingLyrics = true; showNowPlaying = true },
                    onQueue: { showQueue = true })
                    .padding(.horizontal, 12)
                    .padding(.bottom, TX.floatingBarBottomGap)
                tabBar
                    .padding(.horizontal, 12)
                    .padding(.bottom, TX.floatingBarBottomGap)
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
                        .font(TXFont.font(size: 14, weight: .medium))
                        .foregroundColor(pal.text)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 16).padding(.vertical, 10)
                        .background(pal.barBg)
                        .background(.ultraThinMaterial)
                        .clipShape(RoundedRectangle(cornerRadius: 20))
                        .overlay(RoundedRectangle(cornerRadius: 20)
                            .stroke(pal.border, lineWidth: 1))
                        .shadow(color: Color.black.opacity(0.25), radius: 18, y: 6)
                        .padding(.horizontal, 24)
                        .padding(.bottom, 152)
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: app.toastMessage)
        // 全屏呈现：氛围底铺满状态栏下沉浸（顶栏下拉/关闭键收起）
        .fullScreenCover(isPresented: $showNowPlaying) {
            NowPlayingView(startLyrics: nowPlayingLyrics,
                           onClose: { showNowPlaying = false })
                .font(TXFont.body)
                .id(nowPlayingLyrics)
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
        }
        .sheet(isPresented: $showQueue) {
            QueueView()
                .font(TXFont.body)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(app)
                .environmentObject(auth)
        }
        .sheet(item: $app.menuTrack) { track in
            TrackMenuSheet(track: track)
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(player)
                .environmentObject(downloads)
                .environmentObject(auth)
        }
        .sheet(item: $app.commentTrack) { track in
            CommentsSheet(track: track)
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(auth)
        }
        .sheet(item: $app.infoTrack) { track in
            SongInfoSheet(track: track)
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(downloads)
        }
        .fullScreenCover(item: $app.mvTrack) { track in
            MvView(track: track)
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(player)
        }
    }

    @ViewBuilder
    private var content: some View {
        if let route = app.route {
            switch route {
            case .playlist(let playlist):
                PlaylistDetailView(playlist: playlist)
            case .artist(let id, let name):
                ArtistView(artistId: id, name: name)
            case .album(let id, let name):
                AlbumView(albumId: id, name: name)
            case .recommend:
                RecommendView()
            case .record:
                RecordView()
            case .recent:
                RecentView()
            case .similar(let track):
                SimilarView(track: track)
            case .christmas:
                ChristmasView()
            case .collection:
                CollectionView()
            case .local:
                LocalView()
            case .settings:
                SettingsView()
            case .report:
                ListeningReportView()
            case .transfer:
                PlaylistTransferView()
            case .radio:
                SnowRadioView()
            case .mood:
                MoodPickView()
            case .footprint:
                FootprintView()
            case .annual:
                AnnualReportView()
            }
        } else {
            switch app.tab {
            case .home: HomeView()
            case .search: SearchView()
            case .library: LibraryView()
            case .favorites: FavoritesView()
            case .profile: ProfileView()
            }
        }
    }

    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(Tab.allCases, id: \.self) { t in
                // 设置页从「我的」进去，底栏高亮也落在「我的」上（照空间版）
                let active = app.route == nil && app.tab == t
                    || (t == .home && app.route == .christmas)
                    || (t == .library && isPlaylistRoute)
                    || (t == .search && isSearchRoute)
                    || (t == .profile && (app.route == .settings
                        || app.route == .report || app.route == .transfer
                        || app.route == .footprint
                        || app.route == .annual))
                    || (t == .home && (app.route == .radio
                        || app.route == .mood))
                Button {
                    app.openTab(t)
                } label: {
                    ZStack(alignment: .bottom) {
                        VStack(spacing: 4) {
                            Image(systemName: t.icon)
                                .font(.system(size: 22, weight: active ? .semibold : .regular))
                            Text(t.title)
                                .font(TXFont.font(size: 11, weight: .medium))
                        }
                        .frame(maxWidth: .infinity)
                        .frame(height: 56)
                        if active {
                            Circle().fill(pal.accent)
                                .frame(width: 4, height: 4)
                                .padding(.bottom, 3)
                        }
                    }
                    .foregroundColor(active ? pal.accent : pal.dim)
                    .contentShape(Rectangle())
                }
                .buttonStyle(TXPressRowStyle())
                .accessibilityLabel(t.title)
            }
        }
        .background(pal.barBg)
        .background(.ultraThinMaterial)
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
        .overlay(RoundedRectangle(cornerRadius: TX.radiusLarge).stroke(pal.border, lineWidth: 1))
        .shadow(color: Color.black.opacity(scheme == .dark ? 0.45 : 0.14), radius: 18, y: 6)
    }

    private var isPlaylistRoute: Bool {
        if case .playlist = app.route { return true }
        return false
    }
    private var isSearchRoute: Bool {
        switch app.route {
        case .artist, .album, .similar: return true
        default: return false
        }
    }
}

// PlayerBar 移动端（h64 px10 gap2，封面 44 圆角 10，播放键 44，
// 下一首/词 h44 w36，队列 h44 w40 角标 9px，底部进度线 3px）
struct MiniPlayerBar: View {
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var onTap: () -> Void
    var onLyrics: () -> Void
    var onQueue: () -> Void

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        HStack(spacing: 2) {
            Button { onTap() } label: {
                HStack(spacing: 12) {
                    CoverImage(url: player.current?.cover ?? "", size: 44, corner: TX.radiusCover)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(player.current?.title ?? "还没有在播的歌")
                            .font(TXFont.song).foregroundColor(pal.text).lineLimit(1)
                        Text(player.current?.artist ?? "点一首歌开始播放")
                            .font(TXFont.sub).foregroundColor(pal.dim).lineLimit(1)
                    }
                    .layoutPriority(-1)
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 4).padding(.vertical, 4)
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressRowStyle())
            .disabled(player.current == nil)

            Button { player.toggle() } label: {
                ZStack {
                    Circle().fill(pal.accent)
                        .shadow(color: pal.accent.opacity(0.38), radius: 10, y: 4)
                    if player.isLoading {
                        ProgressView().tint(.white)
                    } else {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 23)).foregroundColor(.white)
                            .offset(x: player.isPlaying ? 0 : 2)
                    }
                }
                .frame(width: 44, height: 44)
                .padding(.horizontal, 6)
            }
            .buttonStyle(TXPressStyle())
            .disabled(player.current == nil)
            .opacity(player.current == nil ? 0.35 : 1)

            Button { player.next() } label: {
                Image(systemName: "forward.end.fill")
                    .font(.system(size: 23)).foregroundColor(pal.text)
                    .frame(width: 36, height: 44)
            }
            .buttonStyle(TXPressStyle())
            .disabled(player.current == nil)
            .opacity(player.current == nil ? 0.3 : 1)

            Button { onLyrics() } label: {
                VStack(spacing: 2) {
                    Image(systemName: "text.alignleft")
                        .font(.system(size: 19, weight: .medium))
                    Text("词").font(TXFont.font(size: 10, weight: .semibold))
                }
                .foregroundColor(pal.dim)
                .frame(width: 36, height: 44)
            }
            .buttonStyle(TXPressStyle())
            .disabled(player.current == nil)
            .opacity(player.current == nil ? 0.3 : 1)

            Button { onQueue() } label: {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: "list.bullet")
                        .font(.system(size: 21, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 40, height: 44)
                    if !player.queue.isEmpty {
                        Text(player.queue.count > 999 ? "999+" : "\(player.queue.count)")
                            .font(TXFont.font(size: 9, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 4)
                            .frame(height: 14)
                            .background(pal.accent)
                            .clipShape(Capsule())
                            .offset(x: -2, y: 4)
                    }
                }
            }
            .buttonStyle(TXPressStyle())
        }
        .padding(.horizontal, 10)
        .frame(height: 64)
        .background(pal.barBg)
        .background(.ultraThinMaterial)
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
        .overlay(RoundedRectangle(cornerRadius: TX.radiusLarge).stroke(pal.border, lineWidth: 1))
        .overlay(alignment: .bottom) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Rectangle().fill(pal.fill)
                    Rectangle().fill(pal.accent)
                        .frame(width: geo.size.width * progressFraction)
                }
            }
            .frame(height: 3)
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
            .allowsHitTesting(false)
        }
        .shadow(color: Color.black.opacity(scheme == .dark ? 0.45 : 0.14), radius: 18, y: 6)
    }

    private var progressFraction: CGFloat {
        guard player.duration > 0 else { return 0 }
        return CGFloat(min(max(player.currentTime / player.duration, 0), 1))
    }
}

// 封面图：真封面；失败时 placeholder 底 + 音符（照 App.tsx Cover，不用单字占位）
struct CoverImage: View {
    @Environment(\.colorScheme) var scheme
    var url: String
    var size: CGFloat
    var corner: CGFloat = TX.radiusCover

    var body: some View {
        Group {
            if !url.isEmpty, let u = URL(string: coverURL(url, size: Int(size * 2))) {
                AsyncImage(url: u) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else if phase.error != nil {
                        placeholder
                    } else {
                        TXPalette.resolve(scheme).fill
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
            pal.placeholder
            Image(systemName: "music.note")
                .font(.system(size: size * 0.42))
                .foregroundColor(pal.faint)
        }
    }
}

// 流式方形封面（歌单网格/播放页）
struct CoverSquare: View {
    @Environment(\.colorScheme) var scheme
    var url: String
    var corner: CGFloat = TX.radiusCover

    var body: some View {
        GeometryReader { geo in
            CoverImage(url: url, size: geo.size.width, corner: corner)
        }
        .aspectRatio(1, contentMode: .fit)
    }
}

// 头像：真头像；无头像时 fill 底 + 雪花标（不用单字占位）
struct AvatarImage: View {
    @Environment(\.colorScheme) var scheme
    var url: String
    var size: CGFloat

    var body: some View {
        Group {
            if !url.isEmpty, let u = URL(string: coverURL(url, size: Int(size * 2))) {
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
    }

    private var snowflakeMark: some View {
        let pal = TXPalette.resolve(scheme)
        return ZStack {
            pal.fill
            BrandMark(size: size * 0.62)
                .foregroundColor(pal.dim)
        }
    }
}

// 听雪品牌标：六臂雪花线 + 中心玫红播放三角（照 App.tsx BrandMark 几何）
struct BrandMark: View {
    @Environment(\.colorScheme) var scheme
    var size: CGFloat = 26
    var body: some View {
        Canvas { ctx, canvasSize in
            let scale = canvasSize.width / 48
            ctx.translateBy(x: canvasSize.width / 2, y: canvasSize.height / 2)
            ctx.scaleBy(x: scale, y: scale)
            for deg in [0.0, 60, 120, 180, 240, 300] {
                var c = ctx
                c.rotate(by: .degrees(deg))
                var path = Path()
                path.move(to: CGPoint(x: 0, y: -7.5))
                path.addLine(to: CGPoint(x: 0, y: -18))
                path.move(to: CGPoint(x: -4.4, y: -13.8))
                path.addLine(to: CGPoint(x: 0, y: -9.4))
                path.addLine(to: CGPoint(x: 4.4, y: -13.8))
                c.stroke(path, with: .color(TXPalette.resolve(scheme).dim),
                         style: StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round))
            }
            var tri = Path()
            tri.move(to: CGPoint(x: -2.6, y: -4.4))
            tri.addLine(to: CGPoint(x: 5.2, y: 0))
            tri.addLine(to: CGPoint(x: -2.6, y: 4.4))
            tri.closeSubpath()
            ctx.fill(tri, with: .color(.rose))
        }
        .frame(width: size, height: size)
    }
}

// 正在播放均衡器三柱（照 theme.css .eq-bar）
struct EqBars: View {
    @Environment(\.colorScheme) var scheme
    @State private var up = false
    var body: some View {
        HStack(alignment: .bottom, spacing: 2.5) {
            ForEach(0..<3, id: \.self) { i in
                RoundedRectangle(cornerRadius: 1)
                    .fill(TXPalette.resolve(scheme).accent)
                    .frame(width: 3, height: 14)
                    .scaleEffect(y: up ? 1 : 0.35, anchor: .bottom)
                    .animation(.easeInOut(duration: 0.45)
                        .repeatForever(autoreverses: true)
                        .delay(Double(i) * 0.18), value: up)
            }
        }
        .frame(height: 14)
        .onAppear { up = true }
    }
}

// 黑胶唱片（照 FullPlayer：沟槽盘面、中心封面 62%、光泽、唱针 23°/3°、
// 呼吸光晕由播放页负责；16s 一圈）
struct VinylView: View {
    var track: Track?
    var playing: Bool
    var size: CGFloat = 342
    var progress: Double = 0  // 0...1，唱针随播放进度往里走
    @State private var baseAngle: Double = 0
    @State private var spinStart: Date? = nil

    var body: some View {
        ZStack {
            disc
            tonearm
        }
        .frame(width: size, height: size)
        .onAppear { if playing { spinStart = Date() } }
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
                    .fill(Color(hex: 0x141519))
                    .frame(width: size, height: size)
                    .shadow(color: .black.opacity(0.55), radius: 28, y: 14)
                ForEach(0..<12, id: \.self) { i in
                    Circle()
                        .stroke(Color.white.opacity(i % 2 == 0 ? 0.05 : 0.025), lineWidth: 1)
                        .frame(width: size * (0.98 - Double(i) * 0.035),
                               height: size * (0.98 - Double(i) * 0.035))
                }
                CoverImage(url: track?.cover ?? "", size: size * 0.62, corner: size * 0.31)
                    .overlay(Circle().stroke(Color.white.opacity(0.15), lineWidth: 1))
                Circle()
                    .fill(Color(hex: 0x0C0D10))
                    .frame(width: size * 0.032, height: size * 0.032)
                    .overlay(Circle().stroke(Color.white.opacity(0.25), lineWidth: 2))
            }
            .rotationEffect(.degrees(currentAngle(at: context.date)))
            // 固定光泽不随盘转
            .overlay {
                Circle()
                    .fill(LinearGradient(
                        colors: [Color.white.opacity(0.13), Color.clear,
                                 Color.clear, Color.white.opacity(0.09), Color.clear],
                        startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: size, height: size)
                    .allowsHitTesting(false)
            }
        }
    }

    private var tonearm: some View {
        ZStack {
            Capsule()
                .fill(LinearGradient(colors: [Color(hex: 0xE4E4E7), Color(hex: 0x71717A)],
                                     startPoint: .top, endPoint: .bottom))
                .frame(width: 5, height: size * 0.46)
                .offset(y: size * 0.23)
            Circle()
                .fill(LinearGradient(colors: [Color(hex: 0xF4F4F5), Color(hex: 0x52525B)],
                                     startPoint: .topLeading, endPoint: .bottomTrailing))
                .frame(width: 26, height: 26)
                .overlay(Circle().fill(Color(hex: 0x3F3F46)).frame(width: 8, height: 8))
            ZStack {
                RoundedRectangle(cornerRadius: TX.radiusBadge)
                    .fill(Color(hex: 0x3F3F46))
                    .frame(width: 13, height: 36)
                // 唱针尖：播放时一点红光，暂停熄掉
                Circle().fill(Color(hex: 0xE0483E)).frame(width: 6, height: 6)
                    .shadow(color: playing ? Color(hex: 0xE0483E).opacity(0.9)
                                           : .clear,
                            radius: playing ? 7 : 0)
                    .offset(y: 12)
            }
            .rotationEffect(.degrees(-26))
            .offset(x: -4, y: size * 0.48)
            // 配重锤：转轴另一侧的小圆柱，唱臂更像真的
            Capsule()
                .fill(LinearGradient(colors: [Color(hex: 0x52525B),
                                              Color(hex: 0x27272A)],
                                     startPoint: .top, endPoint: .bottom))
                .frame(width: 16, height: 22)
                .offset(y: -30)
        }
        // 播放时唱针落在盘面并随进度往里走（18°→28°），暂停抬回 3°
        .rotationEffect(.degrees(playing
                                 ? 18 + min(1, max(0, progress)) * 10 : 3),
                        anchor: .center)
        .offset(x: size * 0.42, y: -size * 0.46)
        .animation(.easeInOut(duration: 0.9), value: playing)
        .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
        .allowsHitTesting(false)
    }

    private func currentAngle(at date: Date) -> Double {
        guard playing, let start = spinStart else { return baseAngle }
        return baseAngle + date.timeIntervalSince(start) * (360.0 / 16.0)
    }
}

// 细雪 + 暖光点（照 App.tsx Snowfall：雪粒 36–80、暖点 14、浅色更淡）
struct SnowOverlay: View {
    @Environment(\.colorScheme) var scheme
    private struct Flake {
        var x: Double; var speed: Double; var radius: Double
        var phase: Double; var offset: Double; var alpha: Double
    }
    private let flakes: [Flake] = (0..<64).map { i in
        var seed = UInt64(i &* 2654435761 &+ 97)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return Flake(x: rand(), speed: 14 + rand() * 30, radius: 0.8 + rand() * 2.1,
                     phase: rand() * 6.28, offset: rand(), alpha: 0.25 + rand() * 0.55)
    }
    private let dots: [(Double, Double, Double, Double)] = (0..<14).map { i in
        var seed = UInt64(i &* 40503 &+ 12345)
        func rand() -> Double {
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            return Double((seed >> 33) % 10000) / 10000.0
        }
        return (rand(), rand() * 0.75, 1.4 + rand() * 2.6, rand() * 6.28)
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
            Canvas { ctx, size in
                let t = context.date.timeIntervalSinceReferenceDate
                let dark = scheme == .dark
                for dot in dots {
                    let tw = 0.35 + 0.65 * (0.5 + 0.5 * sin(t * 0.9 + dot.3))
                    let r = dot.2 * 3.4
                    let rect = CGRect(x: dot.0 * size.width - r,
                                      y: dot.1 * size.height - r,
                                      width: r * 2, height: r * 2)
                    ctx.fill(Path(ellipseIn: rect),
                             with: .color(Color(hex: 0xF2B15C)
                                 .opacity((dark ? 0.20 : 0.09) * tw)))
                }
                for f in flakes {
                    let y = (f.offset * size.height + t * f.speed)
                        .truncatingRemainder(dividingBy: size.height + 8) - 4
                    let x = f.x * size.width + sin(t * 0.9 + f.phase) * 6
                    let rect = CGRect(x: x, y: y, width: f.radius * 2, height: f.radius * 2)
                    let color = dark ? Color.white : Color(hex: 0x9FB2C9)
                    ctx.fill(Path(ellipseIn: rect),
                             with: .color(color.opacity(f.alpha * (dark ? 0.85 : 0.7))))
                }
            }
        }
    }
}
