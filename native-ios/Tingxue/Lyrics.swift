import Foundation
import SwiftUI

// 歌词解析与视图对齐 App.tsx parseYrc/parseLrc + FullPlayer lyricBlock：
// yrc 逐字优先、lrc 逐行兜底、翻译按中位偏移校正后最近匹配；
// 每行同字号 21、左对齐、py9、距离透明度 1/0.62/0.42/0.28、
// 当前行 scale 1.07、逐字已唱 accent、翻译 14、点行跳转、手动滚动后「回到当前行」。

enum LyricsParser {
    static func parse(yrc: String, lrc: String, tlyric: String = "") -> [LyricLine] {
        var lines: [LyricLine] = []
        if yrc.range(of: "\\[\\d+,\\d+\\]\\(", options: .regularExpression) != nil {
            for raw in yrc.components(separatedBy: "\n") {
                if let head = match("^\\[(\\d+),(\\d+)\\](.*)$", raw) {
                    let start = (Double(head[1]) ?? 0) / 1000
                    var words: [LyricWord] = []
                    for w in matches("\\((\\d+),(\\d+),\\d+\\)([^()]*)", head[3]) {
                        words.append(LyricWord(t: (Double(w[1]) ?? 0) / 1000,
                                               d: (Double(w[2]) ?? 0) / 1000, text: w[3]))
                    }
                    let text = words.map { $0.text }.joined()
                        .trimmingCharacters(in: .whitespaces)
                    if !text.isEmpty {
                        lines.append(LyricLine(t: start, text: text, words: words))
                    }
                } else if let line = jsonHeaderLine(raw) {
                    lines.append(line)
                }
            }
            lines.sort { $0.t < $1.t }
        }
        if lines.isEmpty {
            lines = parseLrc(lrc)
        }
        if !tlyric.isEmpty && !lines.isEmpty {
            let trans = parseLrc(tlyric)
            if !trans.isEmpty {
                // yrc 与 tlyric 时间戳有漂移：中位偏移校正后最近匹配（2.5s 内）
                let pairCount = min(lines.count, trans.count)
                var diffs: [Double] = []
                for i in 0..<pairCount { diffs.append(lines[i].t - trans[i].t) }
                diffs.sort()
                let offset = diffs.isEmpty ? 0 : diffs[diffs.count / 2]
                var cursor = 0
                for i in lines.indices {
                    var best = -1
                    var bestDiff = 2.5
                    var j = cursor
                    while j < trans.count {
                        let diff = abs(trans[j].t - (lines[i].t - offset))
                        if diff < bestDiff { bestDiff = diff; best = j }
                        j += 1
                    }
                    if best >= 0 && trans[best].text != lines[i].text {
                        lines[i].trans = trans[best].text
                        cursor = best + 1
                    }
                }
            }
        }
        return lines
    }

    static func parseLrc(_ lrc: String) -> [LyricLine] {
        var lines: [LyricLine] = []
        for raw in lrc.components(separatedBy: "\n") {
            if let line = jsonHeaderLine(raw) { lines.append(line); continue }
            if let m = match("^((?:\\[\\d+:\\d+(?:[.:]\\d+)?\\])+)\\s*(.*)$", raw) {
                let text = m[2].trimmingCharacters(in: .whitespaces)
                if !text.isEmpty {
                    for tag in matches("\\[(\\d+):(\\d+(?:[.:]\\d+)?)\\]", m[1]) {
                        let secText = tag[2].replacingOccurrences(of: ":", with: ".")
                        lines.append(LyricLine(t: (Double(tag[1]) ?? 0) * 60
                                                   + (Double(secText) ?? 0),
                                               text: text, words: nil))
                    }
                }
            }
        }
        return lines.sorted { $0.t < $1.t }
    }

    private static func jsonHeaderLine(_ raw: String) -> LyricLine? {
        let trimmed = raw.trimmingCharacters(in: .whitespaces)
        guard trimmed.hasPrefix("{"),
              let data = trimmed.data(using: .utf8),
              let obj = (try? JSONSerialization.jsonObject(with: data)) as? JSONDict,
              let t = obj["t"] as? NSNumber else { return nil }
        let text = jArr(obj["c"]).map { jStr(jDict($0)["tx"]) }.joined()
            .trimmingCharacters(in: .whitespaces)
        if text.isEmpty { return nil }
        return LyricLine(t: t.doubleValue / 1000, text: text, words: nil)
    }

    private static func match(_ pattern: String, _ s: String) -> [String]? {
        matches(pattern, s).first
    }

    private static func matches(_ pattern: String, _ s: String) -> [[String]] {
        guard let re = try? NSRegularExpression(pattern: pattern) else { return [] }
        let range = NSRange(s.startIndex..., in: s)
        return re.matches(in: s, range: range).map { m in
            (0..<m.numberOfRanges).map { i in
                guard let r = Range(m.range(at: i), in: s) else { return "" }
                return String(s[r])
            }
        }
    }

    static func currentIndex(lines: [LyricLine], time: Double) -> Int {
        var lo = 0, hi = lines.count - 1, ans = -1
        while lo <= hi {
            let mid = (lo + hi) / 2
            if lines[mid].t <= time { ans = mid; lo = mid + 1 } else { hi = mid - 1 }
        }
        return ans
    }

