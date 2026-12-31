import SwiftUI
import UniformTypeIdentifiers
import UIKit
import AVKit

// 页面结构与数值对齐空间源码 App.tsx（移动端布局）：
// 内容 px20、页顶 TX.pageTopPadding（安全区外 20，照空间 pt-4+页头 pt-1）、
// 区块 gap36、t-page 28/750、t-section 19/700、
// 歌曲行 h60 封面 44/8、卡片 glass-card 圆角 24；1.0.9 起卡片/搜索框/
// 按钮/chip 无描边，靠 surface 与页底色差 + shadow-card 柔影分层（照空间版观感）。

// MARK: - 通用组件

struct GlassCard<Content: View>: View {
    @Environment(\.colorScheme) var scheme
    var corner: CGFloat = TX.radiusLarge
    @ViewBuilder var content: Content
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        content
            .background(pal.surface)
            .clipShape(RoundedRectangle(cornerRadius: corner))
            .shadow(color: pal.cardShadow, radius: 3, y: 1)
    }
}

struct PageHeader: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var title: String
    var subtitle: String = ""
    var showBack: Bool = false
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(alignment: .leading, spacing: 0) {
            if showBack {
                Button { app.go(nil) } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
                .offset(x: -8)
                .padding(.bottom, 4)
                .accessibilityLabel("返回")
            }
            Text(title).font(TXFont.page).foregroundColor(pal.text)
                .lineLimit(1).minimumScaleFactor(0.7)
            if !subtitle.isEmpty {
                Text(subtitle).font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                    .lineSpacing(3).lineLimit(2)
                    .padding(.top, 8)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct SectionHead: View {
    @Environment(\.colorScheme) var scheme
    var title: String
    var note: String = ""
    var actionLabel: String = ""
    var onAction: (() -> Void)? = nil
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text(title).font(TXFont.section).foregroundColor(pal.text)
                .lineLimit(1).minimumScaleFactor(0.8)
            if !note.isEmpty {
                Text(note).font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                    .lineLimit(1).fixedSize(horizontal: true, vertical: false)
            }
            Spacer(minLength: 8)
            if !actionLabel.isEmpty, let onAction = onAction {
                Button(action: onAction) {
                    HStack(spacing: 2) {
                        Text(actionLabel)
                        Image(systemName: "chevron.right")
                            .font(.system(size: 12, weight: .semibold))
                    }
                    .font(TXFont.font(size: 14, weight: .medium))
                    .foregroundColor(pal.accent)
                    .lineLimit(1).fixedSize(horizontal: true, vertical: false)
                }
                .buttonStyle(TXPressStyle())
            }
        }
        .padding(.bottom, 8)
    }
}

struct TXEmptyView: View {
    @Environment(\.colorScheme) var scheme
    var text: String
    var actionTitle: String = ""
    var onAction: (() -> Void)? = nil
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(spacing: 12) {
            ZStack {
                Circle().fill(pal.fill).frame(width: 56, height: 56)
                Image(systemName: "music.note")
                    .font(.system(size: 26)).foregroundColor(pal.faint)
            }
            Text(text).font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                .multilineTextAlignment(.center)
            if !actionTitle.isEmpty, let onAction = onAction {
                PillButton(title: actionTitle, primary: true, action: onAction)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 56)
    }
}

struct ErrorRetryView: View {
    @Environment(\.colorScheme) var scheme
    var message: String
    var onRetry: () -> Void
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(spacing: 12) {
            Text(message).font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                .multilineTextAlignment(.center)
            Button(action: onRetry) {
                HStack(spacing: 6) {
                    Image(systemName: "arrow.clockwise").font(.system(size: 16, weight: .semibold))
                    Text("重试")
                }
                .font(TXFont.font(size: 15, weight: .semibold))
                .foregroundColor(.white)
                .frame(height: 44).padding(.horizontal, 20)
                .background(pal.accent).clipShape(Capsule())
                .shadow(color: pal.accent.opacity(0.32), radius: 9, y: 3)
            }
            .buttonStyle(TXPressStyle())
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 56)
    }
}

struct SkeletonRows: View {
    @Environment(\.colorScheme) var scheme
    var n: Int = 6
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(spacing: 0) {
            ForEach(0..<n, id: \.self) { i in
                HStack(spacing: 12) {
                    RoundedRectangle(cornerRadius: TX.radiusCover).fill(pal.fill)
                        .frame(width: 44, height: 44)
                    VStack(alignment: .leading, spacing: 8) {
                        RoundedRectangle(cornerRadius: TX.radiusBadge).fill(pal.fill)
                            .frame(width: CGFloat(150 - (i % 3) * 30), height: 14)
                        RoundedRectangle(cornerRadius: TX.radiusBadge).fill(pal.fill)
                            .frame(width: CGFloat(90 - (i % 2) * 20), height: 12)
                    }
                    Spacer()
                }
                .frame(height: 60)
            }
        }
        .accessibilityLabel("加载中")
    }
}

struct PillButton: View {
    @Environment(\.colorScheme) var scheme
    var title: String
    var icon: String? = nil
    var primary: Bool = false
    var disabled: Bool = false
    var action: () -> Void
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        Button(action: action) {
            HStack(spacing: 8) {
                if let icon = icon {
                    Image(systemName: icon).font(.system(size: 16, weight: .semibold))
                }
                Text(title).lineLimit(1)
            }
            .font(TXFont.font(size: 15, weight: .semibold))
            .foregroundColor(primary ? .white : pal.text)
            .frame(height: 44).padding(.horizontal, 20)
            .background(primary ? pal.accent : pal.fill)
            .clipShape(Capsule())
            .shadow(color: primary ? pal.accent.opacity(0.32) : .clear, radius: 9, y: 3)
        }
        .buttonStyle(TXPressStyle())
        .disabled(disabled)
        .opacity(disabled ? 0.35 : 1)
    }
}

/// 开关照空间版 App.tsx role=switch：轨道 52×32、滑块 24、左右内距 4
/// （left 4/24），开=accent、关=fill，滑块白+柔影。不用系统 Toggle，
/// 免得尺寸/艳度跟空间版对不上。
struct TXSwitch: View {
    @Environment(\.colorScheme) var scheme
    @Binding var isOn: Bool
    var label: String = ""
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        Button {
            withAnimation(.easeInOut(duration: 0.18)) { isOn.toggle() }
        } label: {
            ZStack {
                Capsule().fill(isOn ? pal.accent : pal.fill)
                Circle().fill(Color.white)
                    .frame(width: 24, height: 24)
                    .shadow(color: Color.black.opacity(0.18), radius: 2, y: 1)
                    .offset(x: isOn ? 10 : -10)
            }
            .frame(width: 52, height: 32)
            .contentShape(Capsule())
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel(label)
        .accessibilityValue(isOn ? "开" : "关")
        .accessibilityAddTraits(.isButton)
    }
}

struct PlayButtons: View {
    var onPlayAll: () -> Void
    var onShuffle: () -> Void
    var disabled: Bool = false
    var playLabel: String = "播放全部"
    var body: some View {
        HStack(spacing: 10) {
            PillButton(title: playLabel, icon: "play.fill", primary: true,
                       disabled: disabled, action: onPlayAll)
            PillButton(title: "随机播放", icon: "shuffle",
                       disabled: disabled, action: onShuffle)
        }
    }
}

// 歌曲行（h60、封面 44/8、来源/VIP/不可播徽章、红心与菜单 h44 w40）
struct TrackRow: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    var track: Track
    var list: [Track]
    var index: Int = -1
    var onTap: (() -> Void)? = nil
    var playlistId: Int64? = nil
    var playlistMine: Bool = false
    var onRemoved: (() -> Void)? = nil
    /// 固定右列的附加信息（如听歌排行的「9004 次」）：与标题同行排版，
    /// 标题自动省略，绝不绝对定位盖住歌名/歌手（照空间版 TrackRow meta）。
    var meta: String = ""

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var isCurrent: Bool { player.current?.id == track.id }
    private var hearted: Bool { app.hearted(track) }
    private var reason: String {
        auth.isLoggedIn && track.reason.contains("登录后")
            ? "当前账号不可播（无版权或需要更高会员等级）" : track.reason
    }

    var body: some View {
        HStack(spacing: 12) {
            Button {
                if let onTap = onTap {
                    onTap()
                } else {
                    player.play(track: track, in: list)
                }
            } label: {
                HStack(spacing: 12) {
                    CoverImage(url: track.cover, size: 44, corner: TX.radiusCover)
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 8) {
                            Text(track.title)
                                .font(isCurrent
                                      ? TXFont.font(size: 15, weight: .semibold) : TXFont.song)
                                .foregroundColor(isCurrent ? pal.accent
                                                 : (track.playable && !track.isGreyed) ? pal.text : pal.dim)
                                .lineLimit(1)
                            if track.isExternal {
                                badge(track.sourceName, accent: false)
                            }
                            if track.fee == 1 && track.playable && !track.isExternal {
                                badge("VIP", accent: true)
                            }
                            if track.isPreview {
                                badge("试听", accent: true)
                            }
                            if (!track.playable || track.isGreyed) && !downloads.isDownloaded(track) {
                                badge("不可播", accent: false)
                            }
                            if downloads.isDownloaded(track) {
                                Image(systemName: "arrow.down.circle.fill")
                                    .font(.system(size: 12)).foregroundColor(pal.accent)
                            }
                        }
                        Text((track.album.isEmpty ? track.artist
                             : "\(track.artist) · \(track.album)")
                             + (track.isGreyed && !reason.isEmpty ? " · \(reason)" : ""))
                            .font(TXFont.sub).foregroundColor(pal.dim).lineLimit(1)
                    }
                    Spacer(minLength: 0)
                    if isCurrent && player.isPlaying {
                        EqBars()
                    }
                    if !meta.isEmpty {
                        Text(meta)
                            .font(TXFont.font(size: 13, weight: .medium))
                            .monospacedDigit()
                            .foregroundColor(pal.accent)
                            .lineLimit(1)
                            .frame(width: 62, alignment: .trailing)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressRowStyle())

            HStack(spacing: 0) {
                Button { app.heartToggle(track) } label: {
                    Image(systemName: hearted ? "heart.fill" : "heart")
                        .font(.system(size: 20))
                        .foregroundColor(hearted ? pal.accent : pal.faint)
                        .frame(width: 40, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel(hearted ? "取消红心 \(track.title)" : "红心 \(track.title)")
                Button {
                    app.openMenu(track, playlistId: playlistId,
                                 playlistMine: playlistMine, onRemoved: onRemoved)
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 40, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("\(track.title) 的更多操作")
            }
            .offset(x: 8)
        }
        .padding(.horizontal, 4)
        .frame(height: 60)
        .background(isCurrent ? pal.accentSoft : Color.clear)
        .clipShape(RoundedRectangle(cornerRadius: isCurrent ? TX.radiusCover : 0))
        .overlay(alignment: .bottom) {
            Rectangle().fill(pal.hairline).frame(height: 1)
                .opacity(isCurrent ? 0 : 1)
        }
        .accessibilityLabel("播放 \(track.title)\(track.playable ? "" : "（\(reason)）")")
    }

    private func badge(_ text: String, accent: Bool) -> some View {
        Text(text)
            .font(TXFont.font(size: 10, weight: accent ? .semibold : .medium))
            .foregroundColor(accent ? pal.accent : pal.dim)
            .lineLimit(1).fixedSize(horizontal: true, vertical: false)
            .padding(.horizontal, accent ? 4 : 6)
            .frame(height: 16)
            .background(accent ? Color.clear : pal.fill)
            .overlay(RoundedRectangle(cornerRadius: TX.radiusBadge)
                .stroke(accent ? pal.accent.opacity(0.5) : Color.clear, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusBadge))
    }
}

struct TrackList: View {
    var tracks: [Track]
    var playlistId: Int64? = nil
    var playlistMine: Bool = false
    var onRemoved: (() -> Void)? = nil
    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(Array(tracks.enumerated()), id: \.offset) { i, track in
                TrackRow(track: track, list: tracks, index: i,
                         playlistId: playlistId, playlistMine: playlistMine,
                         onRemoved: onRemoved)
            }
        }
    }
}

// 歌单网格（3 列、gap-x16 gap-y24、封面圆角 12、名 14/2 行、副 12）
struct PlaylistGrid: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var playlists: [PlaylistInfo]
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 16, alignment: .top),
                            GridItem(.flexible(), spacing: 16, alignment: .top),
                            GridItem(.flexible(), spacing: 16, alignment: .top)],
                  spacing: 24) {
            ForEach(playlists) { p in
                Button { app.go(.playlist(p)) } label: {
                    VStack(alignment: .leading, spacing: 0) {
                        CoverSquare(url: p.cover, corner: TX.radiusCover)
                            .shadow(color: Color.black.opacity(scheme == .dark ? 0.5 : 0.22),
                                    radius: 14, y: 6)
                        Text(p.name)
                            .font(TXFont.font(size: 14, weight: .medium))
                            .foregroundColor(pal.text)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                            .frame(maxWidth: .infinity, minHeight: 36,
                                   alignment: .topLeading)
                            .padding(.top, 8)
                        Text("\(p.trackCount) 首\(p.playCount > 0 ? " · \(fmtCount(p.playCount))播放" : (!p.creator.isEmpty && !p.mine ? " · \(p.creator)" : ""))")
                            .font(TXFont.font(size: 12)).foregroundColor(pal.dim)
                            .lineLimit(1)
                            .padding(.top, 2)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("打开歌单 \(p.name)，\(p.trackCount) 首")
            }
        }
    }
}

struct AlbumGrid: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var albums: [AlbumInfo]
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 16, alignment: .top),
                            GridItem(.flexible(), spacing: 16, alignment: .top),
                            GridItem(.flexible(), spacing: 16, alignment: .top)],
                  spacing: 24) {
            ForEach(albums) { a in
                Button { app.go(.album(id: a.id, name: a.name)) } label: {
                    VStack(alignment: .leading, spacing: 0) {
                        CoverSquare(url: a.cover, corner: TX.radiusCover)
                            .shadow(color: Color.black.opacity(scheme == .dark ? 0.5 : 0.22),
                                    radius: 14, y: 6)
                        Text(a.name)
                            .font(TXFont.font(size: 14, weight: .medium))
                            .foregroundColor(pal.text).lineLimit(2)
                            .multilineTextAlignment(.leading)
                            .frame(maxWidth: .infinity, minHeight: 36,
                                   alignment: .topLeading)
                            .padding(.top, 8)
                        Text("\(a.trackCount) 首")
                            .font(TXFont.font(size: 12)).foregroundColor(pal.dim)
                            .padding(.top, 2)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("打开专辑 \(a.name)")
            }
        }
    }
}

struct LoginPrompt: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var text: String
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(spacing: 12) {
            ZStack {
                Circle().fill(pal.fill).frame(width: 56, height: 56)
                Image(systemName: "music.note")
                    .font(.system(size: 26)).foregroundColor(pal.faint)
            }
            Text(text).font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                .multilineTextAlignment(.center)
            PillButton(title: "去扫码登录", primary: true) { app.openSettings() }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 56)
    }
}

// 大圆角搜索框（h48、glass-card、圆角全、px16、字 15/16）
struct BigSearchField: View {
    @Environment(\.colorScheme) var scheme
    @Binding var text: String
    var placeholder: String = "歌名、歌手、歌单、专辑…"
    var onSubmit: () -> Void = {}
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 18, weight: .medium))
                .foregroundColor(pal.dim)
            TextField(placeholder, text: $text)
                .font(TXFont.font(size: 16))
                .submitLabel(.search)
                .onSubmit { onSubmit() }
                .foregroundColor(pal.text)
            if !text.isEmpty {
                Button { text = "" } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(pal.dim)
                        .frame(width: 28, height: 28)
                        .background(pal.fill).clipShape(Circle())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("清空搜索")
            }
        }
        .padding(.horizontal, 16)
        .frame(height: 48)
        .background(pal.surface)
        .clipShape(Capsule())
        .shadow(color: pal.cardShadow, radius: 3, y: 1)
    }
}

