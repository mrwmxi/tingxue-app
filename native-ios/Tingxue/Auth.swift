import Foundation
import SwiftUI
import CoreImage
import Security

// 网易云扫码登录：二维码本地生成（CoreImage），unikey 不发第三方；
// 完整登录 cookie（含 MUSIC_U）只存本机钥匙串，不上传任何服务器、不入代码仓库。
// 文案与状态机对齐空间源码 SettingsView 扫码区（800 过期自动刷新、
// 801 等待扫码、802 已扫待确认、803 成功、805 授权但没拿到凭证）。

enum Keychain {
    static func save(_ value: String, key: String) {
        let data = Data(value.utf8)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: key,
        ]
        SecItemDelete(query as CFDictionary)
        var add = query
        add[kSecValueData as String] = data
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        SecItemAdd(add as CFDictionary, nil)
    }

    static func load(key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var out: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &out) == errSecSuccess,
              let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func delete(key: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: key,
        ]
        SecItemDelete(query as CFDictionary)
    }
}

@MainActor
final class AuthStore: ObservableObject {
    @Published var profile: NeteaseProfile?
    @Published var likedIds: Set<String> = []
    var isLoggedIn: Bool { profile != nil }

    private let cookieKey = "tingxue-netease-music-u"
    private let profileKey = "tingxue-netease-profile"

    init() {
        if let stored = Keychain.load(key: cookieKey), !stored.isEmpty {
            // 旧版只存 MUSIC_U 值，新版存完整 cookie 串；两种都认
            NeteaseSession.shared.cookie = stored.contains("MUSIC_U=")
                ? stored : "MUSIC_U=\(stored)"
            if let raw = UserDefaults.standard.data(forKey: profileKey),
               let p = try? JSONDecoder().decode(NeteaseProfile.self, from: raw) {
                profile = p
                AuthUID.shared.value = p.userId
            }
        }
    }

    func adopt(cookie: String, profile: NeteaseProfile?) {
        NeteaseSession.shared.cookie = cookie
        Keychain.save(cookie, key: cookieKey)
        self.profile = profile
        AuthUID.shared.value = profile?.userId ?? 0
        APICache.shared.clear()
        if let p = profile, let raw = try? JSONEncoder().encode(p) {
            UserDefaults.standard.set(raw, forKey: profileKey)
        }
    }

    func logout() {
        NeteaseSession.shared.cookie = ""
        AuthUID.shared.value = 0
        Keychain.delete(key: cookieKey)
        UserDefaults.standard.removeObject(forKey: profileKey)
        profile = nil
        likedIds = []
        APICache.shared.clear()
    }

    func refreshLiked() async {
        guard isLoggedIn else { return }
        if let ids = try? await MusicAPI.fetchLikedIds() {
            likedIds = ids
        }
    }

    /// 红心（只对网易云）：乐观更新，失败回滚并把服务端原因抛给 toast，
    /// 对齐 App.tsx likeToggle。返回 toast 文案。
    func toggleLike(_ track: Track) async throws -> String {
        guard track.source == "netease" else {
            throw APIError.message("红心只支持网易云歌曲")
        }
        guard isLoggedIn else { throw APIError.message("先扫码登录") }
        let like = !likedIds.contains(track.sid)
        if like { likedIds.insert(track.sid) } else { likedIds.remove(track.sid) }
        do {
            _ = try await MusicAPI.likeSong(songId: track.sid, like: like)
            return like ? "《\(track.title)》已红心" : "已取消红心"
        } catch {
            if like { likedIds.remove(track.sid) } else { likedIds.insert(track.sid) }
            throw APIError.message("红心失败：\(error.localizedDescription)")
        }
    }
}

