import SwiftUI

// 正在播放：黑胶（可关）+ 封面主导 + 逐字歌词 + 队列 + 红心 + 下载
struct NowPlayingView: View {
    @EnvironmentObject var player: Player
    @EnvironmentObject var app: AppState
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var downloads: DownloadStore
    @Environment(\.dismiss) var dismiss
    @State private var showLyrics = false
    @State private var showQueue = false
    @State private var scrubbing = false
    @State private var scrubValue: Double = 0

    var body: some View {
        NavigationView {
            ZStack {
                background
                if let track = player.current {
                    VStack(spacing: 14) {
                        if showLyrics {
                            LyricsView(lines: player.lyrics, currentTime: player.currentTime) { t in
                                player.seek(to: t)
                            }
                            .frame(maxHeight: .infinity)
                        } else {
                            Spacer(minLength: 4)
                            if app.vinylOn {
                                VinylView(track: track, playing: player.isPlaying)
                            } else {
                                CoverImage(url: track.cover, size: 300, corner: 22)
                                    .shadow(radius: 18)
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
                    Text("还没有在播的歌").foregroundColor(.secondary)
                }
            }
            .navigationTitle("正在播放")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button {
                        dismiss()
                    } label: { Image(systemName: "chevron.down") }
                }
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        showLyrics.toggle()
                    } label: {
                        Image(systemName: showLyrics ? "music.note" : "text.quote")
                    }
                }
            }
            .sheet(isPresented: $showQueue) {
                QueueView()
                    .environmentObject(player)
                    .environmentObject(downloads)
                    .environmentObject(app)
            }
        }
        .navigationViewStyle(.stack)
    }

    private var background: some View {
        Group {
            if let cover = player.current?.cover, !cover.isEmpty, let url = URL(string: cover) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .clipped()
                            .blur(radius: 60)
                            .overlay(Color.black.opacity(0.35))
                    } else {
                        Color(.systemBackground)
                    }
                }
            } else {
                Color(.systemBackground)
            }
        }
        .ignoresSafeArea()
    }

    private func trackInfo(_ track: Track) -> some View {
        VStack(spacing: 4) {
            Text(track.title).font(.title3.weight(.bold)).lineLimit(1)
            Text("\(track.artist)\(track.album.isEmpty ? "" : " · \(track.album)")")
                .font(.subheadline).foregroundColor(.secondary).lineLimit(1)
            Text(track.sourceName + (downloads.isDownloaded(track) ? " · 已下载离线" : ""))
                .font(.caption).foregroundColor(.rose)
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
            .font(.caption).foregroundColor(.secondary)
        }
    }

    private func controls(_ track: Track) -> some View {
        HStack(spacing: 34) {
            Button {
                player.cycleMode()
                app.toast("播放模式：\(player.mode.label)")
            } label: {
                Image(systemName: player.mode.icon).font(.title3)
                    .foregroundColor(player.mode == .sequence ? .secondary : .rose)
            }
            Button { player.prev() } label: {
                Image(systemName: "backward.fill").font(.title)
            }
            Button { player.toggle() } label: {
                if player.isLoading {
                    ProgressView().frame(width: 66, height: 66)
                } else {
                    Image(systemName: player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                        .font(.system(size: 66))
                        .foregroundColor(.rose)
                }
            }
            Button { player.next() } label: {
                Image(systemName: "forward.fill").font(.title)
            }
            Button { showQueue = true } label: {
                Image(systemName: "list.bullet").font(.title3).foregroundColor(.secondary)
            }
        }
        .foregroundColor(.primary)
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
                    .foregroundColor(liked ? .rose : .secondary)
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
                    .foregroundColor(downloads.isDownloaded(track) ? .rose : .secondary)
            }
            Button {
                showLyrics.toggle()
            } label: {
                Image(systemName: "text.quote").font(.title3)
                    .foregroundColor(showLyrics ? .rose : .secondary)
            }
            Text(player.mode.label).font(.caption).foregroundColor(.secondary)
        }
    }
}

// 黑胶唱片：封面在中心，播放时旋转，暂停停住
struct VinylView: View {
    var track: Track
    var playing: Bool
    @State private var baseAngle: Double = 0
    @State private var spinStart: Date? = nil

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !playing)) { context in
            let angle = currentAngle(at: context.date)
            ZStack {
                Circle()
                    .fill(Color(red: 0.07, green: 0.06, blue: 0.08))
                    .frame(width: 300, height: 300)
                    .shadow(radius: 20)
                ForEach([270, 240, 210], id: \.self) { d in
                    Circle()
                        .stroke(Color.white.opacity(0.07), lineWidth: 1)
                        .frame(width: CGFloat(d), height: CGFloat(d))
                }
                CoverImage(url: track.cover, size: 176, corner: 88)
                Circle()
                    .fill(Color(.systemBackground))
                    .frame(width: 22, height: 22)
                Circle()
                    .stroke(Color.rose, lineWidth: 2)
                    .frame(width: 22, height: 22)
            }
            .rotationEffect(.degrees(angle))
        }
        .onChange(of: playing) { isPlaying in
            if isPlaying {
                spinStart = Date()
            } else {
                baseAngle = currentAngle(at: Date())
                spinStart = nil
            }
        }
        .onChange(of: track.id) { _ in
            baseAngle = 0
            spinStart = playing ? Date() : nil
        }
        .onAppear {
            if playing { spinStart = Date() }
        }
    }

    private func currentAngle(at date: Date) -> Double {
        guard playing, let start = spinStart else { return baseAngle }
        return baseAngle + date.timeIntervalSince(start) * 36  // 36°/s，10 秒一圈
    }
}

// 播放队列
struct QueueView: View {
    @EnvironmentObject var player: Player
    @Environment(\.dismiss) var dismiss

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 2) {
                    if player.queue.isEmpty {
                        Text("队列是空的").foregroundColor(.secondary)
                            .frame(maxWidth: .infinity).padding(.vertical, 30)
                    } else {
                        ForEach(Array(player.queue.enumerated()), id: \.offset) { i, track in
                            HStack(spacing: 8) {
                                if i == player.index {
                                    Image(systemName: player.isPlaying
                                          ? "speaker.wave.2.fill" : "pause.fill")
                                        .foregroundColor(.rose).font(.footnote)
                                }
                                TrackRow(track: track, list: player.queue)
                                Button {
                                    player.removeAt(i)
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .foregroundColor(.secondary)
                                }
                            }
                            Divider().padding(.leading, 64)
                        }
                    }
                }
                .padding(16)
            }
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