// MARK: - 首页（照 HomeView：头部/搜索/圣诞卡/快捷四卡/今日推荐 hero/
// 登录卡/我喜欢+我的歌单/我的歌单网格/推荐歌单/最近听过/我的收藏/添加歌曲）

struct HomeView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var daily: [Track] = []
    @State private var dailyError: String?
    @State private var dailyLoading = false
    @State private var discover: [PlaylistInfo] = []
    @State private var myPlaylists: [PlaylistInfo] = []
    @State private var playlistTotal = 0
    @State private var heroShift = 0
    @State private var link = ""
    @State private var linkBusy = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    // hero 门面曲：按日期轮换，《maybe》永不做门面（列表本身保留）
    private var heroCandidates: [Track] {
        daily.filter {
            !($0.title.trimmingCharacters(in: .whitespaces).lowercased() == "maybe"
              && ($0.artist.lowercased().contains("mixed matches")
                  || $0.artist.lowercased().contains("lukrative")))
        }
    }
    private var featured: Track? {
        let candidates = heroCandidates
        guard !candidates.isEmpty else { return nil }
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
        let daySeed = Int(cal.startOfDay(for: Date()).timeIntervalSince1970 / 86400)
        return candidates[(daySeed + heroShift) % candidates.count]
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                header
                if festivalBanner().showChristmasCard {
                    christmasCard
                }
                shortcuts
                originalRow
                if auth.isLoggedIn {
                    dailySection
                    myMusicCards
                    if myPlaylists.count > 1 {
                        VStack(alignment: .leading, spacing: 0) {
                            SectionHead(title: "我的歌单", actionLabel: "查看全部") {
                                app.openTab(.library)
                            }
                            PlaylistGrid(playlists: Array(myPlaylists.dropFirst().prefix(6)))
                        }
                    }
                } else {
                    loginCard
                }
                if !discover.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        SectionHead(title: "推荐歌单",
                                    note: auth.isLoggedIn ? "按你的口味" : "热门精选")
                        PlaylistGrid(playlists: Array(discover.prefix(6)))
                    }
                }
                if !app.recent.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        SectionHead(title: "最近听过", actionLabel: "最近播放") {
                            app.go(.recent)
                        }
                        TrackList(tracks: Array(app.recent.prefix(5)))  // 与安卓首页一致 5 首（1.0.22）
                    }
                }
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: app.collectionTitle, note: "\(app.collection.count) 首",
                                actionLabel: "查看全部") {
                        app.go(.collection)
                    }
                    if app.collection.isEmpty {
                        TXEmptyView(text: "收藏还是空的，搜一首喜欢的歌加进来")
                    } else {
                        TrackList(tracks: Array(app.collection.prefix(5)))
                    }
                }
                addSongSection
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await load() }
    }

    private var header: some View {
        let fest = festivalBanner()
        return VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top, spacing: 16) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 8) {
                        BrandMark(size: 21).foregroundColor(pal.dim)
                        Text(fest.todayGreeting != nil ? fest.greeting : "Hi，\(fest.greeting)")
                            .font(TXFont.page).foregroundColor(pal.text)
                            .lineLimit(1).minimumScaleFactor(0.7)
                    }
                    Text("\(fest.dateLine)\(auth.profile.map { " · \($0.nickname)" } ?? " · 扫码同步你的歌单")")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .lineLimit(1)
                        .padding(.top, 6)
                    if let line = fest.todaySub ?? fest.countdown {
                        HStack(spacing: 6) {
                            Circle().fill(pal.warm).frame(width: 6, height: 6)
                            Text(line)
                                .font(TXFont.font(size: 13, weight: .medium))
                                .foregroundColor(pal.warm).lineLimit(1)
                        }
                        .padding(.top, 4)
                    }
                }
                Spacer()
                Button { app.openTab(.profile) } label: {
                    AvatarImage(url: auth.profile?.avatarUrl ?? "", size: 40)
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel(auth.isLoggedIn
                                    ? "已登录：\(auth.profile?.nickname ?? "")，打开我的主页"
                                    : "打开我的主页")
            }
            if let cur = player.current {
                HStack(spacing: 8) {
                    if player.isPlaying { EqBars() }
                    (Text(player.isPlaying ? "正在播放 · " : "已暂停 · ")
                        .foregroundColor(pal.dim)
                     + Text(cur.title).foregroundColor(pal.accent)
                        .font(TXFont.font(size: 14, weight: .semibold))
                     + Text(" — \(cur.artist)").foregroundColor(pal.dim))
                        .font(TXFont.font(size: 14)).lineLimit(1)
                }
                .padding(.top, 6)
            }
            Button { app.openSearch() } label: {
                HStack(spacing: 10) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 18, weight: .medium))
                    Text("搜歌曲、歌单、歌手、专辑…")
                        .font(TXFont.font(size: 15))
                    Spacer()
                }
                .foregroundColor(pal.dim)
                .padding(.horizontal, 16)
                .frame(height: 48)
                .background(pal.surface)
                .clipShape(Capsule())
                .shadow(color: pal.cardShadow, radius: 3, y: 1)
            }
            .buttonStyle(TXPressStyle())
            .padding(.top, 16)
            .accessibilityLabel("搜索歌曲、歌单、歌手、专辑")
        }
    }

    private var christmasCard: some View {
        let fest = festivalBanner()
        return Button { app.go(.christmas) } label: {
            HStack(spacing: 16) {
                ZStack {
                    RoundedRectangle(cornerRadius: TX.radiusCard)
                        .fill(Color.white.opacity(0.12))
                        .frame(width: 44, height: 44)
                    Image(systemName: "gift.fill")
                        .font(.system(size: 24))
                        .foregroundColor(Color(hex: 0xFFD9A0))
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(fest.daysToChristmas > 0
                         ? "圣诞歌单 · 还有 \(fest.daysToChristmas) 天"
                         : "圣诞歌单 · 圣诞快乐")
                        .font(TXFont.font(size: 17, weight: .bold))
                        .foregroundColor(.white).lineLimit(1)
                        .minimumScaleFactor(0.8)
                    Text("汤圆 · 苹果 · 圣诞的歌")
                        .font(TXFont.font(size: 13))
                        .foregroundColor(Color.white.opacity(0.75)).lineLimit(1)
                }
                Spacer()
                HStack(spacing: 4) {
                    Image(systemName: "play.fill").font(.system(size: 13))
                    Text("去听").font(TXFont.font(size: 14, weight: .semibold))
                }
                .foregroundColor(.white)
                .lineLimit(1).fixedSize(horizontal: true, vertical: false)
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background(Color.white.opacity(0.14))
                .clipShape(Capsule())
            }
            .padding(20)
            .background(LinearGradient(
                colors: [Color(hex: 0x173D2A), Color(hex: 0x1D5240), Color(hex: 0x5C2320)],
                startPoint: .leading, endPoint: .trailing))
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
            .shadow(color: pal.cardShadow, radius: 3, y: 1)
        }
        .buttonStyle(TXPressStyle())
    }

    private var shortcuts: some View {
        HStack(spacing: 10) {
            shortcut(icon: "calendar", label: "每日推荐") { app.go(.recommend) }
            shortcut(icon: "dot.radiowaves.left.and.right", label: "私人 FM") {
                app.startFm()
            }
            shortcut(icon: "heart", label: "心动模式") { app.startIntelligence() }
            shortcut(icon: "chart.bar", label: "听歌排行") { app.go(.record) }
        }
    }

    private func shortcut(icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                ZStack {
                    Circle().fill(pal.accentSoft).frame(width: 40, height: 40)
                    Image(systemName: icon)
                        .font(.system(size: 19, weight: .medium))
                        .foregroundColor(pal.accent)
                }
                Text(label)
                    .font(TXFont.font(size: 13, weight: .semibold))
                    .foregroundColor(pal.text)
                    .lineLimit(1).minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 6).padding(.vertical, 14)
            .background(pal.surface)
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
            .shadow(color: pal.cardShadow, radius: 3, y: 1)
        }
        .buttonStyle(TXPressStyle())
    }

    // 原创三件套入口（雪夜电台/心情选歌/听歌足迹，与安卓同口径）
    private var originalRow: some View {
        HStack(spacing: 10) {
            originalCard(icon: "moon.stars", title: "雪夜电台",
                         sub: "夜里慢慢听") { app.go(.radio) }
            originalCard(icon: "heart.circle", title: "心情选歌",
                         sub: "按心情挑歌") { app.go(.mood) }
            originalCard(icon: "clock.arrow.circlepath", title: "听歌足迹",
                         sub: "\(app.playLog.count) 次记录") { app.go(.footprint) }
        }
    }

    private func originalCard(icon: String, title: String, sub: String,
                              action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 7) {
                ZStack {
                    Circle().fill(pal.accentSoft).frame(width: 42, height: 42)
                    Image(systemName: icon)
                        .font(.system(size: 19, weight: .medium))
                        .foregroundColor(pal.accent)
                }
                Text(title).font(TXFont.font(size: 15, weight: .bold))
                    .foregroundColor(pal.text).lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(sub).font(TXFont.font(size: 11)).foregroundColor(pal.dim)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 6).padding(.vertical, 14)
            .background(pal.surface)
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
            .shadow(color: pal.cardShadow, radius: 3, y: 1)
            .contentShape(Rectangle())
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel("\(title)，\(sub)")
    }

    private var dailySection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "今日推荐", note: "每天更新", actionLabel: "查看全部") {
                app.go(.recommend)
            }
            if dailyLoading && daily.isEmpty {
                SkeletonRows(n: 4)
            } else if let err = dailyError, daily.isEmpty {
                ErrorRetryView(message: err) { Task { await loadDaily() } }
            } else if daily.isEmpty {
                TXEmptyView(text: "今天还没有推荐，稍后再来")
            } else {
                if let featured = featured {
                    heroCard(featured)
                        .padding(.bottom, 8)
                }
                TrackList(tracks: Array(daily.prefix(8)))
            }
        }
    }

    private func heroCard(_ featured: Track) -> some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 16) {
                    Button {
                        let idx = daily.firstIndex(where: { $0.id == featured.id }) ?? 0
                        player.playQueue(daily, start: idx)
                    } label: {
                        ZStack(alignment: .bottomTrailing) {
                            CoverImage(url: featured.cover, size: 104, corner: TX.radiusCard)
                                .shadow(color: Color.black.opacity(scheme == .dark ? 0.5 : 0.22),
                                        radius: 14, y: 6)
                            ZStack {
                                Circle().fill(pal.accent).frame(width: 36, height: 36)
                                Image(systemName: "play.fill")
                                    .font(.system(size: 15)).foregroundColor(.white)
                                    .offset(x: 1)
                            }
                            .shadow(color: .black.opacity(0.3), radius: 8, y: 3)
                            .offset(x: -8, y: -8)
                        }
                    }
                    .buttonStyle(TXPressStyle())
                    .accessibilityLabel("播放今日推荐 \(featured.title)")
                    VStack(alignment: .leading, spacing: 0) {
                        Text("今日推荐 · 共 \(daily.count) 首")
                            .font(TXFont.font(size: 12, weight: .semibold))
                            .foregroundColor(pal.accent).lineLimit(1)
                        Text(featured.title)
                            .font(TXFont.font(size: 21, weight: .bold))
                            .foregroundColor(pal.text).lineLimit(2)
                            .padding(.top, 6)
                        Text(featured.artist)
                            .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                            .lineLimit(1).padding(.top, 2)
                    }
                    Spacer(minLength: 0)
                }
                // 三键等宽整行（空间版 flex-wrap；塞进文字列会挤压截断）
                HStack(spacing: 8) {
                    heroButton(title: "播放全部", icon: "play.fill", primary: true) {
                        player.playQueue(daily, start: 0)
                    }
                    heroButton(title: "随机播放", icon: "shuffle") {
                        player.playQueue(daily, start: 0, shuffle: true)
                    }
                    heroButton(title: "换一首", icon: "repeat") {
                        heroShift += 1
                    }
                }
            }
            .padding(16)
        }
    }

    private func heroButton(title: String, icon: String, primary: Bool = false,
                            action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 14, weight: .semibold))
                Text(title).lineLimit(1)
            }
            .font(TXFont.font(size: 14, weight: .semibold))
            .foregroundColor(primary ? .white : pal.dim)
            .frame(maxWidth: .infinity)
            .frame(height: 44)
            .background(primary ? pal.accent : pal.fill)
            .clipShape(Capsule())
            .shadow(color: primary ? pal.accent.opacity(0.32) : .clear,
                    radius: 9, y: 3)
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel(title == "换一首" ? "换一首门面曲" : title)
    }

    private var loginCard: some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 0) {
                Text("扫码登录，同步你的音乐").font(TXFont.section).foregroundColor(pal.text)
                Text("登录后，你的歌单、我喜欢的音乐和每日推荐都会出现在这里，VIP 歌按账号权限播放。不登录也能搜索和听免费歌。")
                    .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                    .padding(.top, 6)
                PillButton(title: "扫码登录", primary: true) { app.openSettings() }
                    .padding(.top, 16)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(20)
        }
    }

    private var myMusicCards: some View {
        let liked = myPlaylists.first
        let likedDisplay = (liked?.trackCount ?? 0) > 0
            ? (liked?.trackCount ?? 0) : auth.likedIds.count
        // 两卡同内距/同图标/同字号/定高 76：HStack 不像 CSS grid 自动等高，
        // 375pt 宽时文字列约 85pt，「我喜欢的音乐」完整不截断
        return HStack(spacing: 12) {
            Button {
                if let liked = liked { app.go(.playlist(liked)) } else { app.openTab(.library) }
            } label: {
                entryCardLabel(title: "我喜欢的音乐",
                               subtitle: "\(likedDisplay) 首红心") {
                    if let cover = liked?.cover, !cover.isEmpty {
                        CoverImage(url: cover, size: 48, corner: TX.radiusCover)
                    } else {
                        ZStack {
                            RoundedRectangle(cornerRadius: TX.radiusCover).fill(pal.accent)
                                .frame(width: 48, height: 48)
                            Image(systemName: "heart.fill")
                                .font(.system(size: 22)).foregroundColor(.white)
                        }
                    }
                }
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("打开我喜欢的音乐，共 \(likedDisplay) 首")
            Button { app.openTab(.library) } label: {
                entryCardLabel(title: "我的歌单",
                               subtitle: "\(playlistTotal) 个已同步") {
                    ZStack {
                        RoundedRectangle(cornerRadius: TX.radiusCover).fill(pal.fill)
                            .frame(width: 48, height: 48)
                        Image(systemName: "record.circle")
                            .font(.system(size: 24)).foregroundColor(pal.dim)
                    }
                }
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("打开我的歌单，共 \(playlistTotal) 个")
        }
    }

    private func entryCardLabel<Icon: View>(title: String, subtitle: String,
                                            @ViewBuilder icon: () -> Icon) -> some View {
        HStack(spacing: 8) {
            icon()
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(TXFont.font(size: 13.5, weight: .semibold))
                    .foregroundColor(pal.text).lineLimit(1)
                    .minimumScaleFactor(0.85)
                Text(subtitle)
                    .font(TXFont.font(size: 12)).foregroundColor(pal.dim)
                    .lineLimit(1).minimumScaleFactor(0.85)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 10).padding(.vertical, 14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .frame(height: 76)
        .background(pal.surface)
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
        .shadow(color: pal.cardShadow, radius: 3, y: 1)
    }

    private var addSongSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "添加歌曲")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("粘贴歌曲链接")
                            .font(TXFont.font(size: 15, weight: .medium)).foregroundColor(pal.text)
                        HStack(spacing: 8) {
                            TextField("歌曲链接或 ID", text: $link)
                                .font(TXFont.font(size: 15))
                                .padding(.horizontal, 14)
                                .frame(height: 44)
                                .background(pal.fill)
                                .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                                .onSubmit { Task { await addByLink() } }
                            PillButton(title: linkBusy ? "添加中…" : "加入队列",
                                       primary: true,
                                       disabled: linkBusy
                                           || link.trimmingCharacters(in: .whitespaces).isEmpty) {
                                Task { await addByLink() }
                            }
                        }
                    }
                    .padding(16)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                    Button { app.go(.local) } label: {
                        HStack(spacing: 12) {
                            Image(systemName: "folder")
                                .font(.system(size: 20)).foregroundColor(pal.dim)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("本地音乐")
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text("把 mp3 / flac 放进听雪文件夹就能播，文件只在本机")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 16)).foregroundColor(pal.faint)
                        }
                        .padding(16)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressRowStyle())
                }
            }
        }
    }

    @MainActor private func addByLink() async {
        let text = link.trimmingCharacters(in: .whitespaces)
        let pattern = "(?:song\\?id=|song/|id=)(\\d{4,})"
        var idText: String?
        if let re = try? NSRegularExpression(pattern: pattern),
           let m = re.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
           let r = Range(m.range(at: 1), in: text) {
            idText = String(text[r])
        } else if text.range(of: "^\\d{4,}$", options: .regularExpression) != nil {
            idText = text
        }
        guard let idText = idText, let id = Int64(idText) else {
            app.toast("没认出歌曲 ID，粘贴歌曲链接或纯数字 ID")
            return
        }
        linkBusy = true
        defer { linkBusy = false }
        do {
            let tracks = try await MusicAPI.songDetail(ids: [id])
            guard let track = tracks.first else {
                app.toast("没找到这首歌，ID 可能不对")
                return
            }
            player.appendToQueue(track)
            app.toast("《\(track.title)》已加入队列")
            link = ""
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "添加失败，稍后再试" : error.localizedDescription)
        }
    }

    @MainActor private func load() async {
        async let discoverTask: Void = loadDiscover()
        async let dailyTask: Void = loadDaily()
        async let playlistsTask: Void = loadPlaylists()
        _ = await (discoverTask, dailyTask, playlistsTask)
    }

    @MainActor private func loadDiscover() async {
        discover = (try? await MusicAPI.discoverPlaylists()) ?? []
    }

    @MainActor private func loadDaily() async {
        guard auth.isLoggedIn else { daily = []; return }
        dailyLoading = true
        defer { dailyLoading = false }
        do {
            daily = try await MusicAPI.fetchDailyRecommend()
            dailyError = nil
        } catch {
            dailyError = error.localizedDescription.isEmpty
                ? "日推拉取失败" : error.localizedDescription
        }
    }

    @MainActor private func loadPlaylists() async {
        guard auth.isLoggedIn else { myPlaylists = []; playlistTotal = 0; return }
        let all = (try? await MusicAPI.myPlaylistsAll()) ?? []
        playlistTotal = all.count
        myPlaylists = Array(all.prefix(12))
    }
}

