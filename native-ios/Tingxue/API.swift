import Foundation

// 多源公开接口（免登录搜索；只播公开可播内容，不解锁 VIP）
// 逐源实测 2026-12-20（VM curl/python 同 iOS 请求头，与 Capacitor 版 src/api.js 同接口）：
// - 网易云 cloudsearch / 歌词 / 扫码 unikey：https 200 通；封面 picUrl 是 http://p*.music.126.net，
//   已统一升 https（实测 200）；外链 outer/url 对 VIP/无版权曲跳 404 页（预检如实报错）
// - 酷狗搜索：只有 http 通，https 被远端直接断开（RemoteDisconnected 实测）——必须保留 http，
//   靠 Info.plist ATS 全放行 + mobilecdn.kugou.com 例外域名；播放 getdata err_code 30020（风控/付费）
// - 酷我搜索 + anti.s：http/https 都通，已改 https（返回 https mp3），少一处明文依赖
// - B站 search/all/v2（需 buvid3 cookie）+ view + playurl dash 音频：https 200 通，
//   流带 Referer（AVURLAsset 设头；实测无 Referer 也 206，带上更稳）
// - QQ 歌曲搜索：接口返回 HTTP 500，保留代码路径，失败只标该源；播放需 vkey，暂不可播。
// 真机「连不上网络」排查结论：ATS 本已全放行（Info.plist），接口本身在同等请求下全通；
// 最常见真因是国行 iOS「无线局域网与蜂窝数据」权限对巨魔/侧载 App 默认关闭且不弹窗。
// 代码侧对策：错误按 NSURLError 码翻译成人话并给出设置路径、「我的」页网络自检+打开系统设置、
// 瞬时错误自动重试一次、HTTP 非 200 显形（不再装成空结果）。

enum APIError: LocalizedError {
    case message(String)
    var errorDescription: String? {
        switch self { case .message(let m): return m }
    }
}

typealias JSONDict = [String: Any]

func jDict(_ v: Any?) -> JSONDict { v as? JSONDict ?? [:] }
func jArr(_ v: Any?) -> [Any] { v as? [Any] ?? [] }
func jStr(_ v: Any?) -> String {
    if let s = v as? String { return s }
    if let n = v as? NSNumber { return n.stringValue }
    return ""
}
func jNum(_ v: Any?) -> Double {
    if let n = v as? NSNumber { return n.doubleValue }
    if let s = v as? String { return Double(s) ?? 0 }
    return 0
}

