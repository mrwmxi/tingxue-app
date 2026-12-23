#!/usr/bin/env python3
"""现场下载寒蝉圆黑体官方字体并子集化（CI 构建时执行，与 generate-icon.py 同例）。

字体：ChillRoundGothic（寒蝉圆黑体，SIL OFL 1.1，免费商用）
源：https://github.com/Warren2060/ChillRoundGothic （ttf/ 目录，四档字重
Regular 400 / Medium 500 / Bold 700 / Heavy 900，与空间版 fonts.ts 同一字体）。
授权文本随包分发：Tingxue/Fonts/OFL.txt。

为什么现场下载：子集 ttf 是二进制，仓库快照推送不支持二进制入库
（AppIcon PNG 同理靠 CI 现场生成）；全量字体每档约 9MB、四档 36MB
不能整包塞进 IPA，必须子集化。子集字符集 = GB2312 全部字符
（6763 汉字 + 符号）+ ASCII/拉丁扩展/常用标点/假名/全角 +
Swift 源码里出现过的全部非 ASCII 字符（保证 UI 文案字形齐全）；
歌名等生僻字由 iOS 系统字体回退，与空间版口径一致。

用法: fetch-fonts.py <输出目录 Tingxue/Fonts> <Swift 源码目录 Tingxue>
依赖: fontTools（构建脚本负责 pip install --target 到临时目录）。
任何一步失败都非零退出，让云构建显形失败，绝不静默产出系统字体包。
"""
import os
import sys
import time
import urllib.request

BASE_URL = os.environ.get(
    "CHILL_FONT_BASE_URL",
    "https://raw.githubusercontent.com/Warren2060/ChillRoundGothic/"
    "53505f0818983d2fcdda00dc66e051ad13e81ffb/ttf",
).rstrip("/")
WEIGHTS = ["Regular", "Medium", "Bold", "Heavy"]


def charset(source_dir):
    chars = set()
    # GB2312 全部可编码字符（汉字 + 符号/假名/希腊字母等）
    for b1 in range(0xA1, 0xFF):
        for b2 in range(0xA1, 0xFF):
            try:
                chars.add(bytes([b1, b2]).decode("gb2312"))
            except UnicodeDecodeError:
                pass
    # ASCII 可打印 + 拉丁补充/扩展（拼音、英文歌名）+ 常用标点符号
    ranges = [
        (0x0020, 0x007E),  # ASCII
        (0x00A0, 0x017F),  # Latin-1 补充 + Latin Extended-A
        (0x2000, 0x206F),  # 常用标点（引号/省略号/破折号等）
        (0x2100, 0x214F),  # 字母式符号（℃ № 等）
        (0x2190, 0x21FF),  # 箭头
        (0x3000, 0x30FF),  # CJK 符号标点 + 平假名/片假名
        (0xFF00, 0xFFEF),  # 全角/半角形式
    ]
    for lo, hi in ranges:
        for cp in range(lo, hi + 1):
            chars.add(chr(cp))
    for cp in (0x2605, 0x2606, 0x2665, 0x266A, 0x266B, 0x2713, 0x2717,
               0x00D7, 0x00F7, 0x2212, 0x221E, 0x2260, 0x2264, 0x2265):
        chars.add(chr(cp))
    # Swift 源码里出现过的非 ASCII 字符全收（UI 文案/符号不缺字）
    if source_dir and os.path.isdir(source_dir):
        for name in os.listdir(source_dir):
            if name.endswith(".swift"):
                with open(os.path.join(source_dir, name),
                          encoding="utf-8", errors="ignore") as f:
                    for ch in f.read():
                        if ord(ch) > 0x7E:
                            chars.add(ch)
    return chars


def download(url):
    last = None
    for attempt in range(3):
        try:
            req = urllib.request.Request(
                url, headers={"User-Agent": "tingxue-ios-build"})
            with urllib.request.urlopen(req, timeout=120) as resp:
                data = resp.read()
            if len(data) < 1_000_000:
                raise IOError("downloaded font too small: %d bytes" % len(data))
            if data[:4] not in (b"\x00\x01\x00\x00", b"true", b"OTTO"):
                raise IOError("downloaded file is not a sfnt font: %r" % data[:4])
            return data
        except Exception as e:  # noqa: BLE001 - 重试后统一显形
            last = e
            print("download attempt %d failed: %s" % (attempt + 1, e),
                  file=sys.stderr)
            time.sleep(3 * (attempt + 1))
    raise SystemExit("font download failed after 3 attempts: %s (%s)"
                     % (url, last))


def subset_font(data, chars, out_path, expect_ps_name):
    from fontTools import subset
    from fontTools.ttLib import TTFont
    import io

    font = TTFont(io.BytesIO(data))
    opts = subset.Options()
    opts.flavor = None                 # 输出 ttf，不做 woff2
    opts.layout_features = ["kern", "liga", "tnum"]
    opts.name_IDs = ["*"]              # 保留名称表（PostScript 名要与代码一致）
    opts.name_legacy = True
    opts.notdef_outline = True
    opts.recommended_glyphs = True
    opts.hinting = False               # 去 hinting 减小体积，iOS 渲染不需要
    subsetter = subset.Subsetter(options=opts)
    subsetter.populate(unicodes=sorted(ord(c) for c in chars))
    subsetter.subset(font)
    font.save(out_path)

    # 回读校验：PostScript 名必须与 Swift TXFont 引用一致，否则 App 会
    # 静默回退系统字体——宁可构建失败显形，也不要产出假字体包。
    check = TTFont(out_path)
    ps_name = check["name"].getDebugName(6) or ""
    glyphs = check["maxp"].numGlyphs
    cmap = check.getBestCmap() or {}
    check.close()
    if ps_name != expect_ps_name:
        raise SystemExit(
            "PostScript name mismatch: got %r, expect %r (%s)"
            % (ps_name, expect_ps_name, out_path))
    if glyphs < 1000 or len(cmap) < 1000:
        raise SystemExit("subset too small: glyphs=%d cmap=%d (%s)"
                         % (glyphs, len(cmap), out_path))
    return glyphs, len(cmap)


def main():
    if len(sys.argv) < 2:
        raise SystemExit("usage: fetch-fonts.py <out-dir> [swift-source-dir]")
    out_dir = sys.argv[1]
    source_dir = sys.argv[2] if len(sys.argv) > 2 else ""
    os.makedirs(out_dir, exist_ok=True)
    chars = charset(source_dir)
    print("subset charset: %d chars" % len(chars))
    for weight in WEIGHTS:
        filename = "ChillRoundGothic_%s.ttf" % weight
        url = "%s/%s" % (BASE_URL, filename)
        print("== %s ==" % filename)
        data = download(url)
        print("downloaded %d bytes from %s" % (len(data), url))
        out_path = os.path.join(out_dir, filename)
        glyphs, cmap = subset_font(data, chars, out_path,
                                   "ChillRoundGothic_%s" % weight)
        print("subset -> %s (%d bytes, glyphs=%d, cmap=%d)"
              % (out_path, os.path.getsize(out_path), glyphs, cmap))
    print("fonts ready in %s" % out_dir)


if __name__ == "__main__":
    main()