// MARK: - 搜索（照 SearchView：建议下拉/历史/热搜/类型 tab/多源歌曲分组）

private struct SearchGroup: Identifiable {
    var id: String
    var title: String
    var source: String?
    var tracks: [Track]
}

struct SearchView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var query = ""
    @State private var kind: String = "song"
    @State private var sourceFilter: String = "all"
    @State private var searched = ""
    @State private var groups: [SearchGroup] = []
    @State private var playlists: [PlaylistInfo] = []
    @State private var artists: [ArtistInfo] = []
    @State private var albums: [AlbumInfo] = []
    @State private var total = 0
    @State private var loading = false
    @State private var errorText: String?
    @State private var suggest: [String] = []
    @State private var hot: [String] = []
    @State private var history: [String] = []
    @State private var failedSources: [String: String] = [:]
    @State private var searchTask: Task<Void, Never>?
    @State private var suggestTask: Task<Void, Never>?

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    private var shownGroups: [SearchGroup] {
        sourceFilter == "all" ? groups
            : groups.filter { $0.source == sourceFilter }
    }
    private var allShown: [Track] { shownGroups.flatMap { $0.tracks } }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                PageHeader(title: "搜索")
                BigSearchField(text: $query, onSubmit: { commitSearch(query) })
                    .padding(.top, 16)
                    .onChange(of: query) { q in scheduleSuggest(q) }
                if !suggest.isEmpty {
                    GlassCard(corner: TX.radiusCard) {
                        VStack(spacing: 0) {
                            ForEach(suggest, id: \.self) { s in
                                Button { commitSearch(s) } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: "magnifyingglass")
                                            .font(.system(size: 16))
                                            .foregroundColor(pal.dim)
                                        Text(s).font(TXFont.font(size: 15))
                                            .foregroundColor(pal.text).lineLimit(1)
                                        Spacer()
                                    }
                                    .padding(.horizontal, 16)
                                    .frame(height: 44)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(TXPressStyle())
                            }
                        }
                        .padding(.vertical, 4)
                    }
                    .padding(.top, 8)
                }

                if query.trimmingCharacters(in: .whitespaces).isEmpty {
                    idleContent.padding(.top, 28)
                } else {
                    resultsContent.padding(.top, 20)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .onAppear {
            history = UserDefaults.standard.stringArray(forKey: "xy-search-history") ?? []
            if !app.searchSeed.isEmpty {
                let seed = app.searchSeed
                app.searchSeed = ""
                query = seed
                commitSearch(seed)
            }
        }
        .task {
            if hot.isEmpty {
                hot = (try? await MusicAPI.hotSearch()) ?? []
            }
        }
    }

    private var idleContent: some View {
        VStack(alignment: .leading, spacing: 36) {
            if !history.isEmpty {
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: "搜索历史", actionLabel: "清空") {
                        history = []
                        UserDefaults.standard.removeObject(forKey: "xy-search-history")
                    }
                    FlowChips(items: history, onTap: { q in commitSearch(q) },
                              onRemove: { q in
                                  // 1.0.19：单条删除，不用整表清空
                                  history.removeAll { $0 == q }
                                  UserDefaults.standard.set(
                                      history, forKey: "xy-search-history")
                              })
                }
            }
            if !hot.isEmpty {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 6) {
                        Image(systemName: "flame.fill")
                            .font(.system(size: 18)).foregroundColor(pal.accent)
                        Text("热搜").font(TXFont.section).foregroundColor(pal.text)
                    }
                    .padding(.bottom, 8)
                    ForEach(Array(hot.enumerated()), id: \.offset) { i, word in
                        Button { commitSearch(word) } label: {
                            HStack(spacing: 16) {
                                Text("\(i + 1)")
                                    .font(TXFont.font(size: 15, weight: .bold))
                                    .foregroundColor(i < 3 ? pal.accent : pal.dim)
                                    .frame(width: 24, alignment: .leading)
                                Text(word).font(TXFont.font(size: 15))
                                    .foregroundColor(pal.text).lineLimit(1)
                                Spacer()
                            }
                            .frame(height: 48)
                            .contentShape(Rectangle())
                            .overlay(alignment: .bottom) {
                                Rectangle().fill(pal.hairline).frame(height: 1)
                            }
                        }
                        .buttonStyle(TXPressRowStyle())
                    }
                }
            }
            if history.isEmpty && hot.isEmpty {
                TXEmptyView(text: "输入歌名、歌手或歌单名开始搜索")
            }
        }
    }

    private var resultsContent: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 12) {
                HStack(spacing: 0) {
                    ForEach([("song", "歌曲"), ("playlist", "歌单"),
                             ("artist", "歌手"), ("album", "专辑")], id: \.0) { k in
                        Button {
                            kind = k.0
                            runSearch()
                        } label: {
                            Text(k.1)
                                .font(TXFont.font(size: 14, weight: .medium))
                                .foregroundColor(kind == k.0 ? pal.text : pal.dim)
                                .padding(.horizontal, 14)
                                .frame(height: 36)
                                .background(kind == k.0 ? pal.surface : Color.clear)
                                .clipShape(Capsule())
                                .shadow(color: kind == k.0 ? pal.cardShadow : .clear,
                                        radius: 3, y: 1)
                        }
                        .buttonStyle(TXPressStyle())
                    }
                }
                .padding(4)
                .background(pal.fill)
                .clipShape(Capsule())
                Spacer()
                Text(loading ? "搜索中…"
                     : searched.isEmpty ? "" : "共 \(total) 条")
                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                    .lineLimit(1).fixedSize(horizontal: true, vertical: false)
            }

            if kind == "song" {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        sourceChip(id: "all", label: "全部来源")
                        ForEach(SourceInfo.all.filter { app.enabledSources.contains($0.id) }) { src in
                            sourceChip(id: src.id, label: src.name)
                        }
                    }
                }
                .padding(.top, 16)
                if !failedSources.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        ForEach(failedSources.sorted(by: { $0.key < $1.key }), id: \.key) { name, reason in
                            Text("\(name)暂时不可用（\(reason)）。其他来源不受影响，可在设置里开关各源。")
                                .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        }
                    }
                    .padding(.horizontal, 16).padding(.vertical, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(pal.fill)
                    .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                    .padding(.top, 12)
                }
            }

            if loading {
                SkeletonRows(n: 8).padding(.top, 16)
            } else if let err = errorText {
                ErrorRetryView(message: err) { runSearch() }
            } else if kind == "song" {
                if shownGroups.isEmpty {
                    TXEmptyView(text: "没有找到「\(searched)」相关歌曲，换个关键词试试")
                } else {
                    PlayButtons(onPlayAll: { player.playQueue(allShown, start: 0) },
                                onShuffle: { player.playQueue(allShown, start: 0, shuffle: true) })
                        .padding(.top, 16)
                    ForEach(shownGroups) { group in
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(spacing: 8) {
                                Text(group.title).font(TXFont.section).foregroundColor(pal.text)
                                Text("\(group.tracks.count) 首")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                Spacer()
                            }
                            .padding(.top, 24).padding(.bottom, 8)
                            TrackList(tracks: group.tracks)
                        }
                    }
                }
            } else if kind == "playlist" {
                if playlists.isEmpty {
                    TXEmptyView(text: "没有找到「\(searched)」相关歌单")
                } else {
                    PlaylistGrid(playlists: playlists).padding(.top, 24)
                }
            } else if kind == "artist" {
                if artists.isEmpty {
                    TXEmptyView(text: "没有找到「\(searched)」相关歌手")
                } else {
                    ForEach(artists) { artist in
                        Button { app.go(.artist(id: artist.id, name: artist.name)) } label: {
                            HStack(spacing: 12) {
                                AvatarImage(url: artist.cover, size: 48)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(artist.name)
                                        .font(TXFont.song).foregroundColor(pal.text)
                                        .lineLimit(1)
                                    Text("\(artist.musicSize) 首歌 · \(artist.albumSize) 张专辑")
                                        .font(TXFont.sub).foregroundColor(pal.dim)
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 16)).foregroundColor(pal.faint)
                            }
                            .frame(height: 64)
                            .contentShape(Rectangle())
                            .overlay(alignment: .bottom) {
                                Rectangle().fill(pal.hairline).frame(height: 1)
                            }
                        }
                        .buttonStyle(TXPressRowStyle())
                    }
                }
            } else {
                if albums.isEmpty {
                    TXEmptyView(text: "没有找到「\(searched)」相关专辑")
                } else {
                    AlbumGrid(albums: albums).padding(.top, 24)
                }
            }
        }
    }

    private func sourceChip(id: String, label: String) -> some View {
        Button { sourceFilter = id } label: {
            Text(label)
                .font(TXFont.font(size: 13, weight: .medium))
                .foregroundColor(sourceFilter == id ? pal.text : pal.dim)
                .padding(.horizontal, 14)
                .frame(height: 36)
                .background(sourceFilter == id ? pal.accentSoft : pal.fill)
                .clipShape(Capsule())
        }
        .buttonStyle(TXPressStyle())
    }

    private func scheduleSuggest(_ q: String) {
        suggestTask?.cancel()
        let keyword = q.trimmingCharacters(in: .whitespaces)
        guard !keyword.isEmpty else { suggest = []; return }
        suggestTask = Task {
            try? await Task.sleep(nanoseconds: 300_000_000)
            if Task.isCancelled { return }
            let list = await MusicAPI.searchSuggest(keyword)
            if !Task.isCancelled { suggest = list }
        }
    }

    private func commitSearch(_ q: String) {
        let keyword = q.trimmingCharacters(in: .whitespaces)
        guard !keyword.isEmpty else { return }
        query = keyword
        suggest = []
        history = [keyword] + history.filter { $0 != keyword }
        history = Array(history.prefix(12))
        UserDefaults.standard.set(history, forKey: "xy-search-history")
        runSearch()
    }

    private func runSearch() {
        let keyword = query.trimmingCharacters(in: .whitespaces)
        guard !keyword.isEmpty else { return }
        searched = keyword
        loading = true
        errorText = nil
        searchTask?.cancel()
        let kindSnapshot = kind
        let sources = app.enabledSources
        searchTask = Task {
            if kindSnapshot == "song" {
                // 多源并发（actions.ts multiSearch）：单源失败只标该源
                var found: [String: [Track]] = [:]
                var failed: [String: String] = [:]
                await withTaskGroup(of: (String, [Track]?, String?).self) { group in
                    for src in SourceInfo.all where sources.contains(src.id) {
                        group.addTask {
                            do {
                                return (src.id,
                                        try await MusicAPI.search(source: src.id,
                                                                  keyword: keyword),
                                        nil)
                            } catch {
                                return (src.id, nil,
                                        error.localizedDescription.isEmpty
                                            ? "搜索失败" : error.localizedDescription)
                            }
                        }
                    }
                    for await (id, tracks, err) in group {
                        if let tracks = tracks { found[id] = tracks }
                        if let err = err { failed[SourceInfo.name(id)] = err }
                    }
                }
                if Task.isCancelled { return }
                var newGroups: [SearchGroup] = []
                for src in SourceInfo.all where sources.contains(src.id) {
                    if let tracks = found[src.id], !tracks.isEmpty {
                        newGroups.append(SearchGroup(id: src.id, title: src.name,
                                                     source: src.id, tracks: tracks))
                    }
                }
                groups = newGroups
                total = newGroups.reduce(0) { $0 + $1.tracks.count }
                failedSources = failed
                if newGroups.isEmpty && !failed.isEmpty {
                    let detail = failed.map { "\($0.key)：\($0.value)" }
                        .joined(separator: "；")
                    errorText = "搜索失败（\(detail)），请重试"
                }
            } else {
                do {
                    let res = try await MusicAPI.searchNeteaseKind(keyword,
                                                                   kind: kindSnapshot)
                    if Task.isCancelled { return }
                    playlists = res.playlists
                    artists = res.artists
                    albums = res.albums
                    total = res.total
                    failedSources = [:]
                } catch {
                    if !Task.isCancelled {
                        errorText = error.localizedDescription.isEmpty
                            ? "搜索失败，请重试" : error.localizedDescription
                    }
                }
            }
            if !Task.isCancelled { loading = false }
        }
    }
}

struct FlowChips: View {
    @Environment(\.colorScheme) var scheme
    var items: [String]
    var onTap: (String) -> Void
    var onRemove: (String) -> Void
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        // 简单流式：两行内用 LazyVGrid 近似（历史最多 12 条）
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 110), spacing: 8)],
                  alignment: .leading, spacing: 8) {
            ForEach(items, id: \.self) { item in
                // 1.0.19：历史词可单条删除（右侧小 ×）
                HStack(spacing: 2) {
                    Button { onTap(item) } label: {
                        Text(item)
                            .font(TXFont.font(size: 13))
                            .foregroundColor(pal.text)
                            .lineLimit(1)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(TXPressStyle())
                    Button { onRemove(item) } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundColor(pal.dim)
                            .frame(width: 24, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressStyle())
                    .accessibilityLabel("删除这条搜索历史")
                }
                .padding(.leading, 14)
                .padding(.trailing, 4)
                .frame(height: 40)
                .background(pal.fill)
                .clipShape(Capsule())
            }
        }
    }
}

// MARK: - 我的歌单（照 LibraryView）