final class HTTP {
    static let shared = HTTP()
    static let pcUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    private let session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 15
        cfg.timeoutIntervalForResource = 45
        cfg.allowsCellularAccess = true       // 明确允许蜂窝（系统权限仍以设置为准）
        cfg.waitsForConnectivity = false      // 没网/没权限时快速失败并给出指引，不干等
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        cfg.httpCookieAcceptPolicy = .never  // cookie 全手动管理，不让系统串话
        cfg.httpShouldSetCookies = false
        return URLSession(configuration: cfg)
    }()

    struct Response {
        var status: Int
        var data: Data
        var headers: [String: String]
        var finalURL: URL?
        var json: JSONDict {
            (try? JSONSerialization.jsonObject(with: data)) as? JSONDict ?? [:]
        }
        var text: String { String(data: data, encoding: .utf8) ?? "" }
    }

    func request(_ urlString: String, method: String = "GET",
                 headers: [String: String] = [:], form: [String: String]? = nil) async throws -> Response {
        guard let url = URL(string: urlString) else { throw APIError.message("地址无效") }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue(HTTP.pcUA, forHTTPHeaderField: "User-Agent")
        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        if let form = form {
            let body = form.map { "\($0.key)=\(Self.formEncode($0.value))" }.joined(separator: "&")
            req.httpBody = body.data(using: .utf8)
            req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        }
        // 瞬时网络错误（超时/断连/DNS 抖动）自动重试一次；权限类错误不重试、直接显形指引
        var lastError: Error?
        for attempt in 0..<2 {
            do {
                let (data, resp) = try await session.data(for: req)
                let http = resp as? HTTPURLResponse
                var hdrs: [String: String] = [:]
                http?.allHeaderFields.forEach { hdrs[String(describing: $0.key)] = String(describing: $0.value) }
                let status = http?.statusCode ?? 0
                // 非 200 显形：QQ 搜索实测 HTTP 500，旧版装成空结果，用户只看到「连不上」
                if status >= 400 {
                    throw APIError.message("接口返回 HTTP \(status)（该源暂时不可用）")
                }
                return Response(status: status, data: data, headers: hdrs, finalURL: resp.url)
            } catch let error as URLError {
                lastError = error
                let retryable: Set<URLError.Code> = [.timedOut, .networkConnectionLost,
                                                     .cannotConnectToHost, .dnsLookupFailed]
                if attempt == 0, retryable.contains(error.code) {
                    try? await Task.sleep(nanoseconds: 600_000_000)
                    continue
                }
                throw APIError.message(Self.describe(error))
            }
        }
        throw APIError.message(lastError?.localizedDescription ?? "网络请求失败")
    }

    // NSURLError 翻译成人话：真机连不上时，用户能照着做，而不是看英文报错
    static func describe(_ error: URLError) -> String {
        switch error.code {
        case .notConnectedToInternet, .dataNotAllowed:
            return "连不上网络：请检查 Wi-Fi/蜂窝，并到 iPhone「设置 → 蜂窝网络」里允许「听雪」使用无线局域网与蜂窝数据（巨魔安装的 App 常见默认关闭且不弹窗）"
        case .appTransportSecurityRequiresSecureConnection:
            return "被系统 ATS 拦截了明文请求（\(error.code.rawValue)），请更新到最新版听雪"
        case .timedOut:
            return "网络超时，换个网络或稍后再试"
        case .cannotFindHost, .dnsLookupFailed:
            return "找不到服务器（DNS 失败），检查网络后重试"
        case .secureConnectionFailed, .serverCertificateUntrusted,
             .serverCertificateHasBadDate, .serverCertificateNotYetValid:
            return "安全连接失败（证书问题 \(error.code.rawValue)），检查系统时间与网络"
        case .cannotConnectToHost, .networkConnectionLost:
            return "连接被断开（\(error.code.rawValue)），稍后重试"
        default:
            return "网络错误 \(error.code.rawValue)：\(error.localizedDescription)"
        }
    }

    static func formEncode(_ s: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return s.addingPercentEncoding(withAllowedCharacters: allowed) ?? s
    }

    static func queryURL(_ base: String, _ items: [(String, String)]) -> String {
        var comps = URLComponents(string: base)
        comps?.queryItems = items.map { URLQueryItem(name: $0.0, value: $0.1) }
        return comps?.url?.absoluteString ?? base
    }
}

// 网易云登录态（Auth 注入；写操作带 PC cookie 防风控）
final class NeteaseSession {
    static let shared = NeteaseSession()
    var musicU: String = ""
    var headers: [String: String] {
        var cookie = "appver=2.9.7; os=pc; channel=netease; osver=Microsoft-Windows-10-Professional-build-19045-64bit"
        if !musicU.isEmpty { cookie += "; MUSIC_U=\(musicU)" }
        return ["Referer": "https://music.163.com/", "Cookie": cookie]
    }
}

// 封面地址统一升 https：网易云 picUrl 是 http://p*.music.126.net（https 实测 200），
// 酷狗 imgurl 也常是 http；升 https 后封面不再依赖 ATS 明文放行，AsyncImage 必达
func secureCoverURL(_ raw: String) -> String {
    var u = raw.trimmingCharacters(in: .whitespaces)
    if u.hasPrefix("//") { u = "https:" + u }
    if u.hasPrefix("http://") { u = "https://" + u.dropFirst("http://".count) }
    return u
}

enum MusicAPI {

    // MARK: 搜索（逐源）

    static func search(source: String, keyword: String) async throws -> [Track] {
        switch source {
        case "netease": return try await searchNetease(keyword)
        case "kugou": return try await searchKugou(keyword)
        case "kuwo": return try await searchKuwo(keyword)
        case "bilibili": return try await searchBilibili(keyword)
        case "qq": return try await searchQQ(keyword)
        default: throw APIError.message("未知来源")
        }
    }

    private static func neteaseTrack(_ s: JSONDict) -> Track {
        let fee = jNum(s["fee"])
        let st = jNum(jDict(s["privilege"])["st"])
        let artists = jArr(s["ar"] ?? s["artists"]).map { jStr(jDict($0)["name"]) }.joined(separator: " / ")
        let album = jDict(s["al"] ?? s["album"])
        let sid = jStr(s["id"])
        return Track(
            id: "netease:\(sid)", source: "netease", sid: sid,
            title: jStr(s["name"]), artist: artists, album: jStr(album["name"]),
            cover: secureCoverURL(jStr(album["picUrl"])),
            duration: (jNum(s["dt"]) > 0 ? jNum(s["dt"]) : jNum(s["duration"])) / 1000,
            playable: fee != 1 && st != -100,
            reason: fee == 1 ? "VIP/付费歌曲，公开接口不可播" : (st == -100 ? "无版权/已下架" : ""))
    }

