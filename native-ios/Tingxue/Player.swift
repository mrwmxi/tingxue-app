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
        case .sequence: return "顺序播放"
        case .shuffle: return "随机播放"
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
    @Published var lyricsError: String? = nil
    // 锁屏歌词（默认开）：MPNowPlayingInfo 没有歌词字段，开启时把当前歌词行
    // 写进 artist 副行逐行更新，歌手/专辑挪到 albumTitle 保留（见 updateNowPlaying）。
    @Published var lockLyricsOn: Bool = true {
        didSet {
            guard oldValue != lockLyricsOn else { return }
            UserDefaults.standard.set(lockLyricsOn, forKey: "xy-lock-lyrics")
            updateNowPlaying()  // 开/关立刻反映到锁屏，不等下一行歌词
        }
    }
    @Published var rate: Double = 1 {
        didSet {
            UserDefaults.standard.set(rate, forKey: "xy-rate")
            avPlayer.rate = isPlaying ? Float(rate) : avPlayer.rate
            updateNowPlaying()  // 倍速变了锁屏进度推算也要跟着变
        }
    }
    @Published var sleepEnd: Date? = nil
    @Published var sleepAfterTrack: Bool = false
    var br: Int = 320000  // 播放音质（AppState 注入，照空间版 ncm-br）
    var onPlayed: ((Track) -> Void)?  // 最近播放记录（AppState）
    var fmMode = false
    private var fmRefilling = false
    private var sleepTimer: Timer?
    private var resumeAt: Double?
    private var persistAt = Date.distantPast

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
    private var lastLockLyricText: String?  // 上次已同步到锁屏的歌词行，防 timeObserver 每 0.25s 刷
    private var playToken = 0  // 防快速切歌时旧解析结果串话
    private var wantsPlay = true  // 加载解析中点暂停，解析完不能又自动播

    init() {
        // 队列/当前/模式/倍速/进度恢复（照空间版 xy-queue 等，暂停态恢复）
        let d = UserDefaults.standard
        if let raw = d.data(forKey: "xy-queue"),
           let saved = try? JSONDecoder().decode([Track].self, from: raw) {
            queue = saved.filter { !$0.isLocal }
        }
        let savedIndex = d.integer(forKey: "xy-current")
        index = (savedIndex >= 0 && savedIndex < queue.count) ? savedIndex
            : (queue.isEmpty ? -1 : 0)
        if let rawMode = d.string(forKey: "xy-mode"),
           let savedMode = PlayMode(rawValue: rawMode) {
            mode = savedMode
        }
        let savedRate = d.double(forKey: "xy-rate")
        // 1.0.19：只接受倍速档位范围 0.75–2，脏值回 1x（与安卓一致）
        rate = (0.75...2).contains(savedRate) ? savedRate : 1
        lockLyricsOn = d.object(forKey: "xy-lock-lyrics") as? Bool ?? true
        let savedProgress = d.double(forKey: "xy-progress")
        resumeAt = savedProgress > 3 ? savedProgress : nil
        currentTime = resumeAt ?? 0
        if let cur = current { duration = cur.duration }
        avPlayer.automaticallyWaitsToMinimizeStalling = true
        setupAudioSession()
        setupRemoteCommands()
        timeObserver = avPlayer.addPeriodicTimeObserver(
            forInterval: CMTime(seconds: 0.25, preferredTimescale: 600), queue: .main) { [weak self] t in
            Task { @MainActor in
                guard let self = self else { return }
                self.currentTime = t.seconds.isFinite ? t.seconds : 0
                if Date().timeIntervalSince(self.persistAt) > 2 {
                    self.persistAt = Date()
                    UserDefaults.standard.set(Int(self.currentTime), forKey: "xy-progress")
                }
                if let d = self.avPlayer.currentItem?.duration.seconds, d.isFinite, d > 0 {
                    self.duration = d
                }
                // 锁屏歌词逐行更新：只在歌词行真的变了才刷 nowPlayingInfo，
                // 不能跟着 0.25s 的 timeObserver 一直刷（系统会限流/闪烁）。
                if self.lockLyricsOn, self.currentLyricLine != self.lastLockLyricText {
                    self.updateNowPlaying()  // 内部会把 lastLockLyricText 同步成当前行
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
        // 恢复的队列立刻同步到锁屏/控制中心（暂停态）：不发 nowPlayingInfo 的话，
        // 重启后系统媒体控件不属于本 App，锁屏点播放/上一首/下一首自然没反应。
        if current != nil { updateNowPlaying() }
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

    func playQueue(_ tracks: [Track], start: Int, shuffle: Bool = false) {
        guard !tracks.isEmpty else { return }
        fmMode = false
        resumeAt = nil
        var list = tracks
        var startAt = start
        if shuffle {
            list = tracks.shuffled()
            startAt = 0
            mode = .shuffle
        }
        queue = list
        index = min(max(0, startAt), list.count - 1)
        consecutiveFailures = 0
        persistQueue()
        playCurrent()
    }

    func play(track: Track, in list: [Track]) {
        let start = list.firstIndex(where: { $0.id == track.id }) ?? 0
        playQueue(list, start: start)
    }

    func persistQueue() {
        let d = UserDefaults.standard
        if let raw = try? JSONEncoder().encode(queue.filter { !$0.isLocal }) {
            d.set(raw, forKey: "xy-queue")
        }
        d.set(index, forKey: "xy-current")
        d.set(mode.rawValue, forKey: "xy-mode")
    }

    func playCurrent() {
        guard let track = current else { return }
        wantsPlay = true
        persistQueue()
        playToken += 1
        let token = playToken
        isLoading = true
        currentTime = 0
        duration = track.duration
        lyrics = []
        lyricsError = nil
        // 切歌瞬间先同步锁屏（新歌名/进度归零），别等流地址解析完才更新，
        // 否则解析那几秒锁屏还挂着上一首，看起来像上一首/下一首没反应。
        updateNowPlaying()
        loadLyrics(for: track, token: token)
        Task {
            do {
                let item: AVPlayerItem
                if let local = downloads?.localFileURL(for: track) {
                    item = AVPlayerItem(url: local)  // 离线优先
                } else {
                    let playable = try await MusicAPI.resolvePlayURL(track, br: br)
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
                if let at = resumeAt {
                    resumeAt = nil
                    // 带 completionHandler 走同步重载：async 上下文里无参版会被选成 async 版，
                    // await 它会让下面的 play()/onPlayed 在切歌后才迟到执行（竞态）。
                    avPlayer.seek(to: CMTime(seconds: at, preferredTimescale: 600)) { _ in }
                    currentTime = at
                }
                if wantsPlay {
                    avPlayer.play()
                    avPlayer.rate = Float(rate)
                    isPlaying = true
                } else {
                    // 解析期间用户点了暂停：装好曲目但停住
                    avPlayer.pause()
                    isPlaying = false
                }
                onPlayed?(track)
                isLoading = false
                // 注意：不在这里清连败计数。流地址失效是异步 .failed，
                // 提前清零会让整列不可播时无限循环跳歌；真正 readyToPlay 时才清（见 observeItem）。
                updateNowPlaying()
            } catch {
                guard token == playToken else { return }
                isLoading = false
                isPlaying = false
                handleFailure(track: track, message: "《\(track.title)》\(error.localizedDescription)")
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
        if wantsPlay, queue.count > 1, consecutiveFailures < queue.count {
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
        wantsPlay = true
        if avPlayer.currentItem == nil {
            playCurrent()
            return
        }
        setupAudioSession()
        avPlayer.play()
        avPlayer.rate = Float(rate)
        isPlaying = true
        updateNowPlaying()
    }

    func pause() {
        wantsPlay = false
        avPlayer.pause()
        isPlaying = false
        updateNowPlaying()
    }

    func next(auto: Bool = false) {
        guard !queue.isEmpty else { return }
        if auto, sleepAfterTrack {
            sleepAfterTrack = false
            pause()
            onError?("睡眠定时到，这首播完先停了，晚安")
            return
        }
        refillFmIfNeeded()
        if !auto { consecutiveFailures = 0 }  // 手动切歌重新计连败
        if auto, mode == .repeatOne {
            seek(to: 0)
            avPlayer.play()
            avPlayer.rate = Float(rate)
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
        // 锁屏拖进度可能拖过头，钳到 [0, duration]（时长未知时只钳下限）
        var target = max(0, seconds)
        if duration > 0 { target = min(target, duration) }
        avPlayer.seek(to: CMTime(seconds: target, preferredTimescale: 600))
        currentTime = target
        updateNowPlaying()
    }

    func cycleMode() {
        let all = PlayMode.allCases
        let i = all.firstIndex(of: mode) ?? 0
        mode = all[(i + 1) % all.count]
        persistQueue()
    }

    func setSleep(minutes: Int) {
        sleepTimer?.invalidate()
        sleepTimer = nil
        if minutes == 0 {
            sleepEnd = nil
            sleepAfterTrack = false
            onError?("睡眠定时已关")
        } else if minutes == -1 {
            sleepEnd = nil
            sleepAfterTrack = true
            onError?("这首播完就停")
        } else {
            sleepAfterTrack = false
            sleepEnd = Date().addingTimeInterval(Double(minutes) * 60)
            onError?("\(minutes) 分钟后停止播放")
            sleepTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
                Task { @MainActor in
                    guard let self = self, let end = self.sleepEnd else { return }
                    if Date() >= end {
                        self.sleepEnd = nil
                        self.sleepTimer?.invalidate()
                        self.pause()
                        self.onError?("睡眠定时到，先停了，晚安")
                    }
                }
            }
        }
    }

    private func refillFmIfNeeded() {
        guard fmMode, !fmRefilling, index >= queue.count - 2 else { return }
        fmRefilling = true
        Task {
            let more = (try? await MusicAPI.personalFm()) ?? []
            if fmMode, !more.isEmpty {
                let seen = Set(queue.map { $0.id })
                queue.append(contentsOf: more.filter { !seen.contains($0.id) })
                persistQueue()
            }
            fmRefilling = false
        }
    }

    func jump(to i: Int) {
        guard i >= 0, i < queue.count else { return }
        index = i
        consecutiveFailures = 0
        persistQueue()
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
            updateNowPlaying()  // current 已为 nil：清锁屏信息并置 stopped
            persistQueue()
            return
        }
        persistQueue()
        if i < index {
            index -= 1
        } else if i == index {
            index = min(index, queue.count - 1)
            consecutiveFailures = 0
            playCurrent()
        }
    }

    /// 照空间版 addToQueue：已在队列不重复加；下一首播放则移到当前之后
    func appendToQueue(_ track: Track, next: Bool = false) {
        if queue.isEmpty {
            playQueue([track], start: 0)
            return
        }
        if let existing = queue.firstIndex(where: { $0.id == track.id }), !next {
            return
        }
        var without = queue
        var cur = index
        if let existing = without.firstIndex(where: { $0.id == track.id }) {
            without.remove(at: existing)
            if existing < cur { cur -= 1 }
        }
        if next {
            without.insert(track, at: min(cur + 1, without.count))
        } else {
            without.append(track)
        }
        queue = without
        index = cur
        persistQueue()
    }

    func moveInQueue(from: Int, to: Int) {
        guard from >= 0, to >= 0, from < queue.count, to < queue.count, from != to
        else { return }
        var out = queue
        let item = out.remove(at: from)
        out.insert(item, at: to)
        queue = out
        if index == from { index = to }
        else if from < index && to >= index { index -= 1 }
        else if from > index && to <= index { index += 1 }
        persistQueue()
    }

    /// 队列去重（1.0.21）：同 id 只留一首；当前正在播的那首必留，
    /// 其余重复项移除，播放不中断。返回移除首数。
    @discardableResult
    func dedupeQueue() -> Int {
        guard queue.count >= 2 else { return 0 }
        let currentId = (index >= 0 && index < queue.count) ? queue[index].id : nil
        var seen = Set<String>()
        var kept: [Track] = []
        var newIndex = -1
        for (i, t) in queue.enumerated() {
            if i == index || (t.id != currentId && seen.insert(t.id).inserted) {
                if i == index { newIndex = kept.count }
                kept.append(t)
            }
        }
        let removed = queue.count - kept.count
        guard removed > 0 else { return 0 }
        queue = kept
        index = newIndex >= 0 ? newIndex : min(max(index, 0), queue.count - 1)
        persistQueue()
        return removed
    }

    /// 队列倒序（1.0.22）：整队反转，当前正在播的那首位置同步换算，播放不中断
    func reverseQueue() {
        guard queue.count >= 2 else { return }
        queue.reverse()
        if index >= 0 && index < queue.count {
            index = queue.count - 1 - index
        }
        persistQueue()
    }

    /// 队列打乱（1.0.23）：当前正在播的那首留在原位，其余打乱，播放不中断
    func shuffleQueue() {
        guard queue.count >= 3 else { return }
        if index >= 0 && index < queue.count {
            let current = queue[index]
            var others = queue.enumerated().filter { $0.offset != index }.map { $0.element }
            others.shuffle()
            others.insert(current, at: index)
            queue = others
        } else {
            queue.shuffle()
        }
        persistQueue()
    }

    /// 清已播（1.0.23）：移除当前歌之前的曲目，当前歌变队首，播放不中断。
    /// 返回移除首数。
    @discardableResult
    func clearPlayed() -> Int {
        guard index > 0, index < queue.count else { return 0 }
        let removed = index
        queue = Array(queue.dropFirst(index))
        index = 0
        persistQueue()
        return removed
    }

    /// 清后续（1.0.24）：移除当前歌之后的曲目，只留已播与当前歌，
    /// 播放不中断。返回移除首数。
    @discardableResult
    func clearUpcoming() -> Int {
        guard index >= 0, index < queue.count - 1 else { return 0 }
        let removed = queue.count - index - 1
        queue = Array(queue.prefix(index + 1))
        persistQueue()
        return removed
    }

    func clearQueue() {
        queue = []
        index = -1
        fmMode = false
        avPlayer.pause()
        avPlayer.replaceCurrentItem(with: nil)
        isPlaying = false
        updateNowPlaying()  // current 已为 nil：清锁屏信息并置 stopped
        UserDefaults.standard.removeObject(forKey: "xy-progress")
        persistQueue()
    }

    // MARK: 歌词

    private func loadLyrics(for track: Track, token: Int) {
        lyricsLoading = true
        Task {
            var lines: [LyricLine] = []
            var error: String? = nil
            if let item = downloads?.item(for: track.id), !item.yrc.isEmpty || !item.lrc.isEmpty {
                lines = LyricsParser.parse(yrc: item.yrc, lrc: item.lrc,
                                           tlyric: item.tlyric ?? "")
            } else {
                do {
                    if let raw = try await MusicAPI.fetchLyricsRaw(track) {
                        lines = LyricsParser.parse(yrc: raw.yrc, lrc: raw.lrc,
                                                   tlyric: raw.tlyric)
                    }
                } catch let e {
                    error = e.localizedDescription
                }
            }
            guard token == playToken else { return }
            lyrics = lines
            lyricsError = error
            lyricsLoading = false
            updateNowPlaying()  // 歌词到手立刻上锁屏（暂停时 timeObserver 不跑，等不到行变化）
        }
    }

    // MARK: 锁屏 / 控制中心

    private func setupRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        // 六个命令全部显式启用（不靠默认值），且与 App 内按钮走同一套逻辑：
        // resume/pause/toggle/next/prev/seek，和迷你条、播放页按钮完全一致。
        center.playCommand.isEnabled = true
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        center.pauseCommand.isEnabled = true
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        center.togglePlayPauseCommand.isEnabled = true
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.toggle() }
            return .success
        }
        center.nextTrackCommand.isEnabled = true
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        center.previousTrackCommand.isEnabled = true
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.prev() }
            return .success
        }
        center.changePlaybackPositionCommand.isEnabled = true
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            if let e = event as? MPChangePlaybackPositionCommandEvent {
                Task { @MainActor in self?.seek(to: e.positionTime) }
            }
            return .success
        }
        // 不要启用 skipForward/skipBackward（±10 秒）：iOS 锁屏/控制中心里
        // skip 按钮会顶替上一首/下一首的位置，启用后切歌按钮就没了，
        // 表现为系统媒体控件上一首/下一首没反应。seekForward/seekBackward
        // （长按快进快退）同理一并关掉，拖进度走 changePlaybackPosition。
        center.skipForwardCommand.isEnabled = false
        center.skipBackwardCommand.isEnabled = false
        center.seekForwardCommand.isEnabled = false
        center.seekBackwardCommand.isEnabled = false
    }

    /// 当前歌词行（前奏/无歌词/空行时为 nil），锁屏副行用。
    var currentLyricLine: String? {
        let idx = LyricsParser.currentIndex(lines: lyrics, time: currentTime)
        guard idx >= 0, idx < lyrics.count else { return nil }
        let text = lyrics[idx].text.trimmingCharacters(in: .whitespacesAndNewlines)
        return text.isEmpty ? nil : text
    }

    func updateNowPlaying() {
        guard let track = current else {
            lastLockLyricText = nil
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            MPNowPlayingInfoCenter.default().playbackState = .stopped
            return
        }
        // 锁屏歌词：开且当前有歌词行时，artist 副行显示歌词，
        // 歌手/专辑挪到 albumTitle（「歌手 · 专辑」，空的滤掉）保留信息；
        // 关或无歌词（前奏/纯音乐/没拉到）恢复原样 artist=歌手、albumTitle=专辑。
        // 无论开关都同步 lastLockLyricText，timeObserver 才不会重复刷同一行。
        let lockLyric = lockLyricsOn ? currentLyricLine : nil
        lastLockLyricText = currentLyricLine
        // 解析流地址期间（isLoading 且用户想播）也算 playing：
        // 切歌后 isPlaying 还没翻过来时，锁屏不该闪成暂停态。
        let playing = isPlaying || (isLoading && wantsPlay)
        let elapsed = duration > 0 ? min(max(0, currentTime), duration)
            : max(0, currentTime)
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: lockLyric ?? track.artist,
            MPMediaItemPropertyAlbumTitle: lockLyric != nil
                ? [track.artist, track.album].filter { !$0.isEmpty }
                    .joined(separator: " · ")
                : track.album,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: elapsed,
            // 用真实倍速，别写死 1.0，否则 1.5x/2x 时锁屏进度越推算越偏
            MPNowPlayingInfoPropertyPlaybackRate: playing ? rate : 0.0,
            MPNowPlayingInfoPropertyDefaultPlaybackRate: rate,
            MPNowPlayingInfoPropertyIsLiveStream: false,
        ]
        if duration > 0 { info[MPMediaItemPropertyPlaybackDuration] = duration }
        if let image = artworkCache[track.id] {
            info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
        } else {
            loadArtwork(for: track)
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPNowPlayingInfoCenter.default().playbackState = playing ? .playing : .paused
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
