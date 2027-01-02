import SwiftUI
import UIKit

// 播放页对齐 App.tsx FullPlayer（移动端数值）：氛围底封面 blur+veil 渐变、
// 顶栏 px12、内容 px24、黑胶 min(80vw,342) 在剩余高度里居中、
// 标题块 min(88vw,360) pt12、歌词预览条 mt12 圆角22 毛玻璃、控制 deck px24：
// seek 轨道4 thumb15、控制键居中簇（44/48/64/48/44 gap4）、
// 次级行 icon20+label11 gap3。背景与全 App 同 bg 融为一体。

struct NowPlayingView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.colorScheme) var scheme
    var startLyrics: Bool = false
    var onClose: () -> Void
    @State private var showLyrics: Bool
    @State private var showTrans = true
    @State private var showQueue = false
    @State private var posterItem: PosterItem?
    @State private var posterBusy = false
    @State private var infoTrack: Track?
    @State private var confettiAt: Date?

    init(startLyrics: Bool = false, onClose: @escaping () -> Void) {
        self.startLyrics = startLyrics
        self.onClose = onClose
        _showLyrics = State(initialValue: startLyrics)
    }

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var track: Track? { player.current }

    var body: some View {
        GeometryReader { geo in
            ZStack {
                ambientBackground
                if let track = track {
                    if showLyrics {
                        lyricsPage(track)
                    } else {
                        mainPage(track, height: geo.size.height)
                    }
                } else {
                    VStack(spacing: 16) {
                        topBar(title: "正在播放")
                        Spacer()
                        TXEmptyView(text: "还没有在播的歌，点一首歌开始播放")
                        Spacer()
                    }
                    .padding(.horizontal, 12)
                    .padding(.top, 12)
                }
                // 全局雪只在封面页；歌词页换粒子飘雪（可单独关）
                if app.snowOn && !showLyrics {
                    SnowOverlay().allowsHitTesting(false)
                }
                if showLyrics && app.lyricSnowOn {
                    LyricSnowView().ignoresSafeArea()
                }
                if let confettiAt = confettiAt {
                    ConfettiView(start: confettiAt).ignoresSafeArea()
                }
            }
        }
        .background(pal.bg)
        .sheet(isPresented: $showQueue) {
            QueueView()
                .environmentObject(player)
                .environmentObject(app)
                .environmentObject(auth)
        }
        .sheet(item: $posterItem) { item in
            ShareSheet(items: [item.image])
        }
        .sheet(item: $infoTrack) { track in
            SongInfoSheet(track: track)
                .font(TXFont.body)
                .environmentObject(app)
                .environmentObject(downloads)
        }
    }

    // MARK: 背景（封面放大模糊 + veil）

    private var ambientBackground: some View {
        ZStack {
            pal.bg
            if app.flowBgOn, let cover = track?.cover, !cover.isEmpty {
                CoverFlowBackground(cover: cover)
            }
            if let cover = track?.cover, !cover.isEmpty,
               let url = URL(string: coverURL(cover, size: 600)) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .scaleEffect(1.5)
                .clipped()
                .blur(radius: 64)
                .saturation(1.35)
                .opacity(pal.ambientOpacity)
                // veil 照源码 stops：顶部压一层、中段透出氛围、底部融回 bg
                LinearGradient(
                    stops: [
                        .init(color: pal.playerVeil, location: 0),
                        .init(color: .clear, location: 0.30),
                        .init(color: .clear, location: 0.52),
                        .init(color: pal.bg.opacity(0.72), location: 0.82),
                        .init(color: pal.bg, location: 1),
                    ],
                    startPoint: .top, endPoint: .bottom)
            }
        }
        .ignoresSafeArea()
    }

    // MARK: 顶栏

    private func topBar(title: String) -> some View {
        HStack {
            Button { onClose() } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(pal.dim)
                    .frame(width: 44, height: 44)
                    .background(pal.playerGlass)
                    .overlay(Circle().stroke(pal.playerGlassBorder, lineWidth: 1))
                    .clipShape(Circle())
                    .contentShape(Circle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("收起播放页")
            Spacer()
            Text(title)
                .font(TXFont.font(size: 12, weight: .bold))
                .kerning(2.6)
                .foregroundColor(pal.dim)
            Spacer()
            Button { showLyrics.toggle() } label: {
                HStack(spacing: 4) {
                    Image(systemName: "text.alignleft")
                        .font(.system(size: 15, weight: .semibold))
                    Text("词")
                        .font(TXFont.font(size: 15, weight: .heavy))
                }
                .foregroundColor(showLyrics ? pal.accent : pal.text)
                .frame(height: 44)
                .padding(.horizontal, 14)
                .background(pal.playerGlass)
                .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                .clipShape(Capsule())
                .contentShape(Capsule())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel(showLyrics ? "回到封面" : "看歌词")
        }
        // 顶栏下拉收起（照源码 sheet drag；全屏呈现无系统下拉关闭）
        .gesture(DragGesture(minimumDistance: 24)
            .onEnded { value in
                if value.translation.height > 90 { onClose() }
            })
    }

    // 节日彩蛋：节日当天出现徽章，点它撒彩带（设置可关）
    @ViewBuilder
    private var festivalBadge: some View {
        let fest = festivalBanner()
        if app.festivalFxOn, let greeting = fest.todayGreeting {
            Button {
                confettiAt = Date()
                if let sub = fest.todaySub { app.toast(sub) }
                Task { @MainActor in
                    try? await Task.sleep(nanoseconds: 1_900_000_000)
                    confettiAt = nil
                }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "gift.fill")
                        .font(.system(size: 13, weight: .semibold))
                    Text(greeting)
                        .font(TXFont.font(size: 13, weight: .bold))
                    Text("点我")
                        .font(TXFont.font(size: 11, weight: .medium))
                        .opacity(0.75)
                }
                .foregroundColor(Color(hex: 0xFFD9A0))
                .padding(.horizontal, 14).frame(height: 32)
                .background(LinearGradient(
                    colors: [pal.xmasRed.opacity(0.85),
                             pal.xmasGreen.opacity(0.85)],
                    startPoint: .leading, endPoint: .trailing))
                .clipShape(Capsule())
                .shadow(color: pal.xmasRed.opacity(0.4), radius: 10, y: 4)
            }
            .buttonStyle(TXPressStyle())
            .padding(.top, 2)
            .accessibilityLabel("\(greeting)，点按撒彩带")
        }
    }

    // MARK: 主页

    private func mainPage(_ track: Track, height: CGFloat) -> some View {
        // 黑胶 min(80vw,342)，且不超过剩余高度（源码 100cqh）：顶栏60+
        // 标题块约130+deck约150+间距，预留 362，矮屏自动缩小不重叠
        // 频谱条/节日徽章占的高度从封面预留里扣，矮屏不挤爆
        let extra: CGFloat = (app.spectrumOn ? 36 : 0)
            + (app.festivalFxOn && festivalBanner().todayGreeting != nil
               ? 34 : 0)
        let coverSize = min(min(UIScreen.main.bounds.width * 0.8, 342),
                            max(180, height - 362 - extra))
        let titleWidth = min(UIScreen.main.bounds.width * 0.88, 360)
        return VStack(spacing: 0) {
            topBar(title: "正在播放")
                .padding(.horizontal, 12)
                .padding(.top, 12)
                .padding(.bottom, 4)
            festivalBadge
            // 封面区 flex-1 居中（源码 player-cover-area）
            Spacer(minLength: 8)
            coverArea(track, size: coverSize)
            Spacer(minLength: 8)
            VStack(spacing: 0) {
                titleArea(track)
                if app.spectrumOn {
                    SpectrumBars(playing: player.isPlaying, height: 28)
                        .padding(.top, 8)
                }
                lyricPreview(track)
                    .padding(.top, 12)
            }
            .frame(width: titleWidth)
            .padding(.top, 12)
            controlDeck(track)
        }
    }

    // 控制 deck（源码 px24 pt4 pb12+safe）：seek/控制簇/次级行
    private func controlDeck(_ track: Track) -> some View {
        VStack(spacing: 0) {
            seekBar
            controls
                .padding(.top, 4)
            secondaryRow(track)
                .padding(.top, 4)
        }
        .padding(.horizontal, 24)
        .padding(.top, 4)
        .padding(.bottom, 12)
    }

    private func coverArea(_ track: Track, size: CGFloat) -> some View {
        ZStack {
            if app.glowOn, !track.cover.isEmpty,
               let url = URL(string: coverURL(track.cover, size: 400)) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    }
                }
                .frame(width: size, height: size)
                .clipShape(RoundedRectangle(cornerRadius: 28))
                .blur(radius: 40)
                .saturation(1.45)
                .opacity(player.isPlaying ? 0.55 : 0.3)
                .offset(y: 26)
                .allowsHitTesting(false)
            }
            if app.vinylOn {
                VinylView(track: track, playing: player.isPlaying, size: size,
                          progress: player.duration > 0
                              ? player.currentTime / player.duration : 0)
            } else {
                CoverImage(url: track.cover, size: size, corner: 28)
                    .shadow(color: Color.black.opacity(scheme == .dark ? 0.55 : 0.28),
                            radius: 24, y: 12)
                    .scaleEffect(player.isPlaying ? 1 : 0.94)
                    .animation(.easeInOut(duration: 0.35), value: player.isPlaying)
            }
        }
        .frame(width: size, height: size)
    }

    private func titleArea(_ track: Track) -> some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(track.title)
                    .font(TXFont.font(size: 22, weight: .heavy))
                    .foregroundColor(pal.text)
                    .lineLimit(1)
                Button {
                    if let artistId = track.artistId, artistId != 0,
                       !track.isExternal {
                        onClose()
                        app.go(.artist(id: artistId, name: track.artist))
                    }
                } label: {
                    HStack(spacing: 2) {
                        Text(track.album.isEmpty ? track.artist
                             : "\(track.artist) · \(track.album)")
                            .font(TXFont.font(size: 15, weight: .medium))
                            .foregroundColor(pal.dim)
                            .lineLimit(1)
                        if let artistId = track.artistId, artistId != 0,
                           !track.isExternal {
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(pal.dim)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(TXPressStyle())
            }
            Spacer(minLength: 0)
            Button { app.heartToggle(track) } label: {
                Image(systemName: app.hearted(track) ? "heart.fill" : "heart")
                    .font(.system(size: 20))
                    .foregroundColor(app.hearted(track) ? pal.accent : pal.dim)
                    .frame(width: 44, height: 44)
                    .background(pal.playerGlass)
                    .overlay(Circle().stroke(pal.playerGlassBorder, lineWidth: 1))
                    .clipShape(Circle())
                    .contentShape(Circle())
            }
            .buttonStyle(TXPressStyle())
            .disabled(track.isLocal)
            .opacity(track.isLocal ? 0.3 : 1)
            .accessibilityLabel(app.hearted(track) ? "取消红心" : "红心")
        }
    }

    // 歌词预览条（1.0.11 重做）：真毛玻璃（ultraThinMaterial 模糊氛围底）
    // + playerGlass 渐变染色与顶部高光描边，与背景融合而非平涂色块；
    // 当前行逐字只变文字色（已唱 accent / 正在唱 accentStrong /
    // 未唱 text 38%，照空间版 renderWords），不加任何底色块；
    // 翻译行 dim 中字重、下一行 faint，展开入口是固定宽的柔底胶囊，
    // 文本列优先占宽、单行尾部省略。整条可点，上滑也可展开。
    private func lyricPreview(_ track: Track) -> some View {
        let idx = LyricsParser.currentIndex(lines: player.lyrics,
                                            time: player.currentTime)
        let current = idx >= 0 && idx < player.lyrics.count
            ? player.lyrics[idx] : nil
        let next = idx + 1 < player.lyrics.count ? player.lyrics[idx + 1] : nil
        return Button { showLyrics = true } label: {
            HStack(spacing: 12) {
                previewContent(track, current: current, next: next)
                    .id(current.map { "line-\($0.t)" } ?? "state")
                    .transition(.opacity)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .layoutPriority(1)
                VStack(spacing: 1) {
                    Image(systemName: "chevron.up")
                        .font(.system(size: 13, weight: .bold))
                    Text("歌词")
                        .font(TXFont.font(size: 10, weight: .bold))
                }
                .foregroundColor(pal.accent)
                .frame(width: 40, height: 42)
                .background(pal.accentSoft)
                .clipShape(Capsule())
                .layoutPriority(2)
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 66, alignment: .leading)
            .background(LinearGradient(
                colors: [pal.playerGlass, pal.playerGlass.opacity(0.45)],
                startPoint: .top, endPoint: .bottom))
            .background(.ultraThinMaterial)
            .clipShape(RoundedRectangle(cornerRadius: 22))
            .overlay(RoundedRectangle(cornerRadius: 22)
                .stroke(LinearGradient(
                    colors: [Color.white.opacity(scheme == .dark ? 0.14 : 0.55),
                             pal.playerGlassBorder],
                    startPoint: .top, endPoint: .bottom), lineWidth: 1))
            .shadow(color: Color.black.opacity(scheme == .dark ? 0.30 : 0.10),
                    radius: 18, y: 8)
            .contentShape(RoundedRectangle(cornerRadius: 22))
            .animation(.easeInOut(duration: 0.32), value: idx)
        }
        .buttonStyle(TXPressStyle())
        .simultaneousGesture(DragGesture(minimumDistance: 24)
            .onEnded { value in
                if value.translation.height < -40 { showLyrics = true }
            })
        .accessibilityLabel("打开歌词")
        .accessibilityHint("点按或上滑打开完整歌词")
    }

    @ViewBuilder
    private func previewContent(_ track: Track, current: LyricLine?,
                                next: LyricLine?) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            if track.isLocal {
                previewLine("本地音乐没有在线歌词", dim: true)
                previewSub("点开看看歌词页", emphasized: false)
            } else if player.lyricsLoading {
                // 骨架条照空间版 loading 态，不用文字占位
                Capsule().fill(pal.fill)
                    .frame(width: 176, height: 16)
                    .padding(.vertical, 2)
                Capsule().fill(pal.fill)
                    .frame(width: 104, height: 12)
                    .padding(.vertical, 2)
            } else if player.lyricsError != nil {
                previewLine("歌词拉取失败", dim: true)
                previewSub("点开重试", emphasized: false)
            } else if player.lyrics.isEmpty {
                previewLine("这首歌没有歌词", dim: true)
                previewSub("没有词，也一样好听", emphasized: false)
            } else if LyricsParser.isInstrumental(player.lyrics) {
                previewLine("纯音乐，请欣赏", dim: true)
                previewSub("没有词，也一样好听", emphasized: false)
            } else if let current = current {
                previewWords(current)
                    .font(TXFont.font(size: app.bigLyricsOn ? 21 : 17,
                                      weight: .bold))
                    .lineLimit(1)
                    .truncationMode(.tail)
                    .minimumScaleFactor(0.88)
                if showTrans, let trans = current.trans, !trans.isEmpty {
                    previewSub(trans, emphasized: true)
                } else {
                    previewSub(next?.text ?? " ", emphasized: false)
                }
            } else {
                previewLine("前奏中…", dim: false)
                previewSub(player.lyrics.first?.text ?? " ", emphasized: false)
            }
        }
    }

    /// 当前行逐字文字色：已唱 accent、正在唱 accentStrong、
    /// 未唱压到 text 38%（空间版 opacity .35 量级），无底色高亮。
    private func previewWords(_ line: LyricLine) -> Text {
        guard let words = line.words, !words.isEmpty else {
            return Text(line.text).foregroundColor(pal.text)
        }
        return words.reduce(Text("")) { acc, w in
            let color: Color = player.currentTime >= w.t + w.d
                ? pal.accent
                : player.currentTime >= w.t
                    ? pal.accentStrong
                    : pal.text.opacity(0.38)
            return acc + Text(w.text).foregroundColor(color)
        }
    }

    private func previewLine(_ text: String, dim: Bool) -> some View {
        Text(text)
            .font(TXFont.font(size: app.bigLyricsOn ? (dim ? 19 : 21)
                                  : (dim ? 16 : 17),
                              weight: dim ? .semibold : .bold))
            .foregroundColor(dim ? pal.dim : pal.text)
            .lineLimit(1)
            .truncationMode(.tail)
            .minimumScaleFactor(0.88)
    }

    private func previewSub(_ text: String, emphasized: Bool) -> some View {
        Text(text)
            .font(TXFont.font(size: app.bigLyricsOn ? 15 : 13,
                              weight: emphasized ? .medium : .regular))
            .foregroundColor(emphasized ? pal.dim : pal.faint)
            .lineLimit(1)
            .truncationMode(.tail)
            .minimumScaleFactor(0.9)
    }

    // MARK: seek

    private var seekBar: some View {
        SeekBar(current: player.currentTime,
                duration: max(player.duration, track?.duration ?? 0)) { t in
            player.seek(to: t)
        }
    }

    // MARK: 控制区

    private var controls: some View {
        // 居中簇 gap4：模式44/上一首48/播放64(mx6)/下一首48/队列44
        HStack(spacing: 4) {
            Button { player.cycleMode() } label: {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: player.mode == .shuffle ? "shuffle" : "repeat")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(player.mode == .sequence ? pal.dim : pal.accent)
                        .frame(width: 44, height: 44)
                    if player.mode == .repeatOne {
                        Text("1")
                            .font(TXFont.font(size: 10, weight: .heavy))
                            .foregroundColor(pal.accent)
                            .padding(.top, 6).padding(.trailing, 6)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("播放模式：\(player.mode.label)")
            Button { player.prev() } label: {
                Image(systemName: "backward.fill")
                    .font(.system(size: 30))
                    .foregroundColor(pal.text)
                    .frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("上一首")
            Button { player.toggle() } label: {
                ZStack {
                    Circle()
                        .fill(LinearGradient(
                            colors: [pal.accentStrong, pal.accent],
                            startPoint: .topLeading, endPoint: .bottomTrailing))
                        .frame(width: 64, height: 64)
                        .shadow(color: pal.accent.opacity(0.45), radius: 14, y: 6)
                    if player.isLoading {
                        ProgressView().tint(.white)
                    } else {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 30))
                            .foregroundColor(.white)
                            .offset(x: player.isPlaying ? 0 : 2)
                    }
                }
                .contentShape(Circle())
            }
            .buttonStyle(TXPressStyle())
            .padding(.horizontal, 6)
            .accessibilityLabel(player.isPlaying ? "暂停" : "播放")
            Button { player.next() } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: 30))
                    .foregroundColor(pal.text)
                    .frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("下一首")
            Button { showQueue = true } label: {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: "list.bullet")
                        .font(.system(size: 21, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 44, height: 44)
                    if player.queue.count > 0 {
                        Text(player.queue.count > 999 ? "999+" : "\(player.queue.count)")
                            .font(TXFont.font(size: 9, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 4)
                            .frame(height: 14)
                            .background(pal.accent).clipShape(Capsule())
                            .offset(x: -2, y: 6)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("播放队列，共 \(player.queue.count) 首")
        }
        .frame(maxWidth: .infinity)
    }

    // MARK: 次级按钮行

    private func secondaryRow(_ track: Track) -> some View {
        // 评论/相似/MV/音质只对网易云在线歌（照源码）；海报/倍速/睡眠常驻
        let showOnline = !track.isExternal && !track.isLocal
        return HStack(alignment: .top, spacing: 0) {
            if showOnline {
                secondary(icon: "bubble.left", label: "评论") {
                    onClose()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                        app.commentTrack = track
                    }
                }
                secondary(icon: "sparkles", label: "相似") {
                    onClose()
                    app.go(.similar(track))
                }
                if let mvId = track.mvId, mvId != 0 {
                    secondary(icon: "play.rectangle", label: "MV") {
                        onClose()
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            app.mvTrack = track
                        }
                    }
                }
                Menu {
                    ForEach([(128000, "标准 128k"), (192000, "较高 192k"),
                             (320000, "极高 320k"), (999000, "无损")], id: \.0) { item in
                        Button {
                            app.br = item.0
                            app.toast("音质切到\(item.1)，下一首生效")
                        } label: {
                            if app.br == item.0 {
                                Label(item.1, systemImage: "checkmark")
                            } else {
                                Text(item.1)
                            }
                        }
                    }
                } label: {
                    secondaryLabel(icon: "chart.bar", label: qualityLabel)
                }
            }
            secondary(icon: "info.circle", label: "信息") {
                infoTrack = track
            }
            secondary(icon: "photo", label: posterBusy ? "生成中" : "海报") {
                Task { await makePoster(track) }
            }
            Button { cycleRate() } label: {
                VStack(spacing: 3) {
                    Text(rateText)
                        .font(TXFont.font(size: 15, weight: .heavy))
                        .frame(height: 20)
                    Text("倍速")
                        .font(TXFont.font(size: 11, weight: .semibold))
                        .lineLimit(1).minimumScaleFactor(0.8)
                }
                .foregroundColor(player.rate != 1 ? pal.accent : pal.dim)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 4)
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("播放速度 \(rateText)，点击切换")
            Menu {
                // 睡眠定时剩余（1.0.20）：菜单顶部如实显示当前状态
                if player.sleepAfterTrack {
                    Button("播完这首就停") {}.disabled(true)
                } else if player.sleepEnd != nil {
                    Button("还剩 \(sleepLabel)") {}.disabled(true)
                }
                Button("关闭") { player.setSleep(minutes: 0) }
                Button("15 分钟后停") { player.setSleep(minutes: 15) }
                Button("30 分钟后停") { player.setSleep(minutes: 30) }
                Button("45 分钟后停") { player.setSleep(minutes: 45) }
                Button("60 分钟后停") { player.setSleep(minutes: 60) }
                Button("播完这首停") { player.setSleep(minutes: -1) }
            } label: {
                secondaryLabel(icon: "clock", label: sleepLabel,
                               active: player.sleepEnd != nil || player.sleepAfterTrack)
            }
        }
    }

    private var qualityLabel: String {
        switch app.br {
        case 128000: return "128k"
        case 192000: return "192k"
        case 999000: return "无损"
        default: return "320k"
        }
    }

    private var rateText: String {
        let r = player.rate
        return (r == r.rounded() ? String(format: "%.0f", r)
                : String(format: "%g", r)) + "×"
    }

    private var sleepLabel: String {
        if player.sleepAfterTrack { return "播完这首" }
        if let end = player.sleepEnd {
            let secs = max(0, Int(end.timeIntervalSinceNow.rounded(.up)))
            return String(format: "%d:%02d", secs / 60, secs % 60)
        }
        return "睡眠"
    }

    private func cycleRate() {
        let rates = [1.0, 1.25, 1.5, 2.0, 0.75]
        let i = rates.firstIndex(of: player.rate) ?? 0
        player.rate = rates[(i + 1) % rates.count]
        app.toast("播放速度 \(String(format: "%.2gx", player.rate))")
    }

    private func secondary(icon: String, label: String, active: Bool = false,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            secondaryLabel(icon: icon, label: label, active: active)
        }
        .buttonStyle(TXPressStyle())
    }

    private func secondaryLabel(icon: String, label: String,
                                active: Bool = false) -> some View {
        VStack(spacing: 3) {
            Image(systemName: icon)
                .font(.system(size: 19))
                .frame(height: 20)
            Text(label)
                .font(TXFont.font(size: 11, weight: .semibold))
                .lineLimit(1).minimumScaleFactor(0.8)
        }
        .foregroundColor(active ? pal.accent : pal.dim)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    // MARK: 歌词页

    private func lyricsPage(_ track: Track) -> some View {
        VStack(spacing: 0) {
            topBar(title: "正在播放")
                .padding(.horizontal, 12)
                .padding(.top, 12)
                .padding(.bottom, 4)
            HStack(spacing: 12) {
                CoverImage(url: track.cover, size: 44, corner: TX.radiusCover)
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title)
                        .font(TXFont.font(size: 17, weight: .bold))
                        .foregroundColor(pal.text).lineLimit(1)
                    Text(track.artist)
                        .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                Button { app.bigLyricsOn.toggle() } label: {
                    Text("大字")
                        .font(TXFont.font(size: 14, weight: .bold))
                        .foregroundColor(app.bigLyricsOn ? pal.accent : pal.dim)
                        .frame(height: 36)
                        .padding(.horizontal, 14)
                        .background(pal.playerGlass)
                        .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                        .clipShape(Capsule())
                        .contentShape(Capsule())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel(app.bigLyricsOn ? "关闭大字歌词" : "开启大字歌词")
                if player.lyrics.contains(where: { !($0.trans ?? "").isEmpty }) {
                    Button { showTrans.toggle() } label: {
                        Text("译")
                            .font(TXFont.font(size: 14, weight: .bold))
                            .foregroundColor(showTrans ? pal.accent : pal.dim)
                            .frame(height: 36)
                            .padding(.horizontal, 14)
                            .background(pal.playerGlass)
                            .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                            .clipShape(Capsule())
                            .contentShape(Capsule())
                    }
                    .buttonStyle(TXPressStyle())
                    .accessibilityLabel(showTrans ? "隐藏翻译" : "显示翻译")
                }
            }
            .padding(.horizontal, 24)
            .padding(.top, 4)
            .padding(.bottom, 8)

            if player.lyricsLoading {
                Spacer()
                ProgressView()
                Spacer()
            } else if player.lyrics.isEmpty {
                Spacer()
                TXEmptyView(text: player.lyricsError
                            ?? (track.isLocal ? "本地文件没有歌词" : "暂无歌词"))
                Spacer()
            } else {
                LyricsView(lines: player.lyrics,
                           currentTime: player.currentTime,
                           showTrans: showTrans,
                           bigMode: app.bigLyricsOn) { t in
                    player.seek(to: t)
                }
                .padding(.horizontal, 20)
            }

            controlDeck(track)
        }
    }

    // MARK: 歌词海报 1080×1440

    @MainActor private func makePoster(_ track: Track) async {
        posterBusy = true
        defer { posterBusy = false }
        var coverImage: UIImage?
        if !track.cover.isEmpty, let url = URL(string: coverURL(track.cover, size: 800)),
           let (data, _) = try? await URLSession.shared.data(from: url) {
            coverImage = UIImage(data: data)
        }
        let idx = LyricsParser.currentIndex(lines: player.lyrics,
                                            time: player.currentTime)
        let line = idx >= 0 && idx < player.lyrics.count
            ? player.lyrics[idx].text : track.title
        let trans = idx >= 0 && idx < player.lyrics.count
            ? (player.lyrics[idx].trans ?? "") : ""
        let size = CGSize(width: 1080, height: 1440)
        let renderer = UIGraphicsImageRenderer(size: size)
        let image = renderer.image { ctx in
            let cg = ctx.cgContext
            UIColor(red: 0x0F / 255, green: 0x10 / 255, blue: 0x13 / 255, alpha: 1)
                .setFill()
            cg.fill(CGRect(origin: .zero, size: size))
            if let coverImage = coverImage {
                coverImage.draw(in: CGRect(x: -240, y: -240,
                                           width: 1560, height: 1560),
                                blendMode: .normal, alpha: 0.45)
                UIColor.black.withAlphaComponent(0.45).setFill()
                cg.fill(CGRect(origin: .zero, size: size))
                let coverRect = CGRect(x: 140, y: 150, width: 800, height: 800)
                let path = UIBezierPath(roundedRect: coverRect, cornerRadius: TX.radiusCover)
                cg.saveGState()
                path.addClip()
                coverImage.draw(in: coverRect)
                cg.restoreGState()
            }
            let white = UIColor.white
            let dim = UIColor.white.withAlphaComponent(0.65)
            func drawText(_ text: String, y: CGFloat, font: UIFont,
                          color: UIColor) {
                let style = NSMutableParagraphStyle()
                style.alignment = .center
                style.lineBreakMode = .byTruncatingTail
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: font, .foregroundColor: color,
                    .paragraphStyle: style,
                ]
                (text as NSString).draw(
                    in: CGRect(x: 90, y: y, width: 900, height: 160),
                    withAttributes: attrs)
            }
            drawText(line, y: 1030,
                     font: TXFont.uiFont(size: 52, weight: .bold), color: white)
            if !trans.isEmpty {
                drawText(trans, y: 1140,
                         font: TXFont.uiFont(size: 34),
                         color: dim)
            }
            drawText("\(track.title) — \(track.artist)", y: 1280,
                     font: TXFont.uiFont(size: 32, weight: .medium), color: dim)
            drawText("听雪", y: 1350,
                     font: TXFont.uiFont(size: 28, weight: .semibold),
                     color: UIColor(red: 0xF4 / 255, green: 0x3F / 255,
                                    blue: 0x5E / 255, alpha: 1))
        }
        posterItem = PosterItem(image: image)
    }
}