    private static func searchNetease(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("https://music.163.com/api/cloudsearch/pc",
                                [("s", kw), ("type", "1"), ("offset", "0"), ("limit", "30")])
        let r = try await HTTP.shared.request(url, headers: NeteaseSession.shared.headers)
        let code = Int(jNum(r.json["code"]))
        if code != 0, code != 200 {
            throw APIError.message("网易云搜索被拦（code \(code)），稍后再试")
        }
        return jArr(jDict(r.json["result"])["songs"]).map { neteaseTrack(jDict($0)) }
    }

    private static func searchKugou(_ kw: String) async throws -> [Track] {
        // 注意：酷狗搜索 https 实测被远端断开，只有 http 通（ATS 已放行，见 Info.plist）
        let url = HTTP.queryURL("http://mobilecdn.kugou.com/api/v3/search/song",
                                [("format", "json"), ("keyword", kw), ("page", "1"),
                                 ("pagesize", "30"), ("showtype", "1")])
        let r = try await HTTP.shared.request(url)
        if Int(jNum(r.json["status"])) != 1 {
            throw APIError.message("酷狗搜索失败（err \(jStr(r.json["errcode"])))")
        }
        return jArr(jDict(r.json["data"])["info"]).map { item in
            let s = jDict(item)
            let hash = jStr(s["hash"])
            return Track(
                id: "kugou:\(hash)", source: "kugou", sid: hash,
                title: stripTags(jStr(s["songname"])), artist: jStr(s["singername"]),
                album: jStr(s["album_name"]),
                cover: secureCoverURL(jStr(s["imgurl"]).replacingOccurrences(of: "{size}", with: "400")),
                duration: jNum(s["duration"]), playable: true, reason: "",
                albumId: jStr(s["album_id"]), albumAudioId: jStr(s["album_audio_id"]))
        }
    }

    private static func searchKuwo(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("https://search.kuwo.cn/r.s",
                                [("all", kw), ("ft", "music"), ("itemset", "web_2013"),
                                 ("client", "kt"), ("pn", "0"), ("rn", "30"),
                                 ("rformat", "json"), ("encoding", "utf8")])
        let r = try await HTTP.shared.request(url)
        // 酷我返回单引号伪 JSON
        let fixed = r.text.replacingOccurrences(of: "'", with: "\"")
        let parsed = (try? JSONSerialization.jsonObject(with: Data(fixed.utf8))) as? JSONDict ?? [:]
        return jArr(parsed["abslist"]).map { item in
            let s = jDict(item)
            var rid = jStr(s["MUSICRID"]).replacingOccurrences(of: "MUSIC_", with: "")
            if rid.isEmpty { rid = jStr(s["DC_TARGETID"]) }
            let picShort = jStr(s["web_albumpic_short"])
            return Track(
                id: "kuwo:\(rid)", source: "kuwo", sid: rid,
                title: stripTags(jStr(s["SONGNAME"]).isEmpty ? jStr(s["NAME"]) : jStr(s["SONGNAME"])),
                artist: jStr(s["ARTIST"]), album: jStr(s["ALBUM"]),
                cover: picShort.isEmpty ? secureCoverURL(jStr(s["hts_MVPIC"]))
                                        : "https://img1.kuwo.cn/star/albumcover/\(picShort)",
                duration: jNum(s["DURATION"]), playable: true, reason: "")
        }
    }

    private static let biliHeaders = ["Referer": "https://www.bilibili.com/",
                                      "Cookie": "buvid3=tingxue-ios-client"]

    private static func searchBilibili(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("https://api.bilibili.com/x/web-interface/search/all/v2",
                                [("keyword", kw), ("page", "1")])
        let r = try await HTTP.shared.request(url, headers: biliHeaders)
        if Int(jNum(r.json["code"])) != 0 {
            throw APIError.message("B站搜索被拦（\(jStr(r.json["message"])))")
        }
        let groups = jArr(jDict(r.json["data"])["result"])
        let vids = groups.map { jDict($0) }.first(where: { jStr($0["result_type"]) == "video" })
        return jArr(vids?["data"]).map { item in
            let v = jDict(item)
            let pic = secureCoverURL(jStr(v["pic"]))
            let bvid = jStr(v["bvid"])
            return Track(
                id: "bilibili:\(bvid)", source: "bilibili", sid: bvid,
                title: stripTags(jStr(v["title"])), artist: jStr(v["author"]),
                album: "B站视频音频", cover: pic, duration: 0,
                playable: true, reason: "")
        }
    }

