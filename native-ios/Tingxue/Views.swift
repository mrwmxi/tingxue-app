import SwiftUI
import UniformTypeIdentifiers
import UIKit

// 与网页版（tingxue-app/src/style.css）同一套视觉的 SwiftUI 原生实现：
// 封面主导、单玫红强调、深浅双主题色板、胶囊按钮、来源徽章色、卡片圆角 14。

// MARK: - 歌曲行（网页版 .track：封面 48/圆角10、播放中 surface2+玫红描边、徽章按源配色）

struct TrackRow: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var track: Track
    var list: [Track]

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var isCurrent: Bool { player.current?.id == track.id }

    var body: some View {
        HStack(spacing: 12) {
            CoverImage(url: track.cover, size: 48, corner: 10)
            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(.body.weight(isCurrent ? .bold : .semibold))
                    .foregroundColor(isCurrent ? .rose : pal.text)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.caption).foregroundColor(pal.muted).lineLimit(1)
            }
            Spacer()
            if downloads.isDownloaded(track) {
                Image(systemName: "arrow.down.circle.fill")
                    .foregroundColor(.rose).font(.footnote)
            }
            Text(track.sourceName)
                .font(.system(size: 11))
                .padding(.horizontal, 8).padding(.vertical, 2)
                .background(pal.surface2)
                .foregroundColor(Color.badge(track.source))
                .overlay(Capsule().stroke(pal.border, lineWidth: 1))
                .clipShape(Capsule())
            if track.duration > 0 {
                Text(fmtTime(track.duration)).font(.caption).foregroundColor(pal.muted)
            }
        }
        .padding(10)
        .background(isCurrent ? pal.surface2 : Color.clear)
        .overlay(RoundedRectangle(cornerRadius: 14)
                    .stroke(isCurrent ? Color.rose : Color.clear, lineWidth: 1))
        .cornerRadius(14)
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
    @Environment(\.colorScheme) var scheme
    var tracks: [Track]
    var emptyText: String = "没有结果"

    var body: some View {
        if tracks.isEmpty {
            Text(emptyText).foregroundColor(TXPalette.resolve(scheme).muted)
                .frame(maxWidth: .infinity).padding(.vertical, 28)
        } else {
            LazyVStack(spacing: 2) {
                ForEach(tracks) { track in
                    TrackRow(track: track, list: tracks)
                }
            }
        }
    }
}

// 胶囊按钮（网页版 button / button.primary）
struct PillButton: View {
    @Environment(\.colorScheme) var scheme
    var title: String
    var primary: Bool = false
    var action: () -> Void

    var body: some View {
        let pal = TXPalette.resolve(scheme)
        Button(action: action) {
            Text(title)
                .font(.subheadline.weight(primary ? .bold : .regular))
                .padding(.horizontal, 18).padding(.vertical, 10)
                .background(primary ? Color.rose : pal.surface)
                .foregroundColor(primary ? .white : pal.text)
                .overlay(Capsule().stroke(primary ? Color.rose : pal.border, lineWidth: 1))
                .clipShape(Capsule())
        }
    }
}

// MARK: - 首页（网页版 hero：黑胶+节日大标题+正在播放+快速搜索；
// 原生补：问候、冬至/圣诞双倒计时、圣诞歌单卡、每日推荐）

