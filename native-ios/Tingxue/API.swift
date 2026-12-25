import Foundation
import CommonCrypto
import CryptoKit

// 接口层对齐空间源码 server/src/actions.ts：
// - 网易云走 weapi（AES-128-CBC 双层 + RSA raw，PC 客户端 cookie 防风控，
//   写操作错误显形不吞）；只播账号有权播放的内容，不解锁 VIP/灰色歌曲。
// - 多源（QQ音乐/B站/酷狗/酷我/咪咕/波点/汽水）只取公开可播流，逐源失败只标该源。
//   汽水走车机开放搜索 + 公开元数据（seo_track），未登录：免费曲完整 m4a，
//   会员曲只有试听片段，如实标「试听」，不解密、不冒充完整。
// - 登录 cookie 只存本机钥匙串（Auth.swift），不上传、不入仓库。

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
func jInt(_ v: Any?) -> Int { Int(jNum(v)) }
func jInt64(_ v: Any?) -> Int64 { Int64(jNum(v)) }

final class HTTP {
    static let shared = HTTP()
    // 照 actions.ts UA
    static let pcUA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0"

    private let session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 15
        cfg.timeoutIntervalForResource = 45
        cfg.allowsCellularAccess = true
        cfg.waitsForConnectivity = false
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        cfg.httpCookieAcceptPolicy = .never  // cookie 全手动管理，不让系统串话
        cfg.httpShouldSetCookies = false
        return URLSession(configuration: cfg)
    }()

    struct Response {
        var status: Int
        var data: Data
        var headers: [String: String]
        var setCookies: [String]
        var finalURL: URL?
        var json: JSONDict {
            (try? JSONSerialization.jsonObject(with: data)) as? JSONDict ?? [:]
        }
        var text: String { String(data: data, encoding: .utf8) ?? "" }
    }

    func request(_ urlString: String, method: String = "GET",
                 headers: [String: String] = [:], form: [String: String]? = nil,
                 jsonBody: Data? = nil, timeout: TimeInterval? = nil) async throws -> Response {
        guard let url = URL(string: urlString) else { throw APIError.message("地址无效") }
        var req = URLRequest(url: url)
        req.httpMethod = method
        if let timeout = timeout { req.timeoutInterval = timeout }
        req.setValue(HTTP.pcUA, forHTTPHeaderField: "User-Agent")
        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        if let form = form {
            req.httpBody = form.map { "\($0.key)=\(Self.formEncode($0.value))" }
                .joined(separator: "&").data(using: .utf8)
            req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        }
        if let jsonBody = jsonBody {
            req.httpBody = jsonBody
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        var lastError: Error?
        for attempt in 0..<2 {
            do {
                let (data, resp) = try await session.data(for: req)
                let http = resp as? HTTPURLResponse
                var hdrs: [String: String] = [:]
                var setCookies: [String] = []
                http?.allHeaderFields.forEach { k, v in
                    let key = String(describing: k)
                    hdrs[key] = String(describing: v)
                    if key.lowercased() == "set-cookie" {
                        setCookies.append(String(describing: v))
                    }
                }
                // URLSession 会把多个 Set-Cookie 合并进一个头；逐个解析交给
                // extractCookiePairs（照 actions.ts 双路提取，MUSIC_U 藏在里面）
                if let http = http, let respURL = http.url {
                    let cookies = HTTPCookie.cookies(
                        withResponseHeaderFields: hdrs, for: respURL)
                    setCookies.append(contentsOf: cookies.map { "\($0.name)=\($0.value)" })
                }
                let status = http?.statusCode ?? 0
                if status >= 400 {
                    throw APIError.message("接口返回 HTTP \(status)（该源暂时不可用）")
                }
                return Response(status: status, data: data, headers: hdrs,
                                setCookies: setCookies, finalURL: resp.url)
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

    static func describe(_ error: URLError) -> String {
        switch error.code {
        case .notConnectedToInternet, .dataNotAllowed:
            return "连不上网络：请检查 Wi-Fi/蜂窝，并到 iPhone「设置 → 蜂窝网络」里允许「听雪」使用无线局域网与蜂窝数据（巨魔安装的 App 常见默认关闭且不弹窗）"
        case .appTransportSecurityRequiresSecureConnection:
            return "被系统 ATS 拦截了明文请求（\(error.code.rawValue)），请更新到最新版听雪"
        case .timedOut:
            return "接口响应超时，检查一下网络再重试"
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

// MARK: - 网易云会话（PC 客户端身份，照 actions.ts CLIENT_COOKIES）

final class NeteaseSession {
    static let shared = NeteaseSession()
    /// 完整登录 cookie 串（name=value; ...），只存钥匙串
    var cookie: String = ""
    var isLoggedIn: Bool { cookie.contains("MUSIC_U=") }

    /// 稳定 deviceId：扫码与后续请求必须同一客户端身份，否则写操作被风控
    static var deviceId: String {
        let key = "tx-device-id"
        if let saved = UserDefaults.standard.string(forKey: key), saved.count == 32 {
            return saved
        }
        let hex = (0..<16).map { _ in String(format: "%02x", UInt8.random(in: 0...255)) }.joined()
        UserDefaults.standard.set(hex, forKey: key)
        return hex
    }

    static var clientCookies: [(String, String)] {
        [("os", "pc"), ("appver", "3.0.0"), ("deviceId", deviceId),
         ("channel", "netease"),
         ("osver", "Microsoft-Windows-10-Professional-build-22631-64bit")]
    }

    /// 照 actions.ts withClientCookies：登录 cookie 缺的 PC 字段补齐
    static func withClientCookies(_ cookie: String) -> String {
        if cookie.isEmpty { return cookie }
        let present = Set(cookie.split(separator: ";").map {
            String($0).trimmingCharacters(in: .whitespaces)
                .split(separator: "=", maxSplits: 1).first.map(String.init) ?? ""
        })
        let extra = clientCookies.filter { !present.contains($0.0) }
            .map { "\($0.0)=\($0.1)" }
        return extra.isEmpty ? cookie : cookie + "; " + extra.joined(separator: "; ")
    }

    /// 照 actions.ts QR_CLIENT_COOKIE
    static var qrClientCookie: String { "os=pc; appver=3.0.0; deviceId=\(deviceId)" }
}

// 封面地址统一升 https（actions.ts httpsImageUrl）；网易云封面按尺寸取图
// （App.tsx coverUrl：music.126.net 才认 ?param=WxH）
func secureCoverURL(_ raw: String) -> String {
    var u = raw.trimmingCharacters(in: .whitespaces)
    if u.hasPrefix("//") { u = "https:" + u }
    if u.hasPrefix("http://") { u = "https://" + u.dropFirst("http://".count) }
    return u
}

func coverURL(_ cover: String, size: Int = 200) -> String {
    if cover.isEmpty { return "" }
    let https = secureCoverURL(cover)
    if https.contains("music.126.net") {
        let base = https.split(separator: "?", maxSplits: 1).first.map(String.init) ?? https
        return "\(base)?param=\(size)y\(size)"
    }
    return https
}

// MARK: - weapi 加密（照 actions.ts：AES-128-CBC 双层 + RSA raw 65537）

enum Weapi {
    private static let iv = "0102030405060708"
    private static let presetKey = "0CoJUm6Qyw8W8jud"
    private static let modulusHex =
        "e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"

    static func aesEncrypt(_ text: String, key: String) -> String {
        let input = Array(text.utf8)
        let keyBytes = Array(key.utf8)
        let ivBytes = Array(iv.utf8)
        var out = [UInt8](repeating: 0, count: input.count + kCCBlockSizeAES128)
        var moved = 0
        let status = CCCrypt(CCOperation(kCCEncrypt), CCAlgorithm(kCCAlgorithmAES),
                             CCOptions(kCCOptionPKCS7Padding),
                             keyBytes, keyBytes.count, ivBytes,
                             input, input.count, &out, out.count, &moved)
        guard status == kCCSuccess else { return "" }
        return Data(out.prefix(moved)).base64EncodedString()
    }

    /// RSA raw：secret 反转后作大整数，^65537 mod modulus，输出 256 位 hex
    static func rsaEncryptRaw(_ secret: String) -> String {
        let reversed = Array(String(secret.reversed()).utf8)
        var message = BigUInt(bytesBE: reversed)
        let modulus = BigUInt(hex: modulusHex)
        message = message.modPow(exp: 65537, mod: modulus)
        return message.hexPadded(256)
    }

    static func encrypt(_ data: JSONDict) -> [String: String] {
        let alphabet = Array("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789")
        let secret = String((0..<16).map { _ in alphabet[Int.random(in: 0..<alphabet.count)] })
        let json = (try? JSONSerialization.data(withJSONObject: data)) ?? Data()
        let text = String(data: json, encoding: .utf8) ?? "{}"
        let params = aesEncrypt(aesEncrypt(text, key: presetKey), key: secret)
        return ["params": params, "encSecKey": rsaEncryptRaw(secret)]
    }
}

/// 最小大整数（仅供 RSA raw 1024 位模幂）：小端 UInt32 limbs，
/// 模乘用移位加，指数 65537 只有 17 位，足够快且不易写错。
struct BigUInt {
    var limbs: [UInt32]  // 小端，至少 1 个

    init(bytesBE bytes: [UInt8]) {
        var out: [UInt32] = []
        var i = bytes.count
        while i > 0 {
            var limb: UInt32 = 0
            for j in 0..<4 where i - 1 - j >= 0 {
                limb |= UInt32(bytes[i - 1 - j]) << (8 * j)
            }
            out.append(limb)
            i -= 4
        }
        limbs = out.isEmpty ? [0] : out
        trim()
    }

    init(hex: String) {
        var bytes: [UInt8] = []
        var chars = Array(hex)
        if chars.count % 2 == 1 { chars.insert("0", at: 0) }
        var i = 0
        while i < chars.count {
            bytes.append(UInt8(String(chars[i...(i + 1)]), radix: 16) ?? 0)
            i += 2
        }
        self.init(bytesBE: bytes)
    }

    mutating func trim() {
        while limbs.count > 1 && limbs.last == 0 { limbs.removeLast() }
    }

    func compare(_ other: BigUInt) -> Int {
        if limbs.count != other.limbs.count { return limbs.count < other.limbs.count ? -1 : 1 }
        var i = limbs.count - 1
        while i >= 0 {
            if limbs[i] != other.limbs[i] { return limbs[i] < other.limbs[i] ? -1 : 1 }
            i -= 1
        }
        return 0
    }

    /// self - other，要求 self >= other
    func subtracting(_ other: BigUInt) -> BigUInt {
        var out = limbs
        var borrow: Int64 = 0
        for i in 0..<out.count {
            let sub = i < other.limbs.count ? Int64(other.limbs[i]) : 0
            var v = Int64(out[i]) - sub - borrow
            if v < 0 { v += 1 << 32; borrow = 1 } else { borrow = 0 }
            out[i] = UInt32(v)
        }
        var r = BigUInt(bytesBE: [])
        r.limbs = out
        r.trim()
        return r
    }

    func adding(_ other: BigUInt) -> BigUInt {
        var out: [UInt32] = []
        var carry: UInt64 = 0
        for i in 0..<max(limbs.count, other.limbs.count) {
            let a = i < limbs.count ? UInt64(limbs[i]) : 0
            let b = i < other.limbs.count ? UInt64(other.limbs[i]) : 0
            let v = a + b + carry
            out.append(UInt32(v & 0xFFFF_FFFF))
            carry = v >> 32
        }
        if carry > 0 { out.append(UInt32(carry)) }
        var r = BigUInt(bytesBE: [])
        r.limbs = out.isEmpty ? [0] : out
        r.trim()
        return r
    }

    func shiftedLeftOne() -> BigUInt {
        var out: [UInt32] = []
        var carry: UInt32 = 0
        for limb in limbs {
            out.append((limb << 1) | carry)
            carry = limb >> 31
        }
        if carry > 0 { out.append(carry) }
        var r = BigUInt(bytesBE: [])
        r.limbs = out
        r.trim()
        return r
    }

    func mod(_ m: BigUInt) -> BigUInt {
        var r = self
        // 逐位长除：从最高位往下，r 始终 < 2m
        let totalBits = limbs.count * 32
        var result = BigUInt(bytesBE: [])
        var i = totalBits - 1
        while i >= 0 {
            result = result.shiftedLeftOne()
            let bit = (limbs[i / 32] >> (i % 32)) & 1
            if bit == 1 {
                if result.limbs.isEmpty { result.limbs = [1] } else { result.limbs[0] |= 1 }
            }
            if result.compare(m) >= 0 { result = result.subtracting(m) }
            i -= 1
        }
        r = result
        r.trim()
        return r
    }

    func mulMod(_ other: BigUInt, mod m: BigUInt) -> BigUInt {
        var result = BigUInt(bytesBE: [])
        var a = self.mod(m)
        let totalBits = other.limbs.count * 32
        for i in 0..<totalBits {
            if ((other.limbs[i / 32] >> (i % 32)) & 1) == 1 {
                result = result.adding(a)
                if result.compare(m) >= 0 { result = result.subtracting(m) }
            }
            a = a.shiftedLeftOne()
            if a.compare(m) >= 0 { a = a.subtracting(m) }
        }
        return result
    }

    func modPow(exp: Int, mod m: BigUInt) -> BigUInt {
        var result = BigUInt(bytesBE: [1])
        var base = self.mod(m)
        var e = exp
        while e > 0 {
            if e & 1 == 1 { result = result.mulMod(base, mod: m) }
            e >>= 1
            if e > 0 { base = base.mulMod(base, mod: m) }
        }
        return result
    }

    func hexPadded(_ length: Int) -> String {
        var s = ""
        var i = limbs.count - 1
        while i >= 0 {
            s += String(format: "%08x", limbs[i])
            i -= 1
        }
        let trimmed = String(s.drop(while: { $0 == "0" }))
        let body = trimmed.isEmpty ? "0" : trimmed
        return String(repeating: "0", count: max(0, length - body.count)) + body
    }
}

// MARK: - weapi 调用与归一化（照 actions.ts）

struct WeapiResult {
    var body: JSONDict
    var setCookies: [String]
}

func weapi(_ path: String, _ data: JSONDict, cookie: String? = nil,
           timeout: TimeInterval = 12) async throws -> WeapiResult {
    let rawCookie = cookie ?? NeteaseSession.shared.cookie
    let fullCookie = NeteaseSession.withClientCookies(rawCookie)
    var csrf = ""
    if let r = fullCookie.range(of: "__csrf=") {
        csrf = String(fullCookie[r.upperBound...].prefix(while: { $0 != ";" }))
    }
    // timestamp 防中间缓存（二维码轮询尤其重要，照 actions.ts）
    let ts = Int(Date().timeIntervalSince1970 * 1000)
    let url = "https://music.163.com/weapi\(path)?csrf_token=\(csrf)&timestamp=\(ts)"
    var headers = ["Referer": "https://music.163.com"]
    if !fullCookie.isEmpty { headers["Cookie"] = fullCookie }
    do {
        let r = try await HTTP.shared.request(url, method: "POST", headers: headers,
                                              form: Weapi.encrypt(data), timeout: timeout)
        if r.json.isEmpty && !r.data.isEmpty {
            throw APIError.message("音乐服务返回异常（HTTP \(r.status)），稍后再试")
        }
        return WeapiResult(body: r.json, setCookies: r.setCookies)
    } catch let e as APIError {
        throw e
    } catch {
        throw APIError.message("连不上音乐服务（\(error.localizedDescription)）")
    }
}

/// 短时内存缓存（照 actions.ts cached，防重复视图猛打网易云）
final class APICache {
    static let shared = APICache()
    private var store: [String: (at: Date, value: Any)] = [:]
    func get<T>(_ key: String, ttl: TimeInterval) -> T? {
        guard let hit = store[key], Date().timeIntervalSince(hit.at) < ttl else { return nil }
        return hit.value as? T
    }
    func set(_ key: String, _ value: Any) {
        if store.count > 300 { store.removeAll() }
        store[key] = (Date(), value)
    }
    func remove(_ key: String) { store[key] = nil }
    func clear() { store.removeAll() }
}

func normalizeTrack(_ raw: JSONDict, loggedIn: Bool = false) -> Track {
    let artists = jArr(raw["ar"] ?? raw["artists"]).map { jDict($0) }
    let album = jDict(raw["al"] ?? raw["album"])
    let privilege = jDict(raw["privilege"])
    let fee = jInt(raw["fee"])
    let pl = privilege["pl"] == nil ? -1 : jInt(privilege["pl"])
    let st = privilege["st"] == nil ? jInt(raw["st"]) : jInt(privilege["st"])
    var playable = true
    var reason = ""
    if pl == 0 {
        playable = false
        if loggedIn {
            reason = "当前账号不可播（无版权或需要更高会员等级）"
        } else if st < 0 && fee != 1 {
            reason = "暂无版权，当前账号不可播"
        } else if fee == 1 {
            reason = "VIP 歌曲，登录后按你的账号权限播放"
        } else {
            reason = "当前账号不可播（可能需要 VIP 或已下架）"
        }
    }
    let sid = jStr(raw["id"])
    let names = artists.map { jStr($0["name"]) }.filter { !$0.isEmpty }.joined(separator: " / ")
    return Track(
        id: "netease:\(sid)", source: "netease", sid: sid,
        title: jStr(raw["name"]).isEmpty ? "未知歌曲" : jStr(raw["name"]),
        artist: names.isEmpty ? "未知歌手" : names,
        album: jStr(album["name"]),
        // 排行等接口的 song 形状不一：al.picUrl / album.blurPicUrl /
        // song.picUrl / coverImgUrl 都见过，逐个兜底，别让封面为空变灰占位。
        cover: secureCoverURL(
            [jStr(album["picUrl"]), jStr(album["blurPicUrl"]),
             jStr(raw["picUrl"]), jStr(raw["coverImgUrl"])]
                .first(where: { !$0.isEmpty }) ?? ""),
        duration: (jNum(raw["dt"]) > 0 ? jNum(raw["dt"]) : jNum(raw["duration"])) / 1000,
        playable: playable, reason: reason,
        artistId: artists.first.map { jInt64($0["id"]) },
        neteaseAlbumId: jInt64(album["id"]),
        mvId: jInt64(raw["mv"] ?? raw["mvid"]),
        fee: fee)
}

func normalizePlaylist(_ raw: JSONDict, myUid: Int64 = 0) -> PlaylistInfo {
    let creator = jDict(raw["creator"])
    return PlaylistInfo(
        id: jInt64(raw["id"]),
        name: jStr(raw["name"]).isEmpty ? "未命名歌单" : jStr(raw["name"]),
        cover: secureCoverURL(jStr(raw["coverImgUrl"])),
        trackCount: jInt(raw["trackCount"]),
        isLiked: jInt(raw["specialType"]) == 5,
        playCount: jInt(raw["playCount"]),
        creator: jStr(creator["nickname"]),
        description: jStr(raw["description"]),
        mine: myUid > 0 && jInt64(raw["userId"]) == myUid,
        creatorId: jInt64(raw["userId"]),
        subscribed: (raw["subscribed"] as? Bool) ?? false)
}

func normalizeAlbum(_ raw: JSONDict) -> AlbumInfo {
    let artist = jDict(raw["artist"])
    let artists = jArr(raw["artists"]).map { jDict($0) }
    let name = jStr(artist["name"]).isEmpty
        ? artists.map { jStr($0["name"]) }.filter { !$0.isEmpty }.joined(separator: " / ")
        : jStr(artist["name"])
    return AlbumInfo(
        id: jInt64(raw["id"]),
        name: jStr(raw["name"]).isEmpty ? "未命名专辑" : jStr(raw["name"]),
        cover: secureCoverURL(jStr(raw["picUrl"] ?? raw["blurPicUrl"])),
        artist: name,
        artistId: jInt64(artist["id"] ?? artists.first?["id"]),
        publishTime: jNum(raw["publishTime"]),
        trackCount: jInt(raw["size"] ?? raw["trackCount"]),
        description: String(jStr(raw["description"]).prefix(600)))
}

func normalizeComment(_ raw: JSONDict) -> SongComment {
    let user = jDict(raw["user"])
    let replied = jDict(jArr(raw["beReplied"]).first)
    let repliedUser = jDict(replied["user"])
    return SongComment(
        id: jInt64(raw["commentId"]),
        content: jStr(raw["content"]),
        time: jNum(raw["time"]),
        likedCount: jInt(raw["likedCount"]),
        liked: (raw["liked"] as? Bool) ?? false,
        nickname: jStr(user["nickname"]).isEmpty ? "网易云用户" : jStr(user["nickname"]),
        avatarUrl: secureCoverURL(jStr(user["avatarUrl"])),
        userId: jInt64(user["userId"]),
        beReplied: jStr(replied["content"]).isEmpty ? ""
            : "\(jStr(repliedUser["nickname"]))：\(jStr(replied["content"]))")
}

/// 写操作结果显形（照 actions.ts writeResult）
func writeResult(_ body: JSONDict, okMessage: String) -> (ok: Bool, message: String) {
    let ok = jInt(body["code"]) == 200
    if ok { return (true, okMessage) }
    let msg = jStr(body["message"]).isEmpty ? jStr(body["msg"]) : jStr(body["message"])
    return (false, "\(msg.isEmpty ? "操作失败" : msg)（code \(body["code"] == nil ? "?" : jStr(body["code"]))），稍后再试")
}

func fetchTracksByIds(_ ids: [Int64]) async throws -> [Track] {
    var byId: [Int64: Track] = [:]
    let loggedIn = NeteaseSession.shared.isLoggedIn
    var i = 0
    while i < ids.count {
        let slice = Array(ids[i..<min(i + 500, ids.count)])
        let c = "[" + slice.map { "{\"id\":\($0)}" }.joined(separator: ",") + "]"
        let r = try await weapi("/v3/song/detail", ["c": c], timeout: 25)
        let privileges = jArr(r.body["privileges"]).map { jDict($0) }
        for raw in jArr(r.body["songs"]) {
            var s = jDict(raw)
            if let priv = privileges.first(where: { jInt64($0["id"]) == jInt64(s["id"]) }) {
                s["privilege"] = priv
            }
            let t = normalizeTrack(s, loggedIn: loggedIn)
            byId[t.neteaseId] = t
        }
        i += 500
    }
    return ids.compactMap { byId[$0] }
}

enum MusicAPI {
    static var loggedIn: Bool { NeteaseSession.shared.isLoggedIn }
    static var uid: Int64 { AuthUID.shared.value }

    // MARK: 搜索（actions.ts search / multiSearch 的网易云部分）

    struct SearchResult {
        var tracks: [Track] = []
        var playlists: [PlaylistInfo] = []
        var artists: [ArtistInfo] = []
        var albums: [AlbumInfo] = []
        var total: Int = 0
    }

    static func searchNeteaseKind(_ kw: String, kind: String, offset: Int = 0) async throws -> SearchResult {
        let type = kind == "song" ? 1 : kind == "playlist" ? 1000 : kind == "album" ? 10 : 100
        let key = "search:\(uid):\(type):\(offset):\(kw)"
        if let hit: SearchResult = APICache.shared.get(key, ttl: 60) { return hit }
        let r = try await weapi("/cloudsearch/pc",
                                ["s": kw, "type": type, "limit": 30, "offset": offset, "total": true])
        let result = jDict(r.body["result"])
        if jInt(r.body["code"]) != 200 && r.body["result"] == nil {
            throw APIError.message("搜索失败（code \(jStr(r.body["code"]))），稍后再试")
        }
        let out = SearchResult(
            tracks: jArr(result["songs"]).map { normalizeTrack(jDict($0), loggedIn: loggedIn) },
            playlists: jArr(result["playlists"]).map { normalizePlaylist(jDict($0), myUid: uid) },
            artists: jArr(result["artists"]).map { raw in
                let a = jDict(raw)
                return ArtistInfo(id: jInt64(a["id"]), name: jStr(a["name"]),
                                  cover: secureCoverURL(jStr(a["picUrl"] ?? a["img1v1Url"])),
                                  brief: "", musicSize: jInt(a["musicSize"]),
                                  albumSize: jInt(a["albumSize"]), mvSize: 0,
                                  fans: 0, followed: false)
            },
            albums: jArr(result["albums"]).map { normalizeAlbum(jDict($0)) },
            total: jInt(result["songCount"] ?? result["playlistCount"]
                        ?? result["artistCount"] ?? result["albumCount"]))
        APICache.shared.set(key, out)
        return out
    }

    // MARK: 播放地址 / 歌词 / 详情

    struct Playable {
        var url: URL
        var headers: [String: String]
        var trial: Bool = false
        var reason: String = ""
    }

    /// 网易云 songUrl（actions.ts）：按音质取新鲜地址，试听/不可播如实标注
    static func neteaseSongUrl(id: Int64, br: Int) async throws -> Playable {
        let r = try await weapi("/song/enhance/player/url", ["ids": "[\(id)]", "br": br])
        let item = jDict(jArr(r.body["data"]).first)
        let urlStr = jStr(item["url"])
        let trial = item["freeTrialInfo"] != nil && !(item["freeTrialInfo"] is NSNull)
        guard !urlStr.isEmpty, let url = URL(string: secureCoverURL(urlStr)) else {
            throw APIError.message(loggedIn
                ? "这首歌当前账号不可播（无版权或需要更高会员等级）"
                : "这首歌需要登录/VIP 才能播，扫码登录后再试")
        }
        return Playable(url: url, headers: ["Referer": "https://music.163.com/"],
                        trial: trial, reason: trial ? "正在试听片段（完整版需要 VIP）" : "")
    }

    static func fetchLyricsRaw(_ track: Track) async throws -> (yrc: String, lrc: String, tlyric: String)? {
        if track.isLocal { return nil }
        if track.source == "netease" {
            let key = "lyric:\(track.sid)"
            if let hit: (String, String, String) = APICache.shared.get(key, ttl: 600) {
                return (hit.0, hit.1, hit.2)
            }
            let r = try await weapi("/song/lyric/v1",
                                    ["id": track.neteaseId, "cp": false, "tv": 0, "lv": 0,
                                     "rv": 0, "kv": 0, "yv": 0, "ytv": 0, "yrv": 0])
            let out = (jStr(jDict(r.body["yrc"])["lyric"]),
                       jStr(jDict(r.body["lrc"])["lyric"]),
                       jStr(jDict(r.body["tlyric"])["lyric"]))
            APICache.shared.set(key, out)
            return out
        }
        if track.source == "qishui" {
            let key = "srclyric:qishui:\(track.sid)"
            if let hit: (String, String) = APICache.shared.get(key, ttl: 600) {
                return (hit.0, hit.1, "")
            }
            let out = (try? await qishuiLyric(track.sid)) ?? ("", "")
            APICache.shared.set(key, out)
            return (out.0, out.1, "")
        }
        // QQ/酷狗/波点/咪咕有歌词（汽水见上）
        let key = "srclyric:\(track.source):\(track.sid)"
        if let hit: String = APICache.shared.get(key, ttl: 600) { return ("", hit, "") }
        var lrc = ""
        if track.source == "qq" { lrc = (try? await qqLyric(track.sid)) ?? "" }
        if track.source == "kugou" { lrc = (try? await kugouLyric(track.sid)) ?? "" }
        if track.source == "bodian" { lrc = (try? await bodianLyric(track.sid)) ?? "" }
        if track.source == "migu" { lrc = (try? await miguLyric(track)) ?? "" }
        APICache.shared.set(key, lrc)
        return ("", lrc, "")
    }

    static func songDetail(ids: [Int64]) async throws -> [Track] {
        let c = "[" + ids.map { "{\"id\":\($0)}" }.joined(separator: ",") + "]"
        let r = try await weapi("/v3/song/detail", ["c": c])
        let privileges = jArr(r.body["privileges"]).map { jDict($0) }
        return jArr(r.body["songs"]).map { raw in
            var s = jDict(raw)
            if let priv = privileges.first(where: { jInt64($0["id"]) == jInt64(s["id"]) }) {
                s["privilege"] = priv
            }
            return normalizeTrack(s, loggedIn: loggedIn)
        }
    }

    // MARK: 歌单

    struct PlaylistPage {
        var playlist: PlaylistInfo
        var tracks: [Track]
        var total: Int
    }

    private static func playlistMeta(id: Int64) async throws -> (PlaylistInfo, [Int64]) {
        let key = "playlist-meta:\(uid):\(id)"
        if let hit: (PlaylistInfo, [Int64]) = APICache.shared.get(key, ttl: 180) { return hit }
        let r = try await weapi("/v6/playlist/detail", ["id": id, "n": 100000, "s": 8], timeout: 25)
        let raw = jDict(r.body["playlist"])
        if jInt64(raw["id"]) == 0 {
            throw APIError.message("歌单不存在或暂时打不开（可能是私密歌单）")
        }
        let ids = jArr(raw["trackIds"]).map { jInt64(jDict($0)["id"]) }
        var playlist = normalizePlaylist(raw, myUid: uid)
        playlist.description = String(playlist.description.prefix(300))
        let out = (playlist, ids)
        APICache.shared.set(key, out)
        return out
    }

    /// actions.ts playlistDetail：分页 + 歌单内全量搜索
    static func playlistDetail(id: Int64, offset: Int = 0, limit: Int = 200,
                               q: String = "") async throws -> PlaylistPage {
        let (playlist, trackIds) = try await playlistMeta(id: id)
        if !q.isEmpty {
            let key = "playlist-all:\(uid):\(id):\(trackIds.count)"
            let all: [Track]
            if let hit: [Track] = APICache.shared.get(key, ttl: 300) {
                all = hit
            } else {
                all = try await fetchTracksByIds(trackIds)
                APICache.shared.set(key, all)
            }
            let kw = q.lowercased()
            let hits = all.filter {
                $0.title.lowercased().contains(kw) || $0.artist.lowercased().contains(kw)
                    || $0.album.lowercased().contains(kw)
            }
            return PlaylistPage(playlist: playlist,
                                tracks: Array(hits.dropFirst(offset).prefix(limit)),
                                total: hits.count)
        }
        let pageIds = Array(trackIds.dropFirst(offset).prefix(limit))
        let tracks = pageIds.isEmpty ? [] : try await fetchTracksByIds(pageIds)
        return PlaylistPage(playlist: playlist, tracks: tracks,
                            total: trackIds.isEmpty ? playlist.trackCount : trackIds.count)
    }

    /// actions.ts myPlaylists：一次取 1000 个，本地分页/过滤
    static func myPlaylistsAll() async throws -> [PlaylistInfo] {
        guard loggedIn, uid > 0 else { return [] }
        let key = "myplaylists:\(uid)"
        if let hit: [PlaylistInfo] = APICache.shared.get(key, ttl: 90) { return hit }
        let r = try await weapi("/user/playlist",
                                ["uid": uid, "limit": 1000, "offset": 0, "includeVideo": true],
                                timeout: 20)
        let out = jArr(r.body["playlist"]).map { raw -> PlaylistInfo in
            var p = normalizePlaylist(jDict(raw), myUid: uid)
            p.description = String(p.description.prefix(120))
            if p.isLiked { p.mine = true }
            return p
        }
        APICache.shared.set(key, out)
        return out
    }

    static func fetchLikedIds() async throws -> Set<String> {
        guard loggedIn, uid > 0 else { return [] }
        let key = "liked:\(uid)"
        if let hit: Set<String> = APICache.shared.get(key, ttl: 60) { return hit }
        let r = try await weapi("/song/like/get", ["uid": uid], timeout: 20)
        let ids = Set(jArr(r.body["ids"]).map { jStr($0) }.filter { (Int64($0) ?? 0) > 0 })
        APICache.shared.set(key, ids)
        return ids
    }

    static func fetchDailyRecommend() async throws -> [Track] {
        guard loggedIn else { return [] }
        let r = try await weapi("/v3/discovery/recommend/songs", [:])
        let data = jDict(r.body["data"])
        let songs = jArr(data["dailySongs"] ?? r.body["recommend"])
        return songs.map { normalizeTrack(jDict($0), loggedIn: true) }
    }

    static func discoverPlaylists() async throws -> [PlaylistInfo] {
        let key = "discover:\(uid)"
        if let hit: [PlaylistInfo] = APICache.shared.get(key, ttl: 300) { return hit }
        var out: [PlaylistInfo] = []
        if loggedIn, let r = try? await weapi("/v1/discovery/recommend/resource", [:]) {
            out = jArr(r.body["recommend"]).map { raw in
                var p = jDict(raw)
                if p["coverImgUrl"] == nil { p["coverImgUrl"] = p["picUrl"] }
                return normalizePlaylist(p, myUid: uid)
            }
            out = Array(out.prefix(12))
        }
        if out.isEmpty {
            let r = try await weapi("/personalized/playlist",
                                    ["limit": 12, "total": true, "n": 1000])
            out = jArr(r.body["result"]).map { raw in
                var p = jDict(raw)
                if p["coverImgUrl"] == nil { p["coverImgUrl"] = p["picUrl"] }
                return normalizePlaylist(p, myUid: uid)
            }
        }
        APICache.shared.set(key, out)
        return out
    }

    // MARK: 写操作（错误显形，照 actions.ts 文案）

    static func likeSong(songId: String, like: Bool) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/radio/like",
                                ["alg": "itembased", "trackId": Int64(songId) ?? 0,
                                 "like": like ? "true" : "false", "time": "3"])
        let ok = jInt(r.body["code"]) == 200
        if ok {
            APICache.shared.remove("liked:\(uid)")
            APICache.shared.remove("myplaylists:\(uid)")
            return like ? "已红心" : "已取消红心"
        }
        let msg = jStr(r.body["message"])
        throw APIError.message("红心失败（\(msg.isEmpty ? "code \(jStr(r.body["code"]))" : msg)），稍后再试")
    }

    static func addToPlaylist(pid: Int64, trackId: Int64) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playlist/manipulate/tracks",
                                ["op": "add", "pid": pid,
                                 "trackIds": "[\"\(trackId)\"]", "imme": "true"])
        if jInt(r.body["code"]) == 200 { APICache.shared.clear(); return "已收藏到歌单" }
        let msg = jStr(r.body["message"])
        throw APIError.message(msg.isEmpty ? "收藏失败（code \(jStr(r.body["code"]))），稍后再试" : msg)
    }

    static func removeFromPlaylist(pid: Int64, trackId: Int64) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playlist/manipulate/tracks",
                                ["op": "del", "pid": pid,
                                 "trackIds": "[\"\(trackId)\"]", "imme": "true"])
        let res = writeResult(r.body, okMessage: "已从歌单移除")
        if res.ok { APICache.shared.clear(); return res.message }
        throw APIError.message(res.message)
    }

    static func playlistCreate(name: String, privacy: Bool) async throws -> (String, Int64) {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playlist/create",
                                ["name": name, "privacy": privacy ? 10 : 0, "type": "NORMAL"])
        let res = writeResult(r.body, okMessage: "歌单「\(name)」已创建")
        if res.ok { APICache.shared.clear(); return (res.message, jInt64(jDict(r.body["playlist"])["id"])) }
        throw APIError.message(res.message)
    }

    static func playlistDelete(id: Int64) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playlist/remove", ["ids": "[\(id)]"])
        let res = writeResult(r.body, okMessage: "歌单已删除")
        if res.ok { APICache.shared.clear(); return res.message }
        throw APIError.message(res.message)
    }

    static func playlistRename(id: Int64, name: String) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playlist/update/name", ["id": id, "name": name])
        let res = writeResult(r.body, okMessage: "歌单已改名")
        if res.ok { APICache.shared.clear(); return res.message }
        throw APIError.message(res.message)
    }

    static func playlistSubscribe(id: Int64, subscribe: Bool) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi(subscribe ? "/playlist/subscribe" : "/playlist/unsubscribe",
                                ["id": id])
        let res = writeResult(r.body, okMessage: subscribe ? "已收藏歌单" : "已取消收藏歌单")
        if res.ok { APICache.shared.clear(); return res.message }
        throw APIError.message(res.message)
    }

    static func artistFollow(id: Int64, follow: Bool) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi(follow ? "/artist/sub" : "/artist/unsub",
                                ["artistId": id, "artistIds": "[\(id)]"])
        let res = writeResult(r.body, okMessage: follow ? "已关注歌手" : "已取消关注")
        if res.ok { APICache.shared.clear(); return res.message }
        throw APIError.message(res.message)
    }

    // MARK: 歌手 / 专辑 / 评论

    static func artistDetail(id: Int64) async throws -> (ArtistInfo, [Track], [AlbumInfo]) {
        let key = "artist:\(uid):\(id)"
        if let hit: (ArtistInfo, [Track], [AlbumInfo]) = APICache.shared.get(key, ttl: 180) {
            return hit
        }
        async let headTask = try? weapi("/artist/head/info/get", ["id": id])
        async let topTask = weapi("/artist/top/song", ["id": id])
        async let albumsTask = try? weapi("/artist/albums/\(id)",
                                          ["limit": 60, "offset": 0, "total": true])
        let head = await headTask
        let top = try await topTask
        let albumsRes = await albumsTask
        let data = jDict(head?.body["data"])
        let a = jDict(data["artist"] ?? head?.body["artist"])
        let identify = jDict(data["identify"])
        let hot = jArr(top.body["songs"]).map { normalizeTrack(jDict($0), loggedIn: loggedIn) }
        let user = jDict(data["user"])
        let artist = ArtistInfo(
            id: id,
            name: jStr(a["name"]).isEmpty
                ? (hot.first?.artist.split(separator: "/").first.map {
                    String($0).trimmingCharacters(in: .whitespaces) } ?? "歌手")
                : jStr(a["name"]),
            cover: secureCoverURL(jStr(a["cover"] ?? a["picUrl"] ?? a["img1v1Url"])),
            brief: String((jStr(a["briefDesc"]).isEmpty
                           ? jStr(identify["imageDesc"]) : jStr(a["briefDesc"])).prefix(1200)),
            musicSize: jInt(a["musicSize"]), albumSize: jInt(a["albumSize"]),
            mvSize: jInt(a["mvSize"]),
            fans: jInt(a["fansCount"] ?? user["followeds"]),
            followed: (a["followed"] as? Bool) ?? (user["followed"] as? Bool) ?? false)
        let albums = jArr(albumsRes?.body["hotAlbums"]).map { normalizeAlbum(jDict($0)) }
        let out = (artist, hot, albums)
        APICache.shared.set(key, out)
        return out
    }

    static func albumDetail(id: Int64) async throws -> (AlbumInfo, [Track]) {
        let key = "album:\(uid):\(id)"
        if let hit: (AlbumInfo, [Track]) = APICache.shared.get(key, ttl: 300) { return hit }
        let r = try await weapi("/v1/album/\(id)", [:], timeout: 20)
        var raw = jDict(r.body["album"])
        if jInt64(raw["id"]) == 0 { throw APIError.message("专辑不存在或暂时打不开") }
        let songs = jArr(r.body["songs"])
        raw["size"] = songs.count
        let out = (normalizeAlbum(raw),
                   songs.map { normalizeTrack(jDict($0), loggedIn: loggedIn) })
        APICache.shared.set(key, out)
        return out
    }

    static func comments(id: Int64, offset: Int, limit: Int = 30)
        async throws -> (hot: [SongComment], comments: [SongComment], total: Int) {
        let rid = "R_SO_4_\(id)"
        let r = try await weapi("/v1/resource/comments/\(rid)",
                                ["rid": rid, "limit": limit, "offset": offset, "beforeTime": 0],
                                timeout: 20)
        return (offset == 0 ? jArr(r.body["hotComments"]).map { normalizeComment(jDict($0)) } : [],
                jArr(r.body["comments"]).map { normalizeComment(jDict($0)) },
                jInt(r.body["total"]))
    }

    static func commentAdd(id: Int64, content: String) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录再评论") }
        let r = try await weapi("/resource/comments/add",
                                ["threadId": "R_SO_4_\(id)", "content": content,
                                 "resourceType": "0", "expressionPicId": "-1", "bubbleId": "-1"])
        let res = writeResult(r.body, okMessage: "评论已发布")
        if res.ok { return res.message }
        throw APIError.message(res.message)
    }

    static func commentLike(songId: Int64, commentId: Int64, like: Bool) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi(like ? "/v1/comment/like" : "/v1/comment/unlike",
                                ["threadId": "R_SO_4_\(songId)", "commentId": commentId])
        let res = writeResult(r.body, okMessage: like ? "已点赞" : "已取消点赞")
        if res.ok { return res.message }
        throw APIError.message(res.message)
    }

    // MARK: 最近 / 排行 / FM / 心动 / 热搜 / 相似 / MV / 用户统计

    static func recentSongs(limit: Int = 60) async throws -> [Track] {
        guard loggedIn else { return [] }
        let r = try await weapi("/play-record/song/list", ["limit": limit], timeout: 20)
        let list = jArr(jDict(r.body["data"])["list"] ?? r.body["data"])
        let ids = list.map { item -> Int64 in
            let d = jDict(item)
            return jInt64(jDict(d["data"])["id"] ?? d["id"])
        }.filter { $0 > 0 }
        return ids.isEmpty ? [] : try await fetchTracksByIds(Array(ids.prefix(limit)))
    }

    static func userRecord(type: Int) async throws -> [(Track, Int, Int)] {
        guard loggedIn, uid > 0 else { return [] }
        let key = "record:\(uid):\(type)"
        if let hit: [(Track, Int, Int)] = APICache.shared.get(key, ttl: 120) { return hit }
        let r = try await weapi("/v1/play/record", ["uid": uid, "type": type], timeout: 20)
        let raw = jArr(type == 1 ? r.body["weekData"] : r.body["allData"])
        var out: [(Track, Int, Int)] = raw.map { item in
            let d = jDict(item)
            return (normalizeTrack(jDict(d["song"]), loggedIn: true),
                    jInt(d["playCount"]), jInt(d["score"]))
        }
        // 排行接口偶尔不带封面（al.picUrl 为空）：缺封面的按 id 补拉
        // 歌曲详情填上，补不到也不拖垮整页排行（照空间版 actions.ts）。
        let missingIds = out.filter { $0.0.cover.isEmpty && $0.0.neteaseId > 0 }
            .map { $0.0.neteaseId }
        if !missingIds.isEmpty,
           let detailed = try? await fetchTracksByIds(missingIds) {
            var coverById: [Int64: String] = [:]
            for t in detailed where !t.cover.isEmpty {
                coverById[t.neteaseId] = t.cover
            }
            out = out.map { row in
                guard row.0.cover.isEmpty,
                      let cover = coverById[row.0.neteaseId] else { return row }
                var track = row.0
                track.cover = cover
                return (track, row.1, row.2)
            }
        }
        APICache.shared.set(key, out)
        return out
    }

    static func personalFm() async throws -> [Track] {
        guard loggedIn else { return [] }
        let r = try await weapi("/v1/radio/get", [:], timeout: 20)
        let raw = jArr(r.body["data"])
        let ids = raw.map { jInt64(jDict($0)["id"]) }.filter { $0 > 0 }
        let detailed = ids.isEmpty ? [] : try await fetchTracksByIds(ids)
        return detailed.isEmpty
            ? raw.map { normalizeTrack(jDict($0), loggedIn: true) } : detailed
    }

    static func fmTrash(id: Int64) async throws -> String {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/radio/trash/add", ["songId": id, "alg": "RT", "time": 25])
        let res = writeResult(r.body, okMessage: "已减少这类推荐")
        if res.ok { return res.message }
        throw APIError.message(res.message)
    }

    static func intelligence(songId: Int64, playlistId: Int64) async throws -> [Track] {
        guard loggedIn else { throw APIError.message("先扫码登录") }
        let r = try await weapi("/playmode/intelligence/list",
                                ["songId": songId, "playlistId": playlistId,
                                 "startMusicId": songId, "type": "fromPlayOne", "count": 30],
                                timeout: 20)
        let ids = jArr(r.body["data"]).map { item -> Int64 in
            let d = jDict(item)
            return jInt64(jDict(d["songInfo"])["id"] ?? d["id"])
        }.filter { $0 > 0 }
        let tracks = ids.isEmpty ? [] : try await fetchTracksByIds(ids)
        if tracks.isEmpty {
            let msg = jStr(r.body["message"])
            throw APIError.message(msg.isEmpty
                ? "心动模式没返回歌曲（code \(jStr(r.body["code"]))）" : msg)
        }
        return tracks
    }

    static func hotSearch() async throws -> [String] {
        if let hit: [String] = APICache.shared.get("hotsearch", ttl: 300) { return hit }
        let r = try await weapi("/search/hot", ["type": 1111])
        let out = Array(jArr(jDict(r.body["result"])["hots"])
            .map { jStr(jDict($0)["first"]) }.filter { !$0.isEmpty }.prefix(15))
        APICache.shared.set("hotsearch", out)
        return out
    }

    static func searchSuggest(_ kw: String) async -> [String] {
        guard let r = try? await weapi("/search/suggest/web", ["s": kw]) else { return [] }
        let result = jDict(r.body["result"])
        var out: [String] = []
        for key in ["songs", "artists", "albums", "playlists"] {
            for item in jArr(result[key]) {
                let name = jStr(jDict(item)["name"])
                if !name.isEmpty && !out.contains(name) { out.append(name) }
            }
        }
        return Array(out.prefix(8))
    }

    static func similarSongs(id: Int64) async throws -> [Track] {
        let key = "simi:\(id)"
        if let hit: [Track] = APICache.shared.get(key, ttl: 600) { return hit }
        let r = try await weapi("/v1/discovery/simiSong", ["songid": id])
        let raw = jArr(r.body["songs"])
        let ids = raw.map { jInt64(jDict($0)["id"]) }.filter { $0 > 0 }
        let detailed = ids.isEmpty ? [] : try await fetchTracksByIds(ids)
        let out = detailed.isEmpty
            ? raw.map { normalizeTrack(jDict($0), loggedIn: loggedIn) } : detailed
        APICache.shared.set(key, out)
        return out
    }

    struct MvInfo { var url: String; var name: String; var artist: String
                    var cover: String; var playCount: Int }

    static func mvInfo(id: Int64) async throws -> MvInfo {
        async let detailTask = try? weapi("/v1/mv/detail", ["id": id])
        async let playTask = weapi("/song/enhance/play/mv/url", ["id": id, "r": 720])
        let detail = await detailTask
        let play = try await playTask
        let data = jDict(detail?.body["data"])
        let url = jStr(jDict(play.body["data"])["url"])
        if url.isEmpty {
            throw APIError.message("这个 MV 当前账号播不了（可能需要 VIP 或已下架）")
        }
        return MvInfo(url: secureCoverURL(url), name: jStr(data["name"]),
                      artist: jStr(data["artistName"]),
                      cover: secureCoverURL(jStr(data["cover"])),
                      playCount: jInt(data["playCount"]))
    }

    struct UserStats { var level: Int; var listenSongs: Int; var follows: Int
                       var followeds: Int; var signature: String }

    static func userStats() async throws -> UserStats? {
        guard loggedIn, uid > 0 else { return nil }
        let key = "userstats:\(uid)"
        if let hit: UserStats = APICache.shared.get(key, ttl: 300) { return hit }
        let r = try await weapi("/v1/user/detail/\(uid)", [:])
        let profile = jDict(r.body["profile"])
        let out = UserStats(level: jInt(r.body["level"]),
                            listenSongs: jInt(r.body["listenSongs"]),
                            follows: jInt(profile["follows"]),
                            followeds: jInt(profile["followeds"]),
                            signature: jStr(profile["signature"]))
        APICache.shared.set(key, out)
        return out
    }
}