struct LibraryView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var all: [PlaylistInfo] = []
    @State private var loading = false
    @State private var errorText: String?
    @State private var filter = ""
    @State private var showCount = 60
    @State private var creating = false
    @State private var newName = ""
    @State private var newPrivate = false
    @State private var createBusy = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var shown: [PlaylistInfo] {
        let key = filter.trimmingCharacters(in: .whitespaces).lowercased()
        return key.isEmpty ? all : all.filter { $0.name.lowercased().contains(key) }
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                PageHeader(title: "我的歌单",
                           subtitle: auth.isLoggedIn ? "共 \(all.count) 个" : "")
                if !auth.isLoggedIn {
                    LoginPrompt(text: "扫码登录后，你的网易云歌单会同步到这里")
                } else {
                    HStack(spacing: 12) {
                        PillButton(title: creating ? "收起" : "新建歌单",
                                   icon: creating ? "chevron.up" : "plus",
                                   primary: false) {
                            creating.toggle()
                        }
                        Spacer()
                        HStack(spacing: 8) {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 16)).foregroundColor(pal.dim)
                            TextField("搜歌单名", text: $filter)
                                .font(TXFont.font(size: 15)).foregroundColor(pal.text)
                                .frame(width: 120)
                        }
                        .padding(.horizontal, 16)
                        .frame(height: 44)
                        .background(pal.fill)
                        .clipShape(Capsule())
                    }
                    .padding(.top, 16)
                    if creating {
                        createForm.padding(.top, 16)
                    }
                    if loading && all.isEmpty {
                        SkeletonRows(n: 8).padding(.top, 24)
                    } else if let err = errorText, all.isEmpty {
                        ErrorRetryView(message: err) { Task { await load() } }
                    } else if shown.isEmpty {
                        TXEmptyView(text: "没有匹配「\(filter)」的歌单")
                    } else {
                        PlaylistGrid(playlists: Array(shown.prefix(showCount)))
                            .padding(.top, 24)
                        if shown.count > showCount {
                            Button { showCount += 60 } label: {
                                Text("继续下滑加载更多（还有 \(shown.count - showCount) 个）")
                                    .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 20)
                            }
                            .buttonStyle(TXPressStyle())
                            .onAppear { showCount += 60 }
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await load() }
    }

    private var createForm: some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 12) {
                TextField("歌单名字", text: $newName)
                    .font(TXFont.font(size: 16))
                    .padding(.horizontal, 14)
                    .frame(height: 44)
                    .background(pal.fill)
                    .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                HStack {
                    Text("隐私歌单").font(TXFont.font(size: 15)).foregroundColor(pal.text)
                    Spacer()
                    TXSwitch(isOn: $newPrivate, label: "设为隐私歌单")
                }
                HStack(spacing: 10) {
                    PillButton(title: createBusy ? "创建中…" : "创建",
                               primary: true,
                               disabled: createBusy
                                   || newName.trimmingCharacters(in: .whitespaces).isEmpty) {
                        Task { await create() }
                    }
                    PillButton(title: "取消") { creating = false }
                }
            }
            .padding(16)
        }
    }

    @MainActor private func create() async {
        createBusy = true
        defer { createBusy = false }
        do {
            let name = newName.trimmingCharacters(in: .whitespaces)
            let (_, id) = try await MusicAPI.playlistCreate(name: name, privacy: newPrivate)
            app.toast("歌单「\(name)」建好了")
            creating = false
            newName = ""
            await load()
            if let created = all.first(where: { $0.id == id }) {
                app.go(.playlist(created))
            }
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "新建歌单失败" : error.localizedDescription)
        }
    }

    @MainActor private func load() async {
        guard auth.isLoggedIn else { all = []; return }
        loading = true
        defer { loading = false }
        do {
            all = try await MusicAPI.myPlaylistsAll()
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "歌单拉取失败" : error.localizedDescription
        }
    }
}

// MARK: - 详情头（ListHeader：封面 112/16、标题 24 bold、副 14）

struct ListHeaderView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    var title: String
    var cover: String = ""
    var subtitle: String = ""
    var round: Bool = false
    var body: some View {
        let pal = TXPalette.resolve(scheme)
        VStack(alignment: .leading, spacing: 0) {
            Button { app.go(nil) } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundColor(pal.dim)
                    .frame(width: 40, height: 40)
                    .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .offset(x: -8)
            .padding(.bottom, 12)
            .accessibilityLabel("返回")
            if !cover.isEmpty {
                HStack(spacing: 20) {
                    CoverImage(url: cover, size: 112, corner: round ? 56 : 16)
                        .shadow(color: Color.black.opacity(scheme == .dark ? 0.5 : 0.22),
                                radius: 14, y: 6)
                    VStack(alignment: .leading, spacing: 8) {
                        Text(title)
                            .font(TXFont.font(size: 24, weight: .bold))
                            .foregroundColor(pal.text).lineLimit(3)
                        if !subtitle.isEmpty {
                            Text(subtitle)
                                .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                                .lineLimit(3)
                        }
                    }
                    Spacer(minLength: 0)
                }
            } else {
                Text(title).font(TXFont.page).foregroundColor(pal.text)
                    .lineLimit(1).minimumScaleFactor(0.7)
                if !subtitle.isEmpty {
                    Text(subtitle).font(TXFont.font(size: 15)).foregroundColor(pal.dim)
                        .lineSpacing(3).lineLimit(2)
                        .padding(.top, 8)
                }
            }
        }
    }
}

// MARK: - 歌单详情（照 PlaylistView：大歌单分页、歌单内搜、心动、收藏/管理）

struct PlaylistDetailView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var playlist: PlaylistInfo
    @State private var detail: PlaylistInfo?
    @State private var tracks: [Track] = []
    @State private var total = 0
    @State private var loading = false
    @State private var errorText: String?
    @State private var query = ""
    @State private var searching = false
    @State private var searchResults: [Track] = []
    @State private var subscribed: Bool
    @State private var subBusy = false
    @State private var renaming = false
    @State private var renameText = ""
    @State private var confirmingDelete = false
    @State private var exportItem: ExportItem?

    init(playlist: PlaylistInfo) {
        self.playlist = playlist
        _subscribed = State(initialValue: playlist.subscribed)
    }

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var info: PlaylistInfo { detail ?? playlist }
    private var isLikedPlaylist: Bool {
        info.mine && info.name.contains("喜欢的音乐")
    }
    private var displayed: [Track] {
        query.trimmingCharacters(in: .whitespaces).isEmpty ? tracks : searchResults
    }
    private var playLabel: String {
        query.trimmingCharacters(in: .whitespaces).isEmpty ? "播放全部" : "播放搜索结果"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: info.name, cover: info.cover,
                               subtitle: subtitle)
                if !info.description.isEmpty {
                    Text(info.description)
                        .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                        .lineLimit(3)
                        .padding(.top, 16)
                }
                actions.padding(.top, 20)
                if renaming {
                    renameForm.padding(.top, 16)
                }
                searchField.padding(.top, 20)
                if loading && tracks.isEmpty && searchResults.isEmpty {
                    SkeletonRows(n: 8).padding(.top, 16)
                } else if let err = errorText, displayed.isEmpty {
                    ErrorRetryView(message: err) { Task { await load() } }
                } else if searching && searchResults.isEmpty
                            && !query.trimmingCharacters(in: .whitespaces).isEmpty {
                    TXEmptyView(text: "这个歌单里没有匹配的歌")
                } else if displayed.isEmpty {
                    TXEmptyView(text: "歌单是空的")
                } else {
                    TrackList(tracks: displayed, playlistId: playlist.id,
                              playlistMine: info.mine) {
                        Task { await reloadAfterRemove() }
                    }
                    .padding(.top, 8)
                    if query.trimmingCharacters(in: .whitespaces).isEmpty
                        && tracks.count < total {
                        Text("已加载 \(tracks.count) / \(total) 首，继续下滑加载更多")
                            .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 20)
                            .onAppear { Task { await loadMore() } }
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: playlist.id) { await load() }
        .sheet(item: $exportItem) { item in
            ShareSheet(items: [item.url])
        }
        .alert("删除歌单「\(info.name)」？", isPresented: $confirmingDelete) {
            Button("删除", role: .destructive) { Task { await deletePlaylist() } }
            Button("取消", role: .cancel) {}
        } message: {
            Text("删除后网易云那边也一起删，找不回来。")
        }
    }

    private func exportPlaylist(format: String) {
        // 只导出已加载的歌；没加载完如实提醒，不冒充全量
        if let url = PlaylistTransfer.makeFile(name: info.name,
                                               tracks: tracks,
                                               format: format) {
            exportItem = ExportItem(url: url)
            if tracks.count < total {
                app.toast("只导出了已加载的 \(tracks.count) 首，下滑加载完再导就是全量")
            }
        } else {
            app.toast("导出文件生成失败，换个格式试试")
        }
    }

    private var subtitle: String {
        var parts: [String] = []
        if !info.creator.isEmpty { parts.append(info.creator) }
        parts.append("共 \(max(total, info.trackCount)) 首")
        // 歌单总时长（1.0.20）：已加载曲目累加，未加载完/有时长未知标「约」
        let dur = fmtQueueDuration(
            tracks.reduce(0) { $0 + max(0, $1.duration) },
            approx: tracks.contains { $0.duration <= 0 }
                || (total > 0 && tracks.count < total))
        if !dur.isEmpty { parts.append(dur) }
        if info.playCount > 0 { parts.append("\(fmtCount(info.playCount))播放") }
        return parts.joined(separator: " · ")
    }

    private var actions: some View {
        VStack(alignment: .leading, spacing: 10) {
            PlayButtons(onPlayAll: { playAll(shuffle: false) },
                        onShuffle: { playAll(shuffle: true) },
                        disabled: displayed.isEmpty,
                        playLabel: playLabel)
            HStack(spacing: 10) {
                Menu {
                    Button {
                        exportPlaylist(format: "json")
                    } label: {
                        Label("导出 JSON（已加载 \(tracks.count) 首）",
                              systemImage: "doc.text")
                    }
                    Button {
                        exportPlaylist(format: "txt")
                    } label: {
                        Label("导出 TXT 歌名清单", systemImage: "list.bullet")
                    }
                    Button {
                        app.go(.transfer)
                    } label: {
                        Label("导入歌单…", systemImage: "square.and.arrow.down")
                    }
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 16, weight: .semibold))
                        Text("导出")
                    }
                    .font(TXFont.font(size: 15, weight: .semibold))
                    .foregroundColor(pal.text)
                    .frame(height: 44).padding(.horizontal, 20)
                    .background(pal.fill).clipShape(Capsule())
                }
                .disabled(tracks.isEmpty)
                if isLikedPlaylist {
                    PillButton(title: "心动模式", icon: "heart") {
                        app.startIntelligence()
                    }
                }
                if !info.mine {
                    PillButton(title: subscribed ? "已收藏" : "收藏歌单",
                               icon: subscribed ? "star.fill" : "star",
                               disabled: subBusy) {
                        Task { await toggleSubscribe() }
                    }
                }
                if info.mine && !isLikedPlaylist {
                    PillButton(title: "改名", icon: "pencil") {
                        renameText = info.name
                        renaming.toggle()
                    }
                    PillButton(title: "删除歌单", icon: "trash") {
                        confirmingDelete = true
                    }
                }
            }
        }
    }

    private var renameForm: some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 12) {
                TextField("新名字", text: $renameText)
                    .font(TXFont.font(size: 16))
                    .padding(.horizontal, 14)
                    .frame(height: 44)
                    .background(pal.fill)
                    .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                HStack(spacing: 10) {
                    PillButton(title: "保存", primary: true,
                               disabled: renameText.trimmingCharacters(in: .whitespaces).isEmpty) {
                        Task { await rename() }
                    }
                    PillButton(title: "取消") { renaming = false }
                }
            }
            .padding(16)
        }
    }

    private var searchField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 16)).foregroundColor(pal.dim)
            TextField("搜这个歌单里的歌", text: $query)
                .font(TXFont.font(size: 15)).foregroundColor(pal.text)
                .submitLabel(.search)
                .onSubmit { Task { await runLocalSearch() } }
                .onChange(of: query) { q in
                    if q.trimmingCharacters(in: .whitespaces).isEmpty {
                        searchResults = []
                        searching = false
                    }
                }
            if !query.isEmpty {
                Button {
                    query = ""
                    searchResults = []
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(pal.dim)
                        .frame(width: 26, height: 26)
                        .background(pal.fill).clipShape(Circle())
                }
                .buttonStyle(TXPressStyle())
            }
        }
        .padding(.horizontal, 14)
        .frame(height: 44)
        .background(pal.fill)
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
    }

    private func playAll(shuffle: Bool) {
        if query.trimmingCharacters(in: .whitespaces).isEmpty {
            player.playQueue(tracks, start: 0, shuffle: shuffle)
            if tracks.count < total {
                app.toast("先播已加载的 \(tracks.count) 首，后面 \(total - tracks.count) 首补进队列")
                Task { await fillQueueRemainder() }
            }
        } else {
            player.playQueue(searchResults, start: 0, shuffle: shuffle)
        }
    }

    @MainActor private func fillQueueRemainder() async {
        var loaded = tracks
        while loaded.count < total {
            guard let page = try? await MusicAPI.playlistDetail(
                id: playlist.id, offset: loaded.count, limit: 1000),
                  !page.tracks.isEmpty else { break }
            let newTracks = page.tracks.filter { t in
                !loaded.contains(where: { $0.id == t.id })
            }
            loaded += page.tracks
            for t in newTracks { player.appendToQueue(t) }
            if page.tracks.count < 1000 { break }
        }
        tracks = loaded
    }

    @MainActor private func load() async {
        loading = true
        defer { loading = false }
        do {
            let page = try await MusicAPI.playlistDetail(
                id: playlist.id, offset: 0, limit: 500)
            detail = page.playlist
            tracks = page.tracks
            total = page.total
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "歌单拉取失败" : error.localizedDescription
        }
    }

    @MainActor private func loadMore() async {
        guard tracks.count < total, !loading else { return }
        loading = true
        defer { loading = false }
        if let page = try? await MusicAPI.playlistDetail(
            id: playlist.id, offset: tracks.count, limit: 500) {
            tracks += page.tracks
            total = page.total
        }
    }

    @MainActor private func runLocalSearch() async {
        let key = query.trimmingCharacters(in: .whitespaces)
        guard !key.isEmpty else { return }
        searching = true
        defer { searching = false }
        do {
            let page = try await MusicAPI.playlistDetail(
                id: playlist.id, offset: 0, limit: 100000, q: key)
            searchResults = page.tracks
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "歌单内搜索失败" : error.localizedDescription)
        }
    }

    @MainActor private func reloadAfterRemove() async {
        tracks = []
        await load()
    }

    @MainActor private func toggleSubscribe() async {
        guard auth.isLoggedIn else {
            app.toast("先扫码登录，才能收藏歌单")
            return
        }
        subBusy = true
        defer { subBusy = false }
        do {
            _ = try await MusicAPI.playlistSubscribe(id: playlist.id, subscribe: !subscribed)
            subscribed.toggle()
            app.toast(subscribed ? "已收藏歌单" : "已取消收藏")
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "收藏歌单失败" : error.localizedDescription)
        }
    }

    @MainActor private func rename() async {
        let name = renameText.trimmingCharacters(in: .whitespaces)
        do {
            _ = try await MusicAPI.playlistRename(id: playlist.id, name: name)
            detail?.name = name
            renaming = false
            app.toast("歌单已改名")
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "改名失败" : error.localizedDescription)
        }
    }

    @MainActor private func deletePlaylist() async {
        do {
            _ = try await MusicAPI.playlistDelete(id: playlist.id)
            app.toast("歌单已删除")
            app.go(nil)
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "删除歌单失败" : error.localizedDescription)
        }
    }
}

// MARK: - 歌手（照 ArtistView）

