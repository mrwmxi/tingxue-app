import Foundation
import SwiftUI
import CoreImage
import Security

// 网易云扫码登录：二维码本地生成（CoreImage），unikey 不发第三方；
// MUSIC_U 只存本机钥匙串，不上传任何服务器、不入代码仓库。
// 注意：二维码显示在本机时没法用本机网易云扫自己——请用另一台设备的网易云扫码，
// 或复制登录链接到网易云打开确认（后者未真机验证）。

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

    private let musicUKey = "tingxue-netease-music-u"
    private let profileKey = "tingxue-netease-profile"

    init() {
        if let musicU = Keychain.load(key: musicUKey), !musicU.isEmpty {
            NeteaseSession.shared.musicU = musicU
            if let raw = UserDefaults.standard.data(forKey: profileKey),
               let p = try? JSONDecoder().decode(NeteaseProfile.self, from: raw) {
                profile = p
            }
        }
    }

    func adopt(musicU: String, profile: NeteaseProfile?) {
        NeteaseSession.shared.musicU = musicU
        Keychain.save(musicU, key: musicUKey)
        self.profile = profile
        if let p = profile, let raw = try? JSONEncoder().encode(p) {
            UserDefaults.standard.set(raw, forKey: profileKey)
        }
    }

    func logout() {
        NeteaseSession.shared.musicU = ""
        Keychain.delete(key: musicUKey)
        UserDefaults.standard.removeObject(forKey: profileKey)
        profile = nil
        likedIds = []
    }

    func refreshLiked() async {
        guard let uid = profile?.userId else { return }
        if let ids = try? await MusicAPI.fetchLikedIds(uid: uid) {
            likedIds = ids
        }
    }

    func toggleLike(_ track: Track) async throws {
        guard track.source == "netease" else {
            throw APIError.message("红心只支持网易云歌曲")
        }
        guard isLoggedIn else { throw APIError.message("先扫码登录网易云") }
        let like = !likedIds.contains(track.sid)
        try await MusicAPI.likeSong(songId: track.sid, like: like)
        if like { likedIds.insert(track.sid) } else { likedIds.remove(track.sid) }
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

// 扫码登录页
struct LoginView: View {
    @EnvironmentObject var auth: AuthStore
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) var dismiss
    @Environment(\.colorScheme) var scheme
    @State private var qrImage: UIImage?
    @State private var loginURL: String = ""
    @State private var status: String = "正在生成二维码…"
    @State private var polling = false
    @State private var generation = 0  // 轮询代次：刷新二维码后旧轮询立即作废，不与新轮询并发

    var body: some View {
        NavigationView {
            VStack(spacing: 20) {
                if let img = qrImage {
                    Image(uiImage: img)
                        .interpolation(.none)
                        .resizable()
                        .frame(width: 230, height: 230)
                        .padding(14)
                        .background(Color.white)
                        .cornerRadius(18)
                        .shadow(radius: 8)
                } else {
                    ProgressView().frame(width: 230, height: 230)
                }
                Text(status).font(.headline)
                    .foregroundColor(TXPalette.resolve(scheme).text)
                Text("请用另一台设备上的网易云音乐 App 扫码\n（本机没法扫自己的屏幕；也可复制链接到网易云打开确认，未真机验证）")
                    .font(.footnote).foregroundColor(TXPalette.resolve(scheme).muted)
                    .multilineTextAlignment(.center)
                HStack(spacing: 12) {
                    Button("刷新二维码") { Task { await start() } }
                        .buttonStyle(.bordered)
                    Button("复制登录链接") {
                        UIPasteboard.general.string = loginURL
                        app.toast("登录链接已复制")
                    }
                    .buttonStyle(.bordered)
                    .disabled(loginURL.isEmpty)
                }
                Spacer()
            }
            .padding(.top, 32)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(TXPalette.resolve(scheme).bg)
            .navigationTitle("扫码登录网易云")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { polling = false; generation += 1; dismiss() }
                }
            }
            .task { await start() }
            .onDisappear { polling = false; generation += 1 }
        }
    }

    @MainActor private func start() async {
        generation += 1
        let gen = generation
        polling = false
        status = "正在生成二维码…"
        do {
            let key = try await MusicAPI.qrUnikey()
            loginURL = "https://music.163.com/login?codekey=\(key)"
            qrImage = makeQRImage(loginURL)
            status = "请用网易云音乐 App 扫码"
            guard gen == generation else { return }  // 生成期间又刷新了，旧的作废
            polling = true
            for _ in 0..<90 {
                if !polling || gen != generation { return }
                try await Task.sleep(nanoseconds: 2_000_000_000)
                if !polling || gen != generation { return }
                let r = try await MusicAPI.qrCheck(key: key)
                switch r.code {
                case 800:
                    status = "二维码已过期，请点刷新二维码"
                    polling = false
                    return
                case 801: status = "等待扫码…"
                case 802: status = "已扫码，请在手机上确认"
                case 803:
                    if r.musicU.isEmpty {
                        status = "授权成功但未拿到登录凭证，请刷新重新扫码"
                        polling = false
                        return
                    }
                    var prof = r.profile
                    if prof == nil {
                        NeteaseSession.shared.musicU = r.musicU
                        prof = try? await MusicAPI.fetchProfile()
                    }
                    await auth.adopt(musicU: r.musicU, profile: prof)
                    status = "登录成功"
                    polling = false
                    app.toast("登录成功")
                    await auth.refreshLiked()
                    dismiss()
                    return
                default:
                    if !r.message.isEmpty { status = r.message }
                }
            }
            status = "扫码超时，请刷新重试"
            polling = false
        } catch {
            status = "生成失败：\(error.localizedDescription)"
            polling = false
        }
    }
}