struct HomeView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var onSearch: (String) -> Void
    @State private var quickKeyword = ""
    @State private var daily: [Track] = []
    @State private var dailyError: String?
    @State private var christmas: [Track] = []
    @State private var christmasError: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    hero
                    christmasCard
                    dailySection
                }
                .padding(18)
            }
            .background(pal.bg)
            .navigationTitle("听雪")
            .task(id: auth.profile?.userId) { await loadDaily() }
            .task { await loadChristmas() }
        }
        .navigationViewStyle(.stack)
    }

    private var hero: some View {
        let fest = festivalBanner()
        return VStack(spacing: 14) {
            if app.vinylOn {
                VinylView(track: player.current, playing: player.isPlaying, size: 252)
            } else if let track = player.current {
                CoverImage(url: track.cover, size: 252, corner: 18)
                    .shadow(color: Color.rose.opacity(0.30), radius: 30)
            } else {
                CoverImage(url: "", size: 252, corner: 18)
            }
            VStack(spacing: 6) {
                Text(fest.greeting)
                    .font(.subheadline).foregroundColor(pal.muted)
                Text(fest.title)
                    .font(.system(size: 34, weight: .heavy))
                    .foregroundColor(pal.text)
                    .multilineTextAlignment(.center)
                Text(fest.text)
                    .font(.subheadline).foregroundColor(pal.muted)
                // 双节倒计时：冬至（葡萄成熟时）+ 圣诞，两行都在
                VStack(spacing: 4) {
                    countdownRow(icon: "snowflake", text: fest.winterLine)
                    countdownRow(icon: "sparkles", text: fest.christmasLine)
                }
                .padding(.top, 6)
            }
            VStack(spacing: 2) {
                Text(player.current?.title ?? "还没开始播放")
                    .font(.title3.weight(.bold)).foregroundColor(pal.text).lineLimit(1)
                Text(player.current.map { "\($0.artist)\($0.album.isEmpty ? "" : " · \($0.album)")" } ?? "")
                    .font(.subheadline).foregroundColor(pal.muted).lineLimit(1)
            }
            .padding(.top, 4)
            HStack(spacing: 10) {
                TextField("搜歌：试试 Nightwish / 周志华", text: $quickKeyword)
                    .submitLabel(.search)
                    .onSubmit { submitQuick() }
                    .padding(.horizontal, 16).padding(.vertical, 12)
                    .background(pal.surface)
                    .foregroundColor(pal.text)
                    .overlay(Capsule().stroke(pal.border, lineWidth: 1))
                    .clipShape(Capsule())
                PillButton(title: "搜索", primary: true) { submitQuick() }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
    }

    private func countdownRow(icon: String, text: String) -> some View {
        HStack(spacing: 8) {
            Image(systemName: icon).foregroundColor(.rose).font(.footnote)
            Text(text).font(.subheadline.weight(.semibold)).foregroundColor(pal.text)
        }
        .padding(.horizontal, 14).padding(.vertical, 7)
        .background(pal.surface)
        .overlay(Capsule().stroke(pal.border, lineWidth: 1))
        .clipShape(Capsule())
    }

    private func submitQuick() {
        let kw = quickKeyword.trimmingCharacters(in: .whitespaces)
        onSearch(kw.isEmpty ? "Nightwish" : kw)
    }

    // 圣诞歌单卡：网易云公开搜索「圣诞快乐」前 5 首，点行直接播
    private var christmasCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                CoverImage(url: christmas.first?.cover ?? "", size: 64, corner: 12)
                VStack(alignment: .leading, spacing: 3) {
                    Text("圣诞歌单").font(.title3.weight(.bold)).foregroundColor(.white)
                    Text("雪落有声 · 网易云公开可播")
                        .font(.caption).foregroundColor(.white.opacity(0.85))
                }
                Spacer()
                Image(systemName: "snowflake").foregroundColor(.white.opacity(0.9))
            }
            if let err = christmasError {
                Text("圣诞歌单加载失败：\(err)")
                    .font(.caption).foregroundColor(.white.opacity(0.9))
                Button("重试") { Task { await loadChristmas() } }
                    .font(.caption.weight(.bold)).foregroundColor(.white)
                    .padding(.horizontal, 14).padding(.vertical, 6)
                    .overlay(Capsule().stroke(Color.white.opacity(0.7), lineWidth: 1))
            } else if christmas.isEmpty {
                ProgressView().tint(.white)
            } else {
                ForEach(christmas) { track in
                    ChristmasRow(track: track, list: christmas)
                }
            }
        }
        .padding(16)
        .background(LinearGradient(colors: [Color(hex: 0x241A26), Color(hex: 0x5A1024)],
                                   startPoint: .topLeading, endPoint: .bottomTrailing))
        .cornerRadius(18)
        .shadow(color: Color.rose.opacity(0.25), radius: 18, y: 6)
    }

    private var dailySection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("每日推荐").font(.title3.weight(.bold)).foregroundColor(pal.text)
            if !auth.isLoggedIn {
                Text("扫码登录网易云后，这里会出现你的每日推荐和歌单（「歌单」页）。")
                    .font(.subheadline).foregroundColor(pal.muted)
            } else if let err = dailyError {
                Text("每日推荐加载失败：\(err)").font(.subheadline).foregroundColor(pal.muted)
            } else if daily.isEmpty {
                ProgressView()
            } else {
                TrackList(tracks: daily)
            }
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
            christmas = Array(tracks.prefix(5))
            christmasError = christmas.isEmpty ? "暂时没搜到" : nil
        } catch {
            christmasError = error.localizedDescription
        }
    }
}

