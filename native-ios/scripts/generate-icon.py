#!/usr/bin/env python3
"""生成听雪 App 图标 1024x1024 PNG：深色底 + 白雪花 + 玫红播放三角。
纯标准库（zlib/struct 写 PNG），CI mac runner 无 PIL 也能跑。
用法: generate-icon.py <输出路径>"""
import math
import struct
import sys
import zlib

S = 1024
BG = (20, 16, 23)        # #141017
SNOW = (245, 240, 244)   # #f5f0f4
ROSE = (232, 50, 90)     # #e8325a

pixels = bytearray(bytes(BG) * S * S)


def blend(x, y, color, alpha):
    if alpha <= 0 or x < 0 or y < 0 or x >= S or y >= S:
        return
    i = (y * S + x) * 3
    a = min(1.0, alpha)
    for c in range(3):
        pixels[i + c] = int(pixels[i + c] * (1 - a) + color[c] * a)


def draw_segment(x1, y1, x2, y2, width, color):
    half = width / 2.0
    pad = half + 2
    minx = max(0, int(min(x1, x2) - pad))
    maxx = min(S - 1, int(max(x1, x2) + pad))
    miny = max(0, int(min(y1, y2) - pad))
    maxy = min(S - 1, int(max(y1, y2) + pad))
    dx, dy = x2 - x1, y2 - y1
    length2 = dx * dx + dy * dy or 1.0
    for y in range(miny, maxy + 1):
        for x in range(minx, maxx + 1):
            t = max(0.0, min(1.0, ((x - x1) * dx + (y - y1) * dy) / length2))
            px, py = x1 + t * dx, y1 + t * dy
            dist = math.hypot(x - px, y - py)
            alpha = half + 0.5 - dist  # 边缘 1px 抗锯齿
            if alpha > 0:
                blend(x, y, color, alpha)


def draw_triangle(points, color):
    (x1, y1), (x2, y2), (x3, y3) = points
    minx = max(0, int(min(x1, x2, x3)) - 2)
    maxx = min(S - 1, int(max(x1, x2, x3)) + 2)
    miny = max(0, int(min(y1, y2, y3)) - 2)
    maxy = min(S - 1, int(max(y1, y2, y3)) + 2)
    denom = (y2 - y3) * (x1 - x3) + (x3 - x2) * (y1 - y3)
    for y in range(miny, maxy + 1):
        for x in range(minx, maxx + 1):
            a = ((y2 - y3) * (x - x3) + (x3 - x2) * (y - y3)) / denom
            b = ((y3 - y1) * (x - x3) + (x1 - x3) * (y - y3)) / denom
            c = 1 - a - b
            m = min(a, b, c)
            if m >= 0:
                blend(x, y, color, 1.0)
            elif m > -0.004:  # 边缘抗锯齿近似
                blend(x, y, color, 1.0 + m / 0.004)


cx = cy = S / 2.0
# 雪花：6 条主臂 + 每臂末端小分叉（与现有 icon.svg 同构图放大 2 倍坐标）
arm = 372.0
for k in range(6):
    ang = math.radians(90 + k * 60)
    ex, ey = cx + arm * math.cos(ang), cy - arm * math.sin(ang)
    draw_segment(cx, cy, ex, ey, 52, SNOW)
    # 分叉：从臂上 68% 处向外前方斜出，形成雪花枝杈（不是箭头）
    sx, sy = cx + arm * 0.68 * math.cos(ang), cy - arm * 0.68 * math.sin(ang)
    for sign in (-1, 1):
        bang = ang + sign * math.radians(48)
        bx, by = sx + 118 * math.cos(bang), sy - 118 * math.sin(bang)
        draw_segment(sx, sy, bx, by, 40, SNOW)

# 玫红播放三角（盖在雪花中心）
draw_triangle([(444, 392), (668, 512), (444, 632)], ROSE)


def chunk(tag, data):
    c = struct.pack(">I", len(data)) + tag + data
    c += struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    return c


raw = b"".join(b"\x00" + bytes(pixels[y * S * 3:(y + 1) * S * 3]) for y in range(S))
png = (b"\x89PNG\r\n\x1a\n"
       + chunk(b"IHDR", struct.pack(">IIBBBBB", S, S, 8, 2, 0, 0, 0))
       + chunk(b"IDAT", zlib.compress(raw, 9))
       + chunk(b"IEND", b""))
out = sys.argv[1] if len(sys.argv) > 1 else "AppIcon-1024.png"
with open(out, "wb") as f:
    f.write(png)
print("icon written", out, len(png), "bytes")
