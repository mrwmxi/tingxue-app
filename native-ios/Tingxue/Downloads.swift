import Foundation
import SwiftUI

// 离线下载缓存：音频 + 歌词 + 封面一起存到 Documents/Downloads，
// 没网时播已下载并显示歌词。本地导入文件存 Documents/Local。
// 另开 UIFileSharingEnabled（Info.plist），可从「文件」App 往听雪 Documents 里放音频，
// 启动/刷新时自动扫描 Documents 根目录的音频文件。

struct DownloadedItem: Codable, Identifiable {
    var track: Track
    var fileName: String      // Documents/Downloads 下文件名
    var coverFile: String?    // 同目录封面文件名
    var yrc: String
    var lrc: String
    var tlyric: String?
    var size: Int64
    var downloadedAt: Date
    var id: String { track.id }
}

@MainActor
final class DownloadStore: ObservableObject {
    @Published var items: [DownloadedItem] = []
    @Published var localTracks: [Track] = []
    @Published var progress: [String: Double] = [:]  // track.id -> 0...1
    @Published var downloadingIds: Set<String> = []

    static var documentsURL: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }
    static var downloadsURL: URL { documentsURL.appendingPathComponent("Downloads", isDirectory: true) }
    static var localURL: URL { documentsURL.appendingPathComponent("Local", isDirectory: true) }
    private var indexURL: URL { Self.downloadsURL.appendingPathComponent("index.json") }

    private var downloadTasks: [String: URLSessionDownloadTask] = [:]
    private lazy var session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForResource = 600
        cfg.allowsCellularAccess = true
        return URLSession(configuration: cfg, delegate: DownloadDelegate(store: self),
                          delegateQueue: nil)
    }()

    init() {
        try? FileManager.default.createDirectory(at: Self.downloadsURL, withIntermediateDirectories: true)
        try? FileManager.default.createDirectory(at: Self.localURL, withIntermediateDirectories: true)
        loadIndex()
        scanLocalFiles()
    }

    // MARK: 索引

    private func loadIndex() {
        guard let data = try? Data(contentsOf: indexURL),
              let decoded = try? JSONDecoder().decode([DownloadedItem].self, from: data) else { return }
        // 文件被外部删掉的条目清掉
        items = decoded.filter {
            FileManager.default.fileExists(atPath: Self.downloadsURL.appendingPathComponent($0.fileName).path)
        }
    }

    private func saveIndex() {
        if let data = try? JSONEncoder().encode(items) {
            try? data.write(to: indexURL, options: .atomic)
        }
    }

    func item(for trackId: String) -> DownloadedItem? {
        items.first(where: { $0.track.id == trackId })
    }

    func isDownloaded(_ track: Track) -> Bool { item(for: track.id) != nil }

    func localFileURL(for track: Track) -> URL? {
        if let item = item(for: track.id) {
            return Self.downloadsURL.appendingPathComponent(item.fileName)
        }
        if let local = track.localFile {
            let url = Self.documentsURL.appendingPathComponent(local)
            if FileManager.default.fileExists(atPath: url.path) { return url }
        }
        return nil
    }

    var totalSize: Int64 { items.reduce(0) { $0 + $1.size } }

    // MARK: 下载

    func download(_ track: Track) async throws {
        if isDownloaded(track) { throw APIError.message("已经下载过了") }
        if downloadingIds.contains(track.id) { throw APIError.message("正在下载中") }
        if !track.playable { throw APIError.message(track.reason.isEmpty ? "不可播，不能下载" : track.reason) }
        if (track.source == "qishui" || track.source == "bodian") && track.isPreview {
            throw APIError.message("\(track.sourceName)这首只有试听片段，不能下载冒充完整版（完整版需\(track.sourceName)会员）")
        }
        if track.source == "apple" && track.isPreview {
            throw APIError.message("Apple Music 只有 30 秒试听，不能下载冒充完整版（完整版需订阅）")
        }
        if track.isGreyed {
            throw APIError.message(track.reason.isEmpty ? "这首暂时不可播，不能下载" : track.reason)
        }
        downloadingIds.insert(track.id)
        progress[track.id] = 0
        defer {
            downloadingIds.remove(track.id)
            progress[track.id] = nil
            downloadTasks[track.id] = nil
        }
        let playable = try await MusicAPI.resolvePlayURL(track)
        if (track.source == "qishui" || track.source == "bodian") && playable.trial {
            throw APIError.message("\(track.sourceName)这首只有试听片段，不能下载冒充完整版（完整版需\(track.sourceName)会员）")
        }
        if track.source == "apple" && playable.trial {
            throw APIError.message("Apple Music 只有 30 秒试听，不能下载冒充完整版（完整版需订阅）")
        }
        var req = URLRequest(url: playable.url)
        req.setValue(HTTP.pcUA, forHTTPHeaderField: "User-Agent")
        for (k, v) in playable.headers { req.setValue(v, forHTTPHeaderField: k) }

        let task = session.downloadTask(with: req)
        task.taskDescription = track.id
        downloadTasks[track.id] = task
        let tempURL: URL = try await withCheckedThrowingContinuation { cont in
            DownloadDelegate.register(trackId: track.id, continuation: cont)
            task.resume()
        }

        let ext = Self.guessExtension(url: playable.url, source: track.source)
        let safeId = track.id.replacingOccurrences(of: ":", with: "_")
            .replacingOccurrences(of: "/", with: "_")
        let fileName = "\(safeId).\(ext)"
        let dest = Self.downloadsURL.appendingPathComponent(fileName)
        try? FileManager.default.removeItem(at: dest)
        try FileManager.default.moveItem(at: tempURL, to: dest)
        var size: Int64 = 0
        if let attrs = try? FileManager.default.attributesOfItem(atPath: dest.path),
           let num = attrs[.size] as? NSNumber {
            size = num.int64Value
        }
        if size < 10240 {
            try? FileManager.default.removeItem(at: dest)
            throw APIError.message("下载到的文件太小，可能是付费/风控拦截，已丢弃")
        }

        // 歌词 + 封面一并缓存，离线可用
        var yrc = "", lrc = "", tlyric = ""
        if let raw = try? await MusicAPI.fetchLyricsRaw(track) {
            yrc = raw.yrc; lrc = raw.lrc; tlyric = raw.tlyric
        }
        var coverFile: String? = nil
        if !track.cover.isEmpty, let coverURL = URL(string: track.cover),
           let (data, _) = try? await URLSession.shared.data(from: coverURL), !data.isEmpty {
            let name = "\(safeId).cover.jpg"
            if (try? data.write(to: Self.downloadsURL.appendingPathComponent(name))) != nil {
                coverFile = name
            }
        }

        var stored = track
        stored.localFile = "Downloads/\(fileName)"
        items.insert(DownloadedItem(track: stored, fileName: fileName, coverFile: coverFile,
                                    yrc: yrc, lrc: lrc, tlyric: tlyric, size: size, downloadedAt: Date()), at: 0)
        saveIndex()
    }

    func cancelDownload(_ track: Track) {
        downloadTasks[track.id]?.cancel()
    }

    func delete(_ item: DownloadedItem) {
        try? FileManager.default.removeItem(at: Self.downloadsURL.appendingPathComponent(item.fileName))
        if let cover = item.coverFile {
            try? FileManager.default.removeItem(at: Self.downloadsURL.appendingPathComponent(cover))
        }
        items.removeAll { $0.id == item.id }
        saveIndex()
    }

    static func guessExtension(url: URL, source: String) -> String {
        let ext = url.pathExtension.lowercased()
        if ["mp3", "m4a", "aac", "flac", "wav", "ogg"].contains(ext) { return ext }
        if source == "bilibili" { return "m4a" }  // B站 dash 音频是 m4a 容器，扩展名要对 AVPlayer 才认
        return "mp3"
    }

    // MARK: 本地文件

    static let audioExtensions: Set<String> = ["mp3", "m4a", "aac", "flac", "wav", "ogg", "aiff", "caf"]

    func scanLocalFiles() {
        var found: [Track] = []
        let fm = FileManager.default
        for dir in [Self.documentsURL, Self.localURL] {
            let files = (try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
            for file in files where Self.audioExtensions.contains(file.pathExtension.lowercased()) {
                let rel = dir == Self.documentsURL ? file.lastPathComponent
                                                   : "Local/\(file.lastPathComponent)"
                let name = file.deletingPathExtension().lastPathComponent
                found.append(Track(id: "local:\(rel)", source: "local", sid: rel,
                                   title: name, artist: "本地文件", album: "", cover: "",
                                   duration: 0, playable: true, reason: "", localFile: rel))
            }
        }
        localTracks = found.sorted { $0.title < $1.title }
    }

    func importFiles(_ urls: [URL]) throws -> Int {
        var count = 0
        for url in urls {
            let accessing = url.startAccessingSecurityScopedResource()
            // 注意不能用 defer：循环里的 defer 到函数结束才执行，授权会一直攒着不释放
            do {
                var dest = Self.localURL.appendingPathComponent(url.lastPathComponent)
                var n = 1
                while FileManager.default.fileExists(atPath: dest.path) {
                    let base = url.deletingPathExtension().lastPathComponent
                    let ext = url.pathExtension
                    dest = Self.localURL.appendingPathComponent(
                        ext.isEmpty ? "\(base) (\(n))" : "\(base) (\(n)).\(ext)")
                    n += 1
                }
                try FileManager.default.copyItem(at: url, to: dest)
                count += 1
            } catch {
                if accessing { url.stopAccessingSecurityScopedResource() }
                throw error
            }
            if accessing { url.stopAccessingSecurityScopedResource() }
        }
        scanLocalFiles()
        return count
    }

    func deleteLocal(_ track: Track) {
        if let rel = track.localFile {
            try? FileManager.default.removeItem(at: Self.documentsURL.appendingPathComponent(rel))
        }
        scanLocalFiles()
    }
}