    private static func searchQQ(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("https://c.y.qq.com/soso/fcgi-bin/client_search_cp",
                                [("ct", "24"), ("qqmusic_ver", "1298"), ("new_json", "1"),
                                 ("remoteplace", "txt.yqq.song"), ("t", "0"), ("aggr", "1"),
                                 ("cr", "1"), ("p", "1"), ("n", "30"), ("w", kw), ("format", "json")])
        let r = try await HTTP.shared.request(url, headers: ["Referer": "https://y.qq.com/"])
        let list = jArr(jDict(jDict(r.json["data"])["song"])["list"])
        if list.isEmpty { throw APIError.message("QQ 公开搜索无结果/接口受限") }
        return list.map { item in
            let s = jDict(item)
            let mid = jStr(s["mid"])
            let album = jDict(s["album"])
            let albumMid = jStr(album["mid"])
            return Track(
                id: "qq:\(mid)", source: "qq", sid: mid,
                title: jStr(s["name"]).isEmpty ? jStr(s["songname"]) : jStr(s["name"]),
                artist: jArr(s["singer"]).map { jStr(jDict($0)["name"]) }.joined(separator: " / "),
                album: jStr(album["name"]),
                cover: albumMid.isEmpty ? "" : "https://y.gtimg.cn/music/photo_new/T002R300x300M000\(albumMid).jpg",
                duration: jNum(s["interval"]), playable: false,
                reason: "QQ 播放需 vkey，公开接口暂不可播")
        }
    }

    // MARK: 播放地址解析

    struct Playable {
        var url: URL
        var headers: [String: String]  // AVURLAsset / 下载请求要带的头（B站 Referer 等）
    }

    static func resolvePlayURL(_ track: Track) async throws -> Playable {
        switch track.source {
        case "netease":
            if !track.playable { throw APIError.message(track.reason.isEmpty ? "不可播" : track.reason) }
            let outer = "https://music.163.com/song/media/outer/url?id=\(track.sid).mp3"
            // 预检：无版权/VIP 时外链会跳到 404 网页，先探一下如实报错，不让播放器哑火
            var probeHeaders = NeteaseSession.shared.headers
            probeHeaders["Range"] = "bytes=0-1023"
            let probe = try await HTTP.shared.request(outer, headers: probeHeaders)
            let finalPath = probe.finalURL?.path ?? ""
            let ctype = probe.headers["Content-Type"] ?? probe.headers["content-type"] ?? ""
            if finalPath.contains("404") || ctype.contains("text/html") {
                throw APIError.message("网易云公开接口不可播（多为 VIP/无版权）")
            }
            guard let u = probe.finalURL ?? URL(string: outer) else {
                throw APIError.message("播放地址无效")
            }
            return Playable(url: u, headers: ["Referer": "https://music.163.com/"])
        case "kuwo":
            let url = HTTP.queryURL("https://antiserver.kuwo.cn/anti.s",
                                    [("type", "convert_url"), ("rid", track.sid),
                                     ("format", "mp3"), ("response", "url")])
            let r = try await HTTP.shared.request(url)
            let text = r.text.trimmingCharacters(in: .whitespacesAndNewlines)
            guard text.hasPrefix("http"), let u = URL(string: text) else {
                throw APIError.message("酷我未返回播放地址")
            }
            return Playable(url: u, headers: [:])
        case "kugou":
            let mid = "tingxue" + String(UUID().uuidString.prefix(8)).lowercased()
            let url = HTTP.queryURL("https://wwwapi.kugou.com/yy/index.php",
                                    [("r", "play/getdata"), ("hash", track.sid),
                                     ("album_id", track.albumId ?? "0"),
                                     ("album_audio_id", track.albumAudioId ?? "0"),
                                     ("mid", mid), ("platid", "4")])
            let r = try await HTTP.shared.request(url, headers: [
                "Referer": "https://www.kugou.com/", "Cookie": "kg_mid=\(mid)"])
            let d = jDict(r.json["data"])
            let play = jStr(d["play_url"]).isEmpty ? jStr(d["play_backup_url"]) : jStr(d["play_url"])
            guard !play.isEmpty, let u = URL(string: play) else {
                let err = jStr(r.json["err_code"]).isEmpty ? jStr(r.json["status"]) : jStr(r.json["err_code"])
                throw APIError.message("酷狗不可播（err \(err.isEmpty ? "未知" : err)，多为付费/风控）")
            }
            return Playable(url: u, headers: ["Referer": "https://www.kugou.com/"])
        case "bilibili":
            let viewURL = HTTP.queryURL("https://api.bilibili.com/x/web-interface/view",
                                        [("bvid", track.sid)])
            let view = try await HTTP.shared.request(viewURL, headers: biliHeaders)
            let cid = jStr(jDict(view.json["data"])["cid"])
            if cid.isEmpty || cid == "0" { throw APIError.message("B站视频信息获取失败") }
            let playURL = HTTP.queryURL("https://api.bilibili.com/x/player/playurl",
                                        [("bvid", track.sid), ("cid", cid), ("qn", "16"),
                                         ("fnval", "16"), ("fourk", "1")])
            let play = try await HTTP.shared.request(playURL, headers: biliHeaders)
            let data = jDict(play.json["data"])
            var audio = jStr(jDict(jArr(jDict(data["dash"])["audio"]).first)["baseUrl"])
            if audio.isEmpty { audio = jStr(jDict(jArr(data["durl"]).first)["url"]) }
            guard !audio.isEmpty, let u = URL(string: audio) else {
                throw APIError.message("B站未返回音频流")
            }
            return Playable(url: u, headers: ["Referer": "https://www.bilibili.com/",
                                               "User-Agent": HTTP.pcUA])
        default:
            throw APIError.message(track.reason.isEmpty ? "该源暂不可播" : track.reason)
        }
    }