struct ArtistView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var artistId: Int64
    var name: String
    @State private var info: ArtistInfo?
    @State private var hot: [Track] = []
    @State private var albums: [AlbumInfo] = []
    @State private var loading = false
    @State private var errorText: String?
    @State private var tab: String = "hot"
    @State private var following: Bool
    @State private var followBusy = false

    init(artistId: Int64, name: String) {
        self.artistId = artistId
        self.name = name
        _following = State(initialValue: false)
    }

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                Button { app.go(nil) } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
                .offset(x: -8)
                .padding(.bottom, 12)
                .accessibilityLabel("返回")
                HStack(spacing: 20) {
                    AvatarImage(url: info?.cover ?? "", size: 112)
                        .shadow(color: Color.black.opacity(scheme == .dark ? 0.5 : 0.22),
                                radius: 14, y: 6)
                    VStack(alignment: .leading, spacing: 8) {
                        Text(info?.name ?? name)
                            .font(TXFont.font(size: 26, weight: .bold))
                            .foregroundColor(pal.text).lineLimit(2)
                        if let info = info {
                            Text("\(info.musicSize) 首歌 · \(info.albumSize) 张专辑\(info.mvSize > 0 ? " · \(info.mvSize) 个 MV" : "")\(info.fans > 0 ? " · \(fmtCount(info.fans))粉丝" : "")")
                                .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                        }
                    }
                    Spacer(minLength: 0)
                }
                HStack(spacing: 10) {
                    PillButton(title: "播放热门", icon: "play.fill", primary: true,
                               disabled: hot.isEmpty) {
                        player.playQueue(hot, start: 0)
                    }
                    PillButton(title: following ? "已关注" : "关注",
                               icon: following ? "checkmark" : "plus",
                               disabled: followBusy) {
                        Task { await toggleFollow() }
                    }
                }
                .padding(.top, 20)

                HStack(spacing: 24) {
                    tabButton("hot", "热门歌曲")
                    tabButton("albums", albums.isEmpty ? "专辑" : "专辑 \(albums.count)")
                    tabButton("bio", "简介")
                    Spacer()
                }
                .padding(.top, 28)
                .overlay(alignment: .bottom) {
                    Rectangle().fill(pal.hairline).frame(height: 1)
                }

                if loading && hot.isEmpty {
                    SkeletonRows(n: 8).padding(.top, 16)
                } else if let err = errorText, hot.isEmpty {
                    ErrorRetryView(message: err) { Task { await load() } }
                } else if tab == "hot" {
                    if hot.isEmpty {
                        TXEmptyView(text: "这位歌手暂时没有热门歌曲")
                    } else {
                        TrackList(tracks: hot).padding(.top, 8)
                    }
                } else if tab == "albums" {
                    if albums.isEmpty {
                        TXEmptyView(text: "这位歌手暂时没有专辑")
                    } else {
                        AlbumGrid(albums: albums).padding(.top, 24)
                    }
                } else {
                    Text(info?.brief.isEmpty == false ? info!.brief : "暂无简介")
                        .font(TXFont.font(size: 15))
                        .lineSpacing(13.5)
                        .foregroundColor(pal.text)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.top, 20)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: artistId) { await load() }
    }

    private func tabButton(_ id: String, _ label: String) -> some View {
        Button { tab = id } label: {
            VStack(spacing: 8) {
                Text(label)
                    .font(TXFont.font(size: 15, weight: tab == id ? .semibold : .medium))
                    .foregroundColor(tab == id ? pal.text : pal.dim)
                Rectangle()
                    .fill(tab == id ? pal.accent : Color.clear)
                    .frame(height: 3)
                    .clipShape(Capsule())
            }
            .fixedSize()
        }
        .buttonStyle(TXPressStyle())
    }

    @MainActor private func load() async {
        loading = true
        defer { loading = false }
        do {
            let (fetchedInfo, fetchedHot, fetchedAlbums) =
                try await MusicAPI.artistDetail(id: artistId)
            info = fetchedInfo
            following = fetchedInfo.followed
            hot = fetchedHot
            albums = fetchedAlbums
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "歌手信息拉取失败" : error.localizedDescription
        }
    }

    @MainActor private func toggleFollow() async {
        guard auth.isLoggedIn else {
            app.toast("先扫码登录，才能关注歌手")
            return
        }
        followBusy = true
        defer { followBusy = false }
        do {
            _ = try await MusicAPI.artistFollow(id: artistId, follow: !following)
            following.toggle()
            app.toast(following ? "已关注 \(info?.name ?? name)" : "已取消关注")
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "关注操作失败" : error.localizedDescription)
        }
    }
}

// MARK: - 专辑（照 AlbumView）

struct AlbumView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var albumId: Int64
    var name: String
    @State private var info: AlbumInfo?
    @State private var tracks: [Track] = []
    @State private var loading = false
    @State private var errorText: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: info?.name ?? name,
                               cover: info?.cover ?? "",
                               subtitle: subtitle)
                VStack(alignment: .leading, spacing: 10) {
                    PlayButtons(onPlayAll: { player.playQueue(tracks, start: 0) },
                                onShuffle: { player.playQueue(tracks, start: 0, shuffle: true) },
                                disabled: tracks.isEmpty)
                    if let artistId = info?.artistId, artistId != 0 {
                        PillButton(title: "查看歌手") {
                            app.go(.artist(id: artistId, name: info?.artist ?? ""))
                        }
                    }
                }
                .padding(.top, 20)
                if loading && tracks.isEmpty {
                    SkeletonRows(n: 8).padding(.top, 16)
                } else if let err = errorText, tracks.isEmpty {
                    ErrorRetryView(message: err) { Task { await load() } }
                } else if tracks.isEmpty {
                    TXEmptyView(text: "专辑里暂时没有歌曲")
                } else {
                    TrackList(tracks: tracks).padding(.top, 8)
                }
                if let desc = info?.description, !desc.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        SectionHead(title: "专辑介绍")
                        Text(desc)
                            .font(TXFont.font(size: 14))
                            .lineSpacing(10)
                            .foregroundColor(pal.dim)
                    }
                    .padding(.top, 36)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: albumId) { await load() }
    }

    private var subtitle: String {
        guard let info = info else { return "" }
        var parts: [String] = []
        if !info.artist.isEmpty { parts.append(info.artist) }
        parts.append("共 \(tracks.isEmpty ? info.trackCount : tracks.count) 首")
        if info.publishTime > 0 {
            let f = DateFormatter()
            f.dateFormat = "yyyy-MM-dd"
            parts.append(f.string(from: Date(
                timeIntervalSince1970: info.publishTime / 1000)))
        }
        return parts.joined(separator: " · ")
    }

    @MainActor private func load() async {
        loading = true
        defer { loading = false }
        do {
            let (fetchedInfo, fetchedTracks) =
                try await MusicAPI.albumDetail(id: albumId)
            info = fetchedInfo
            tracks = fetchedTracks
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "专辑拉取失败" : error.localizedDescription
        }
    }
}

// MARK: - 每日推荐 / 听歌排行 / 最近播放 / 相似歌曲（照对应 View）

struct RecommendView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var tracks: [Track] = []
    @State private var loading = false
    @State private var errorText: String?

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: "每日推荐", subtitle: "按你的口味，每天更新")
                if !auth.isLoggedIn {
                    LoginPrompt(text: "每日推荐需要扫码登录后才能生成")
                } else {
                    PlayButtons(onPlayAll: { player.playQueue(tracks, start: 0) },
                                onShuffle: { player.playQueue(tracks, start: 0, shuffle: true) },
                                disabled: tracks.isEmpty)
                        .padding(.top, 20)
                    if loading && tracks.isEmpty {
                        SkeletonRows(n: 8).padding(.top, 16)
                    } else if let err = errorText, tracks.isEmpty {
                        ErrorRetryView(message: err) { Task { await load() } }
                    } else if tracks.isEmpty {
                        TXEmptyView(text: "今天还没有推荐，稍后再来")
                    } else {
                        TrackList(tracks: tracks).padding(.top, 8)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(TXPalette.resolve(scheme).bg)
        .task { await load() }
    }

    @MainActor private func load() async {
        guard auth.isLoggedIn else { return }
        loading = true
        defer { loading = false }
        do {
            tracks = try await MusicAPI.fetchDailyRecommend()
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "日推拉取失败" : error.localizedDescription
        }
    }
}

struct RecordView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var period: Int = 1
    @State private var rows: [(Track, Int, Int)] = []
    @State private var loading = false
    @State private var errorText: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: "听歌排行",
                               subtitle: period == 1 ? "最近一周你听得最多的歌"
                                                     : "有史以来你听得最多的歌")
                if !auth.isLoggedIn {
                    LoginPrompt(text: "听歌排行要登录后才能同步")
                } else {
                    PlayButtons(onPlayAll: { player.playQueue(rows.map { $0.0 }, start: 0) },
                                onShuffle: { player.playQueue(rows.map { $0.0 }, start: 0, shuffle: true) },
                                disabled: rows.isEmpty)
                        .padding(.top, 20)
                    HStack(spacing: 0) {
                        periodButton(1, "最近一周")
                        periodButton(0, "全部时间")
                    }
                    .padding(4)
                    .background(pal.fill)
                    .clipShape(Capsule())
                    .padding(.top, 16)
                    if loading && rows.isEmpty {
                        SkeletonRows(n: 8).padding(.top, 16)
                    } else if let err = errorText, rows.isEmpty {
                        ErrorRetryView(message: err) { Task { await load() } }
                    } else if rows.isEmpty {
                        TXEmptyView(text: "这段时间还没有听歌记录")
                    } else {
                        // 次数走 TrackRow 固定右列（照空间版 meta），
                        // 不再在行下挂粉色进度横线。
                        LazyVStack(spacing: 0) {
                            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                                TrackRow(track: row.0,
                                         list: rows.map { $0.0 },
                                         meta: "\(row.1) 次")
                            }
                        }
                        .padding(.top, 8)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: period) { await load() }
    }

    private func periodButton(_ value: Int, _ label: String) -> some View {
        Button { period = value } label: {
            Text(label)
                .font(TXFont.font(size: 14, weight: period == value ? .semibold : .regular))
                .foregroundColor(period == value ? pal.text : pal.dim)
                .frame(maxWidth: .infinity)
                .frame(height: 36)
                .background(period == value ? pal.surface : Color.clear)
                .clipShape(Capsule())
                .shadow(color: period == value ? pal.cardShadow : .clear, radius: 3, y: 1)
        }
        .buttonStyle(TXPressStyle())
    }

    @MainActor private func load() async {
        guard auth.isLoggedIn else { return }
        loading = true
        defer { loading = false }
        do {
            rows = try await MusicAPI.userRecord(type: period)
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "排行拉取失败" : error.localizedDescription
        }
    }
}

struct RecentView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var accountTracks: [Track] = []
    @State private var loading = false

    // 副标题带首数与总时长（1.0.22），随账号数据回来刷新
    private var recentSubtitle: String {
        let base = auth.isLoggedIn ? "账号里最近听过的歌，和网易云同步"
                                   : "在这台设备上最近听过的歌（登录后和账号同步）"
        guard !tracks.isEmpty else { return base }
        let total = tracks.reduce(0) { $0 + max(0, $1.duration) }
        let dur = fmtQueueDuration(total, approx: tracks.contains { $0.duration <= 0 })
        return base + " · \(tracks.count) 首" + (dur.isEmpty ? "" : " · \(dur)")
    }

    // 账号最近为空时回退本机最近（照空间版 RecentView）
    private var tracks: [Track] {
        auth.isLoggedIn && !accountTracks.isEmpty ? accountTracks : app.recent
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: "最近播放", subtitle: recentSubtitle)
                PlayButtons(onPlayAll: { player.playQueue(tracks, start: 0) },
                            onShuffle: { player.playQueue(tracks, start: 0, shuffle: true) },
                            disabled: tracks.isEmpty)
                    .padding(.top, 20)
                if loading && tracks.isEmpty {
                    SkeletonRows(n: 8).padding(.top, 16)
                } else if tracks.isEmpty {
                    if auth.isLoggedIn {
                        TXEmptyView(text: "还没有播放记录，点一首歌开始听")
                    } else {
                        TXEmptyView(text: "还没有播放记录，点一首歌开始听",
                                    actionTitle: "扫码登录同步") {
                            app.openSettings()
                        }
                    }
                } else {
                    TrackList(tracks: tracks).padding(.top, 8)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(TXPalette.resolve(scheme).bg)
        .task(id: auth.profile?.userId) { await load() }
    }

    @MainActor private func load() async {
        guard auth.isLoggedIn else { return }
        loading = true
        defer { loading = false }
        accountTracks = (try? await MusicAPI.recentSongs()) ?? app.recent
    }
}

// MARK: - 个人主页「我的」（照空间版 ProfileView：底栏第五格，设置收进主页入口）
// 头像/昵称/Lv/签名/累计听歌/红心/歌单数/关注/粉丝全部走真实接口
// （userStats / myPlaylistsAll / likedIds / recentSongs / userRecord），
// 文案不写死任何人的名字；未登录「你好，请先登录」+ 扫码入口（进设置账号区）。

