import SwiftUI
import UniformTypeIdentifiers

// MARK: - 歌曲行（封面主导 + 来源徽章 + 下载/队列操作）

struct TrackRow: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var app: AppState
    var track: Track
    var list: [Track]

    private var isCurrent: Bool { player.current?.id == track.id }

    var body: some View {
        HStack(spacing: 12) {
            CoverImage(url: track.cover, size: 52)
            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(.body.weight(isCurrent ? .bold : .regular))
                    .foregroundColor(isCurrent ? .rose : .primary)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.caption).foregroundColor(.secondary).lineLimit(1)
            }
            Spacer()
            if downloads.isDownloaded(track) {
                Image(systemName: "arrow.down.circle.fill")
                    .foregroundColor(.rose).font(.footnote)
            }
            Text(track.sourceName)
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 7).padding(.vertical, 3)
                .background(Color.rose.opacity(0.14))
                .foregroundColor(.rose)
                .cornerRadius(8)
            if track.duration > 0 {
                Text(fmtTime(track.duration)).font(.caption).foregroundColor(.secondary)
            }
        }
        .padding(.vertical, 4)
        .opacity(track.playable || downloads.isDownloaded(track) ? 1 : 0.45)
        .contentShape(Rectangle())
        .onTapGesture {
            if track.playable || downloads.isDownloaded(track) {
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
    var tracks: [Track]
    var emptyText: String = "没有结果"

    var body: some View {
        if tracks.isEmpty {
            Text(emptyText).foregroundColor(.secondary)
                .frame(maxWidth: .infinity).padding(.vertical, 28)
        } else {
            LazyVStack(spacing: 2) {
                ForEach(tracks) { track in
                    TrackRow(track: track, list: tracks)
                    Divider().padding(.leading, 64)
                }
            }
        }
    }
}

// MARK: - 首页

struct HomeView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    var goSearch: () -> Void
    @State private var daily: [Track] = []
    @State private var dailyError: String?

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    festivalCard
                    Button(action: goSearch) {
                        HStack {
                            Image(systemName: "magnifyingglass")
                            Text("搜歌：网易云 / 酷狗 / 酷我 / B站 / QQ")
                            Spacer()
                        }
                        .foregroundColor(.secondary)
                        .padding(14)
                        .background(Color.secondary.opacity(0.12))
                        .cornerRadius(14)
                    }
                    Text("每日推荐").font(.title3.weight(.bold))
                    if !auth.isLoggedIn {
                        Text("扫码登录网易云后，这里会出现你的每日推荐和歌单（「歌单」页）。")
                            .font(.subheadline).foregroundColor(.secondary)
                    } else if let err = dailyError {
                        Text("每日推荐加载失败：\(err)").font(.subheadline).foregroundColor(.secondary)
                    } else if daily.isEmpty {
                        ProgressView()
                    } else {
                        TrackList(tracks: daily)
                    }
                }
                .padding(16)
            }
            .navigationTitle("听雪")
            .task(id: auth.profile?.userId) { await loadDaily() }
        }
        .navigationViewStyle(.stack)
    }

    private var festivalCard: some View {
        let fest = festivalBanner()
        return ZStack(alignment: .bottomLeading) {
            LinearGradient(colors: [Color(red: 0.08, green: 0.06, blue: 0.12),
                                    Color(red: 0.35, green: 0.08, blue: 0.18)],
                           startPoint: .topLeading, endPoint: .bottomTrailing)
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    Image(systemName: "snowflake").foregroundColor(.white)
                    Text(fest.title).font(.title2.weight(.bold)).foregroundColor(.white)
                }
                Text(fest.text).font(.subheadline).foregroundColor(.white.opacity(0.85))
                Text("2026 冬至 12/21 · 平安夜 12/24 · 圣诞 12/25")
                    .font(.caption).foregroundColor(.white.opacity(0.6))
            }
            .padding(18)
        }
        .frame(height: 132)
        .cornerRadius(20)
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
}

// MARK: - 搜索（多源并行，逐源状态）

struct SearchView: View {
    @State private var keyword: String = ""
    @State private var results: [String: [Track]] = [:]
    @State private var errors: [String: String] = [:]
    @State private var searching: Set<String> = []
    @State private var filter: String = "all"
    @State private var searched: Bool = false