struct PosterItem: Identifiable {
    let id = UUID()
    var image: UIImage
}

struct ShareSheet: UIViewControllerRepresentable {
    var items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

// MARK: - Seek 条（轨道 4、thumb 15、时间 12、右侧负剩余）

struct SeekBar: View {
    @Environment(\.colorScheme) var scheme
    var current: Double
    var duration: Double
    var onSeek: (Double) -> Void
    @State private var dragValue: Double?

    private var pal: TXPalette { TXPalette.resolve(scheme) }
    private var shown: Double { dragValue ?? current }
    private var fraction: CGFloat {
        duration > 0 ? CGFloat(min(1, max(0, shown / duration))) : 0
    }

    var body: some View {
        VStack(spacing: -2) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(pal.text.opacity(0.16)).frame(height: 4)
                    Capsule()
                        .fill(LinearGradient(colors: [pal.accent, pal.accentStrong],
                                             startPoint: .leading,
                                             endPoint: .trailing))
                        .frame(width: geo.size.width * fraction, height: 4)
                    Circle()
                        .fill(Color.white)
                        .frame(width: 15, height: 15)
                        .shadow(color: pal.accent.opacity(0.5), radius: 5, y: 1)
                        .offset(x: geo.size.width * fraction - 7.5)
                }
                .frame(height: 30)
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            guard duration > 0 else { return }
                            let f = min(1, max(0, value.location.x / geo.size.width))
                            dragValue = Double(f) * duration
                        }
                        .onEnded { _ in
                            if let dragValue = dragValue {
                                onSeek(dragValue)
                            }
                            dragValue = nil
                        })
            }
            .frame(height: 30)
            HStack {
                Text(fmtTime(shown))
                Spacer()
                Text(duration > 0 ? "-\(fmtTime(max(0, duration - shown)))"
                                  : fmtTime(duration))
            }
            .font(TXFont.font(size: 12, weight: .medium))
            .foregroundColor(pal.dim)
        }
    }
}