struct ProfileView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var stats: MusicAPI.UserStats?
    @State private var playlists: [PlaylistInfo] = []
    @State private var playlistsLoading = false
    @State private var accountRecent: [Track] = []
    @State private var recentLoading = false
    @State private var topRows: [(Track, Int, Int)] = []
    @State private var recordLoading = false
    @State private var recordError: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var likedPlaylist: PlaylistInfo? {
        playlists.first(where: { $0.isLiked }) ?? playlists.first
    }
    private var likedCount: Int {
        auth.likedIds.isEmpty ? (likedPlaylist?.trackCount ?? 0)
                              : auth.likedIds.count
    }
    private var signatureText: String {
        let sig = stats?.signature ?? ""
        return sig.isEmpty ? "歌单与每日推荐已同步，能播什么按账号会员权限来" : sig
    }
    private var recentTracks: [Track] {
        let base = auth.isLoggedIn && !accountRecent.isEmpty
            ? accountRecent : app.recent
        return Array(base.prefix(6))
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                headerCard
                entriesRow
                AnnualReportBanner()
                toolsRow
                if auth.isLoggedIn {
                    playlistsSection
                }
                recentSection
                if auth.isLoggedIn {
                    recordSection
                }
                if !auth.isLoggedIn && !app.collection.isEmpty {
                    collectionSection
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await load() }
    }

    // MARK: 头部卡（头像/昵称/Lv/签名 + 五格统计；未登录引导扫码）

    private var headerCard: some View {
        GlassCard(corner: TX.radiusLarge) {
            VStack(alignment: .leading, spacing: 0) {
                if let profile = auth.profile {
                    HStack(spacing: 16) {
                        ZStack {
                            Circle().fill(pal.accentSoft)
                                .frame(width: 80, height: 80)
                            AvatarImage(url: profile.avatarUrl, size: 72)
                        }
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(spacing: 10) {
                                Text(profile.nickname)
                                    .font(TXFont.font(size: 26, weight: .bold))
                                    .foregroundColor(pal.text)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.7)
                                if let level = stats?.level, level > 0 {
                                    Text("Lv.\(level)")
                                        .font(TXFont.font(size: 12, weight: .bold))
                                        .monospacedDigit()
                                        .foregroundColor(pal.accent)
                                        .lineLimit(1)
                                        .fixedSize(horizontal: true, vertical: false)
                                        .padding(.horizontal, 8)
                                        .frame(height: 20)
                                        .background(pal.accentSoft)
                                        .clipShape(Capsule())
                                }
                            }
                            Text(signatureText)
                                .font(TXFont.font(size: 14))
                                .foregroundColor(pal.dim)
                                .lineSpacing(3)
                                .lineLimit(2)
                                .padding(.top, 4)
                        }
                        Spacer(minLength: 0)
                    }
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.top, 20)
                    HStack(spacing: 4) {
                        statCell(label: "累计听歌",
                                 value: stats.map { fmtCount($0.listenSongs) } ?? "—") {
                            app.go(.record)
                        }
                        statCell(label: "红心收藏",
                                 value: fmtCount(likedCount)) {
                            if let liked = likedPlaylist {
                                app.go(.playlist(liked))
                            } else {
                                app.openTab(.library)
                            }
                        }
                        statCell(label: "我的歌单",
                                 value: fmtCount(playlists.count)) {
                            app.openTab(.library)
                        }
                        statCell(label: "关注",
                                 value: stats.map { fmtCount($0.follows) } ?? "—",
                                 action: nil)
                        statCell(label: "粉丝",
                                 value: stats.map { fmtCount($0.followeds) } ?? "—",
                                 action: nil)
                    }
                    .padding(.top, 16)
                } else {
                    VStack(alignment: .leading, spacing: 16) {
                        HStack(spacing: 16) {
                            ZStack {
                                Circle().fill(pal.accentSoft)
                                    .frame(width: 72, height: 72)
                                AvatarImage(url: "", size: 64)
                            }
                            VStack(alignment: .leading, spacing: 0) {
                                Text("你好，请先登录")
                                    .font(TXFont.font(size: 26, weight: .bold))
                                    .foregroundColor(pal.text)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                                Text("登录后这里会显示你的头像、等级、累计听歌和歌单，和网易云账号同步。")
                                    .font(TXFont.font(size: 14))
                                    .foregroundColor(pal.dim)
                                    .lineSpacing(3)
                                    .padding(.top, 4)
                            }
                            Spacer(minLength: 0)
                        }
                        PillButton(title: "扫码登录", icon: "person", primary: true) {
                            app.openSettings()
                        }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(20)
        }
    }

    @ViewBuilder
    private func statCell(label: String, value: String,
                          action: (() -> Void)?) -> some View {
        let inner = VStack(spacing: 2) {
            Text(value)
                .font(TXFont.font(size: 20, weight: .bold))
                .monospacedDigit()
                .foregroundColor(pal.text)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(label)
                .font(TXFont.font(size: 11))
                .foregroundColor(pal.dim)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        if let action = action {
            Button(action: action) { inner }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("\(label) \(value)，查看详情")
        } else {
            inner
                .accessibilityLabel("\(label) \(value)")
        }
    }

    // MARK: 四入口（最近播放/听歌排行/我的收藏/设置；未登录换本地音乐）

    private var entriesRow: some View {
        HStack(spacing: 10) {
            if auth.isLoggedIn {
                entryCard(icon: "clock", label: "最近播放", sub: "刚听过的歌") {
                    app.go(.recent)
                }
                entryCard(icon: "chart.bar", label: "听歌排行", sub: "你最常听的") {
                    app.go(.record)
                }
                entryCard(icon: "heart", label: "我的收藏",
                          sub: "\(app.collection.count) 首") {
                    app.go(.collection)
                }
                entryCard(icon: "gearshape", label: "设置", sub: "音质 · 主题") {
                    app.openSettings()
                }
            } else {
                entryCard(icon: "heart", label: "我的收藏",
                          sub: "\(app.collection.count) 首") {
                    app.go(.collection)
                }
                entryCard(icon: "clock", label: "最近播放", sub: "在这台设备听的") {
                    app.go(.recent)
                }
                entryCard(icon: "folder", label: "本地音乐", sub: "导入文件播放") {
                    app.go(.local)
                }
                entryCard(icon: "gearshape", label: "设置", sub: "音质 · 主题") {
                    app.openSettings()
                }
            }
        }
    }

    private func entryCard(icon: String, label: String, sub: String,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                ZStack {
                    Circle().fill(pal.accentSoft).frame(width: 40, height: 40)
                    Image(systemName: icon)
                        .font(.system(size: 19, weight: .medium))
                        .foregroundColor(pal.accent)
                }
                Text(label)
                    .font(TXFont.font(size: 15, weight: .bold))
                    .foregroundColor(pal.text)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 6).padding(.vertical, 14)
            .background(pal.surface)
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
            .shadow(color: pal.cardShadow, radius: 3, y: 1)
            .contentShape(Rectangle())
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel("\(label)，\(sub)")
    }

    // 听歌报告 / 歌单导入导出 / 听歌足迹
    private var toolsRow: some View {
        HStack(spacing: 10) {
            entryCard(icon: "chart.pie", label: "听歌报告", sub: "本地统计") {
                app.go(.report)
            }
            entryCard(icon: "arrow.up.arrow.down", label: "导入导出",
                      sub: "歌单搬家") {
                app.go(.transfer)
            }
            entryCard(icon: "clock.arrow.circlepath", label: "听歌足迹",
                      sub: "\(app.playLog.count) 次") {
                app.go(.footprint)
            }
        }
    }

    // MARK: 我的歌单 / 最近播放 / 听歌排行 Top5 / 我的收藏（未登录）

    private var playlistsSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "我的歌单",
                        note: playlists.isEmpty ? "" : "共 \(playlists.count) 个",
                        actionLabel: "查看全部") {
                app.openTab(.library)
            }
            if playlistsLoading && playlists.isEmpty {
                SkeletonRows(n: 3)
            } else if playlists.isEmpty {
                TXEmptyView(text: "还没有歌单，去每日推荐逛逛")
            } else {
                PlaylistGrid(playlists: Array(playlists.prefix(9)))
            }
        }
    }

    private var recentSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "最近播放", actionLabel: "查看全部") {
                app.go(.recent)
            }
            if auth.isLoggedIn && recentLoading && recentTracks.isEmpty {
                SkeletonRows(n: 4)
            } else if recentTracks.isEmpty {
                TXEmptyView(text: "还没有播放记录，点一首歌开始听")
            } else {
                TrackList(tracks: recentTracks)
            }
        }
    }

    private var recordSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "听歌排行", note: "全部时间",
                        actionLabel: "查看全部") {
                app.go(.record)
            }
            if recordLoading && topRows.isEmpty {
                SkeletonRows(n: 4)
            } else if let err = recordError, topRows.isEmpty {
                ErrorRetryView(message: err) { Task { await load() } }
            } else if topRows.isEmpty {
                TXEmptyView(text: "还没有听歌排行数据")
            } else {
                LazyVStack(spacing: 0) {
                    ForEach(Array(topRows.enumerated()), id: \.offset) { _, row in
                        TrackRow(track: row.0,
                                 list: topRows.map { $0.0 },
                                 meta: "\(row.1) 次")
                    }
                }
            }
        }
    }

    private var collectionSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionHead(title: "我的收藏", note: "\(app.collection.count) 首",
                        actionLabel: "查看全部") {
                app.go(.collection)
            }
            TrackList(tracks: Array(app.collection.prefix(6)))
        }
    }

    @MainActor private func load() async {
        guard auth.isLoggedIn else {
            stats = nil
            playlists = []
            accountRecent = []
            topRows = []
            recordError = nil
            return
        }
        playlistsLoading = playlists.isEmpty
        recentLoading = accountRecent.isEmpty
        recordLoading = topRows.isEmpty
        async let statsTask = try? await MusicAPI.userStats()
        async let playlistsTask = try? await MusicAPI.myPlaylistsAll()
        async let recentTask = try? await MusicAPI.recentSongs(limit: 60)
        stats = (await statsTask) ?? nil
        playlists = (await playlistsTask) ?? []
        accountRecent = (await recentTask) ?? []
        playlistsLoading = false
        recentLoading = false
        await auth.refreshLiked()
        do {
            topRows = Array(try await MusicAPI.userRecord(type: 0).prefix(5))
            recordError = nil
        } catch {
            recordError = error.localizedDescription.isEmpty
                ? "排行拉取失败" : error.localizedDescription
        }
        recordLoading = false
    }
}

struct SimilarView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    var track: Track
    @State private var tracks: [Track] = []
    @State private var loading = false
    @State private var errorText: String?

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: "相似歌曲",
                               subtitle: "和《\(track.title)》— \(track.artist) 味道相近的歌")
                if track.isExternal {
                    TXEmptyView(text: "相似歌曲只支持网易云歌曲，这首是\(track.sourceName)的")
                } else {
                    PlayButtons(onPlayAll: { player.playQueue(tracks, start: 0) },
                                onShuffle: { player.playQueue(tracks, start: 0, shuffle: true) },
                                disabled: tracks.isEmpty)
                        .padding(.top, 20)
                    if loading && tracks.isEmpty {
                        SkeletonRows(n: 8).padding(.top, 16)
                    } else if let err = errorText, tracks.isEmpty {
                        ErrorRetryView(message: err) { Task { await load() } }
                    } else if tracks.isEmpty {
                        TXEmptyView(text: "暂时没有找到相似歌曲")
                    } else {
                        TrackList(tracks: tracks).padding(.top, 8)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(TXPalette.resolve(scheme).bg)
        .task { await load() }
    }

    @MainActor private func load() async {
        guard !track.isExternal else { return }
        loading = true
        defer { loading = false }
        do {
            tracks = try await MusicAPI.similarSongs(id: track.neteaseId)
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "相似歌曲拉取失败" : error.localizedDescription
        }
    }
}

// MARK: - 圣诞歌单（照 ChristmasView：多源聚合 + 网易云歌单现搜）

struct ChristmasView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme
    @State private var songs: [Track] = []
    @State private var playlists: [PlaylistInfo] = []
    @State private var loading = false
    @State private var errorText: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                Button { app.go(nil) } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
                .offset(x: -8)
                .padding(.bottom, 12)
                .accessibilityLabel("返回")
                headerCard
                if loading && songs.isEmpty {
                    SkeletonRows(n: 8).padding(.top, 16)
                } else if let err = errorText, songs.isEmpty {
                    ErrorRetryView(message: err) { Task { await load() } }
                } else if songs.isEmpty {
                    TXEmptyView(text: "圣诞歌曲暂时拉不到，稍后再试")
                } else {
                    TrackList(tracks: songs).padding(.top, 8)
                }
                if !playlists.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        SectionHead(title: "圣诞歌单")
                        PlaylistGrid(playlists: playlists)
                    }
                    .padding(.top, 36)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task { await load() }
    }

    private var headerCard: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                Image(systemName: "gift.fill")
                    .font(.system(size: 20))
                    .foregroundColor(Color(hex: 0xFFD9A0))
                Text("冬至 · 平安夜 · 圣诞")
                    .font(TXFont.font(size: 13, weight: .semibold))
                    .foregroundColor(Color(hex: 0xFFD9A0))
            }
            Text("圣诞歌单")
                .font(TXFont.font(size: 30, weight: .heavy))
                .foregroundColor(.white)
                .padding(.top, 10)
            Text("吃汤圆，咬苹果，听一首圣诞的歌。歌单来自网易云现搜、QQ音乐、酷狗、酷我和B站现场，只收公开可播的版本。")
                .font(TXFont.font(size: 14))
                .foregroundColor(Color.white.opacity(0.8))
                .padding(.top, 8)
            HStack(spacing: 10) {
                Button { player.playQueue(songs, start: 0) } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "play.fill").font(.system(size: 15))
                        Text("播放圣诞歌")
                    }
                    .font(TXFont.font(size: 15, weight: .semibold))
                    .foregroundColor(Color(hex: 0x173D2A))
                    .frame(height: 44).padding(.horizontal, 20)
                    .background(Color.white).clipShape(Capsule())
                }
                .buttonStyle(TXPressStyle())
                .disabled(songs.isEmpty)
                Button { player.playQueue(songs, start: 0, shuffle: true) } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "shuffle").font(.system(size: 15))
                        Text("随机播放")
                    }
                    .font(TXFont.font(size: 15, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(height: 44).padding(.horizontal, 20)
                    .background(Color.white.opacity(0.14))
                    .clipShape(Capsule())
                }
                .buttonStyle(TXPressStyle())
                .disabled(songs.isEmpty)
            }
            .padding(.top, 20)
        }
        .padding(24)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LinearGradient(
            colors: [Color(hex: 0x173D2A), Color(hex: 0x1D5240), Color(hex: 0x5C2320)],
            startPoint: .leading, endPoint: .trailing))
        .clipShape(RoundedRectangle(cornerRadius: TX.radiusLarge))
        .shadow(color: pal.cardShadow, radius: 3, y: 1)
    }

    @MainActor private func load() async {
        loading = true
        defer { loading = false }
        // 圣诞歌曲多源聚合（照 ChristmasView）：各源搜「圣诞」，
        // B站过短音轨过滤、可播优先、按歌名+歌手去重
        var collected: [Track] = []
        var seen = Set<String>()
        await withTaskGroup(of: [Track].self) { group in
            // Apple 试听/YT Music 标灰不参与圣诞聚合
            for src in SourceInfo.all where app.enabledSources.contains(src.id)
                && src.id != "apple" && src.id != "ytmusic" {
                group.addTask {
                    (try? await MusicAPI.search(source: src.id, keyword: "圣诞")) ?? []
                }
            }
            for await tracks in group {
                for t in tracks {
                    if t.source == "bilibili", t.duration > 0, t.duration < 60 {
                        continue
                    }
                    let key = "\(t.title.lowercased())|\(t.artist.lowercased())"
                    if seen.contains(key) { continue }
                    seen.insert(key)
                    collected.append(t)
                }
            }
        }
        songs = collected.sorted { a, b in
            if a.playable != b.playable { return a.playable }
            return a.title < b.title
        }
        if songs.isEmpty {
            errorText = "圣诞歌曲暂时拉不到，稍后再试"
        } else {
            errorText = nil
        }
        let res = try? await MusicAPI.searchNeteaseKind("圣诞歌单", kind: "playlist")
        playlists = res?.playlists ?? []
    }
}

// 收藏副标题（1.0.23）：本地收藏首数 + 总时长，未知时长标「约」
@MainActor
private func collectionSubtitle(_ app: AppState, loggedIn: Bool) -> String {
    let dur = fmtQueueDuration(
        app.collection.reduce(0) { $0 + max(0, $1.duration) },
        approx: app.collection.contains { $0.duration <= 0 })
    let note = "\(app.collection.count) 首" + (dur.isEmpty ? "" : " · \(dur)")
    return loggedIn
        ? "\(note) · 存在这台设备里，不依赖登录"
        : "登录后同步歌单、红心和每日推荐\n本地收藏 \(note) 也在这里"
}

// MARK: - 收藏页（空间版收藏页主内容；标题随登录态/昵称走）

struct CollectionView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var player: Player
    @Environment(\.colorScheme) var scheme

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: app.collectionPageTitle,
                               subtitle: collectionSubtitle(app, loggedIn: auth.isLoggedIn))
                if !auth.isLoggedIn {
                    PillButton(title: "去扫码登录", primary: true) {
                        app.openSettings()
                    }
                    .padding(.top, 16)
                }
                PlayButtons(onPlayAll: { player.playQueue(app.collection, start: 0) },
                            onShuffle: { player.playQueue(app.collection, start: 0, shuffle: true) },
                            disabled: app.collection.isEmpty)
                    .padding(.top, 20)
                if app.collection.isEmpty {
                    TXEmptyView(text: "还没有收藏，搜到喜欢的歌点菜单加进来")
                } else {
                    TrackList(tracks: app.collection).padding(.top, 8)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(TXPalette.resolve(scheme).bg)
    }
}

// 下载/本地注脚（1.0.21）：首数 · 大小 · 总时长，未知时长标「约」
@MainActor
private func downloadsNote(_ downloads: DownloadStore) -> String {
    guard !downloads.items.isEmpty else { return "0 首" }
    let dur = fmtQueueDuration(
        downloads.items.reduce(0) { $0 + max(0, $1.track.duration) },
        approx: downloads.items.contains { $0.track.duration <= 0 })
    return "\(downloads.items.count) 首 · \(fmtSize(downloads.totalSize))"
        + (dur.isEmpty ? "" : " · \(dur)")
}

private func tracksNote(_ tracks: [Track]) -> String {
    let dur = fmtQueueDuration(
        tracks.reduce(0) { $0 + max(0, $1.duration) },
        approx: tracks.contains { $0.duration <= 0 })
    return "\(tracks.count) 首" + (dur.isEmpty ? "" : " · \(dur)")
}