    var body: some View {
        NavigationView {
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    HStack {
                        Image(systemName: "magnifyingglass").foregroundColor(.secondary)
                        TextField("歌名 / 歌手", text: $keyword)
                            .submitLabel(.search)
                            .onSubmit { Task { await search() } }
                    }
                    .padding(11)
                    .background(Color.secondary.opacity(0.12))
                    .cornerRadius(12)
                    Button("搜索") { Task { await search() } }
                        .font(.headline).foregroundColor(.rose)
                }
                .padding(16)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        filterChip(id: "all", name: "全部")
                        ForEach(SourceInfo.all, id: \.id) { s in
                            filterChip(id: s.id, name: s.name)
                        }
                    }
                    .padding(.horizontal, 16)
                }
                if searched {
                    Text(statusLine)
                        .font(.caption).foregroundColor(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16).padding(.top, 10)
                }
                ScrollView {
                    TrackList(tracks: visibleTracks,
                              emptyText: searched ? "没有结果，换个关键词试试" : "输入关键词，五个源一起搜")
                        .padding(.horizontal, 16).padding(.top, 8)
                }
            }
            .navigationTitle("搜索")
        }
        .navigationViewStyle(.stack)
    }

    private func filterChip(id: String, name: String) -> some View {
        Button { filter = id } label: {
            Text(name)
                .font(.subheadline.weight(filter == id ? .bold : .regular))
                .padding(.horizontal, 14).padding(.vertical, 7)
                .background(filter == id ? Color.rose : Color.secondary.opacity(0.14))
                .foregroundColor(filter == id ? .white : .primary)
                .cornerRadius(16)
        }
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

// MARK: - 歌单（网易云：我的歌单 + 每日推荐 + 红心歌单在歌单列表里）

struct LibraryView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @State private var playlists: [PlaylistInfo] = []
    @State private var selected: PlaylistInfo?
    @State private var tracks: [Track] = []
    @State private var loadingTracks = false
    @State private var errorText: String?
    @State private var showLogin = false

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if !auth.isLoggedIn {
                        VStack(spacing: 12) {
                            Image(systemName: "music.note.list")
                                .font(.largeTitle).foregroundColor(.secondary)
                            Text("还没登录网易云").font(.headline)
                            Text("扫码登录后同步你的歌单、红心和每日推荐。")
                                .font(.subheadline).foregroundColor(.secondary)
                            Button("扫码登录") { showLogin = true }
                                .buttonStyle(.borderedProminent).tint(.rose)
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 40)
                    } else {
                        if let err = errorText {
                            Text(err).font(.subheadline).foregroundColor(.secondary)
                        }
                        if playlists.isEmpty, errorText == nil {
                            ProgressView().frame(maxWidth: .infinity).padding(.vertical, 30)
                        }
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())],
                                  spacing: 14) {
                            ForEach(playlists) { p in
                                Button { Task { await open(p) } } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        CoverImage(url: p.cover, size: 150, corner: 14)
                                            .frame(maxWidth: .infinity)
                                        Text((p.isLiked ? "♥ " : "") + p.name)
                                            .font(.subheadline.weight(.semibold))
                                            .foregroundColor(.primary).lineLimit(1)
                                        Text("\(p.trackCount) 首")
                                            .font(.caption).foregroundColor(.secondary)
                                    }
                                }
                            }
                        }
                        if let selected = selected {
                            Divider()
                            HStack {
                                Text(selected.name).font(.title3.weight(.bold)).lineLimit(1)
                                Spacer()
                                if loadingTracks { ProgressView() }
                            }
                            TrackList(tracks: tracks,
                                      emptyText: loadingTracks ? "加载中…" : "这个歌单是空的")
                        }
                    }
                }
                .padding(16)
            }
            .navigationTitle("歌单")
            .task(id: auth.profile?.userId) { await loadPlaylists() }
            .sheet(isPresented: $showLogin) {
                LoginView().environmentObject(auth).environmentObject(app)
            }
        }
        .navigationViewStyle(.stack)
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

// MARK: - 下载 / 本地（离线）