/// 当前登录 uid（AuthStore 注入，避免 API 层反向依赖 Auth）
final class AuthUID {
    static let shared = AuthUID()
    var value: Int64 = 0
}

// MARK: - 多源（照 actions.ts，只播公开可播内容）

extension MusicAPI {
    static func externalTrack(source: String, sid: String, name: String, artist: String,
                              album: String = "", cover: String = "", duration: Double = 0,
                              fee: Int = 0, playable: Bool = true, reason: String = "",
                              preview: Bool = false, previewStart: Double = 0,
                              albumId: String? = nil) -> Track {
        Track(id: "\(source):\(sid)", source: source, sid: sid,
              title: name.isEmpty ? "未知歌曲" : name,
              artist: artist.isEmpty ? "未知歌手" : artist,
              album: album, cover: secureCoverURL(cover), duration: duration,
              playable: playable, reason: reason, albumId: albumId, fee: fee,
              preview: preview ? true : nil,
              previewStart: preview ? previewStart : nil)
    }

    static func search(source: String, keyword: String) async throws -> [Track] {
        switch source {
        case "netease":
            // multiSearch 的网易云部分：limit 20
            let r = try await weapi("/cloudsearch/pc",
                                    ["s": keyword, "type": 1, "limit": 20,
                                     "offset": 0, "total": true])
            if jInt(r.body["code"]) != 200 && r.body["result"] == nil {
                throw APIError.message("网易云搜索失败（code \(jStr(r.body["code"]))）")
            }
            return jArr(jDict(r.body["result"])["songs"])
                .map { normalizeTrack(jDict($0), loggedIn: loggedIn) }
        case "qq": return try await searchQq(keyword)
        case "bilibili": return try await searchBilibili(keyword)
        case "kugou": return try await searchKugou(keyword)
        case "kuwo": return try await searchKuwo(keyword)
        case "migu": return try await searchMigu(keyword)
        case "bodian": return try await searchBodian(keyword)
        case "qishui": return try await searchQishui(keyword)
        case "apple": return try await searchApple(keyword)
        case "ytmusic": return try await searchYtMusic(keyword)
        default: throw APIError.message("未知来源")
        }
    }

