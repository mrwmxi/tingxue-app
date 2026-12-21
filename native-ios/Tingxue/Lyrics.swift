import Foundation
import SwiftUI

// 歌词解析：yrc 逐字优先，lrc 逐行兜底
// yrc 行: [startMs,durMs](wordStart,wordDur,0)词...
// lrc 行: [mm:ss.xx]文本；头部 JSON 行 {"t":..,"c":[{"tx":..}]} 作词作曲保留为普通行
enum LyricsParser {
    static func parse(yrc: String, lrc: String) -> [LyricLine] {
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
                    if !words.isEmpty {
                        lines.append(LyricLine(t: start, text: words.map { $0.text }.joined(),
                                               words: words))
                    }
                } else if let line = jsonHeaderLine(raw) {
                    lines.append(line)
                }
            }
            if !lines.isEmpty { return lines.sorted { $0.t < $1.t } }
        }
        for raw in lrc.components(separatedBy: "\n") {
            if let line = jsonHeaderLine(raw) { lines.append(line); continue }
            // 一行可带多个时间标签（副歌复用）：[00:10.00][01:20.00]歌词，每个标签一行
            if let m = match("^((?:\\[\\d+:\\d+(?:\\.\\d+)?\\])+)\\s*(.*)$", raw) {
                let text = m[2].trimmingCharacters(in: .whitespaces)
                if !text.isEmpty {
                    for tag in matches("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]", m[1]) {
                        lines.append(LyricLine(t: (Double(tag[1]) ?? 0) * 60
                                                   + (Double(tag[2]) ?? 0),
                                               text: text, words: nil))
                    }
                }
            }
        }
        return lines.sorted { $0.t < $1.t }
    }

    private static func jsonHeaderLine(_ raw: String) -> LyricLine? {
        guard let m = match("^\\{\"t\":(\\d+),\"c\":\\[(.*)\\]\\}$", raw),
              let data = "[\(m[2])]".data(using: .utf8),
              let arr = (try? JSONSerialization.jsonObject(with: data)) as? [Any] else { return nil }
        let text = arr.map { jStr(jDict($0)["tx"]) }.joined()
        if text.isEmpty { return nil }
        return LyricLine(t: (Double(m[1]) ?? 0) / 1000, text: text, words: nil)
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
}

// 歌词视图：逐字高亮、当前行平滑居中、手动滚动不抢（停手 2.5s 回位）、点行跳转
struct LyricsView: View {
    @Environment(\.colorScheme) var scheme
    var lines: [LyricLine]
    var currentTime: Double
    var onSeek: (Double) -> Void
    @State private var holdUntil: Date = .distantPast

    var body: some View {
        if lines.isEmpty {
            VStack(spacing: 8) {
                Image(systemName: "text.quote").font(.largeTitle).foregroundColor(TXPalette.resolve(scheme).muted)
                Text("暂无歌词").font(.headline).foregroundColor(TXPalette.resolve(scheme).text)
                Text("这首歌还没有歌词，听个纯享版").font(.subheadline).foregroundColor(TXPalette.resolve(scheme).muted)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            let idx = LyricsParser.currentIndex(lines: lines, time: currentTime)
            ScrollViewReader { proxy in
                ScrollView(showsIndicators: false) {
                    LazyVStack(alignment: .center, spacing: 18) {
                        Color.clear.frame(height: 120)
                        ForEach(Array(lines.enumerated()), id: \.offset) { i, line in
                            lineView(line, active: i == idx)
                                .id(i)
                                .onTapGesture { onSeek(line.t) }
                        }
                        Color.clear.frame(height: 160)
                    }
                    .padding(.horizontal, 24)
                }
                .simultaneousGesture(
                    DragGesture().onChanged { _ in
                        holdUntil = Date().addingTimeInterval(2.5)
                    })
                .onChange(of: idx) { newIdx in
                    guard newIdx >= 0, Date() > holdUntil else { return }
                    withAnimation(.easeInOut(duration: 0.45)) {
                        proxy.scrollTo(newIdx, anchor: .center)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func lineView(_ line: LyricLine, active: Bool) -> some View {
        if let words = line.words, active {
            // 逐字：已唱玫红、未唱次级色
            words.reduce(Text("")) { acc, w in
                acc + Text(w.text).foregroundColor(currentTime >= w.t ? .rose : TXPalette.resolve(scheme).muted)
            }
            .font(.system(size: 22, weight: .bold))
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, alignment: .center)
        } else {
            Text(line.text)
                .font(active ? .system(size: 22, weight: .bold) : .system(size: 18))
                .foregroundColor(active ? TXPalette.resolve(scheme).text : TXPalette.resolve(scheme).muted)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, alignment: .center)
        }
    }
}
