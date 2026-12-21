import Foundation
import AVFoundation
import MediaPlayer
import UIKit

// 原生播放器：AVPlayer + 后台音频 + 锁屏/控制中心（MPNowPlayingInfoCenter /
// MPRemoteCommandCenter）。已下载的歌优先播本地文件（没网也能播），
// 在线流按源带请求头（B站 Referer 等）。不可播如实报错并跳下一首（连败有上限防死循环）。

enum PlayMode: String, CaseIterable {
    case sequence, shuffle, repeatOne
    var label: String {
        switch self {
        case .sequence: return "顺序"
        case .shuffle: return "随机"
        case .repeatOne: return "单曲循环"
        }
    }
    var icon: String {
        switch self {
        case .sequence: return "repeat"
        case .shuffle: return "shuffle"
        case .repeatOne: return "repeat.1"
        }
    }
}

@MainActor
final class Player: ObservableObject {
    @Published var queue: [Track] = []
    @Published var index: Int = -1
    @Published var mode: PlayMode = .sequence
    @Published var isPlaying: Bool = false
    @Published var isLoading: Bool = false
    @Published var currentTime: Double = 0
    @Published var duration: Double = 0
    @Published var lyrics: [LyricLine] = []
    @Published var lyricsLoading: Bool = false

    var onError: ((String) -> Void)?
    weak var downloads: DownloadStore?

    var current: Track? {
        guard index >= 0, index < queue.count else { return nil }
        return queue[index]
    }

    private let avPlayer = AVPlayer()
    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var statusObservation: NSKeyValueObservation?
    private var consecutiveFailures = 0
    private var artworkCache: [String: UIImage] = [:]
    private var playToken = 0  // 防快速切歌时旧解析结果串话