    // MARK: 歌词（网易云逐字 yrc 优先，其余源暂无公开歌词）

    static func fetchLyricsRaw(_ track: Track) async throws -> (yrc: String, lrc: String)? {
        guard track.source == "netease" else { return nil }
        let url = HTTP.queryURL("https://music.163.com/api/song/lyric/v1",
                                [("id", track.sid), ("cp", "false"), ("tv", "0"), ("lv", "0"),
                                 ("rv", "0"), ("kv", "0"), ("yv", "0"), ("ytv", "0"), ("yrv", "0")])
        let r = try await HTTP.shared.request(url, headers: NeteaseSession.shared.headers)
        return (jStr(jDict(r.json["yrc"])["lyric"]), jStr(jDict(r.json["lrc"])["lyric"]))
    }

    // MARK: 网络自检（「我的」页：逐项实测 https 源 + 酷狗 http 源，定位连不上卡在哪）

    static func networkSelfTest() async -> [(String, Bool, String)] {
        let probes: [(String, String, [String: String])] = [
            ("网易云 https", "https://music.163.com/api/cloudsearch/pc?s=test&type=1&limit=1",
             NeteaseSession.shared.headers),
            ("酷狗 http（明文）", "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=test&page=1&pagesize=1&showtype=1", [:]),
            ("酷我 https", "https://search.kuwo.cn/r.s?all=test&ft=music&itemset=web_2013&client=kt&pn=0&rn=1&rformat=json&encoding=utf8", [:]),
            ("B站 https", "https://api.bilibili.com/x/web-interface/search/all/v2?keyword=test&page=1", biliHeaders),
        ]
        // 四源并行测（串行时每源超时+重试最坏要等两分钟，用户以为卡死），结果按原顺序排
        var slots: [(String, Bool, String)?] = Array(repeating: nil, count: probes.count)
        await withTaskGroup(of: (Int, String, Bool, String).self) { group in
            for (i, probe) in probes.enumerated() {
                group.addTask {
                    do {
                        let r = try await HTTP.shared.request(probe.1, headers: probe.2)
                        return (i, probe.0, true, "通（HTTP \(r.status)）")
                    } catch {
                        return (i, probe.0, false, error.localizedDescription)
                    }
                }
            }
            for await (i, name, ok, detail) in group {
                slots[i] = (name, ok, detail)
            }
        }
        return slots.compactMap { $0 }
    }

    // MARK: 网易云账号

    static func qrUnikey() async throws -> String {
        let r = try await HTTP.shared.request(
            "https://music.163.com/api/login/qrcode/unikey", method: "POST",
            headers: NeteaseSession.shared.headers, form: ["type": "1"])
        let key = jStr(r.json["unikey"])
        if key.isEmpty { throw APIError.message("二维码 key 获取失败") }
        return key  // 二维码本地生成（Auth.swift），unikey 不发第三方
    }