    // QQ音乐：smartbox 搜索；播放 vkey 由本机直连取（空间版 JSONP 的原生等价）
    static func searchQq(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg",
                                [("key", kw), ("g_tk", "5381"), ("format", "json")])
        let r = try await HTTP.shared.request(url, headers: ["Referer": "https://y.qq.com"])
        let data = jDict(r.json["data"])
        let songs = jArr(jDict(data["song"])["itemlist"]).map { jDict($0) }
        let albums = jArr(jDict(data["album"])["itemlist"]).map { jDict($0) }
        var albumPic: [String: String] = [:]
        for a in albums { albumPic[jStr(a["name"])] = jStr(a["pic"]) }
        return songs.filter { !jStr($0["mid"]).isEmpty }.map { s in
            externalTrack(source: "qq", sid: jStr(s["mid"]),
                          name: stripTags(jStr(s["name"])),
                          artist: stripTags(jStr(s["singer"])),
                          cover: albumPic[jStr(s["name"])] ?? "")
        }
    }

    static func qqSongUrl(_ mid: String) async throws -> String {
        let payload: JSONDict = [
            "req_1": ["module": "vkey.GetVkeyServer", "method": "CgiGetVkey",
                      "param": ["guid": "1234567890", "songmid": [mid], "songtype": [0],
                                "uin": "0", "loginflag": 1, "platform": "20"]],
            "comm": ["uin": 0, "format": "json", "ct": 24, "cv": 0],
        ]
        let body = try JSONSerialization.data(withJSONObject: payload)
        let r = try await HTTP.shared.request("https://u.y.qq.com/cgi-bin/musicu.fcg",
                                              method: "POST",
                                              headers: ["Referer": "https://y.qq.com"],
                                              jsonBody: body)
        let data = jDict(jDict(r.json["req_1"])["data"])
        let info = jDict(jArr(data["midurlinfo"]).first)
        let purl = jStr(info["purl"])
        let sip = jArr(data["sip"]).map { jStr($0) }.first(where: { !$0.isEmpty })
            ?? "https://ws.stream.qqmusic.qq.com/"
        if !purl.isEmpty { return sip + purl }
        throw APIError.message(jInt(data["retcode"]) == 104009
            ? "QQ音乐播放地址被地域限制，当前网络取不到（可能需要登录或 VIP）"
            : "QQ音乐这首暂时取不到播放地址（可能需要登录或 VIP）")
    }

    static func qqLyric(_ mid: String) async throws -> String {
        let url = HTTP.queryURL("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg",
                                [("songmid", mid), ("format", "json"),
                                 ("nobase64", "1"), ("g_tk", "5381")])
        let r = try await HTTP.shared.request(url, headers: ["Referer": "https://y.qq.com"])
        return jStr(r.json["lyric"])
    }

    // B站：buvid cookie + search/type + view/playurl dash 最高码率音轨
    private static var biliCookie = ""
    private static var biliCookieAt = Date.distantPast

    static func biliGet(_ path: String) async throws -> JSONDict {
        var lastMessage = ""
        for attempt in 0..<3 {
            do {
                if biliCookie.isEmpty || Date().timeIntervalSince(biliCookieAt) > 6 * 3600 {
                    let spi = try await HTTP.shared.request(
                        "https://api.bilibili.com/x/frontend/finger/spi",
                        headers: ["Referer": "https://www.bilibili.com"])
                    let d = jDict(spi.json["data"])
                    biliCookie = "buvid3=\(jStr(d["b_3"])); buvid4=\(jStr(d["b_4"]))"
                    biliCookieAt = Date()
                }
                let r = try await HTTP.shared.request(
                    "https://api.bilibili.com\(path)",
                    headers: ["Referer": "https://search.bilibili.com/all?keyword=music",
                              "Cookie": biliCookie])
                if r.json.isEmpty { throw APIError.message("HTTP \(r.status)") }
                if jInt(r.json["code"]) != 0 {
                    throw APIError.message(jStr(r.json["message"]).isEmpty
                        ? "code \(jStr(r.json["code"]))" : jStr(r.json["message"]))
                }
                return r.json
            } catch {
                lastMessage = error.localizedDescription
                biliCookie = ""
                if attempt < 2 {
                    try? await Task.sleep(nanoseconds: UInt64(900_000_000 * (attempt + 1)))
                }
            }
        }
        throw APIError.message(lastMessage.hasPrefix("HTTP ")
            ? "B站风控拦截，稍后再搜一次"
            : (lastMessage.isEmpty ? "B站接口异常" : lastMessage))
    }

    static func searchBilibili(_ kw: String) async throws -> [Track] {
        let body = try await biliGet(
            "/x/web-interface/search/type?search_type=video&keyword=\(HTTP.formEncode(kw))&page=1")
        let list = jArr(jDict(body["data"])["result"]).map { jDict($0) }
        return list.filter { !jStr($0["bvid"]).isEmpty }.prefix(20).map { v in
            let parts = jStr(v["duration"]).split(separator: ":").map { Double($0) ?? -1 }
            let dur = parts.contains(-1) ? 0
                : parts.reduce(0) { $0 * 60 + $1 }
            return externalTrack(source: "bilibili", sid: jStr(v["bvid"]),
                                 name: stripTags(jStr(v["title"])),
                                 artist: stripTags(jStr(v["author"])).isEmpty
                                     ? "B站UP主" : stripTags(jStr(v["author"])),
                                 album: "B站视频音轨",
                                 cover: secureCoverURL(jStr(v["pic"])),
                                 duration: dur)
        }
    }

    static func bilibiliSongUrl(_ bvid: String) async throws -> String {
        let view = try await biliGet("/x/web-interface/view?bvid=\(HTTP.formEncode(bvid))")
        let cid = jInt64(jDict(view["data"])["cid"])
        if cid == 0 { throw APIError.message("这个B站视频暂时取不到音轨") }
        let play = try await biliGet(
            "/x/player/playurl?bvid=\(HTTP.formEncode(bvid))&cid=\(cid)&qn=64&fnval=16&fourk=1")
        let dash = jDict(jDict(play["data"])["dash"])
        let audios = jArr(dash["audio"]).map { jDict($0) }
            .sorted { jNum($0["bandwidth"]) > jNum($1["bandwidth"]) }
        let url = jStr(audios.first?["baseUrl"] ?? audios.first?["base_url"])
        if url.isEmpty { throw APIError.message("这个B站视频没有可单独播放的音轨") }
        return url
    }

    // 酷狗：mobilecdn 搜索（http）+ m.kugou playInfo + krcs 歌词
    static func searchKugou(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("http://mobilecdn.kugou.com/api/v3/search/song",
                                [("format", "json"), ("keyword", kw), ("page", "1"),
                                 ("pagesize", "20"), ("showtype", "1")])
        let r = try await HTTP.shared.request(url)
        return jArr(jDict(r.json["data"])["info"]).map { jDict($0) }
            .filter { !jStr($0["hash"]).isEmpty }.map { s in
                externalTrack(source: "kugou", sid: jStr(s["hash"]),
                              name: stripTags(jStr(s["songname"])),
                              artist: stripTags(jStr(s["singername"])),
                              album: stripTags(jStr(s["album_name"])),
                              duration: jNum(s["duration"]),
                              fee: jInt(s["pay_type"]) > 0 ? 1 : 0)
            }
    }

    static func kugouSongUrl(_ hash: String) async throws -> String {
        let url = HTTP.queryURL("http://m.kugou.com/app/i/getSongInfo.php",
                                [("cmd", "playInfo"), ("hash", hash)])
        let r = try await HTTP.shared.request(url, headers: ["Referer": "http://m.kugou.com/"])
        let play = secureCoverURL(jStr(r.json["url"]))
        if !play.isEmpty { return play }
        let error = jStr(r.json["error"])
        throw APIError.message(error.contains("付费")
            ? "酷狗这首需要付费/VIP，当前不能播"
            : "酷狗这首暂时不能播\(error.isEmpty ? "" : "（\(error)）")")
    }

    static func kugouLyric(_ hash: String) async throws -> String {
        let searchURL = HTTP.queryURL("http://krcs.kugou.com/search",
                                      [("ver", "1"), ("man", "yes"),
                                       ("client", "mobi"), ("hash", hash)])
        let search = try await HTTP.shared.request(searchURL)
        let candidate = jDict(jArr(search.json["candidates"]).first)
        let id = jStr(candidate["id"])
        let accesskey = jStr(candidate["accesskey"])
        if id.isEmpty || accesskey.isEmpty { return "" }
        let url = HTTP.queryURL("http://lyrics.kugou.com/download",
                                [("ver", "1"), ("client", "pc"), ("id", id),
                                 ("accesskey", accesskey), ("fmt", "lrc"),
                                 ("charset", "utf8")])
        let r = try await HTTP.shared.request(url)
        let content = jStr(r.json["content"])
        guard let data = Data(base64Encoded: content),
              let text = String(data: data, encoding: .utf8) else { return "" }
        return text.hasPrefix("\u{FEFF}") ? String(text.dropFirst()) : text
    }

    // 酷我：search.kuwo.cn + antiserver convert_url3
    static func searchKuwo(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL("http://search.kuwo.cn/r.s",
                                [("all", kw), ("ft", "music"), ("itemset", "web_2013"),
                                 ("client", "kt"), ("pn", "0"), ("rn", "20"),
                                 ("rformat", "json"), ("encoding", "utf8")])
        let r = try await HTTP.shared.request(url)
        let fixed = r.text.replacingOccurrences(of: "'", with: "\"")
        let parsed = (try? JSONSerialization.jsonObject(with: Data(fixed.utf8))) as? JSONDict ?? [:]
        return jArr(parsed["abslist"]).map { jDict($0) }
            .filter { !jStr($0["MUSICRID"]).isEmpty }.map { s in
                let pic = jStr(s["web_albumpic_short"])
                return externalTrack(
                    source: "kuwo",
                    sid: jStr(s["MUSICRID"]).replacingOccurrences(of: "MUSIC_", with: ""),
                    name: stripTags(jStr(s["SONGNAME"])),
                    artist: stripTags(jStr(s["ARTIST"])),
                    album: stripTags(jStr(s["ALBUM"])),
                    cover: pic.isEmpty ? "" : "https://img1.kuwo.cn/star/albumcover/500/\(pic)",
                    duration: jNum(s["DURATION"]))
            }
    }

    static func kuwoSongUrl(_ rid: String) async throws -> String {
        let url = HTTP.queryURL("https://antiserver.kuwo.cn/anti.s",
                                [("type", "convert_url3"), ("rid", "MUSIC_\(rid)"),
                                 ("format", "mp3"), ("response", "url")])
        let r = try await HTTP.shared.request(url)
        let play = jStr(r.json["url"])
        if play.isEmpty {
            throw APIError.message("酷我这首暂时取不到播放地址（可能需要 VIP）")
        }
        return play
    }

    // 咪咕：旧 app.c.nf.migu.cn/MIGUM3.0 搜索在当前网络恒返回
    // {"code":"000000","info":"success"} 无数据（境外出口被过滤，波点接口
    // 同网络明确回 407「仅限中国大陆」可佐证）；改走现行 H5 路由
    // c.musicapp.migu.cn + isCopyright/sort + H5 头，播放走
    // strategy/listen-url/h5（响应为 signature 混淆字节，需解码），
    // sid 存 contentId|copyrightId（播放/歌词都要两个 id），
    // albumId 借存搜索结果的 lyricUrl。只播未登录公开可播，不解锁 VIP。
    static let miguHeaders: [String: String] = [
        "Accept": "application/json, text/plain, */*",
        "Origin": "https://h5.nf.migu.cn", "Referer": "https://h5.nf.migu.cn/",
        "ua": "Android_migu", "version": "6.8.8",
        "channel": "014021I", "subchannel": "014021I",
    ]

    static func searchMigu(_ kw: String) async throws -> [Track] {
        let switchJSON = "{\"song\":1,\"album\":0,\"singer\":0,\"tagSong\":1,\"mvSong\":0,\"bestShow\":1}"
        let url = HTTP.queryURL(
            "https://c.musicapp.migu.cn/v1.0/content/search_all.do",
            [("text", kw), ("pageNo", "1"), ("pageSize", "20"),
             ("isCopyright", "1"), ("sort", "1"),
             ("searchSwitch", switchJSON)])
        let r = try await HTTP.shared.request(url, headers: miguHeaders)
        let songs = jArr(jDict(r.json["songResultData"])["result"]).map { jDict($0) }
        if songs.isEmpty {
            let info = jStr(r.json["info"])
            throw APIError.message(info.isEmpty || info == "success"
                ? "咪咕搜索返回为空（当前网络可能不在中国大陆，或接口暂时不可用）"
                : "咪咕搜索失败（\(info)）")
        }
        return songs.compactMap { s in
            let contentId = jStr(s["contentId"])
            let copyrightId = jStr(s["copyrightId"]).isEmpty
                ? jStr(s["songId"]) : jStr(s["copyrightId"])
            if contentId.isEmpty && copyrightId.isEmpty { return nil }
            let sid = contentId.isEmpty ? copyrightId
                : "\(contentId)|\(copyrightId)"
            let singers = jArr(s["singers"]).isEmpty
                ? jArr(s["singerList"]) : jArr(s["singers"])
            let albumName = jStr(jDict(s["album"])["name"]).isEmpty
                ? jStr(s["album"]) : jStr(jDict(s["album"])["name"])
            var cover = jStr(jArr(s["imgItems"]).map { jDict($0) }.last?["img"])
            if cover.hasPrefix("/") { cover = "https://d.musicapp.migu.cn" + cover }
            // duration 可能是秒数，也可能是 "03:25"
            var duration = jNum(s["duration"])
            if duration == 0, jStr(s["duration"]).contains(":") {
                duration = jStr(s["duration"]).split(separator: ":")
                    .reduce(0) { $0 * 60 + (Double($1) ?? 0) }
            }
            let lyricUrl = jStr(s["lyricUrl"])
            return externalTrack(
                source: "migu", sid: sid,
                name: stripTags(jStr(s["name"]).isEmpty
                    ? jStr(s["songName"]) : jStr(s["name"])),
                artist: singers.map { jStr(jDict($0)["name"]) }
                    .filter { !$0.isEmpty }.joined(separator: " / "),
                album: stripTags(albumName),
                cover: cover, duration: duration,
                fee: (jInt(s["vipType"]) > 0 || jStr(s["isVip"]) == "1") ? 1 : 0,
                albumId: lyricUrl.isEmpty ? nil : lyricUrl)
        }
    }

    /// 咪咕 listen-url 响应混淆解码：魔数 AB CD 01 + seed，
    /// plain[i] = raw[4+i] + seed - key[i % 32]（mod 256）；明文 JSON 原样解析。
    static func miguDecodeJSON(_ data: Data) -> JSONDict {
        var raw = [UInt8](data)
        if raw.count > 4, raw[0] == 0xAB, raw[1] == 0xCD, raw[2] == 0x01 {
            let key = Array("Jk8qzuePiJ1qE3mDYhLQ3T73DtDoAhLP".utf8)
            let seed = Int(raw[3])
            raw = raw.dropFirst(4).enumerated().map { i, b in
                UInt8((Int(b) + seed - Int(key[i % key.count])) & 0xFF)
            }
        }
        return (try? JSONSerialization.jsonObject(with: Data(raw))) as? JSONDict ?? [:]
    }

    static func miguPlayable(_ track: Track) async throws -> Playable {
        let parts = track.sid.split(separator: "|").map(String.init)
        var lastInfo = ""
        if parts.count == 2 {
            // 未登录只试普通音质档（PQ/HQ），不碰无损/VIP 档
            for (resourceType, toneFlag) in [("E", "PQ"), ("E", "HQ"), ("2", "PQ")] {
                let url = HTTP.queryURL(
                    "https://c.musicapp.migu.cn/strategy/listen-url/h5/v2.4",
                    [("contentId", parts[0]), ("copyrightId", parts[1]),
                     ("resourceType", resourceType), ("netType", "01"),
                     ("toneFlag", toneFlag), ("scene", ""),
                     ("lowerQualityContentId", parts[0])])
                var headers = miguHeaders
                headers["Content-Type"] = "application/json;charset=UTF-8"
                headers["birth"] = "h5page"
                headers["signature"] = "1"
                guard let r = try? await HTTP.shared.request(url, headers: headers)
                else { continue }
                let body = miguDecodeJSON(r.data)
                let play = jStr(jDict(body["data"])["url"])
                if !play.isEmpty, let u = URL(string: secureCoverURL(play)) {
                    return Playable(url: u,
                                    headers: ["Referer": "https://h5.nf.migu.cn/"])
                }
                let info = jStr(body["info"])
                if !info.isEmpty { lastInfo = info }
            }
        }
        // 旧存档 sid 只有 copyrightId / H5 路由失败时，老接口兜底
        let songId = parts.count == 2 ? parts[1] : track.sid
        let url = HTTP.queryURL(
            "https://app.c.nf.migu.cn/MIGUM3.0/strategy/listen-url/v2.4",
            [("netType", "01"), ("resourceType", "E"),
             ("songId", songId), ("toneFlag", "PQ")])
        if let r = try? await HTTP.shared.request(
            url, headers: ["Referer": "https://music.migu.cn",
                           "channel": "0146951", "uid": "12345678"]) {
            let play = jStr(jDict(r.json["data"])["url"])
            if !play.isEmpty, let u = URL(string: secureCoverURL(play)) {
                return Playable(url: u, headers: ["Referer": "https://music.migu.cn"])
            }
            let info = jStr(r.json["info"])
            if !info.isEmpty && info != "success" { lastInfo = info }
        }
        throw APIError.message(lastInfo.isEmpty
            ? "咪咕这首暂时取不到播放地址（可能需要登录或 VIP）"
            : "咪咕这首暂时不能播（\(lastInfo)）")
    }

    static func miguLyric(_ track: Track) async throws -> String {
        var lyricUrl = track.albumId ?? ""
        if !lyricUrl.hasPrefix("http") {
            let parts = track.sid.split(separator: "|").map(String.init)
            if parts.count == 2 {
                let url = HTTP.queryURL(
                    "https://app.c.nf.migu.cn/MIGUM3.0/strategy/pc/listen/v1.0",
                    [("scene", ""), ("netType", "01"), ("resourceType", "2"),
                     ("copyrightId", parts[1]), ("contentId", parts[0]),
                     ("toneFlag", "PQ")])
                let r = try await HTTP.shared.request(url, headers: miguHeaders)
                lyricUrl = jStr(jDict(r.json["data"])["lrcUrl"])
            }
        }
        if !lyricUrl.hasPrefix("http") { return "" }
        let r = try await HTTP.shared.request(
            secureCoverURL(lyricUrl), headers: ["Referer": "https://y.migu.cn/"])
        return r.text.contains("[") ? r.text : ""
    }

    // 波点音乐（酷我旗下，bd-api.kuwo.cn）：未登录 uid=-1 可搜、可取歌词；
    // 会员歌 checkRight 只给约 29 秒试听片段并标「试听」，免费歌 status=1，
    // 完整地址走 audioUrl（签名 GET；境外网络回 407 仅限中国大陆，
    // 此时用同 rid 的酷我公开 convert_url3 兜底，/nf/ 片段如实标试听）。
    // 实测 2026-12-25（境外出口）：搜索/歌词/checkRight 试听均通，
    // audioUrl 407、antiserver 免费曲完整 mp3 / 会员曲试听片段。
    static var bodianHeaders: [String: String] {
        ["User-Agent": "Dart/3.3 (dart:io)", "plat": "win",
         "api-ver": "application/json", "channel": "W1",
         "brand": "Windows 11 Pro", "net": "wifi",
         "content-type": "application/json", "ver": "1.1.5", "svrver": "13",
         "devid": NeteaseSession.deviceId, "qimei36": NeteaseSession.deviceId]
    }

    static func bodianMD5(_ text: String) -> String {
        Insecure.MD5.hash(data: Data(text.utf8))
            .map { String(format: "%02x", $0) }.joined()
    }

    /// 波点签名：md5("kuwotest" + 参数键值中字母数字字符排序串 + path)
    static func bodianSignedURL(_ path: String,
                                _ params: [(String, String)]) -> String {
        let chars = params.flatMap { Array(($0.0 + $0.1)) }
            .filter { $0.isLetter || $0.isNumber }
            .sorted()
        let sign = bodianMD5("kuwotest" + String(chars) + path)
        return HTTP.queryURL("https://bd-api.kuwo.cn" + path,
                             params + [("sign", sign)])
    }

    static func searchBodian(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL(
            "https://bd-api.kuwo.cn/api/search/music/list",
            [("pn", "0"), ("rn", "20"), ("keyword", kw),
             ("correct", "1"), ("uid", "-1"), ("token", "")])
        let r = try await HTTP.shared.request(url, headers: bodianHeaders)
        if jInt(r.json["code"]) != 200 {
            throw APIError.message("波点搜索失败（\(jStr(r.json["msg"]))），稍后再试")
        }
        return jArr(jDict(r.json["data"])["resultList"]).map { jDict($0) }
            .filter { !jStr($0["id"]).isEmpty }.map { s in
                let pay = jDict(s["payInfo"])
                let feeType = jDict(pay["feeType"])
                let isVip = jStr(feeType["vip"]) == "1"
                let isPreview = isVip && jStr(pay["listen_fragment"]) == "1"
                let cannotPlay = jInt(pay["cannotOnlinePlay"]) == 1
                let artists = jArr(s["artists"]).map { jStr(jDict($0)["name"]) }
                    .filter { !$0.isEmpty }.joined(separator: " / ")
                return externalTrack(
                    source: "bodian", sid: jStr(s["id"]),
                    name: stripTags(jStr(s["name"]).isEmpty
                        ? jStr(s["songName"]) : jStr(s["name"])),
                    artist: artists.isEmpty ? stripTags(jStr(s["artist"])) : artists,
                    album: stripTags(jStr(s["album"])),
                    cover: jStr(s["albumPic"]),
                    duration: jNum(s["duration"]),
                    fee: isVip ? 1 : 0,
                    playable: !cannotPlay,
                    reason: cannotPlay ? "波点这首当前不可在线播放"
                        : (isPreview ? "试听片段（完整版需波点会员）" : ""),
                    preview: isPreview)
            }
    }

    static func bodianPlayable(_ sid: String, br: Int) async throws -> Playable {
        let ts = String(Int64(Date().timeIntervalSince1970 * 1000))
        // 先查权益：会员歌直接拿官方试听片段，不冒充完整版
        let rightURL = bodianSignedURL("/api/play/music/v2/checkRight", [
            ("uid", "-1"), ("token", ""), ("timestamp", ts),
            ("musicId", sid), ("freeSign", "")])
        if let r = try? await HTTP.shared.request(rightURL, headers: bodianHeaders) {
            let audition = jDict(jDict(r.json["data"])["audition"])
            let preview = jStr(audition["https"]).isEmpty
                ? jStr(audition["url"]) : jStr(audition["https"])
            if !preview.isEmpty, let u = URL(string: secureCoverURL(preview)) {
                let secs = Int((jNum(audition["end"]) - jNum(audition["start"])).rounded())
                return Playable(
                    url: u, headers: [:], trial: true,
                    reason: secs > 0
                        ? "正在试听片段（约 \(secs) 秒，完整版需波点会员）"
                        : "正在试听片段（完整版需波点会员）")
            }
        }
        // 免费歌：官方 audioUrl 按音质档取（320k/128k mp3）
        var lastMsg = ""
        let qualities = br >= 320000 ? ["320kmp3", "128kmp3"] : ["128kmp3", "320kmp3"]
        for quality in qualities {
            let url = bodianSignedURL("/api/play/music/v2/audioUrl", [
                ("uid", "-1"), ("token", ""), ("timestamp", ts),
                ("devId", NeteaseSession.deviceId), ("musicId", sid),
                ("format", "mp3"), ("br", quality), ("freeSign", "")])
            var headers = bodianHeaders
            headers["uid"] = "-1"
            headers["token"] = ""
            guard let r = try? await HTTP.shared.request(url, headers: headers)
            else { continue }
            let data = jDict(r.json["data"])
            let play = jStr(data["audioHttpsUrl"]).isEmpty
                ? jStr(data["audioUrl"]) : jStr(data["audioHttpsUrl"])
            if !play.isEmpty, let u = URL(string: secureCoverURL(play)) {
                return Playable(url: u, headers: [:])
            }
            let msg = jStr(r.json["msg"])
            if !msg.isEmpty && msg != "success" { lastMsg = msg }
        }
        // audioUrl 境外 407 等失败时：同 rid 酷我公开地址兜底（与酷我源同一路径）
        if let play = try? await kuwoSongUrl(sid),
           let u = URL(string: secureCoverURL(play)) {
            let trial = play.contains("/nf/")
            return Playable(url: u, headers: [:], trial: trial,
                            reason: trial ? "正在试听片段（完整版需波点会员）" : "")
        }
        throw APIError.message(lastMsg.isEmpty
            ? "波点这首暂时取不到播放地址（可能需要会员）"
            : "波点这首暂时不能播（\(lastMsg)）")
    }

    static func bodianLyric(_ sid: String) async throws -> String {
        let raw = "type=lyric&req=2&lrcx=1&rid=\(sid)&songname=&artist=&corp=kuwo&fromchannel=bodian"
        let q = Data(raw.utf8).base64EncodedString()
        let url = HTTP.queryURL("http://mlyric.kuwo.cn/mobi.s",
                                [("f", "bodian"), ("q", q),
                                 ("uid", "-1"), ("token", "")])
        let r = try await HTTP.shared.request(url, headers: bodianHeaders)
        let content = jStr(jDict(r.json["data"])["content"])
        guard let data = Data(base64Encoded: content),
              let text = String(data: data, encoding: .utf8) else { return "" }
        // lrcx 逐字标签 <off,dur> 去掉，留逐行 lrc
        return text.replacingOccurrences(
            of: "<-?\\d+,-?\\d+>", with: "", options: .regularExpression)
    }

    // 汽水音乐：车机开放搜索（open.douyin.com，未登录可搜）+
    // 公开元数据 seo_track（beta-luna.douyin.com，未登录可取详情/歌词/播放）。
    // 实测（2026-12-25）：免费曲 player_type=1，seo 给完整 m4a（明文 ftyp，
    // 无 spade 加密）；会员曲 player_type=2，seo 只给 30–60 秒试听片段
    // （audition_info 有起始偏移），标「试听」不冒充完整。
    static func searchQishui(_ kw: String) async throws -> [Track] {
        let url = HTTP.queryURL(
            "https://open.douyin.com/api/luna/v1/platform/search/",
            [("aid", "765213"), ("app_id", "765213"),
             ("app_name", "luna_music_car"), ("version_code", "101035"),
             ("version_name", "1.1.35"), ("channel", "byd"),
             ("sdk_aid", "753999"), ("caller_name", "luna_open_sdk"),
             ("luna_sdk_version_code", "101033"), ("sdk_version_name", "1.1.33"),
             ("sdk_channel", "byd"), ("device_platform", "android"),
             ("_timestamp", String(Int(Date().timeIntervalSince1970))),
             ("_nonce", String(Int.random(in: 0..<65535)))])
        let payload: JSONDict = [
            "common_params": ["user_id": ""], "q": kw,
            "search_type": "track", "cursor": "0", "search_method": "input",
            "search_id": UUID().uuidString, "from_search_id": "",
            "search_scene": "main", "scene_name": "search",
        ]
        let body = try JSONSerialization.data(withJSONObject: payload)
        let r = try await HTTP.shared.request(
            url, method: "POST",
            headers: ["User-Agent": "com.luna.music.car/1.1.33",
                      "x-luna-teen-mode": "0",
                      "x-luna-is-background-req": "0",
                      "x-luna-background-type": "0"],
            jsonBody: body, timeout: 20)
        if jInt(r.json["err_no"]) != 0 {
            throw APIError.message("汽水搜索失败（err_no \(jStr(r.json["err_no"]))），稍后再试")
        }
        var tracks: [Track] = []
        for group in jArr(jDict(r.json["data"])["result_groups"]) {
            for item in jArr(jDict(group)["data"]) {
                let track = jDict(jDict(jDict(item)["entity"])["track"])
                let base = jDict(track["base_info"])
                let sid = jStr(base["id"])
                if sid.isEmpty { continue }
                let related = jDict(track["related_info"])
                let artist = jArr(related["artist_links"]).map { a -> String in
                    let name = jStr(jDict(a)["name"])
                    return name.isEmpty ? jStr(jDict(a)["simple_display_name"]) : name
                }.filter { !$0.isEmpty }.joined(separator: " / ")
                let coverInfo = jDict(jDict(track["display_info"])["cover_url"])
                let coverBase = jArr(coverInfo["urls"]).map { jStr($0) }
                    .first(where: { !$0.isEmpty }) ?? ""
                let coverUri = jStr(coverInfo["uri"])
                let template = jStr(coverInfo["template_prefix"])
                // 裸 urls+uri 返回 400，必须带图片模板后缀（实测 400x400 jpeg 可用）
                let cover = (coverBase.isEmpty || coverUri.isEmpty) ? ""
                    : coverBase + coverUri + (template.isEmpty ? ""
                        : "~\(template)-crop-center:400:400.jpeg")
                let player = jDict(track["player_info"])
                let full = jDict(player["full"])
                let previewInfo = jDict(player["preview"])
                let isPreview = jInt(player["player_type"]) == 2
                    || (full["video_model_info"] == nil
                        && previewInfo["video_model_info"] != nil)
                let previewStart = jNum(jDict(previewInfo["duration"])["start_ms"]) / 1000
                tracks.append(externalTrack(
                    source: "qishui", sid: sid,
                    name: stripTags(jStr(base["name"])),
                    artist: artist,
                    album: stripTags(jStr(jDict(related["album_link"])["name"])),
                    cover: cover,
                    duration: jNum(base["duration_ms"]) / 1000,
                    reason: isPreview ? "试听片段（完整版需汽水会员）" : "",
                    preview: isPreview, previewStart: previewStart))
                if tracks.count >= 20 { return tracks }
            }
        }
        return tracks
    }

    /// 公开元数据详情（歌词 + 播放共用，短缓存防同首歌打两次）
    static func qishuiSeoTrack(_ sid: String) async throws -> JSONDict {
        let key = "qishui-seo:\(sid)"
        if let hit: JSONDict = APICache.shared.get(key, ttl: 180) { return hit }
        let url = HTTP.queryURL(
            "https://beta-luna.douyin.com/luna/h5/seo_track",
            [("track_id", sid), ("device_platform", "web")])
        var lastError = "汽水这首暂时取不到详情，稍后再试"
        for attempt in 0..<2 {
            do {
                let r = try await HTTP.shared.request(url, timeout: 20)
                let track = jDict(jDict(r.json["seo_track"])["track"])
                if jStr(track["id"]) == sid {
                    APICache.shared.set(key, r.json)
                    return r.json
                }
                lastError = "汽水这首暂时取不到详情，稍后再试"
            } catch {
                lastError = error.localizedDescription
            }
            if attempt == 0 { try? await Task.sleep(nanoseconds: 600_000_000) }
        }
        throw APIError.message(lastError)
    }

    static func qishuiPlayable(_ sid: String, br: Int) async throws -> Playable {
        let seo = try await qishuiSeoTrack(sid)
        let track = jDict(jDict(seo["seo_track"])["track"])
        let player = jDict(seo["track_player"])
        let modelText = jStr(player["video_model"])
        let model = (try? JSONSerialization.jsonObject(
            with: Data(modelText.utf8))) as? JSONDict ?? [:]
        let entries = jArr(model["video_list"]).map { jDict($0) }
            .filter { !jStr($0["main_url"]).isEmpty || !jStr($0["backup_url"]).isEmpty }
            .sorted {
                jNum(jDict($0["video_meta"])["bitrate"])
                    < jNum(jDict($1["video_meta"])["bitrate"])
            }
        // 按音质档选最接近的码率（medium≈65k / higher≈129k / highest≈257k）
        let cap = Double(max(br, 128000)) * 1.1
        let chosen = entries.last(where: {
            jNum(jDict($0["video_meta"])["bitrate"]) <= cap
        }) ?? entries.first
        let urlText = jStr(chosen?["main_url"]).isEmpty
            ? jStr(chosen?["backup_url"]) : jStr(chosen?["main_url"])
        guard let url = URL(string: urlText), !urlText.isEmpty else {
            throw APIError.message("汽水这首暂时取不到播放地址（可能需要会员）")
        }
        let audition = jDict(track["audition_info"])
        let auditionMs = jNum(audition["duration_ms"])
        let fullMs = jNum(track["duration"])
        let playSec = jNum(model["video_duration"])
        let trial = auditionMs > 0 || jInt(player["video_model_type"]) == 2
            || (playSec > 0 && fullMs > 0 && playSec * 1000 < fullMs * 0.8)
        let reason = trial
            ? (auditionMs > 0
                ? "正在试听片段（约 \(Int((auditionMs / 1000).rounded())) 秒，完整版需汽水会员）"
                : "正在试听片段（完整版需汽水会员）")
            : ""
        return Playable(url: url, headers: ["User-Agent": HTTP.pcUA],
                        trial: trial, reason: reason)
    }

    /// 汽水歌词为逐字格式 [startMs,durMs]<offMs,durMs,0>字…，
    /// 转成网易云 yrc 同构格式复用现有解析器；试听片段按起始偏移平移对齐。
    static func qishuiLyric(_ sid: String) async throws -> (String, String) {
        let seo = try await qishuiSeoTrack(sid)
        let content = jStr(jDict(seo["lyric"])["content"])
        if content.isEmpty { return ("", "") }
        let audition = jDict(jDict(jDict(seo["seo_track"])["track"])["audition_info"])
        let shiftMs = jNum(audition["duration_ms"]) > 0
            ? Int(jNum(audition["start_time_ms"])) : 0
        if let yrc = qishuiLyricToYrc(content, shiftMs: shiftMs), !yrc.isEmpty {
            return (yrc, "")
        }
        return ("", content)  // 非逐字格式时按 lrc 兜底
    }

    static func qishuiLyricToYrc(_ content: String, shiftMs: Int) -> String? {
        guard let headRe = try? NSRegularExpression(
                pattern: "^\\[(\\d+),(\\d+)\\](.*)$"),
              let wordRe = try? NSRegularExpression(
                pattern: "<(\\d+),(\\d+),\\d+>([^<]*)") else { return nil }
        var out: [String] = []
        for raw in content.components(separatedBy: "\n") {
            let range = NSRange(raw.startIndex..., in: raw)
            guard let m = headRe.firstMatch(in: raw, range: range),
                  let startRange = Range(m.range(at: 1), in: raw),
                  let durRange = Range(m.range(at: 2), in: raw),
                  let restRange = Range(m.range(at: 3), in: raw),
                  let start = Int(raw[startRange]),
                  let dur = Int(raw[durRange]) else { continue }
            let rest = String(raw[restRange])
            let newStart = start - shiftMs
            if newStart + dur <= 0 { continue }
            var words = ""
            let restRangeNS = NSRange(rest.startIndex..., in: rest)
            for w in wordRe.matches(in: rest, range: restRangeNS) {
                guard let offR = Range(w.range(at: 1), in: rest),
                      let wdR = Range(w.range(at: 2), in: rest),
                      let textR = Range(w.range(at: 3), in: rest),
                      let off = Int(rest[offR]),
                      let wd = Int(rest[wdR]) else { continue }
                let at = start + off - shiftMs
                if at + wd <= 0 { continue }
                words += "(\(max(0, at)),\(wd),0)\(rest[textR])"
            }
            if words.isEmpty {
                let text = rest.replacingOccurrences(
                    of: "<[^>]+>", with: "", options: .regularExpression)
                    .trimmingCharacters(in: .whitespaces)
                if text.isEmpty { continue }
                words = "(\(max(0, newStart)),\(dur),0)\(text)"
            }
            out.append("[\(max(0, newStart)),\(dur)]\(words)")
        }
        return out.isEmpty ? nil : out.joined(separator: "\n")
    }

    // Apple Music：iTunes Search API 公开搜索 + 官方 30 秒试听（previewUrl）。
    // 实测（2026-12-25）：country=CN 曲库为空，TW 中英文都全，US 兜底；
    // 试听直链 audio/x-m4p 可播。完整版需订阅，不解锁；无试听的歌标灰。
    static func searchApple(_ kw: String) async throws -> [Track] {
        for country in ["TW", "US"] {
            let url = HTTP.queryURL("https://itunes.apple.com/search",
                                    [("term", kw), ("media", "music"),
                                     ("entity", "song"), ("limit", "20"),
                                     ("country", country)])
            let r = try await HTTP.shared.request(url)
            let tracks = jArr(r.json["results"]).map { jDict($0) }
                .filter { jStr($0["kind"]) == "song" && jInt64($0["trackId"]) != 0 }
                .map { s -> Track in
                    let hasPreview = !jStr(s["previewUrl"]).isEmpty
                    return externalTrack(
                        source: "apple", sid: String(jInt64(s["trackId"])),
                        name: jStr(s["trackName"]), artist: jStr(s["artistName"]),
                        album: jStr(s["collectionName"]),
                        cover: jStr(s["artworkUrl100"])
                            .replacingOccurrences(of: "100x100bb", with: "600x600bb"),
                        duration: hasPreview ? 30 : jNum(s["trackTimeMillis"]) / 1000,
                        playable: hasPreview,
                        reason: hasPreview ? "" : "没有公开试听片段（完整版需订阅）",
                        preview: hasPreview)
                }
            if !tracks.isEmpty { return tracks }
        }
        return []
    }

    static func applePlayable(_ sid: String) async throws -> Playable {
        for country in ["TW", "US"] {
            let url = HTTP.queryURL("https://itunes.apple.com/lookup",
                                    [("id", sid), ("country", country)])
            let r = try await HTTP.shared.request(url)
            for item in jArr(r.json["results"]).map({ jDict($0) }) {
                let preview = jStr(item["previewUrl"])
                if !preview.isEmpty, let u = URL(string: preview) {
                    return Playable(url: u, headers: [:], trial: true,
                                    reason: "Apple Music 30 秒试听（完整版需订阅）")
                }
            }
        }
        throw APIError.message("Apple Music 这首没有公开试听片段（完整版需订阅）")
    }

    // YouTube Music：InnerTube 未登录搜索可用（实测 2026-12-25，WEB_REMIX +
    // 首页取 visitorData/apiKey）；播放 player 未登录被登录验证/机器人检查
    // 拦下（LOGIN_REQUIRED/UNPLAYABLE），故搜索结果标灰、点播时真试一次
    // ANDROID_VR 客户端，取不到如实报错，不绕验证、不解锁 Premium。
    private static var ytmKey = ""
    private static var ytmVisitor = ""
    private static var ytmAt = Date.distantPast

    static func ytmSession() async throws -> (String, String) {
        if !ytmKey.isEmpty, Date().timeIntervalSince(ytmAt) < 6 * 3600 {
            return (ytmKey, ytmVisitor)
        }
        let r: HTTP.Response
        do {
            r = try await HTTP.shared.request(
                "https://music.youtube.com/",
                headers: ["Accept-Language": "zh-CN,zh;q=0.9"])
        } catch {
            throw APIError.message("YouTube Music 暂时连不上（当前网络可能需要代理）")
        }
        func grab(_ marker: String) -> String {
            guard let start = r.text.range(of: marker)?.upperBound,
                  let end = r.text[start...].firstIndex(of: "\"") else { return "" }
            return String(r.text[start..<end])
        }
        let key = grab("\"INNERTUBE_API_KEY\":\"")
        let visitor = grab("\"VISITOR_DATA\":\"")
        if key.isEmpty {
            ytmKey = ""
            throw APIError.message("YouTube Music 暂时连不上（当前网络可能需要代理）")
        }
        ytmKey = key; ytmVisitor = visitor; ytmAt = Date()
        return (key, visitor)
    }

    static func searchYtMusic(_ kw: String) async throws -> [Track] {
        let (key, visitor) = try await ytmSession()
        let payload: JSONDict = [
            "context": ["client": ["clientName": "WEB_REMIX",
                                   "clientVersion": "1.20241202.01.00",
                                   "hl": "zh-CN", "gl": "TW",
                                   "visitorData": visitor]],
            "query": kw,
            "params": "EgWKAQIIAWoKEAkQBRAKEAMQBA==",  // 只搜歌曲
        ]
        let body = try JSONSerialization.data(withJSONObject: payload)
        let r: HTTP.Response
        do {
            r = try await HTTP.shared.request(
                "https://music.youtube.com/youtubei/v1/search?key=\(key)&prettyPrint=false",
                method: "POST",
                headers: ["Referer": "https://music.youtube.com/",
                          "Origin": "https://music.youtube.com",
                          "Accept-Language": "zh-CN,zh;q=0.9",
                          "X-Goog-Visitor-Id": visitor],
                jsonBody: body)
        } catch {
            ytmKey = ""
            throw APIError.message("YouTube Music 搜索被 Google 验证拦下，稍后再试")
        }
        var items: [JSONDict] = []
        func walk(_ v: Any?) {
            if let d = v as? JSONDict {
                if let item = d["musicResponsiveListItemRenderer"] as? JSONDict {
                    items.append(item)
                }
                d.values.forEach(walk)
            } else if let a = v as? [Any] {
                a.forEach(walk)
            }
        }
        walk(r.json)
        var seen = Set<String>()
        var tracks: [Track] = []
        for item in items {
            let vid = jStr(jDict(item["playlistItemData"])["videoId"])
            if vid.isEmpty || seen.contains(vid) { continue }
            seen.insert(vid)
            let cols = jArr(item["flexColumns"]).map { col -> String in
                let runs = jArr(jDict(jDict(jDict(col)["musicResponsiveListItemFlexColumnRenderer"])["text"])["runs"])
                return runs.map { jStr(jDict($0)["text"]) }.joined()
            }
            let parts = (cols.count > 1 ? cols[1] : "")
                .components(separatedBy: " • ")
                .map { $0.trimmingCharacters(in: .whitespaces) }
            let durText = parts.last ?? ""
            let durParts = durText.split(separator: ":").map { Double($0) ?? -1 }
            let hasDur = (2...3).contains(durParts.count) && !durParts.contains(-1)
                && durText.range(of: "^\\d+(:\\d{2})+$", options: .regularExpression) != nil
            let thumbs = jArr(jDict(jDict(jDict(item["thumbnail"])["musicThumbnailRenderer"])["thumbnail"])["thumbnails"])
            var cover = jStr(jDict(thumbs.last)["url"])
            if let eq = cover.range(of: "=w", options: .backwards) {
                cover = String(cover[..<eq.lowerBound]) + "=w544-h544-l90-rj"
            }
            var track = externalTrack(
                source: "ytmusic", sid: vid,
                name: cols.first ?? "",
                artist: parts.first ?? "",
                album: parts.dropFirst().dropLast(hasDur ? 1 : 0)
                    .joined(separator: " • "),
                cover: cover,
                duration: hasDur ? durParts.reduce(0) { $0 * 60 + $1 } : 0,
                reason: "未登录暂不可播（YouTube 登录验证）")
            track.greyed = true
            tracks.append(track)
            if tracks.count >= 20 { break }
        }
        return tracks
    }

    static func ytMusicPlayable(_ sid: String) async throws -> Playable {
        let (key, visitor) = try await ytmSession()
        let vrUA = "com.google.android.apps.youtube.vr.oculus/1.62.27 "
            + "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        let payload: JSONDict = [
            "context": ["client": ["clientName": "ANDROID_VR",
                                   "clientVersion": "1.62.27",
                                   "deviceMake": "Oculus", "deviceModel": "Quest 3",
                                   "osName": "Android", "osVersion": "12L",
                                   "hl": "zh-CN", "gl": "TW",
                                   "visitorData": visitor]],
            "videoId": sid,
        ]
        let body = try JSONSerialization.data(withJSONObject: payload)
        let r = try await HTTP.shared.request(
            "https://www.youtube.com/youtubei/v1/player?key=\(key)&prettyPrint=false",
            method: "POST",
            headers: ["User-Agent": vrUA, "X-Goog-Visitor-Id": visitor],
            jsonBody: body)
        let formats = jArr(jDict(r.json["streamingData"])["adaptiveFormats"])
            .map { jDict($0) }
            .filter { jStr($0["mimeType"]).hasPrefix("audio/mp4")
                && !jStr($0["url"]).isEmpty }
            .sorted { jNum($0["bitrate"]) > jNum($1["bitrate"]) }
        if let url = formats.first.map({ jStr($0["url"]) }),
           let u = URL(string: url) {
            return Playable(url: u, headers: ["User-Agent": vrUA])
        }
        let status = jStr(jDict(r.json["playabilityStatus"])["status"])
        throw APIError.message(status == "LOGIN_REQUIRED"
            ? "YouTube 要求登录验证，未登录暂不可播"
            : "YouTube Music 这首未登录暂不可播（\(status.isEmpty ? "无公开音轨" : status)）")
    }

    // MARK: 播放地址解析（actions.ts songUrl / sourceSongUrl）

    static func resolvePlayURL(_ track: Track, br: Int = 320000) async throws -> Playable {
        switch track.source {
        case "netease":
            return try await neteaseSongUrl(id: track.neteaseId, br: br)
        case "qq":
            let url = try await qqSongUrl(track.sid)
            guard let u = URL(string: url) else { throw APIError.message("播放地址无效") }
            return Playable(url: u, headers: ["Referer": "https://y.qq.com/"])
        case "bilibili":
            let url = try await bilibiliSongUrl(track.sid)
            guard let u = URL(string: url) else { throw APIError.message("播放地址无效") }
            // B站 CDN 拒外站 Referer、无 Referer 可播；AVURLAsset 无法设
            // no-referrer，带 bilibili Referer 是原生侧等价做法（空间版另有服务端代理兜底）
            return Playable(url: u, headers: ["Referer": "https://www.bilibili.com/",
                                              "User-Agent": HTTP.pcUA])
        case "kugou":
            let url = try await kugouSongUrl(track.sid)
            guard let u = URL(string: url) else { throw APIError.message("播放地址无效") }
            return Playable(url: u, headers: ["Referer": "https://www.kugou.com/"])
        case "kuwo":
            let url = try await kuwoSongUrl(track.sid)
            guard let u = URL(string: url) else { throw APIError.message("播放地址无效") }
            return Playable(url: u, headers: [:])
        case "migu":
            return try await miguPlayable(track)
        case "bodian":
            return try await bodianPlayable(track.sid, br: br)
        case "qishui":
            return try await qishuiPlayable(track.sid, br: br)
        case "apple":
            return try await applePlayable(track.sid)
        case "ytmusic":
            return try await ytMusicPlayable(track.sid)
        default:
            throw APIError.message(track.reason.isEmpty ? "该源暂不可播" : track.reason)
        }
    }

    // MARK: 扫码登录（actions.ts qrStart/qrCheck，type 3 + PC cookie）

    static func qrUnikey() async throws -> String {
        let r = try await weapi("/login/qrcode/unikey", ["type": 3],
                                cookie: NeteaseSession.qrClientCookie)
        let key = jStr(r.body["unikey"])
        if key.isEmpty { throw APIError.message("二维码生成失败，稍后再试") }
        return key
    }

    struct QRCheck {
        var code: Int
        var message: String
        var cookie: String
        var profile: NeteaseProfile?
    }

    /// 照 actions.ts extractCookiePairs：Set-Cookie 头与 body cookie 双路提取
    static func extractCookiePairs(setCookies: [String], bodyCookie: String) -> [(String, String)] {
        let attributes: Set<String> = ["expires", "max-age", "path", "domain", "samesite",
                                       "secure", "httponly", "partitioned"]
        var pairs: [(String, String)] = []
        var seen: Set<String> = []
        func scan(_ text: String) {
            for segment in text.split(whereSeparator: { $0 == ";" || $0 == "," }) {
                let part = segment.trimmingCharacters(in: .whitespaces)
                guard let eq = part.firstIndex(of: "=") else { continue }
                let name = String(part[..<eq]).trimmingCharacters(in: .whitespaces)
                let value = String(part[part.index(after: eq)...])
                    .trimmingCharacters(in: .whitespaces)
                if name.isEmpty || value.isEmpty { continue }
                if attributes.contains(name.lowercased()) { continue }
                if seen.contains(name) {
                    pairs.removeAll { $0.0 == name }
                }
                seen.insert(name)
                pairs.append((name, value))
            }
        }
        setCookies.forEach(scan)
        if !bodyCookie.isEmpty { scan(bodyCookie) }
        return pairs
    }

    static func qrCheck(key: String) async throws -> QRCheck {
        let r = try await weapi("/login/qrcode/client/login",
                                ["key": key, "type": 3],
                                cookie: NeteaseSession.qrClientCookie)
        let code = jInt(r.body["code"])
        let messages = [800: "二维码已过期，重新生成一个",
                        801: "等待扫码…",
                        802: "已扫码，在手机上点确认登录"]
        if code != 803 {
            return QRCheck(code: code,
                           message: messages[code] ?? (jStr(r.body["message"]).isEmpty
                               ? "登录状态异常（\(code)）" : jStr(r.body["message"])),
                           cookie: "", profile: nil)
        }
        let pairs = extractCookiePairs(setCookies: r.setCookies,
                                       bodyCookie: jStr(r.body["cookie"]))
        if !pairs.contains(where: { $0.0 == "MUSIC_U" }) {
            return QRCheck(code: 805,
                           message: "手机已授权，但没拿到登录凭证，请刷新二维码重新扫一次",
                           cookie: "", profile: nil)
        }
        let cookie = pairs.map { "\($0.0)=\($0.1)" }.joined(separator: "; ")
        // 先存凭证再取资料（unikey 已被 803 消费，不能因资料失败丢登录）
        NeteaseSession.shared.cookie = cookie
        let profile = try? await fetchProfile()
        return QRCheck(code: 803, message: "登录成功", cookie: cookie, profile: profile ?? nil)
    }

    static func parseProfile(_ v: Any?) -> NeteaseProfile? {
        let p = jDict(v)
        let uid = jInt64(p["userId"])
        guard uid != 0 else { return nil }
        return NeteaseProfile(userId: uid,
                              nickname: jStr(p["nickname"]).isEmpty
                                  ? "已登录用户" : jStr(p["nickname"]),
                              avatarUrl: secureCoverURL(jStr(p["avatarUrl"])))
    }

    static func fetchProfile() async throws -> NeteaseProfile? {
        let r = try await weapi("/w/nuser/account/get", [:])
        return parseProfile(r.body["profile"])
    }

    // MARK: 网络自检（原生版保留：定位真机连不上卡在哪）

    static func networkSelfTest() async -> [(String, Bool, String)] {
        let probes: [(String, String, [String: String])] = [
            ("网易云 weapi", "https://music.163.com/weapi/search/hot?csrf_token=", [:]),
            ("酷狗 http（明文）", "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=test&page=1&pagesize=1&showtype=1", [:]),
            ("酷我", "http://search.kuwo.cn/r.s?all=test&ft=music&itemset=web_2013&client=kt&pn=0&rn=1&rformat=json&encoding=utf8", [:]),
            ("B站 https", "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=test&page=1",
             ["Referer": "https://search.bilibili.com/all?keyword=music"]),
            ("QQ音乐", "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?key=test&g_tk=5381&format=json",
             ["Referer": "https://y.qq.com"]),
        ]
        var slots: [(String, Bool, String)?] = Array(repeating: nil, count: probes.count)
        await withTaskGroup(of: (Int, String, Bool, String).self) { group in
            for (i, probe) in probes.enumerated() {
                group.addTask {
                    do {
                        if i == 0 {
                            _ = try await weapi("/search/hot", ["type": 1111])
                            return (i, probe.0, true, "通")
                        }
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
}