    init() {
        avPlayer.automaticallyWaitsToMinimizeStalling = true
        setupAudioSession()
        setupRemoteCommands()
        timeObserver = avPlayer.addPeriodicTimeObserver(
            forInterval: CMTime(seconds: 0.25, preferredTimescale: 600), queue: .main) { [weak self] t in
            Task { @MainActor in
                guard let self = self else { return }
                self.currentTime = t.seconds.isFinite ? t.seconds : 0
                if let d = self.avPlayer.currentItem?.duration.seconds, d.isFinite, d > 0 {
                    self.duration = d
                }
            }
        }
        NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            Task { @MainActor in
                guard let self = self,
                      let type = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                      let kind = AVAudioSession.InterruptionType(rawValue: type) else { return }
                if kind == .began {
                    self.pause()
                } else if kind == .ended,
                          let opts = note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt,
                          AVAudioSession.InterruptionOptions(rawValue: opts).contains(.shouldResume) {
                    self.resume()
                }
            }
        }
        NotificationCenter.default.addObserver(
            forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            Task { @MainActor in
                guard let self = self,
                      let reason = note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
                      AVAudioSession.RouteChangeReason(rawValue: reason) == .oldDeviceUnavailable
                else { return }
                self.pause()  // 耳机拔掉自动暂停
            }
        }
    }

    private func setupAudioSession() {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default)
            try session.setActive(true)
        } catch {
            onError?("音频会话启动失败：\(error.localizedDescription)")
        }
    }

    // MARK: 队列控制

    func playQueue(_ tracks: [Track], start: Int) {
        let playable = tracks.filter { $0.playable || downloads?.isDownloaded($0) == true }
        guard !playable.isEmpty else {
            onError?("这一列没有可播的歌")
            return
        }
        queue = playable
        index = min(max(0, start), playable.count - 1)
        consecutiveFailures = 0
        playCurrent()
    }

    func play(track: Track, in list: [Track]) {
        let playable = list.filter { $0.playable || downloads?.isDownloaded($0) == true }
        let start = playable.firstIndex(where: { $0.id == track.id }) ?? 0
        playQueue(list, start: start)
    }

    func playCurrent() {
        guard let track = current else { return }
        playToken += 1
        let token = playToken
        isLoading = true
        currentTime = 0
        duration = track.duration
        lyrics = []
        loadLyrics(for: track, token: token)
        Task {
            do {
                let item: AVPlayerItem
                if let local = downloads?.localFileURL(for: track) {
                    item = AVPlayerItem(url: local)  // 离线优先
                } else {
                    let playable = try await MusicAPI.resolvePlayURL(track)
                    guard token == playToken else { return }
                    let asset: AVURLAsset
                    if playable.headers.isEmpty {
                        asset = AVURLAsset(url: playable.url)
                    } else {
                        asset = AVURLAsset(url: playable.url, options: [
                            "AVURLAssetHTTPHeaderFieldsKey": playable.headers])
                    }
                    item = AVPlayerItem(asset: asset)
                }
                guard token == playToken else { return }
                observeItem(item, track: track, token: token)
                avPlayer.replaceCurrentItem(with: item)
                setupAudioSession()
                avPlayer.play()
                isPlaying = true
                isLoading = false
                // 注意：不在这里清连败计数。流地址失效是异步 .failed，
                // 提前清零会让整列不可播时无限循环跳歌；真正 readyToPlay 时才清（见 observeItem）。
                updateNowPlaying()
            } catch {
                guard token == playToken else { return }
                isLoading = false
                isPlaying = false
                handleFailure(track: track, message: error.localizedDescription)
            }
        }
    }

    private func observeItem(_ item: AVPlayerItem, track: Track, token: Int) {
        if let endObserver = endObserver {
            NotificationCenter.default.removeObserver(endObserver)
        }
        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.next(auto: true) }
        }
        statusObservation?.invalidate()
        statusObservation = item.observe(\.status, options: [.new]) { [weak self] item, _ in
            Task { @MainActor in
                guard let self = self, token == self.playToken else { return }
                if item.status == .failed {
                    self.isPlaying = false
                    self.handleFailure(
                        track: track,
                        message: "播放失败：\(track.title)（流地址失效或需登录/VIP）")
                } else if item.status == .readyToPlay {
                    self.consecutiveFailures = 0  // 真正能播了才清连败计数
                    if item.duration.seconds.isFinite, item.duration.seconds > 0 {
                        self.duration = item.duration.seconds
                    }
                    self.updateNowPlaying()
                }
            }
        }
    }

    private func handleFailure(track: Track, message: String) {
        onError?(message)
        consecutiveFailures += 1
        // 跳下一首，但连败不超过队列长度，避免整列不可播时死循环
        if queue.count > 1, consecutiveFailures < queue.count {
            index = (index + 1) % queue.count
            playCurrent()
        } else {
            // 整列都播不了（或只有一首）：停下并显形，不再空转
            avPlayer.pause()
            isPlaying = false
            isLoading = false
            updateNowPlaying()
        }
    }

    func toggle() {
        guard current != nil else { return }
        if isPlaying { pause() } else { resume() }
    }

    func resume() {
        guard current != nil else { return }
        if avPlayer.currentItem == nil {
            playCurrent()
            return
        }
        setupAudioSession()
        avPlayer.play()
        isPlaying = true
        updateNowPlaying()
    }

    func pause() {
        avPlayer.pause()
        isPlaying = false
        updateNowPlaying()
    }

    func next(auto: Bool = false) {
        guard !queue.isEmpty else { return }
        if !auto { consecutiveFailures = 0 }  // 手动切歌重新计连败
        if auto, mode == .repeatOne {
            seek(to: 0)
            avPlayer.play()
            isPlaying = true
            updateNowPlaying()
            return
        }
        if mode == .shuffle, queue.count > 1 {
            var n = index
            while n == index { n = Int.random(in: 0..<queue.count) }
            index = n
        } else {
            index = (index + 1) % queue.count
        }
        playCurrent()
    }

    func prev() {
        guard !queue.isEmpty else { return }
        consecutiveFailures = 0  // 手动切歌重新计连败
        if currentTime > 3 {
            seek(to: 0)
            return
        }
        index = (index - 1 + queue.count) % queue.count
        playCurrent()
    }

    func seek(to seconds: Double) {
        guard seconds.isFinite else { return }
        avPlayer.seek(to: CMTime(seconds: max(0, seconds), preferredTimescale: 600))
        currentTime = max(0, seconds)
        updateNowPlaying()
    }

    func cycleMode() {
        let all = PlayMode.allCases
        let i = all.firstIndex(of: mode) ?? 0
        mode = all[(i + 1) % all.count]
    }

    func jump(to i: Int) {
        guard i >= 0, i < queue.count else { return }
        index = i
        consecutiveFailures = 0
        playCurrent()
    }

    func removeAt(_ i: Int) {
        guard i >= 0, i < queue.count else { return }
        queue.remove(at: i)
        if queue.isEmpty {
            index = -1
            avPlayer.pause()
            avPlayer.replaceCurrentItem(with: nil)
            isPlaying = false
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        if i < index {
            index -= 1
        } else if i == index {
            index = min(index, queue.count - 1)
            consecutiveFailures = 0
            playCurrent()
        }
    }

    func appendToQueue(_ track: Track) {
        if queue.isEmpty {
            playQueue([track], start: 0)
        } else {
            queue.append(track)
        }
    }

    // MARK: 歌词

    private func loadLyrics(for track: Track, token: Int) {
        lyricsLoading = true
        Task {
            var lines: [LyricLine] = []
            if let item = downloads?.item(for: track.id), !item.yrc.isEmpty || !item.lrc.isEmpty {
                lines = LyricsParser.parse(yrc: item.yrc, lrc: item.lrc)  // 离线歌词
            } else if let raw = try? await MusicAPI.fetchLyricsRaw(track) {
                lines = LyricsParser.parse(yrc: raw.yrc, lrc: raw.lrc)
            }
            guard token == playToken else { return }
            lyrics = lines
            lyricsLoading = false
        }
    }

    // MARK: 锁屏 / 控制中心

    private func setupRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.toggle() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.prev() }
            return .success
        }
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            if let e = event as? MPChangePlaybackPositionCommandEvent {
                Task { @MainActor in self?.seek(to: e.positionTime) }
            }
            return .success
        }
        center.skipForwardCommand.preferredIntervals = [15]
        center.skipForwardCommand.addTarget { [weak self] _ in
            Task { @MainActor in
                guard let self = self else { return }
                self.seek(to: self.currentTime + 15)
            }
            return .success
        }
        center.skipBackwardCommand.preferredIntervals = [15]
        center.skipBackwardCommand.addTarget { [weak self] _ in
            Task { @MainActor in
                guard let self = self else { return }
                self.seek(to: max(0, self.currentTime - 15))
            }
            return .success
        }
    }

    func updateNowPlaying() {
        guard let track = current else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: track.artist,
            MPMediaItemPropertyAlbumTitle: track.album,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: currentTime,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if duration > 0 { info[MPMediaItemPropertyPlaybackDuration] = duration }
        if let image = artworkCache[track.id] {
            info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
        } else {
            loadArtwork(for: track)
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPNowPlayingInfoCenter.default().playbackState = isPlaying ? .playing : .paused
    }

    private func loadArtwork(for track: Track) {
        // 先看下载缓存的封面（离线也有图），再走网络
        if let item = downloads?.item(for: track.id), let cover = item.coverFile {
            let url = DownloadStore.downloadsURL.appendingPathComponent(cover)
            if let image = UIImage(contentsOfFile: url.path) {
                artworkCache[track.id] = image
                updateNowPlaying()
                return
            }
        }
        guard !track.cover.isEmpty, let url = URL(string: track.cover) else { return }
        Task {
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data) else { return }
            artworkCache[track.id] = image
            if current?.id == track.id { updateNowPlaying() }
        }
    }
}