// MARK: - 播放队列（照队列抽屉：行高 56、当前 accentSoft、上移/下移/移除、清空）

struct QueueView: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    @Environment(\.dismiss) var dismiss
    @State private var showCount = 100
    @State private var didLocateCurrent = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    // 1.0.19：队列总时长（已知时长累加，有未知标「约」）
    private var queueSubtitle: String {
        let total = player.queue.reduce(0) { $0 + max(0, $1.duration) }
        let dur = fmtQueueDuration(total,
                                   approx: player.queue.contains { $0.duration <= 0 })
        return "\(player.queue.count) 首 · \(player.mode.label)"
            + (dur.isEmpty ? "" : " · \(dur)")
    }

    // 后面剩余首数+时长（1.0.24/1.0.25）：当前歌之后还有几首、
    // 还要播多久，未知时长标「约」，末首/无当前歌返回空不显示
    private var remainingText: String {
        guard player.index >= 0, player.index < player.queue.count - 1
        else { return "" }
        let upcoming = Array(player.queue.dropFirst(player.index + 1))
        let dur = fmtDuration(upcoming.reduce(0) { $0 + max(0, $1.duration) },
                              approx: upcoming.contains { $0.duration <= 0 })
        return "后面还有 \(upcoming.count) 首" + (dur.isEmpty ? "" : " · \(dur)")
    }

    private func queueAction(_ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(TXFont.font(size: 14, weight: .medium))
                .foregroundColor(pal.accent)
                .frame(height: 36)
                .padding(.horizontal, 7)
                .contentShape(Rectangle())
        }
        .buttonStyle(TXPressStyle())
    }

    var body: some View {
        NavigationView {
            ScrollViewReader { proxy in
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .firstTextBaseline) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("播放队列")
                                .font(TXFont.font(size: 17, weight: .bold))
                                .foregroundColor(pal.text)
                            Text(queueSubtitle)
                                .font(TXFont.font(size: 13)).foregroundColor(pal.dim)
                        }
                        Spacer()
                        if !player.queue.isEmpty {
                            Button {
                                player.clearQueue()
                                app.toast("队列已清空")
                            } label: {
                                Text("清空")
                                    .font(TXFont.font(size: 14, weight: .medium))
                                    .foregroundColor(pal.accent)
                                    .frame(height: 40)
                                    .padding(.horizontal, 12)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(TXPressStyle())
                        }
                    }
                    .padding(.bottom, 8)

                    // 队列整理操作单独一行（1.0.23，1.0.24 左侧加后面剩余首数）：
                    // 倒序/打乱/去重/清已播/清后续右对齐，
                    // 不再和标题挤同一行
                    if player.queue.count > 1 {
                        HStack(spacing: 0) {
                            // 后面剩余首数+时长（1.0.25）：单行省略，
                            // 窄屏不挤右侧操作按钮
                            if !remainingText.isEmpty {
                                Text(remainingText)
                                    .font(TXFont.font(size: 12))
                                    .foregroundColor(pal.dim)
                                    .lineLimit(1)
                                    .truncationMode(.tail)
                                    .padding(.leading, 8)
                            }
                            Spacer(minLength: 4)
                            queueAction("倒序") {
                                player.reverseQueue()
                                app.toast("队列已倒序")
                            }
                            // 打乱至少 3 首才有意义（当前歌原位，其余打乱）
                            if player.queue.count > 2 {
                                queueAction("打乱") {
                                    player.shuffleQueue()
                                    app.toast("队列已打乱，当前歌没动")
                                }
                            }
                            // 有重复才露出去重（1.0.21）
                            if Set(player.queue.map { $0.id }).count != player.queue.count {
                                queueAction("去重") {
                                    let removed = player.dedupeQueue()
                                    if removed > 0 { app.toast("已移除 \(removed) 首重复") }
                                }
                            }
                            // 当前歌之前有已播曲目才露出清已播（1.0.23）
                            if player.index > 0 {
                                queueAction("清已播") {
                                    let removed = player.clearPlayed()
                                    if removed > 0 { app.toast("已清掉 \(removed) 首已播") }
                                }
                            }
                            // 当前歌之后有曲目才露出清后续（1.0.24）
                            if player.index >= 0 && player.index < player.queue.count - 1 {
                                queueAction("清后续") {
                                    let removed = player.clearUpcoming()
                                    if removed > 0 { app.toast("已清掉后面 \(removed) 首") }
                                }
                            }
                        }
                        .padding(.bottom, 4)
                    }

                    if player.queue.isEmpty {
                        TXEmptyView(text: "队列是空的，点任意一首歌开始")
                    } else {
                        ForEach(Array(player.queue.prefix(showCount).enumerated()),
                                id: \.offset) { i, track in
                            queueRow(i, track).id(i)
                        }
                        if player.queue.count > showCount {
                            Button { showCount += 100 } label: {
                                Text("显示更多（还有 \(player.queue.count - showCount) 首）")
                                    .font(TXFont.font(size: 14, weight: .medium))
                                    .foregroundColor(pal.accent)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 18)
                            }
                            .buttonStyle(TXPressStyle())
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
            .onAppear {
                // 打开队列直接定位当前歌（1.0.20）：先扩到包含当前下标再滚过去
                guard !didLocateCurrent, player.queue.indices.contains(player.index)
                else { return }
                didLocateCurrent = true
                if showCount <= player.index { showCount = player.index + 20 }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
                    proxy.scrollTo(player.index, anchor: .center)
                }
            }
            }
        }
        .navigationViewStyle(.stack)
    }

    private func queueRow(_ i: Int, _ track: Track) -> some View {
        let isCurrent = i == player.index
        return HStack(spacing: 12) {
            Button { player.jump(to: i) } label: {
                HStack(spacing: 12) {
                    CoverImage(url: track.cover, size: 44, corner: TX.radiusCover)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(track.title)
                            .font(isCurrent
                                  ? TXFont.font(size: 15, weight: .semibold) : TXFont.song)
                            .foregroundColor(isCurrent ? pal.accent : pal.text)
                            .lineLimit(1)
                        // 歌手后带单曲时长（1.0.25），未知不显示不编造
                        Text(track.artist + (track.duration > 0
                             ? " · \(fmtTime(track.duration))" : ""))
                            .font(TXFont.sub).foregroundColor(pal.dim)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                    // 当前歌状态标识（1.0.25）：暂停/加载时也不只靠高亮猜
                    if isCurrent {
                        Text(player.isLoading ? "加载中"
                             : (player.isPlaying ? "正在播放" : "已暂停"))
                            .font(TXFont.font(size: 11, weight: .bold))
                            .foregroundColor(pal.accent)
                            .lineLimit(1)
                            .padding(.horizontal, 8).padding(.vertical, 3)
                            .background(pal.accentSoft)
                            .clipShape(Capsule())
                    }
                    if isCurrent && player.isPlaying {
                        EqBars()
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressRowStyle())
            HStack(spacing: 0) {
                queueButton(icon: "chevron.up", label: "上移") {
                    player.moveInQueue(from: i, to: i - 1)
                }
                queueButton(icon: "chevron.down", label: "下移") {
                    player.moveInQueue(from: i, to: i + 1)
                }
                queueButton(icon: "xmark", label: "移出队列") {
                    player.removeAt(i)
                }
            }
        }
        .padding(.horizontal, 4)
        .frame(height: 56)
        .background(isCurrent ? pal.accentSoft : Color.clear)
        .clipShape(RoundedRectangle(cornerRadius: isCurrent ? TX.radiusCover : 0))
        .overlay(alignment: .bottom) {
            Rectangle().fill(pal.hairline).frame(height: 1)
                .opacity(isCurrent ? 0 : 1)
        }
    }

    private func queueButton(icon: String, label: String,
                             action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(pal.dim)
                .frame(width: 36, height: 40)
                .contentShape(Rectangle())
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel(label)
    }
}
