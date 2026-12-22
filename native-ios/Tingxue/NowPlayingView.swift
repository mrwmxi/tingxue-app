import SwiftUI
import UIKit

// 播放页对齐 App.tsx FullPlayer：封面模糊氛围底、player-glass 控件、
// 封面 min(80vw,342) 圆角 28、标题 22 extrabold、歌词预览卡、
// seek 轨道 4 thumb 15、播放键 64 play-core 渐变、次级按钮行
// （评论/相似/MV/音质/海报/倍速/睡眠）。

struct NowPlayingView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var player: Player
    @EnvironmentObject var auth: AuthStore
    @Environment(\.colorScheme) var scheme
    var startLyrics: Bool = false
    var onClose: () -> Void
    @State private var showLyrics: Bool
    @State private var showTrans = true
    @State private var showQueue = false
    @State private var posterItem: PosterItem?
    @State private var posterBusy = false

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
                    .padding(.horizontal, 20)
                    .padding(.top, 12)
                }
                if app.snowOn {
                    SnowOverlay().allowsHitTesting(false)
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
    }

    // MARK: 背景（封面放大模糊 + veil）

    private var ambientBackground: some View {
        ZStack {
            pal.bg
            if let cover = track?.cover, !cover.isEmpty,
               let url = URL(string: coverURL(cover, size: 600)) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
                .blur(radius: 60)
                .saturation(1.35)
                .opacity(pal.ambientOpacity)
            }
            LinearGradient(
                colors: [pal.playerVeil, pal.bg.opacity(0.72)],
                startPoint: .top, endPoint: .bottom)
        }
        .ignoresSafeArea()
    }

    // MARK: 顶栏

    private func topBar(title: String) -> some View {
        HStack {
            Button { onClose() } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundColor(pal.text)
                    .frame(width: 44, height: 44)
                    .background(pal.playerGlass)
                    .overlay(Circle().stroke(pal.playerGlassBorder, lineWidth: 1))
                    .clipShape(Circle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("收起播放页")
            Spacer()
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .kerning(2.6)
                .foregroundColor(pal.dim)
            Spacer()
            Button { showLyrics.toggle() } label: {
                Text("词")
                    .font(.system(size: 15, weight: .heavy))
                    .foregroundColor(showLyrics ? pal.accent : pal.text)
                    .frame(height: 44)
                    .padding(.horizontal, 16)
                    .background(pal.playerGlass)
                    .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                    .clipShape(Capsule())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel(showLyrics ? "回到封面" : "看歌词")
        }
    }

    // MARK: 主页

    private func mainPage(_ track: Track, height: CGFloat) -> some View {
        let coverSize = min(min(UIScreen.main.bounds.width * 0.8, 342),
                            max(200, height * 0.38))
        return VStack(spacing: 0) {
            topBar(title: "正在播放")
            Spacer(minLength: 12)
            coverArea(track, size: coverSize)
            Spacer(minLength: 16)
            titleArea(track)
            lyricPreview(track)
                .padding(.top, 16)
            Spacer(minLength: 12)
            seekBar
            controls
                .padding(.top, 8)
            secondaryRow(track)
                .padding(.top, 14)
        }
        .padding(.horizontal, 20)
        .padding(.top, 12)
        .padding(.bottom, 20)
    }

    private func coverArea(_ track: Track, size: CGFloat) -> some View {
        ZStack {
            if app.glowOn {
                Circle()
                    .fill(pal.accent.opacity(scheme == .dark ? 0.28 : 0.18))
                    .frame(width: size * 0.92, height: size * 0.92)
                    .blur(radius: 48)
            }
            if app.vinylOn {
                VinylView(track: track, playing: player.isPlaying, size: size)
            } else {
                CoverImage(url: track.cover, size: size, corner: TX.radiusLarge)
                    .shadow(color: Color.black.opacity(scheme == .dark ? 0.55 : 0.28),
                            radius: 24, y: 12)
                    .scaleEffect(player.isPlaying ? 1 : 0.94)
                    .animation(.easeInOut(duration: 0.35), value: player.isPlaying)
            }
        }
        .frame(width: size, height: size)
    }

    private func titleArea(_ track: Track) -> some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(track.title)
                    .font(.system(size: 22, weight: .heavy))
                    .foregroundColor(pal.text)
                    .lineLimit(1)
                Button {
                    if let artistId = track.artistId, artistId != 0,
                       !track.isExternal {
                        onClose()
                        app.go(.artist(id: artistId, name: track.artist))
                    }
                } label: {
                    Text(track.album.isEmpty ? track.artist
                         : "\(track.artist) · \(track.album)")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(pal.dim)
                        .lineLimit(1)
                }
                .buttonStyle(TXPressStyle())
            }
            Spacer()
            Button { app.heartToggle(track) } label: {
                Image(systemName: app.hearted(track) ? "heart.fill" : "heart")
                    .font(.system(size: 19))
                    .foregroundColor(app.hearted(track) ? pal.accent : pal.text)
                    .frame(width: 44, height: 44)
                    .background(pal.playerGlass)
                    .overlay(Circle().stroke(pal.playerGlassBorder, lineWidth: 1))
                    .clipShape(Circle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel(app.hearted(track) ? "取消红心" : "红心")
        }
        .frame(maxWidth: 360)
    }

    private func lyricPreview(_ track: Track) -> some View {
        let idx = LyricsParser.currentIndex(lines: player.lyrics,
                                            time: player.currentTime)
        let current = idx >= 0 && idx < player.lyrics.count
            ? player.lyrics[idx] : nil
        let next = idx + 1 < player.lyrics.count ? player.lyrics[idx + 1] : nil
        return Button { showLyrics = true } label: {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    if player.lyricsLoading {
                        Text("歌词加载中…")
                            .font(.system(size: 15)).foregroundColor(pal.dim)
                    } else if let err = player.lyricsError {
                        Text(err)
                            .font(.system(size: 15)).foregroundColor(pal.dim)
                            .lineLimit(1)
                    } else if player.lyrics.isEmpty {
                        Text(track.isLocal ? "本地文件没有歌词" : "暂无歌词")
                            .font(.system(size: 15)).foregroundColor(pal.dim)
                    } else if LyricsParser.isInstrumental(player.lyrics) {
                        Text("纯音乐，欣赏就好")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(pal.text)
                    } else if let current = current {
                        Text(current.text)
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(pal.text).lineLimit(1)
                        if showTrans, let trans = current.trans, !trans.isEmpty {
                            Text(trans)
                                .font(.system(size: 13)).foregroundColor(pal.dim)
                                .lineLimit(1)
                        } else if let next = next {
                            Text(next.text)
                                .font(.system(size: 13)).foregroundColor(pal.dim)
                                .lineLimit(1)
                        }
                    } else {
                        Text("前奏中…")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(pal.text)
                        if let first = player.lyrics.first {
                            Text(first.text)
                                .font(.system(size: 13)).foregroundColor(pal.dim)
                                .lineLimit(1)
                        }
                    }
                }
                Spacer()
                VStack(spacing: 2) {
                    Image(systemName: "chevron.up")
                        .font(.system(size: 13, weight: .bold))
                    Text("歌词")
                        .font(.system(size: 11, weight: .bold))
                }
                .foregroundColor(pal.accent)
            }
            .padding(.horizontal, 16).padding(.vertical, 10)
            .frame(maxWidth: 360)
            .background(pal.playerGlass)
            .overlay(RoundedRectangle(cornerRadius: TX.radiusCard)
                .stroke(pal.playerGlassBorder, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: TX.radiusCard))
        }
        .buttonStyle(TXPressStyle())
        .accessibilityLabel("打开歌词")
    }

    // MARK: seek

    private var seekBar: some View {
        SeekBar(current: player.currentTime,
                duration: max(player.duration, track?.duration ?? 0)) { t in
            player.seek(to: t)
        }
        .frame(maxWidth: 360)
    }

    // MARK: 控制区

    private var controls: some View {
        HStack(spacing: 0) {
            Button { player.cycleMode() } label: {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: player.mode == .shuffle ? "shuffle" : "repeat")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(player.mode == .sequence ? pal.dim : pal.accent)
                        .frame(width: 44, height: 44)
                    if player.mode == .repeatOne {
                        Text("1")
                            .font(.system(size: 9, weight: .bold))
                            .foregroundColor(.white)
                            .frame(width: 14, height: 14)
                            .background(pal.accent).clipShape(Circle())
                            .offset(x: -2, y: 2)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("播放模式：\(player.mode.label)")
            Spacer()
            Button { player.prev() } label: {
                Image(systemName: "backward.fill")
                    .font(.system(size: 32))
                    .foregroundColor(pal.text)
                    .frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("上一首")
            Spacer()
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
                            .font(.system(size: 26))
                            .foregroundColor(.white)
                            .offset(x: player.isPlaying ? 0 : 2)
                    }
                }
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel(player.isPlaying ? "暂停" : "播放")
            Spacer()
            Button { player.next() } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: 32))
                    .foregroundColor(pal.text)
                    .frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("下一首")
            Spacer()
            Button { showQueue = true } label: {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: "list.bullet")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(width: 44, height: 44)
                    if player.queue.count > 0 {
                        Text(player.queue.count > 999 ? "999+" : "\(player.queue.count)")
                            .font(.system(size: 9, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 4)
                            .frame(height: 14)
                            .background(pal.accent).clipShape(Capsule())
                            .offset(x: -2, y: 2)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(TXPressStyle())
            .accessibilityLabel("播放队列，共 \(player.queue.count) 首")
        }
        .frame(maxWidth: 360)
    }

    // MARK: 次级按钮行

    private func secondaryRow(_ track: Track) -> some View {
        HStack(spacing: 0) {
            if !track.isExternal {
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
                secondaryLabel(icon: "waveform", label: qualityLabel)
            }
            secondary(icon: "photo", label: posterBusy ? "生成中" : "海报") {
                Task { await makePoster(track) }
            }
            secondary(icon: "speedometer",
                      label: rateLabel,
                      active: player.rate != 1) {
                cycleRate()
            }
            Menu {
                Button("关闭") { player.setSleep(minutes: 0) }
                Button("15 分钟后停") { player.setSleep(minutes: 15) }
                Button("30 分钟后停") { player.setSleep(minutes: 30) }
                Button("45 分钟后停") { player.setSleep(minutes: 45) }
                Button("60 分钟后停") { player.setSleep(minutes: 60) }
                Button("播完这首停") { player.setSleep(minutes: -1) }
            } label: {
                secondaryLabel(icon: "moon",
                               label: sleepLabel,
                               active: player.sleepEnd != nil || player.sleepAfterTrack)
            }
        }
        .frame(maxWidth: 360)
    }

    private var qualityLabel: String {
        switch app.br {
        case 128000: return "128k"
        case 192000: return "192k"
        case 999000: return "无损"
        default: return "320k"
        }
    }

    private var rateLabel: String {
        player.rate == 1 ? "倍速" : String(format: "%.2gx", player.rate)
    }

    private var sleepLabel: String {
        if player.sleepAfterTrack { return "播完停" }
        if let end = player.sleepEnd {
            let mins = max(1, Int(end.timeIntervalSinceNow / 60))
            return "\(mins) 分"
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
        VStack(spacing: 4) {
            Image(systemName: icon)
                .font(.system(size: 20))
            Text(label)
                .font(.system(size: 11, weight: .semibold))
                .lineLimit(1)
        }
        .foregroundColor(active ? pal.accent : pal.dim)
        .frame(maxWidth: .infinity)
        .frame(height: 48)
        .contentShape(Rectangle())
    }

    // MARK: 歌词页

    private func lyricsPage(_ track: Track) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button { showLyrics = false } label: {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(pal.text)
                        .frame(width: 44, height: 44)
                        .background(pal.playerGlass)
                        .overlay(Circle().stroke(pal.playerGlassBorder, lineWidth: 1))
                        .clipShape(Circle())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel("回到封面")
                CoverImage(url: track.cover, size: 44, corner: TX.radiusCover)
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title)
                        .font(.system(size: 17, weight: .bold))
                        .foregroundColor(pal.text).lineLimit(1)
                    Text(track.artist)
                        .font(.system(size: 13)).foregroundColor(pal.dim)
                        .lineLimit(1)
                }
                Spacer()
                Button { showTrans.toggle() } label: {
                    Text("译")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(showTrans ? pal.accent : pal.dim)
                        .frame(height: 36)
                        .padding(.horizontal, 14)
                        .background(pal.playerGlass)
                        .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                        .clipShape(Capsule())
                }
                .buttonStyle(TXPressStyle())
                .accessibilityLabel(showTrans ? "隐藏翻译" : "显示翻译")
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)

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
                           showTrans: showTrans) { t in
                    player.seek(to: t)
                }
                .padding(.horizontal, 24)
            }

            seekBar.padding(.horizontal, 20)
            controls
                .padding(.horizontal, 20)
                .padding(.top, 4)
                .padding(.bottom, 20)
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
                let path = UIBezierPath(roundedRect: coverRect, cornerRadius: TX.radiusBadge8)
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
                     font: .systemFont(ofSize: 52, weight: .bold), color: white)
            if !trans.isEmpty {
                drawText(trans, y: 1140,
                         font: .systemFont(ofSize: 34, weight: .regular),
                         color: dim)
            }
            drawText("\(track.title) — \(track.artist)", y: 1280,
                     font: .systemFont(ofSize: 32, weight: .medium), color: dim)
            drawText("听雪", y: 1350,
                     font: .systemFont(ofSize: 28, weight: .semibold),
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
        VStack(spacing: 2) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(pal.fill).frame(height: 4)
                    Capsule()
                        .fill(LinearGradient(colors: [pal.accent, pal.accentStrong],
                                             startPoint: .leading,
                                             endPoint: .trailing))
                        .frame(width: geo.size.width * fraction, height: 4)
                    Circle()
                        .fill(pal.accent)
                        .frame(width: 15, height: 15)
                        .shadow(color: .black.opacity(0.3), radius: 4, y: 1)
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
            .font(.system(size: 12, weight: .medium))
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

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .firstTextBaseline) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("播放队列")
                                .font(.system(size: 17, weight: .bold))
                                .foregroundColor(pal.text)
                            Text("\(player.queue.count) 首 · \(player.mode.label)")
                                .font(.system(size: 13)).foregroundColor(pal.dim)
                        }
                        Spacer()
                        if !player.queue.isEmpty {
                            Button {
                                player.clearQueue()
                                app.toast("队列已清空")
                            } label: {
                                Text("清空")
                                    .font(.system(size: 14, weight: .medium))
                                    .foregroundColor(pal.accent)
                                    .frame(height: 40)
                                    .padding(.horizontal, 12)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(TXPressStyle())
                        }
                    }
                    .padding(.bottom, 8)

                    if player.queue.isEmpty {
                        TXEmptyView(text: "队列是空的，点任意一首歌开始")
                    } else {
                        ForEach(Array(player.queue.prefix(showCount).enumerated()),
                                id: \.offset) { i, track in
                            queueRow(i, track)
                        }
                        if player.queue.count > showCount {
                            Button { showCount += 100 } label: {
                                Text("显示更多（还有 \(player.queue.count - showCount) 首）")
                                    .font(.system(size: 14, weight: .medium))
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
                                  ? .system(size: 15, weight: .semibold) : TXFont.song)
                            .foregroundColor(isCurrent ? pal.accent : pal.text)
                            .lineLimit(1)
                        Text(track.artist)
                            .font(TXFont.sub).foregroundColor(pal.dim)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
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