    struct QRCheck {
        var code: Int
        var message: String
        var musicU: String
        var profile: NeteaseProfile?
    }

    static func qrCheck(key: String) async throws -> QRCheck {
        let r = try await HTTP.shared.request(
            "https://music.163.com/api/login/qrcode/client/login", method: "POST",
            headers: NeteaseSession.shared.headers, form: ["type": "1", "key": key])
        // 800 过期 / 801 等待扫码 / 802 已扫待确认 / 803 成功（cookie 在 body 或 Set-Cookie）
        var cookie = jStr(r.json["cookie"])
        if cookie.isEmpty {
            cookie = r.headers["Set-Cookie"] ?? r.headers["set-cookie"] ?? ""
        }
        var musicU = ""
        if let m = cookie.range(of: "MUSIC_U=") {
            musicU = String(cookie[m.upperBound...].prefix(while: { $0 != ";" }))
        }
        return QRCheck(code: Int(jNum(r.json["code"])), message: jStr(r.json["message"]),
                       musicU: musicU, profile: parseProfile(r.json["profile"]))
    }

    static func parseProfile(_ v: Any?) -> NeteaseProfile? {
        let p = jDict(v)
        let uid = Int64(jNum(p["userId"]))
        guard uid != 0 else { return nil }
        return NeteaseProfile(userId: uid, nickname: jStr(p["nickname"]),
                              avatarUrl: secureCoverURL(jStr(p["avatarUrl"])))
    }

    static func fetchProfile() async throws -> NeteaseProfile? {
        let r = try await HTTP.shared.request("https://music.163.com/api/nuser/account/get",
                                              headers: NeteaseSession.shared.headers)
        return parseProfile(r.json["profile"])
    }

    static func fetchUserPlaylists(uid: Int64) async throws -> [PlaylistInfo] {
        let url = HTTP.queryURL("https://music.163.com/api/user/playlist/",
                                [("offset", "0"), ("limit", "100"), ("uid", String(uid))])
        let r = try await HTTP.shared.request(url, headers: NeteaseSession.shared.headers)
        return jArr(r.json["playlist"]).map { item in
            let p = jDict(item)
            return PlaylistInfo(id: Int64(jNum(p["id"])), name: jStr(p["name"]),
                                cover: secureCoverURL(jStr(p["coverImgUrl"])),
                                trackCount: Int(jNum(p["trackCount"])),
                                isLiked: Int(jNum(p["specialType"])) == 5)
        }
    }

    static func fetchPlaylistTracks(id: Int64) async throws -> [Track] {
        let url = HTTP.queryURL("https://music.163.com/api/v6/playlist/detail",
                                [("id", String(id)), ("n", "1000")])
        let r = try await HTTP.shared.request(url, headers: NeteaseSession.shared.headers)
        return jArr(jDict(r.json["playlist"])["tracks"]).map { neteaseTrack(jDict($0)) }
    }

    static func fetchDailyRecommend() async throws -> [Track] {
        let r = try await HTTP.shared.request(
            "https://music.163.com/api/v1/discovery/recommend/songs",
            headers: NeteaseSession.shared.headers)
        return jArr(r.json["recommend"]).map { neteaseTrack(jDict($0)) }
    }

    // 红心：写操作带 PC cookie 防风控，错误显形不吞
    static func likeSong(songId: String, like: Bool) async throws {
        let url = HTTP.queryURL("https://music.163.com/api/song/like",
                                [("alg", "itembased"), ("trackId", songId),
                                 ("like", like ? "true" : "false"), ("time", "3")])
        let r = try await HTTP.shared.request(url, method: "POST",
                                              headers: NeteaseSession.shared.headers, form: [:])
        if Int(jNum(r.json["code"])) != 200 {
            let msg = jStr(r.json["message"])
            throw APIError.message(msg.isEmpty ? "红心失败 code=\(Int(jNum(r.json["code"])))" : msg)
        }
    }

    static func fetchLikedIds(uid: Int64) async throws -> Set<String> {
        let url = HTTP.queryURL("https://music.163.com/api/song/like/get",
                                [("uid", String(uid))])
        let r = try await HTTP.shared.request(url, headers: NeteaseSession.shared.headers)
        return Set(jArr(r.json["ids"]).map { jStr($0) })
    }
}