// 收藏 tab（移动端「收藏」；原生额外保留离线下载入口）
struct FavoritesView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                VStack(alignment: .leading, spacing: 0) {
                    PageHeader(title: app.collectionPageTitle,
                               subtitle: collectionSubtitle(app, loggedIn: auth.isLoggedIn))
                    if !auth.isLoggedIn {
                        PillButton(title: "去扫码登录", primary: true) {
                            app.openSettings()
                        }
                        .padding(.top, 16)
                    }
                    PlayButtons(onPlayAll: { player.playQueue(app.collection, start: 0) },
                                onShuffle: { player.playQueue(app.collection, start: 0, shuffle: true) },
                                disabled: app.collection.isEmpty)
                        .padding(.top, 20)
                    if app.collection.isEmpty {
                        TXEmptyView(text: "还没有收藏，搜到喜欢的歌点菜单加进来")
                    } else {
                        TrackList(tracks: app.collection).padding(.top, 8)
                    }
                }
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: "离线下载", note: downloadsNote(downloads),
                                actionLabel: "本地音乐") {
                        app.go(.local)
                    }
                    if downloads.items.isEmpty {
                        TXEmptyView(text: "还没有下载的歌，歌曲菜单里可以下载到本机")
                    } else {
                        TrackList(tracks: downloads.items.map { $0.track })
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
    }
}

// MARK: - 本地音乐（照 LocalView + 原生导入/下载管理）

struct LocalView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @State private var importing = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0) {
                ListHeaderView(title: "本地音乐",
                               subtitle: "把 mp3 / flac 放进听雪文件夹就能播，文件只在本机")
                Button { importing = true } label: {
                    VStack(spacing: 8) {
                        Image(systemName: "square.and.arrow.down")
                            .font(.system(size: 28)).foregroundColor(pal.dim)
                        Text("选择本地音频文件")
                            .font(TXFont.font(size: 15, weight: .medium))
                            .foregroundColor(pal.text)
                        Text("从文件 App 导入，存进听雪文件夹，不上传")
                            .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 28)
                    .background(pal.fill)
                    .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
                    .overlay(RoundedRectangle(cornerRadius: TX.radiusCard)
                        .stroke(pal.border, style: StrokeStyle(lineWidth: 1, dash: [6, 5])))
                }
                .buttonStyle(TXPressStyle())
                .padding(.top, 20)

                if !downloads.localTracks.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        SectionHead(title: "本机文件", note: tracksNote(downloads.localTracks))
                        TrackList(tracks: downloads.localTracks)
                    }
                    .padding(.top, 36)
                }
                VStack(alignment: .leading, spacing: 0) {
                    SectionHead(title: "离线下载", note: downloadsNote(downloads))
                    if downloads.items.isEmpty {
                        TXEmptyView(text: "还没有下载的歌，歌曲菜单里可以下载到本机")
                    } else {
                        PlayButtons(onPlayAll: { player.playQueue(downloads.items.map { $0.track }, start: 0) },
                                    onShuffle: { player.playQueue(downloads.items.map { $0.track }, start: 0, shuffle: true) })
                        ForEach(Array(downloads.items.enumerated()), id: \.offset) { _, item in
                            HStack(spacing: 0) {
                                TrackRow(track: item.track, list: downloads.items.map { $0.track })
                                Button {
                                    downloads.delete(item)
                                    app.toast("已删除下载")
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.system(size: 16))
                                        .foregroundColor(pal.dim)
                                        .frame(width: 40, height: 44)
                                        .contentShape(Rectangle())
                                }
                                .buttonStyle(TXPressStyle())
                                .accessibilityLabel("删除下载 \(item.track.title)")
                            }
                        }
                    }
                }
                .padding(.top, 36)
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .fileImporter(isPresented: $importing,
                      allowedContentTypes: [.audio],
                      allowsMultipleSelection: true) { result in
            switch result {
            case .success(let urls):
                do {
                    let count = try downloads.importFiles(urls)
                    app.toast(count > 0 ? "已导入 \(count) 首本地音乐"
                                        : "没导入成功，换个文件试试")
                } catch {
                    app.toast("导入失败：\(error.localizedDescription)")
                }
            case .failure(let error):
                app.toast("导入失败：\(error.localizedDescription)")
            }
        }
        .onAppear { downloads.scanLocalFiles() }
    }
}

// MARK: - 设置（照 SettingsView：账号/音乐源/音质/后台/氛围/外观/CLI/关于）

struct SettingsView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @State private var stats: MusicAPI.UserStats?
    @State private var netTesting = false
    @State private var netResult: String?

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var bundleVersion: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? ""
        return "\(short)（\(build)）"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 36) {
                PageHeader(title: "设置", showBack: true)
                accountSection
                sourcesSection
                qualitySection
                EqualizerSection()
                EffectsSection()
                backgroundSection
                atmosphereSection
                appearanceSection
                cliSection
                aboutSection
            }
            .padding(.horizontal, 20)
            .padding(.top, TX.pageTopPadding)
            .padding(.bottom, 64)
        }
        .background(pal.bg)
        .task(id: auth.profile?.userId) { await loadStats() }
    }

    @MainActor private func loadStats() async {
        guard auth.isLoggedIn else { stats = nil; return }
        stats = try? await MusicAPI.userStats()
    }

    private func sectionTitle(_ title: String) -> some View {
        Text(title).font(TXFont.section).foregroundColor(pal.text)
            .padding(.bottom, 8)
    }

    private var accountSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("账号")
            if let profile = auth.profile {
                GlassCard(corner: TX.radiusLarge) {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack(spacing: 14) {
                            AvatarImage(url: profile.avatarUrl, size: 56)
                            VStack(alignment: .leading, spacing: 4) {
                                HStack(spacing: 8) {
                                    Text(profile.nickname)
                                        .font(TXFont.font(size: 17, weight: .semibold))
                                        .foregroundColor(pal.text).lineLimit(1)
                                    if let level = stats?.level {
                                        Text("Lv.\(level)")
                                            .font(TXFont.font(size: 11, weight: .bold))
                                            .foregroundColor(pal.accent)
                                            .lineLimit(1)
                                            .fixedSize(horizontal: true, vertical: false)
                                            .padding(.horizontal, 6)
                                            .frame(height: 18)
                                            .background(pal.accentSoft)
                                            .clipShape(Capsule())
                                    }
                                }
                                if let stats = stats {
                                    Text("累计听歌 \(stats.listenSongs) 首 · 关注 \(stats.follows) · 粉丝 \(stats.followeds)")
                                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                        .lineLimit(1)
                                }
                            }
                            Spacer()
                        }
                        if let signature = stats?.signature, !signature.isEmpty {
                            Text(signature)
                                .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                .padding(.top, 10)
                        }
                        PillButton(title: "退出登录") {
                            auth.logout()
                            app.toast("已退出登录")
                        }
                        .padding(.top, 16)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(20)
                }
            } else {
                LoginView()
            }
        }
    }

    private var sourcesSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("音乐源")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    ForEach(Array(SourceInfo.all.enumerated()), id: \.offset) { i, src in
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(src.name)
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text(src.desc)
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                    .lineLimit(2)
                            }
                            Spacer()
                            TXSwitch(isOn: Binding(
                                get: { app.enabledSources.contains(src.id) },
                                set: { on in
                                    if on {
                                        if !app.enabledSources.contains(src.id) {
                                            app.enabledSources.append(src.id)
                                        }
                                    } else if app.enabledSources.count <= 1 {
                                        app.toast("至少留一个音乐源")
                                    } else {
                                        app.enabledSources.removeAll { $0 == src.id }
                                    }
                                }), label: src.name)
                        }
                        .padding(.horizontal, 20)
                        .frame(height: 56)
                        if i < SourceInfo.all.count - 1 {
                            Rectangle().fill(pal.hairline).frame(height: 1)
                                .padding(.horizontal, 20)
                        }
                    }
                }
            }
        }
    }

    private var qualitySection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("播放音质")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 8) {
                        qualityChip(128000, "标准 128k")
                        qualityChip(192000, "较高 192k")
                        qualityChip(320000, "极高 320k")
                        qualityChip(999000, "无损")
                    }
                    Text("实际音质以账号权限为准，下一首歌生效。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .padding(.top, 12)
                }
                .padding(20)
            }
        }
    }

    private func qualityChip(_ value: Int, _ label: String) -> some View {
        Button { app.br = value } label: {
            Text(label)
                .font(TXFont.font(size: 13, weight: .medium))
                .foregroundColor(app.br == value ? pal.text : pal.dim)
                .lineLimit(1).minimumScaleFactor(0.85)
                .padding(.horizontal, 6)
                .frame(maxWidth: .infinity)
                .frame(height: 36)
                .background(app.br == value ? pal.accentSoft : pal.fill)
                .clipShape(Capsule())
        }
        .buttonStyle(TXPressStyle())
    }

    private var backgroundSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("后台播放")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    Text("这是原生 App，切到别的 App、锁屏都会继续播放；锁屏和控制中心可以暂停、切歌、拖进度。")
                        .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20)
                        .padding(.top, 20).padding(.bottom, 14)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    toggleRow(title: "锁屏显示歌词",
                              note: "锁屏副行逐行显示当前歌词",
                              isOn: $app.lockLyricsOn)
                }
            }
        }
    }

    private var atmosphereSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("氛围")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    toggleRow(title: "飘雪与暖光",
                              note: "播放页和首页飘一点雪，配暖黄光点",
                              isOn: $app.snowOn)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    toggleRow(title: "黑胶唱片",
                              note: "播放页封面变成转动的唱片",
                              isOn: $app.vinylOn)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    toggleRow(title: "封面光晕",
                              note: "封面后面透出柔和的呼吸光",
                              isOn: $app.glowOn)
                    Text("歌词海报在播放页底部，可以保存当前歌词成图。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20).padding(.vertical, 14)
                }
            }
        }
    }

    private func toggleRow(title: String, note: String, isOn: Binding<Bool>) -> some View {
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

    private var appearanceSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("外观")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    HStack(spacing: 12) {
                        Text("主题").font(TXFont.font(size: 15, weight: .medium))
                            .foregroundColor(pal.text)
                        Spacer()
                        HStack(spacing: 0) {
                            themeButton(.system, "跟随系统")
                            themeButton(.dark, "深色")
                            themeButton(.light, "浅色")
                        }
                        .padding(4)
                        .background(pal.fill)
                        .clipShape(Capsule())
                    }
                    .padding(.horizontal, 20)
                    .frame(height: 56)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    Button { app.go(.local) } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("本地音乐")
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text("导入 mp3 / flac，离线下载也在这里管")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 16)).foregroundColor(pal.faint)
                        }
                        .padding(.horizontal, 20)
                        .frame(height: 56)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressRowStyle())
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    Button {
                        Task { await runNetTest() }
                    } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(netTesting ? "正在自检…" : "网络自检")
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text(netResult ?? "测网易云和各音乐源能不能连上")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                    .lineLimit(3)
                            }
                            Spacer()
                            if netTesting { ProgressView() }
                        }
                        .padding(.horizontal, 20)
                        .frame(minHeight: 56)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressRowStyle())
                    .disabled(netTesting)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("打开系统设置")
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text("无线数据被关掉时在这里打开")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 16)).foregroundColor(pal.faint)
                        }
                        .padding(.horizontal, 20)
                        .frame(height: 56)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressRowStyle())
                }
            }
        }
    }

    private func themeButton(_ value: AppTheme, _ label: String) -> some View {
        Button { app.theme = value } label: {
            Text(label)
                .font(TXFont.font(size: 13, weight: .medium))
                .foregroundColor(app.theme == value ? pal.text : pal.dim)
                .padding(.horizontal, 12)
                .frame(height: 32)
                .background(app.theme == value ? pal.surface : Color.clear)
                .clipShape(Capsule())
                .shadow(color: app.theme == value ? pal.cardShadow : .clear, radius: 3, y: 1)
        }
        .buttonStyle(TXPressStyle())
    }

    @MainActor private func runNetTest() async {
        netTesting = true
        defer { netTesting = false }
        let rows = await MusicAPI.networkSelfTest()
        netResult = rows.map { "\($0.1 ? "✓" : "✗") \($0.0) \($0.2)" }
            .joined(separator: "\n")
    }

    private var cliSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("关于官方 CLI")
            GlassCard(corner: TX.radiusLarge) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("网易云开放平台有官方命令行工具 @music163/ncm-cli，播放走电脑上的播放器，没法直接给这个 App 用。")
                    Text("想用它需要自己去开放平台申请 AppID 和 PrivateKey；PrivateKey 是密钥，不要填进任何网页或发给别人。")
                    Text("听雪这边继续用扫码登录的账号权限播放，不需要 CLI 也能听。")
                }
                .font(TXFont.font(size: 14))
                .foregroundColor(pal.dim)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
        }
    }

    private var aboutSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionTitle("关于")
            GlassCard(corner: TX.radiusLarge) {
                VStack(spacing: 0) {
                    HStack(spacing: 12) {
                        BrandMark(size: 26).foregroundColor(pal.dim)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("听雪")
                                .font(TXFont.font(size: 15, weight: .semibold))
                                .foregroundColor(pal.text)
                            Text("版本 \(bundleVersion)")
                                .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 20).padding(.vertical, 14)
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    Link(destination: URL(string: "https://www.coolapk.com/u/33918763")!) {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("反馈联系慕容（酷安）")
                                    .font(TXFont.font(size: 15, weight: .medium))
                                    .foregroundColor(pal.text)
                                Text("有问题或建议，去酷安找慕容反馈")
                                    .font(TXFont.font(size: 12)).foregroundColor(pal.dim)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(pal.dim)
                        }
                        .padding(.horizontal, 20).padding(.vertical, 14)
                        .contentShape(Rectangle())
                    }
                    Rectangle().fill(pal.hairline).frame(height: 1)
                        .padding(.horizontal, 20)
                    Text("只播放公开内容和你账号有权播放的歌，不解锁 VIP。登录凭据只存在这台设备的钥匙串里。")
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20).padding(.vertical, 14)
                }
            }
        }
    }
}

// MARK: - 歌曲菜单（照 TrackMenu：下一首/队列/红心/收藏/歌手专辑/评论/相似/MV/收藏到歌单）