struct DownloadsView: View {
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    @State private var showImporter = false

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("已下载 \(downloads.items.count) 首")
                                .font(.headline)
                            Text("共 \(sizeText(downloads.totalSize)) · 没网也能播，歌词也在")
                                .font(.caption).foregroundColor(.secondary)
                        }
                        Spacer()
                        Button {
                            showImporter = true
                        } label: {
                            Label("导入本地音频", systemImage: "square.and.arrow.down")
                                .font(.subheadline)
                        }
                        .buttonStyle(.bordered)
                    }

                    if !downloads.progress.isEmpty {
                        ForEach(Array(downloads.progress.keys.sorted()), id: \.self) { id in
                            HStack(spacing: 10) {
                                ProgressView(value: downloads.progress[id] ?? 0)
                                Text("\(Int((downloads.progress[id] ?? 0) * 100))%")
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    }

                    if downloads.items.isEmpty {
                        Text("还没有下载。搜索结果里长按一首歌，选「下载离线听」。")
                            .font(.subheadline).foregroundColor(.secondary)
                            .padding(.vertical, 12)
                    } else {
                        LazyVStack(spacing: 2) {
                            ForEach(downloads.items) { item in
                                HStack(spacing: 8) {
                                    TrackRow(track: item.track,
                                             list: downloads.items.map { $0.track })
                                    Button {
                                        downloads.delete(item)
                                        app.toast("已删除下载")
                                    } label: {
                                        Image(systemName: "trash").foregroundColor(.secondary)
                                    }
                                }
                                Divider().padding(.leading, 64)
                            }
                        }
                    }

                    Divider()
                    HStack {
                        Text("本地文件").font(.title3.weight(.bold))
                        Spacer()
                        Button("刷新") { downloads.scanLocalFiles() }
                            .font(.subheadline)
                    }
                    Text("导入的音频，或从「文件」App 放进听雪文件夹的音频，都会出现在这里。")
                        .font(.caption).foregroundColor(.secondary)
                    if downloads.localTracks.isEmpty {
                        Text("暂无本地文件").font(.subheadline).foregroundColor(.secondary)
                            .padding(.vertical, 8)
                    } else {
                        LazyVStack(spacing: 2) {
                            ForEach(downloads.localTracks) { track in
                                HStack(spacing: 8) {
                                    TrackRow(track: track, list: downloads.localTracks)
                                    Button {
                                        downloads.deleteLocal(track)
                                        app.toast("已删除本地文件")
                                    } label: {
                                        Image(systemName: "trash").foregroundColor(.secondary)
                                    }
                                }
                                Divider().padding(.leading, 64)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .navigationTitle("下载")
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
        .navigationViewStyle(.stack)
    }

    private func sizeText(_ bytes: Int64) -> String {
        let mb = Double(bytes) / 1024 / 1024
        if mb >= 1024 { return String(format: "%.2f GB", mb / 1024) }
        return String(format: "%.1f MB", mb)
    }
}

// MARK: - 我的（登录 / 主题 / 飘雪黑胶开关 / 来源说明）

struct MineView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @State private var showLogin = false
    @State private var confirmLogout = false

    var body: some View {
        NavigationView {
            List {
                Section("网易云账号") {
                    if let profile = auth.profile {
                        HStack(spacing: 12) {
                            CoverImage(url: profile.avatarUrl, size: 48, corner: 24)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(profile.nickname).font(.headline)
                                Text("红心 \(auth.likedIds.count) 首").font(.caption)
                                    .foregroundColor(.secondary)
                            }
                        }
                        Button("退出登录", role: .destructive) { confirmLogout = true }
                    } else {
                        Button("扫码登录网易云") { showLogin = true }
                        Text("登录后同步歌单、红心、每日推荐。凭证只存本机钥匙串。")
                            .font(.caption).foregroundColor(.secondary)
                    }
                }
                Section("外观") {
                    Picker("主题", selection: $app.theme) {
                        ForEach(AppTheme.allCases, id: \.self) { t in
                            Text(t.label).tag(t)
                        }
                    }
                    Toggle("飘雪", isOn: $app.snowOn)
                    Toggle("黑胶唱片", isOn: $app.vinylOn)
                }
                Section("音乐来源（实测 2026-12-20）") {
                    sourceRow("网易云", "搜索/歌词/歌单通；VIP、无版权曲公开接口不可播")
                    sourceRow("酷我", "搜索和播放通")
                    sourceRow("B站", "视频音频通（带 Referer 播放）")
                    sourceRow("酷狗", "搜索通；播放多被风控/付费拦截（err 30020）")
                    sourceRow("QQ", "公开搜索接口受限；播放需 vkey，暂不可播")
                    Text("只播公开可播内容，不解锁 VIP。下载的是公开流地址，离线听。")
                        .font(.caption).foregroundColor(.secondary)
                }
                Section("关于") {
                    HStack {
                        Text("听雪")
                        Spacer()
                        Text("原生版 1.0").foregroundColor(.secondary)
                    }
                    Text("雪落的时候，歌声最清楚。")
                        .font(.caption).foregroundColor(.secondary)
                }
            }
            .navigationTitle("我的")
            .sheet(isPresented: $showLogin) {
                LoginView().environmentObject(auth).environmentObject(app)
            }
            .confirmationDialog("退出网易云登录？", isPresented: $confirmLogout,
                                titleVisibility: .visible) {
                Button("退出登录", role: .destructive) { Task { @MainActor in auth.logout() } }
                Button("取消", role: .cancel) {}
            }
        }
        .navigationViewStyle(.stack)
    }

    private func sourceRow(_ name: String, _ desc: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(name).font(.body)
            Text(desc).font(.caption).foregroundColor(.secondary)
        }
    }
}