    static func isCredit(_ text: String) -> Bool {
        text.range(of: "^(作词|作曲|编曲|词|曲|制作人|演唱|歌手|混音|母带|录音|吉他|贝斯|鼓|弦乐|弦乐编写|合声|合声编写|和声|出品|发行|监制)[\\s:：]",
                   options: .regularExpression) != nil
    }

    static func isInstrumental(_ lines: [LyricLine]) -> Bool {
        lines.contains { $0.text.contains("纯音乐") }
            && lines.allSatisfy { $0.text.contains("纯音乐") || isCredit($0.text) }
    }
}

struct LyricsView: View {
    @Environment(\.colorScheme) var scheme
    var lines: [LyricLine]
    var currentTime: Double
    var showTrans: Bool = true
    var bigMode: Bool = false  // 大字歌词：21→30，翻译/署名同步放大
    var onSeek: (Double) -> Void
    @State private var manualUntil: Date = .distantPast
    @State private var showReturn = false

    private var pal: TXPalette { TXPalette.resolve(scheme) }

    var body: some View {
        let idx = LyricsParser.currentIndex(lines: lines, time: currentTime)
        ScrollViewReader { proxy in
            ZStack(alignment: .bottom) {
                ScrollView(showsIndicators: false) {
                    LazyVStack(alignment: .leading, spacing: 0) {
                        Color.clear.frame(height: 180)
                        ForEach(Array(lines.enumerated()), id: \.offset) { i, line in
                            lineView(line, active: i == idx, dist: abs(i - idx))
                                .id(i)
                                .onTapGesture {
                                    manualUntil = .distantPast
                                    showReturn = false
                                    onSeek(line.t)
                                    withAnimation(.easeInOut(duration: 0.45)) {
                                        proxy.scrollTo(i, anchor: .center)
                                    }
                                }
                        }
                        Color.clear.frame(height: 220)
                    }
                    .padding(.leading, 8).padding(.trailing, 24)
                }
                .simultaneousGesture(
                    DragGesture().onChanged { _ in
                        // 1.0.12：拖动中每帧写 @State 会整页重绘发涩，
                        // 只在需要延长时才写（手动不抢、停手约 2.5s 回位）
                        let until = Date().addingTimeInterval(2.5)
                        if until.timeIntervalSince(manualUntil) > 0.5 {
                            manualUntil = until
                        }
                        if !showReturn { showReturn = true }
                    })
                .onChange(of: idx) { newIdx in
                    guard newIdx >= 0, Date() > manualUntil else { return }
                    showReturn = false
                    withAnimation(.easeInOut(duration: 0.45)) {
                        proxy.scrollTo(newIdx, anchor: .center)
                    }
                }
                .onAppear {
                    if idx >= 0 { proxy.scrollTo(idx, anchor: .center) }
                }
                if showReturn && idx >= 0 {
                    Button {
                        manualUntil = .distantPast
                        showReturn = false
                        withAnimation(.easeInOut(duration: 0.45)) {
                            proxy.scrollTo(idx, anchor: .center)
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "chevron.down")
                                .font(.system(size: 13, weight: .semibold))
                            Text("回到当前行").font(TXFont.font(size: 14, weight: .semibold))
                        }
                        .foregroundColor(pal.accent)
                        .padding(.leading, 12).padding(.trailing, 16)
                        .padding(.vertical, 8)
                        .background(pal.playerGlass)
                        .background(.ultraThinMaterial)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(pal.playerGlassBorder, lineWidth: 1))
                        .shadow(color: Color.black.opacity(0.25), radius: 14, y: 6)
                    }
                    .buttonStyle(TXPressStyle())
                    .padding(.bottom, 12)
                }
            }
        }
    }

    @ViewBuilder
    private func lineView(_ line: LyricLine, active: Bool, dist: Int) -> some View {
        let credit = LyricsParser.isCredit(line.text)
        VStack(alignment: .leading, spacing: 0) {
            if credit {
                Text(line.text)
                    .font(TXFont.font(size: bigMode ? 17 : 14, weight: .medium))
                    .foregroundColor(pal.dim)
            } else if let words = line.words, active {
                // 逐字只变文字色（照空间版 renderWords）：已唱 accent、
                // 正在唱 accentStrong、未唱 text 38%，不加底色块
                words.reduce(Text("")) { acc, w in
                    let color: Color = currentTime >= w.t + w.d
                        ? pal.accent
                        : currentTime >= w.t
                            ? pal.accentStrong
                            : pal.text.opacity(0.38)
                    return acc + Text(w.text).foregroundColor(color)
                }
                .font(TXFont.font(size: bigMode ? 30 : 21, weight: .heavy))
            } else {
                Text(line.text)
                    .font(TXFont.font(size: bigMode ? 30 : 21,
                                      weight: active ? .heavy : .semibold))
                    .foregroundColor(pal.text)
            }
            if showTrans, let trans = line.trans, !trans.isEmpty {
                Text(trans)
                    .font(TXFont.font(size: bigMode ? 17 : 14,
                                      weight: active ? .semibold : .regular))
                    .foregroundColor(pal.dim)
                    .padding(.top, 4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, bigMode ? 14 : 9)
        .scaleEffect(active && !credit ? (bigMode ? 1.03 : 1.07) : 1,
                     anchor: .leading)
        .opacity(credit ? 0.55 : active ? 1 : dist == 1 ? 0.62 : dist == 2 ? 0.42 : 0.28)
        .contentShape(Rectangle())
        .animation(.easeInOut(duration: 0.35), value: active)
    }
}