// 圣诞卡内歌曲行（深底白字版 TrackRow）
struct ChristmasRow: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    var track: Track
    var list: [Track]

    var body: some View {
        HStack(spacing: 12) {
            CoverImage(url: track.cover, size: 44, corner: 8)
            VStack(alignment: .leading, spacing: 2) {
                Text(track.title).font(.subheadline.weight(.semibold))
                    .foregroundColor(player.current?.id == track.id ? .rose : .white)
                    .lineLimit(1)
                Text(track.artist).font(.caption)
                    .foregroundColor(.white.opacity(0.75)).lineLimit(1)
            }
            Spacer()
            Image(systemName: "play.circle.fill").foregroundColor(.white.opacity(0.9))
        }
        .padding(.vertical, 4)
        .opacity(track.playable ? 1 : 0.45)
        .contentShape(Rectangle())
        .onTapGesture {
            if track.playable {
                player.play(track: track, in: list)
            } else {
                app.toast(track.reason.isEmpty ? "不可播" : track.reason)
            }
        }
    }
}

// MARK: - 搜索（多源并行，逐源状态；网页版 searchbar + chips）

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
        NavigationView {
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    TextField("歌曲 / 歌手，多源一起搜", text: $keyword)
                        .submitLabel(.search)
                        .onSubmit { Task { await search() } }
                        .padding(.horizontal, 16).padding(.vertical, 12)
                        .background(pal.surface)
                        .foregroundColor(pal.text)
                        .overlay(Capsule().stroke(pal.border, lineWidth: 1))
                        .clipShape(Capsule())
                    PillButton(title: "搜索", primary: true) { Task { await search() } }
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
                        .font(.caption).foregroundColor(pal.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16).padding(.top, 10)
                }
                ScrollView {
                    TrackList(tracks: visibleTracks,
                              emptyText: searched ? "没有结果，换个关键词试试" : "输入关键词，五个源一起搜")
                        .padding(.horizontal, 12).padding(.top, 8)
                }
            }
            .background(pal.bg)
            .navigationTitle("搜索")
            .onAppear { consumeSeed() }
            .onChange(of: seed) { _ in consumeSeed() }
        }
        .navigationViewStyle(.stack)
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
                .font(.subheadline.weight(filter == id ? .bold : .regular))
                .padding(.horizontal, 16).padding(.vertical, 8)
                .background(filter == id ? Color.rose : pal.surface)
                .foregroundColor(filter == id ? .white : pal.text)
                .overlay(Capsule().stroke(filter == id ? Color.rose : pal.border, lineWidth: 1))
                .clipShape(Capsule())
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

// MARK: - 歌单（网页版 playlist-grid 卡片：surface+边框+圆角14+封面满幅）