// URLSessionDownloadDelegate：进度 + 完成回调（delegate 在后台队列，跳回主线程更新）
final class DownloadDelegate: NSObject, URLSessionDownloadDelegate {
    weak var store: DownloadStore?
    private static var continuations: [String: CheckedContinuation<URL, Error>] = [:]
    private static let lock = NSLock()

    init(store: DownloadStore) { self.store = store }

    static func register(trackId: String, continuation: CheckedContinuation<URL, Error>) {
        lock.lock(); continuations[trackId] = continuation; lock.unlock()
    }

    private static func take(_ trackId: String) -> CheckedContinuation<URL, Error>? {
        lock.lock(); defer { lock.unlock() }
        return continuations.removeValue(forKey: trackId)
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask,
                    didWriteData bytesWritten: Int64, totalBytesWritten: Int64,
                    totalBytesExpectedToWrite: Int64) {
        guard let id = downloadTask.taskDescription, totalBytesExpectedToWrite > 0 else { return }
        let p = Double(totalBytesWritten) / Double(totalBytesExpectedToWrite)
        Task { @MainActor in self.store?.progress[id] = p }
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask,
                    didFinishDownloadingTo location: URL) {
        guard let id = downloadTask.taskDescription else { return }
        // location 在回调返回后即失效，先挪到临时位置再交出去
        let tmp = FileManager.default.temporaryDirectory
            .appendingPathComponent("tingxue-dl-\(UUID().uuidString)")
        do {
            try FileManager.default.moveItem(at: location, to: tmp)
            if let http = downloadTask.response as? HTTPURLResponse, http.statusCode >= 400 {
                try? FileManager.default.removeItem(at: tmp)
                Self.take(id)?.resume(throwing: APIError.message("下载失败 HTTP \(http.statusCode)"))
            } else {
                Self.take(id)?.resume(returning: tmp)
            }
        } catch {
            Self.take(id)?.resume(throwing: error)
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard let error = error, let id = task.taskDescription else { return }
        Self.take(id)?.resume(throwing: error)
    }
}
