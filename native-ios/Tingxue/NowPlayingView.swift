import SwiftUI
import UIKit
import CoreImage

// 正在播放（空间版同色板）：封面取色背景 + 黑胶转动/唱针/呼吸光晕 +
// 逐字歌词玫红高亮 + 队列 + 红心 + 下载。迷你条「词」可直达歌词页。
struct NowPlayingView: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.dismiss) var dismiss
    @Environment(\.colorScheme) var scheme
    @State private var showLyrics: Bool
    @State private var showQueue = false
    @State private var scrubbing = false
    @State private var scrubValue: Double = 0
    @State private var tint: Color = .rose
    @State private var flow = false

    init(startLyrics: Bool = false) {
        _showLyrics = State(initialValue: startLyrics)
    }

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        Group {
            ZStack {
                background
                if let track = player.current {
                    VStack(spacing: 14) {
                        topBar(track)
                        if showLyrics {
                            lyricsHeader(track)
                            LyricsView(lines: player.lyrics, currentTime: player.currentTime) { t in
                                player.seek(to: t)
                            }
                            .frame(maxHeight: .infinity)
                        } else {
                            Spacer(minLength: 4)
                            if app.vinylOn {
                                VinylView(track: track, playing: player.isPlaying, size: 280)  // 含唱针/光晕不超小屏宽
                            } else {
                                CoverImage(url: track.cover, size: 300, corner: 18)
                                    .shadow(color: tint.opacity(0.45), radius: 34)
                            }
                            Spacer(minLength: 4)
                        }
                        trackInfo(track)
                        progressBar
                        controls(track)
                        bottomBar(track)
                    }
                    .padding(.horizontal, 24)
                    .padding(.bottom, 18)
                } else {
                    Text("还没有在播的歌").foregroundColor(pal.muted)
                }
            }
            .sheet(isPresented: $showQueue) {
                QueueView()
                    .environmentObject(player)
                    .environmentObject(downloads)
                    .environmentObject(app)
            }
            .task(id: player.current?.id) { await loadTint() }
            .onAppear { flow = true }
        }
    }

    // 顶部：左圆形收起、中间歌名、右「词」胶囊
    private func topBar(_ track: Track) -> some View {
        HStack {
            Button { dismiss() } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(pal.text)
                    .frame(width: 44, height: 44)
                    .background(pal.surface.opacity(0.85))
                    .clipShape(Circle())
                    .overlay(Circle().stroke(pal.border.opacity(0.6), lineWidth: 1))
            }
            .buttonStyle(.plain)
            Spacer()
            Text(showLyrics ? "歌词" : "正在播放")
                .font(.system(size: 16, weight: .bold)).foregroundColor(pal.text)
            Spacer()
            Button { showLyrics.toggle() } label: {
                Text(showLyrics ? "碟" : "词")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(showLyrics ? .white : pal.text)
                    .frame(width: 44, height: 44)
                    .background(showLyrics ? Color.rose : pal.surface.opacity(0.85))
                    .clipShape(Circle())
                    .overlay(Circle().stroke(pal.border.opacity(0.6), lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
        .padding(.top, 10)
    }

    // 取色背景流动：封面放大模糊缓慢漂移 + 主色渐变罩，深浅主题各自压暗/提亮保文字可读
    private var background: some View {
        ZStack {
            pal.bg
            if let cover = player.current?.cover, !cover.isEmpty,
               let url = URL(string: secureCoverURL(cover)) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                            .scaleEffect(flow ? 1.25 : 1.08)
                            .offset(x: flow ? -18 : 18, y: flow ? 12 : -12)
                            .blur(radius: 55)
                            .animation(.easeInOut(duration: 14).repeatForever(autoreverses: true),
                                       value: flow)
                    }
                }
            }
            LinearGradient(colors: [tint.opacity(scheme == .dark ? 0.34 : 0.20),
                                    pal.bg.opacity(scheme == .dark ? 0.72 : 0.82)],
                           startPoint: .top, endPoint: .bottom)
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.8), value: tint)
    }

    // 网页版歌词页头：84 封面 + 标题/歌手
    private func lyricsHeader(_ track: Track) -> some View {
        HStack(spacing: 16) {
            CoverImage(url: track.cover, size: 64, corner: 16)
            VStack(alignment: .leading, spacing: 4) {
                Text(track.title).font(.title3.weight(.bold))
                    .foregroundColor(pal.text).lineLimit(1)
                Text(track.artist).font(.subheadline)
                    .foregroundColor(pal.muted).lineLimit(1)
            }
            Spacer()
        }
        .padding(.top, 8)
    }

    private func trackInfo(_ track: Track) -> some View {
        VStack(spacing: 4) {
            Text(track.title).font(.title3.weight(.bold))
                .foregroundColor(pal.text).lineLimit(1)
            Text("\(track.artist)\(track.album.isEmpty ? "" : " · \(track.album)")")
                .font(.subheadline).foregroundColor(pal.muted).lineLimit(1)
            Text(track.sourceName + (downloads.isDownloaded(track) ? " · 已下载离线" : ""))
                .font(.caption).foregroundColor(Color.badge(track.source))
        }
        .frame(maxWidth: .infinity)
    }

    private var progressBar: some View {
        VStack(spacing: 4) {
            Slider(value: Binding(
                get: { scrubbing ? scrubValue : player.currentTime },
                set: { scrubValue = $0 }),
                   in: 0...max(player.duration, 1),
                   onEditingChanged: { editing in
                       if editing {
                           scrubbing = true
                           scrubValue = player.currentTime
                       } else {
                           scrubbing = false
                           player.seek(to: scrubValue)
                       }
                   })
            .tint(.rose)
            HStack {
                Text(fmtTime(scrubbing ? scrubValue : player.currentTime))
                Spacer()
                Text(fmtTime(player.duration))
            }
            .font(.caption).foregroundColor(pal.muted)
        }
    }

    private func controls(_ track: Track) -> some View {
        HStack(spacing: 34) {
            Button {
                player.cycleMode()
                app.toast("播放模式：\(player.mode.label)")
            } label: {
                Image(systemName: player.mode.icon).font(.title3)
                    .foregroundColor(player.mode == .sequence ? pal.muted : .rose)
            }
            Button { player.prev() } label: {
                Image(systemName: "backward.fill").font(.title).foregroundColor(pal.text)
            }
            Button { player.toggle() } label: {
                ZStack {
                    Circle().fill(Color.rose)
                        .shadow(color: Color.rose.opacity(0.45), radius: 16, y: 6)
                    if player.isLoading {
                        ProgressView().tint(.white)
                    } else {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 28)).foregroundColor(.white)
                            .offset(x: player.isPlaying ? 0 : 3)
                    }
                }
                .frame(width: 68, height: 68)
            }
            Button { player.next() } label: {
                Image(systemName: "forward.fill").font(.title).foregroundColor(pal.text)
            }
            Button { showQueue = true } label: {
                Image(systemName: "list.bullet").font(.title3).foregroundColor(pal.muted)
            }
        }
    }

    private func bottomBar(_ track: Track) -> some View {
        HStack(spacing: 36) {
            Button {
                Task {
                    do {
                        try await auth.toggleLike(track)
                        app.toast(auth.likedIds.contains(track.sid) ? "已红心 ♥" : "已取消红心")
                    } catch {
                        app.toast(error.localizedDescription)
                    }
                }
            } label: {
                let liked = track.source == "netease" && auth.likedIds.contains(track.sid)
                Image(systemName: liked ? "heart.fill" : "heart")
                    .font(.title3)
                    .foregroundColor(liked ? .rose : pal.muted)
            }
            Button {
                if downloads.isDownloaded(track) {
                    app.toast("已经下载过了，没网也能听")
                } else if downloads.downloadingIds.contains(track.id) {
                    app.toast("正在下载 \(Int((downloads.progress[track.id] ?? 0) * 100))%")
                } else {
                    Task {
                        do {
                            try await downloads.download(track)
                            app.toast("已下载，没网也能听")
                        } catch {
                            app.toast("下载失败：\(error.localizedDescription)")
                        }
                    }
                }
            } label: {
                Image(systemName: downloads.isDownloaded(track)
                      ? "arrow.down.circle.fill" : "arrow.down.circle")
                    .font(.title3)
                    .foregroundColor(downloads.isDownloaded(track) ? .rose : pal.muted)
            }
            Button {
                showLyrics.toggle()
            } label: {
                Image(systemName: "text.quote").font(.title3)
                    .foregroundColor(showLyrics ? .rose : pal.muted)
            }
            Button { showQueue = true } label: {
                VStack(spacing: 1) {
                    Image(systemName: "list.bullet").font(.title3)
                    Text("\(player.queue.count)").font(.system(size: 10, weight: .bold))
                }
                .foregroundColor(pal.muted)
            }
            .buttonStyle(.plain)
        }
    }

    // 封面主色（CIAreaAverage），失败回玫红
    @MainActor private func loadTint() async {
        guard let cover = player.current?.cover, !cover.isEmpty,
              let url = URL(string: secureCoverURL(cover)),
              let (data, _) = try? await URLSession.shared.data(from: url),
              let image = UIImage(data: data),
              let ci = CIImage(image: image) else {
            tint = .rose
            return
        }
        let extent = ci.extent
        guard let filter = CIFilter(name: "CIAreaAverage",
                                    parameters: [kCIInputImageKey: ci,
                                                 kCIInputExtentKey: CIVector(cgRect: extent)]),
              let output = filter.outputImage else {
            tint = .rose
            return
        }
        var bitmap = [UInt8](repeating: 0, count: 4)
        let context = CIContext(options: [.workingColorSpace: NSNull()])
        context.render(output, toBitmap: &bitmap, rowBytes: 4,
                       bounds: CGRect(x: 0, y: 0, width: 1, height: 1),
                       format: .RGBA8, colorSpace: nil)
        tint = Color(red: Double(bitmap[0]) / 255, green: Double(bitmap[1]) / 255,
                     blue: Double(bitmap[2]) / 255)
    }
}

// 播放队列
struct QueueView: View {
    @EnvironmentObject var player: Player
    @Environment(\.dismiss) var dismiss
    @Environment(\.colorScheme) var scheme

    var body: some View {
        let pal = TXPalette.resolve(scheme)
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 2) {
                    if player.queue.isEmpty {
                        Text("队列是空的").foregroundColor(pal.muted)
                            .frame(maxWidth: .infinity).padding(.vertical, 30)
                    } else {
                        ForEach(Array(player.queue.enumerated()), id: \.offset) { i, track in
                            HStack(spacing: 4) {
                                if i == player.index {
                                    Image(systemName: player.isPlaying
                                          ? "speaker.wave.2.fill" : "pause.fill")
                                        .foregroundColor(.rose).font(.footnote)
                                }
                                TrackRow(track: track, list: player.queue,
                                         onTap: { player.jump(to: i) })
                                Button {
                                    player.removeAt(i)
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundColor(pal.muted)
                                }
                            }
                        }
                    }
                }
                .padding(12)
            }
            .background(pal.bg)
            .navigationTitle("播放队列（\(player.queue.count)）")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
        }
        .navigationViewStyle(.stack)
    }
}