func makeQRImage(_ text: String) -> UIImage? {
    guard let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
    filter.setValue(Data(text.utf8), forKey: "inputMessage")
    filter.setValue("M", forKey: "inputCorrectionLevel")
    guard let output = filter.outputImage else { return nil }
    let scaled = output.transformed(by: CGAffineTransform(scaleX: 12, y: 12))
    let context = CIContext()
    guard let cg = context.createCGImage(scaled, from: scaled.extent) else { return nil }
    return UIImage(cgImage: cg)
}

// 扫码登录页（数值照 SettingsView：qr-frame 圆角 26 内边距 12、
// 白底圆角 18 内边距 16、二维码 232、状态 15 semibold、按钮 h44 胶囊）
struct LoginView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss
    @Environment(\.colorScheme) var scheme
    @State private var qrImage: UIImage?
    @State private var loginURL: String = ""
    @State private var status: String = "等待扫码…"
    @State private var statusKind: String = "waiting"  // waiting/scanned/success/expired/error
    @State private var busy = false
    @State private var checking = false
    @State private var generation = 0
    @State private var currentKey = ""

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 0) {
                    Text("扫码登录").font(TXFont.font(size: 17, weight: .semibold))
                        .foregroundColor(pal.text)
                    Text("用手机上的网易云音乐 App「扫一扫」扫这个二维码，确认后这里会自动登录，歌单和每日推荐随即同步。正在用手机看这个页面、扫不了自己的屏幕时，点「打开登录链接」跳过去确认也一样。")
                        .font(TXFont.font(size: 14)).foregroundColor(pal.dim)
                        .multilineTextAlignment(.center)
                        .padding(.top, 6)

                    ZStack {
                        RoundedRectangle(cornerRadius: TX.radiusLarge).fill(pal.surfaceElevated)
                            .shadow(color: pal.cardShadow, radius: 3, y: 1)
                        RoundedRectangle(cornerRadius: TX.radiusCard).fill(Color.white)
                            .padding(12)
                        if let img = qrImage {
                            Image(uiImage: img)
                                .interpolation(.none).resizable()
                                .frame(width: 232, height: 232)
                                .padding(28)
                        } else {
                            ProgressView().frame(width: 232, height: 232).padding(28)
                        }
                    }
                    .frame(width: 288, height: 288)
                    .padding(.top, 20)

                    HStack(spacing: 8) {
                        Circle().fill(statusColor).frame(width: 8, height: 8)
                        Text(status).font(TXFont.font(size: 15, weight: .semibold))
                            .foregroundColor(pal.text)
                    }
                    .padding(.top, 16)

                    VStack(spacing: 8) {
                        Button {
                            if let url = URL(string: loginURL) {
                                UIApplication.shared.open(url)
                            }
                        } label: {
                            Text("打开登录链接").lineLimit(1)
                                .font(TXFont.font(size: 15, weight: .semibold))
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity).frame(height: 44)
                                .background(pal.accent).clipShape(Capsule())
                        }
                        .buttonStyle(TXPressStyle()).disabled(loginURL.isEmpty)
                        HStack(spacing: 8) {
                            Button { Task { await manualCheck() } } label: {
                                Text(checking ? "检查中…" : "我已授权，检查状态")
                                    .lineLimit(1).minimumScaleFactor(0.85)
                                    .font(TXFont.font(size: 15, weight: .semibold))
                                    .foregroundColor(pal.accent)
                                    .frame(maxWidth: .infinity).frame(height: 44)
                                    .background(pal.fill).clipShape(Capsule())
                            }
                            .buttonStyle(TXPressStyle()).disabled(checking || currentKey.isEmpty)
                            Button { Task { await start() } } label: {
                                Text(busy ? "生成中…" : "刷新二维码").lineLimit(1)
                                    .font(TXFont.font(size: 15, weight: .semibold))
                                    .foregroundColor(pal.text)
                                    .frame(maxWidth: .infinity).frame(height: 44)
                                    .background(pal.fill).clipShape(Capsule())
                            }
                            .buttonStyle(TXPressStyle()).disabled(busy)
                        }
                        Button("复制链接") {
                            UIPasteboard.general.string = loginURL
                            app.toast("登录链接已复制")
                        }
                        .font(TXFont.font(size: 15, weight: .medium))
                        .foregroundColor(pal.dim)
                        .frame(height: 44)
                        .disabled(loginURL.isEmpty)
                    }
                    .padding(.top, 20)

                    Text("二维码在本机生成，登录链接不会发给任何第三方；登录态只保存在本机钥匙串。")
                        .font(TXFont.font(size: 12)).foregroundColor(pal.dim)
                        .multilineTextAlignment(.center)
                        .padding(.top, 16)
                }
                .padding(24)
            }
            .background(pal.bg)
            .navigationTitle("扫码登录网易云")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { generation += 1; dismiss() }
                }
            }
            .task { await start() }
            .onDisappear { generation += 1 }
        }
        .navigationViewStyle(.stack)
    }

    private var statusColor: Color {
        switch statusKind {
        case "success": return pal.xmasGreen
        case "scanned": return pal.warm
        case "expired", "error": return pal.accent
        default: return pal.faint
        }
    }

    @MainActor private func start() async {
        generation += 1
        let gen = generation
        busy = true
        status = "正在生成二维码…"
        statusKind = "waiting"
        do {
            let key = try await MusicAPI.qrUnikey()
            guard gen == generation else { return }
            currentKey = key
            loginURL = "https://music.163.com/login?codekey=\(key)"
            qrImage = makeQRImage(loginURL)
            status = "等待扫码…"
            busy = false
            await poll(key: key, gen: gen)
        } catch {
            guard gen == generation else { return }
            status = error.localizedDescription.isEmpty
                ? "二维码生成失败，点刷新重试" : error.localizedDescription
            statusKind = "error"
            busy = false
        }
    }

    @MainActor private func poll(key: String, gen: Int) async {
        // 2 秒一轮（空间版同），800 自动刷新，网络失败自动重试不中断
        while gen == generation {
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            if gen != generation { return }
            do {
                let r = try await MusicAPI.qrCheck(key: key)
                if gen != generation { return }
                switch r.code {
                case 803:
                    await finishLogin(r)
                    return
                case 802:
                    status = "已扫码，在手机上点确认登录"
                    statusKind = "scanned"
                case 801:
                    status = "等待扫码…"
                    statusKind = "waiting"
                case 800:
                    status = "二维码已过期，正在自动刷新…"
                    statusKind = "expired"
                    await start()
                    return
                case 805:
                    status = r.message
                    statusKind = "error"
                    return
                default:
                    status = r.message
                }
            } catch {
                if gen != generation { return }
                status = "检查登录状态失败（\(error.localizedDescription)），正在自动重试…"
                statusKind = "error"
            }
        }
    }

    @MainActor private func manualCheck() async {
        guard !currentKey.isEmpty, !checking else { return }
        checking = true
        defer { checking = false }
        do {
            let r = try await MusicAPI.qrCheck(key: currentKey)
            switch r.code {
            case 803: await finishLogin(r)
            case 802:
                status = "已扫码，在手机上点确认登录"
                statusKind = "scanned"
            case 800:
                status = "二维码已过期，正在自动刷新…"
                statusKind = "expired"
                await start()
            default:
                status = r.message
                if r.code == 805 { statusKind = "error" }
            }
        } catch {
            status = "检查登录状态失败（\(error.localizedDescription)），正在自动重试…"
            statusKind = "error"
        }
    }

    @MainActor private func finishLogin(_ r: MusicAPI.QRCheck) async {
        status = "登录成功，正在同步你的歌单…"
        statusKind = "success"
        var prof = r.profile
        if prof == nil {
            prof = try? await MusicAPI.fetchProfile()
        }
        auth.adopt(cookie: r.cookie, profile: prof)
        app.toast(prof.map { "欢迎回来，\($0.nickname)" } ?? "登录成功")
        await auth.refreshLiked()
        dismiss()
    }
}