struct TrackMenuSheet: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    @Environment(\.dismiss) var dismiss
    var track: Track
    @State private var myPlaylists: [PlaylistInfo] = []
    @State private var playlistFilter = ""
    @State private var downloading = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var hearted: Bool { app.hearted(track) }
    private var inCollection: Bool { app.collection.contains(where: { $0.id == track.id }) }
    private var ownPlaylists: [PlaylistInfo] {
        let own = myPlaylists.filter { $0.mine && !$0.name.contains("喜欢的音乐") }
        let key = playlistFilter.trimmingCharacters(in: .whitespaces).lowercased()
        return key.isEmpty ? own : own.filter { $0.name.lowercased().contains(key) }
    }

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 14) {
                        CoverImage(url: track.cover, size: 56, corner: TX.radiusCover)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(track.title)
                                .font(TXFont.font(size: 17, weight: .semibold))
                                .foregroundColor(pal.text).lineLimit(1)
                            Text(track.album.isEmpty ? track.artist
                                 : "\(track.artist) · \(track.album)")
                                .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                .lineLimit(1)
                            if track.isExternal {
                                Text("\(track.sourceName)歌曲：播放和歌词可以，红心会存进\(app.collectionTitle)。")
                                    .font(TXFont.font(size: 12)).foregroundColor(pal.faint)
                                    .lineLimit(2)
                            }
                        }
                        Spacer()
                    }
                    .padding(.bottom, 16)

                    menuRow(icon: "text.line.first.and.arrowtriangle.forward",
                            label: "下一首播放") {
                        player.appendToQueue(track, next: true)
                        app.toast("《\(track.title)》下一首播放")
                        dismiss()
                    }
                    menuRow(icon: "text.append", label: "加入播放队列") {
                        player.appendToQueue(track)
                        app.toast("《\(track.title)》已加入队列")
                        dismiss()
                    }
                    menuRow(icon: hearted ? "heart.fill" : "heart",
                            label: hearted ? "取消红心" : "红心",
                            accent: hearted) {
                        app.heartToggle(track)
                        dismiss()
                    }
                    menuRow(icon: inCollection ? "star.fill" : "star",
                            label: inCollection ? "移出\(app.collectionTitle)"
                                                : "加入\(app.collectionTitle)",
                            accent: inCollection) {
                        app.toggleCollection(track)
                        dismiss()
                    }
                    if let artistId = track.artistId, artistId != 0, !track.isExternal {
                        menuRow(icon: "person", label: "查看歌手") {
                            dismiss()
                            app.go(.artist(id: artistId, name: track.artist))
                        }
                    }
                    if let albumId = track.neteaseAlbumId, albumId != 0, !track.isExternal {
                        menuRow(icon: "opticaldisc", label: "查看专辑") {
                            dismiss()
                            app.go(.album(id: albumId, name: track.album))
                        }
                    }
                    if !track.isExternal {
                        menuRow(icon: "bubble.left", label: "歌曲评论") {
                            dismiss()
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                app.commentTrack = track
                            }
                        }
                        menuRow(icon: "sparkles", label: "相似歌曲") {
                            dismiss()
                            app.go(.similar(track))
                        }
                        if let mvId = track.mvId, mvId != 0 {
                            menuRow(icon: "play.rectangle", label: "播放 MV") {
                                dismiss()
                                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                    app.mvTrack = track
                                }
                            }
                        }
                    }
                    if player.fmMode && player.current?.id == track.id {
                        menuRow(icon: "hand.thumbsdown", label: "私人 FM 不感兴趣") {
                            dismiss()
                            Task {
                                _ = try? await MusicAPI.fmTrash(id: track.neteaseId)
                                player.next()
                                app.toast("已标记不感兴趣，换一首")
                            }
                        }
                    }
                    if app.menuPlaylistMine, let pid = app.menuPlaylistId,
                       !track.isExternal {
                        menuRow(icon: "trash", label: "从这个歌单移除") {
                            Task { await removeFromPlaylist(pid) }
                        }
                    }
                    if downloads.isDownloaded(track) {
                        menuRow(icon: "arrow.down.circle.fill", label: "已下载（点按删除）",
                                accent: true) {
                            if let item = downloads.item(for: track.id) {
                                downloads.delete(item)
                            }
                            app.toast("已删除下载")
                            dismiss()
                        }
                    } else {
                        menuRow(icon: "arrow.down.circle",
                                label: downloading ? "下载中…" : "下载到本机") {
                            Task { await download() }
                        }
                    }

                    menuRow(icon: "info.circle", label: "歌曲信息") {
                        dismiss()
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            app.infoTrack = track
                        }
                    }

                    if auth.isLoggedIn && !track.isExternal {
                        VStack(alignment: .leading, spacing: 0) {
                            Text("收藏到我的歌单")
                                .font(TXFont.font(size: 15, weight: .semibold))
                                .foregroundColor(pal.text)
                                .padding(.top, 20).padding(.bottom, 10)
                            HStack(spacing: 8) {
                                Image(systemName: "magnifyingglass")
                                    .font(.system(size: 15)).foregroundColor(pal.dim)
                                TextField("搜歌单名", text: $playlistFilter)
                                    .font(TXFont.font(size: 15)).foregroundColor(pal.text)
                            }
                            .padding(.horizontal, 14)
                            .frame(height: 44)
                            .background(pal.fill)
                            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                            if ownPlaylists.isEmpty {
                                Text("没有可收藏的自建歌单")
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                    .padding(.vertical, 16)
                            } else {
                                ForEach(ownPlaylists) { p in
                                    Button { Task { await addToPlaylist(p) } } label: {
                                        HStack(spacing: 12) {
                                            CoverImage(url: p.cover, size: 44, corner: TX.radiusCover)
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(p.name)
                                                    .font(TXFont.song)
                                                    .foregroundColor(pal.text)
                                                    .lineLimit(1)
                                                Text("\(p.trackCount) 首")
                                                    .font(TXFont.sub)
                                                    .foregroundColor(pal.dim)
                                            }
                                            Spacer()
                                            Image(systemName: "plus")
                                                .font(.system(size: 16))
                                                .foregroundColor(pal.accent)
                                        }
                                        .frame(height: 60)
                                        .contentShape(Rectangle())
                                        .overlay(alignment: .bottom) {
                                            Rectangle().fill(pal.hairline).frame(height: 1)
                                        }
                                    }
                                    .buttonStyle(TXPressRowStyle())
                                }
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
                    Button("完成") { dismiss() }
                        .foregroundColor(pal.accent)
                }
            }
        }
        .navigationViewStyle(.stack)
        .task {
            if auth.isLoggedIn && !track.isExternal {
                myPlaylists = (try? await MusicAPI.myPlaylistsAll()) ?? []
            }
        }
    }

    private func menuRow(icon: String, label: String, accent: Bool = false,
                         action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon)
                    .font(.system(size: 19))
                    .foregroundColor(accent ? pal.accent : pal.dim)
                    .frame(width: 28)
                Text(label)
                    .font(TXFont.font(size: 15, weight: .medium))
                    .foregroundColor(accent ? pal.accent : pal.text)
                Spacer()
            }
            .frame(height: 52)
            .contentShape(Rectangle())
            .overlay(alignment: .bottom) {
                Rectangle().fill(pal.hairline).frame(height: 1)
            }
        }
        .buttonStyle(TXPressRowStyle())
    }

    @MainActor private func download() async {
        downloading = true
        defer { downloading = false }
        do {
            try await downloads.download(track)
            app.toast("《\(track.title)》已下载到本机")
            dismiss()
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "下载失败" : error.localizedDescription)
        }
    }

    @MainActor private func removeFromPlaylist(_ pid: Int64) async {
        do {
            _ = try await MusicAPI.removeFromPlaylist(pid: pid, trackId: track.neteaseId)
            app.toast("已从歌单移除")
            app.menuOnRemoved?()
            dismiss()
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "移除失败" : error.localizedDescription)
        }
    }

    @MainActor private func addToPlaylist(_ playlist: PlaylistInfo) async {
        do {
            _ = try await MusicAPI.addToPlaylist(pid: playlist.id, trackId: track.neteaseId)
            app.toast("已收藏到「\(playlist.name)」")
            dismiss()
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "收藏到歌单失败" : error.localizedDescription)
        }
    }
}

// MARK: - 评论（照 CommentsView）

struct CommentsSheet: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.colorScheme) var scheme
    @Environment(\.dismiss) var dismiss
    var track: Track
    @State private var hot: [SongComment] = []
    @State private var latest: [SongComment] = []
    @State private var total = 0
    @State private var loading = false
    @State private var errorText: String?
    @State private var draft = ""
    @State private var posting = false
    @State private var likedIds: Set<Int64> = []

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            VStack(spacing: 0) {
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack(spacing: 12) {
                            CoverImage(url: track.cover, size: 44, corner: TX.radiusCover)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(track.title)
                                    .font(TXFont.font(size: 16, weight: .semibold))
                                    .foregroundColor(pal.text).lineLimit(1)
                                Text(total > 0 ? "\(track.artist) · 共 \(total) 条评论"
                                               : track.artist)
                                    .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                                    .lineLimit(1)
                            }
                            Spacer()
                        }
                        .padding(.bottom, 8)

                        if loading && hot.isEmpty && latest.isEmpty {
                            SkeletonRows(n: 6).padding(.top, 16)
                        } else if let err = errorText, hot.isEmpty && latest.isEmpty {
                            ErrorRetryView(message: err) { Task { await load(reset: true) } }
                        } else {
                            if !hot.isEmpty {
                                SectionHead(title: "热门评论")
                                    .padding(.top, 20)
                                ForEach(hot) { comment in commentRow(comment) }
                            }
                            if !latest.isEmpty {
                                SectionHead(title: "最新评论")
                                    .padding(.top, 28)
                                ForEach(latest) { comment in commentRow(comment) }
                                if latest.count < total {
                                    Button { Task { await load(reset: false) } } label: {
                                        Text("加载更多评论")
                                            .font(TXFont.font(size: 14, weight: .medium))
                                            .foregroundColor(pal.accent)
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 18)
                                    }
                                    .buttonStyle(TXPressStyle())
                                }
                            }
                            if hot.isEmpty && latest.isEmpty {
                                TXEmptyView(text: "还没有评论，来说第一句")
                            }
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 20)
                    .padding(.bottom, 24)
                }
                inputBar
            }
            .background(pal.bg)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("完成") { dismiss() }
                        .foregroundColor(pal.accent)
                }
            }
        }
        .navigationViewStyle(.stack)
        .task { await load(reset: true) }
    }

    private func commentRow(_ comment: SongComment) -> some View {
        HStack(alignment: .top, spacing: 12) {
            AvatarImage(url: comment.avatarUrl, size: 36)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 8) {
                    Text(comment.nickname)
                        .font(TXFont.font(size: 13, weight: .semibold))
                        .foregroundColor(pal.text).lineLimit(1)
                    Text(relativeTime(comment.time))
                        .font(TXFont.font(size: 12)).foregroundColor(pal.faint)
                        .lineLimit(1).fixedSize(horizontal: true, vertical: false)
                    Spacer()
                    Button { Task { await toggleLike(comment) } } label: {
                        HStack(spacing: 4) {
                            Image(systemName: likedIds.contains(comment.id)
                                  ? "hand.thumbsup.fill" : "hand.thumbsup")
                                .font(.system(size: 14))
                            Text("\(comment.likedCount + (likedIds.contains(comment.id) ? 1 : 0))")
                                .font(TXFont.font(size: 12))
                        }
                        .foregroundColor(likedIds.contains(comment.id) ? pal.accent : pal.dim)
                        .lineLimit(1).fixedSize(horizontal: true, vertical: false)
                        .frame(height: 32)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(TXPressStyle())
                    .accessibilityLabel("点赞这条评论")
                }
                if !comment.beReplied.isEmpty {
                    Text(comment.beReplied)
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .padding(.horizontal, 10).padding(.vertical, 6)
                        .background(pal.fill)
                        .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                }
                Text(comment.content)
                    .font(TXFont.font(size: 15)).foregroundColor(pal.text)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            Rectangle().fill(pal.hairline).frame(height: 1)
        }
    }

    private var inputBar: some View {
        HStack(spacing: 10) {
            TextField(auth.isLoggedIn ? "说点什么…" : "扫码登录后可以评论",
                      text: $draft)
                .font(TXFont.font(size: 15))
                .padding(.horizontal, 14)
                .frame(height: 44)
                .background(pal.fill)
                .clipShape(Capsule())
                .disabled(!auth.isLoggedIn || posting)
                .onSubmit { Task { await post() } }
            Button { Task { await post() } } label: {
                Text(posting ? "发布中" : "发布")
                    .font(TXFont.font(size: 15, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(height: 44).padding(.horizontal, 18)
                    .background(pal.accent).clipShape(Capsule())
            }
            .buttonStyle(TXPressStyle())
            .disabled(!auth.isLoggedIn || posting
                      || draft.trimmingCharacters(in: .whitespaces).isEmpty)
            .opacity(draft.trimmingCharacters(in: .whitespaces).isEmpty ? 0.4 : 1)
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .background(pal.surface)
        .overlay(alignment: .top) {
            Rectangle().fill(pal.hairline).frame(height: 1)
        }
    }

    private func relativeTime(_ ms: Double) -> String {
        guard ms > 0 else { return "" }
        let date = Date(timeIntervalSince1970: ms / 1000)
        let diff = Date().timeIntervalSince(date)
        if diff < 60 { return "刚刚" }
        if diff < 3600 { return "\(Int(diff / 60)) 分钟前" }
        if diff < 86400 { return "\(Int(diff / 3600)) 小时前" }
        if diff < 86400 * 30 { return "\(Int(diff / 86400)) 天前" }
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: date)
    }

    @MainActor private func load(reset: Bool) async {
        loading = true
        defer { loading = false }
        do {
            let page = try await MusicAPI.comments(
                id: track.neteaseId, offset: reset ? 0 : latest.count, limit: 20)
            if reset {
                hot = page.hot
                latest = page.comments
                likedIds = Set((page.hot + page.comments)
                    .filter { $0.liked }.map { $0.id })
            } else {
                latest += page.comments
            }
            total = page.total
            errorText = nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "评论拉取失败" : error.localizedDescription
        }
    }

    @MainActor private func post() async {
        let content = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !content.isEmpty else { return }
        posting = true
        defer { posting = false }
        do {
            _ = try await MusicAPI.commentAdd(id: track.neteaseId, content: content)
            draft = ""
            app.toast("评论已发布")
            await load(reset: true)
        } catch {
            app.toast(error.localizedDescription.isEmpty
                      ? "评论发布失败" : error.localizedDescription)
        }
    }

    @MainActor private func toggleLike(_ comment: SongComment) async {
        guard auth.isLoggedIn else {
            app.toast("先扫码登录，才能点赞评论")
            return
        }
        let liking = !likedIds.contains(comment.id)
        if liking { likedIds.insert(comment.id) } else { likedIds.remove(comment.id) }
        do {
            _ = try await MusicAPI.commentLike(songId: track.neteaseId,
                                               commentId: comment.id, like: liking)
        } catch {
            if liking { likedIds.remove(comment.id) } else { likedIds.insert(comment.id) }
            app.toast(error.localizedDescription.isEmpty
                      ? "点赞失败" : error.localizedDescription)
        }
    }
}

// MARK: - MV（照 MvPlayer：黑底、标题、暂停歌曲）

struct MvView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @Environment(\.dismiss) var dismiss
    var track: Track
    @State private var info: MusicAPI.MvInfo?
    @State private var errorText: String?
    @State private var avPlayer: AVPlayer?

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 16) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(info?.name ?? track.title)
                            .font(TXFont.font(size: 18, weight: .bold))
                            .foregroundColor(.white).lineLimit(2)
                        Text("\(info?.artist ?? track.artist)\(info.map { " · \($0.playCount) 次播放" } ?? "")")
                            .font(TXFont.font(size: 13))
                            .foregroundColor(Color.white.opacity(0.7))
                    }
                    Spacer()
                    Button { dismiss() } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 40, height: 40)
                            .background(Color.white.opacity(0.14))
                            .clipShape(Circle())
                    }
                    .buttonStyle(TXPressStyle())
                    .accessibilityLabel("关闭 MV")
                }
                if let avPlayer = avPlayer {
                    VideoPlayer(player: avPlayer)
                        .aspectRatio(16.0 / 9.0, contentMode: .fit)
                        .clipShape(RoundedRectangle(cornerRadius: TX.radiusCover))
                        .onAppear { avPlayer.play() }
                } else if let err = errorText {
                    VStack(spacing: 12) {
                        Text(err)
                            .font(TXFont.font(size: 15))
                            .foregroundColor(Color.white.opacity(0.8))
                            .multilineTextAlignment(.center)
                        Button { Task { await load() } } label: {
                            Text("重试")
                                .font(TXFont.font(size: 15, weight: .semibold))
                                .foregroundColor(.white)
                                .frame(height: 44).padding(.horizontal, 20)
                                .background(Color.rose).clipShape(Capsule())
                        }
                        .buttonStyle(TXPressStyle())
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 48)
                } else {
                    ProgressView()
                        .tint(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 64)
                }
                Text("MV 播放时歌曲会暂停，关掉 MV 点播放继续听歌")
                    .font(TXFont.font(size: 13))
                    .foregroundColor(Color.white.opacity(0.6))
                Spacer()
            }
            .padding(20)
        }
        // 黑底页强制深色外观，状态栏走浅色字不隐形
        .environment(\.colorScheme, .dark)
        .task { await load() }
        .onDisappear {
            avPlayer?.pause()
            avPlayer = nil
        }
    }

    @MainActor private func load() async {
        player.pause()
        guard let mvId = track.mvId, mvId != 0 else {
            errorText = "这首歌没有 MV"
            return
        }
        do {
            let fetched = try await MusicAPI.mvInfo(id: mvId)
            info = fetched
            if let url = URL(string: fetched.url) {
                avPlayer = AVPlayer(url: url)
            } else {
                errorText = "MV 地址拿不到，稍后再试"
            }
            errorText = avPlayer == nil ? errorText : nil
        } catch {
            errorText = error.localizedDescription.isEmpty
                ? "MV 拉取失败" : error.localizedDescription
        }
    }
}