struct LibraryView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var playlists: [PlaylistInfo] = []
    @State private var selected: PlaylistInfo?
    @State private var tracks: [Track] = []
    @State private var loadingTracks = false
    @State private var errorText: String?
    @State private var showLogin = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if !auth.isLoggedIn {
                        VStack(spacing: 12) {
                            Image(systemName: "music.note.list")
                                .font(.largeTitle).foregroundColor(pal.muted)
                            Text("还没登录网易云").font(.headline).foregroundColor(pal.text)
                            Text("扫码登录后同步你的歌单、红心和每日推荐。")
                                .font(.subheadline).foregroundColor(pal.muted)
                            PillButton(title: "扫码登录", primary: true) { showLogin = true }
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 40)
                    } else {
                        if let err = errorText {
                            Text(err).font(.subheadline).foregroundColor(pal.muted)
                        }
                        if playlists.isEmpty, errorText == nil {
                            ProgressView().frame(maxWidth: .infinity).padding(.vertical, 30)
                        }
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())],
                                  spacing: 14) {
                            ForEach(playlists) { p in
                                Button { Task { await open(p) } } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        CoverImage(url: p.cover, size: 150, corner: 10)
                                            .frame(maxWidth: .infinity)
                                        Text((p.isLiked ? "♥ " : "") + p.name)
                                            .font(.subheadline)
                                            .foregroundColor(pal.text).lineLimit(1)
                                        Text("\(p.trackCount) 首")
                                            .font(.caption).foregroundColor(pal.muted)
                                    }
                                    .padding(10)
                                    .background(pal.surface)
                                    .overlay(RoundedRectangle(cornerRadius: 14)
                                                .stroke(selected?.id == p.id ? Color.rose : pal.border,
                                                        lineWidth: 1))
                                    .cornerRadius(14)
                                }
                            }
                        }
                        if let selected = selected {
                            Divider()
                            HStack {
                                Text(selected.name).font(.title3.weight(.bold))
                                    .foregroundColor(pal.text).lineLimit(1)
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
            .background(pal.bg)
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
    @Environment(\.colorScheme) var scheme
    @State private var showImporter = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("已下载 \(downloads.items.count) 首")
                                .font(.headline).foregroundColor(pal.text)
                            Text("共 \(sizeText(downloads.totalSize)) · 没网也能播，歌词也在")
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
                            .padding(.vertical, 12)
                    } else {
                        LazyVStack(spacing: 2) {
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
                                }
                            }
                        }
                    }

                    Divider()
                    HStack {
                        Text("本地文件").font(.title3.weight(.bold)).foregroundColor(pal.text)
                        Spacer()
                        Button("刷新") { downloads.scanLocalFiles() }
                            .font(.subheadline).foregroundColor(.rose)
                    }
                    Text("导入的音频，或从「文件」App 放进听雪文件夹的音频，都会出现在这里。")
                        .font(.caption).foregroundColor(pal.muted)
                    if downloads.localTracks.isEmpty {
                        Text("暂无本地文件").font(.subheadline).foregroundColor(pal.muted)
                            .padding(.vertical, 8)
                    } else {
                        LazyVStack(spacing: 2) {
                            ForEach(downloads.localTracks) { track in
                                HStack(spacing: 4) {
                                    TrackRow(track: track, list: downloads.localTracks)
                                    Button {
                                        downloads.deleteLocal(track)
                                        app.toast("已删除本地文件")
                                    } label: {
                                        Image(systemName: "trash").foregroundColor(pal.muted)
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(pal.bg)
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

// MARK: - 我的（登录 / 主题 / 飘雪黑胶开关 / 网络自检 / 来源说明）

struct MineView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var showLogin = false
    @State private var confirmLogout = false
    @State private var selfTest: [(String, Bool, String)] = []
    @State private var testing = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    section("网易云账号") {
                        if let profile = auth.profile {
                            HStack(spacing: 12) {
                                CoverImage(url: profile.avatarUrl, size: 48, corner: 24)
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
                        Picker("主题", selection: $app.theme) {
                            ForEach(AppTheme.allCases, id: \.self) { t in
                                Text(t.label).tag(t)
                            }
                        }
                        .pickerStyle(.segmented)
                        Toggle("飘雪", isOn: $app.snowOn).foregroundColor(pal.text)
                        Toggle("黑胶唱片", isOn: $app.vinylOn).foregroundColor(pal.text)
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
                                Text("原生版 1.0").foregroundColor(pal.muted)
                            }
                            Text("雪落的时候，歌声最清楚。")
                                .font(.caption).foregroundColor(pal.muted)
                        }
                    }
                }
                .padding(16)
            }
            .background(pal.bg)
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

    private func section<Content: View>(_ title: String,
                                        @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.headline).foregroundColor(pal.text)
            content()
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .background(pal.surface)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(pal.border, lineWidth: 1))
                .cornerRadius(14)
        }
    }

    private func sourceRow(_ name: String, _ desc: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(name).font(.body).foregroundColor(pal.text)
            Text(desc).font(.caption).foregroundColor(pal.muted)
        }
    }

    @MainActor private func runSelfTest() async {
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
