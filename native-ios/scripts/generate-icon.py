#!/usr/bin/env python3
"""生成听雪 App 图标 1024x1024 PNG：墨底 + 六臂雪花 + 中心玫红播放三角。

与 Android adaptive 前景（ic_launcher_foreground.xml）同一套几何：
单位 R（臂尖含线帽约 1.015R），主臂长 0.94R/线宽 0.15R，
双层枝杈（根 0.50R 长 0.34R、根 0.74R 长 0.25R，夹角 46°，线宽 0.10R），
中心墨盘半径 0.405R + 玫红环，播放三角高 0.44R 宽 0.40R。
纯标准库（zlib/struct 写 PNG），CI mac runner 无 PIL 也能跑。
用法: generate-icon.py <输出路径>"""
import math
import struct
import sys
import zlib

S = 1024
BG = (15, 16, 19)        # #0f1013 空间版深色底
SNOW = (242, 243, 245)   # #f2f3f5
BRANCH = (197, 198, 200)  # 雪花白 80% 叠墨底的等效色
ROSE = (244, 63, 94)     # #f43f5e
DISC = (21, 23, 28)      # #15171c

cx = cy = S / 2.0
R = 0.40 * S  # 雪花半径（臂尖含线帽约 0.406S，留足呼吸边距）

# 背景：墨底 + 中心极 subtle 玫红径向微光晕（按距离查表）
glow_lut = []
for d in range(int(S * 0.75) + 2):
    t = max(0.0, 1.0 - d / (0.62 * S))
    a = 0.17 * t * t
    glow_lut.append(bytes(int(BG[c] + (ROSE[c] - BG[c]) * a) for c in range(3)))
pixels = bytearray(S * S * 3)
for y in range(S):
    dy = y - cy
    row = y * S * 3
    for x in range(S):
        d = int(math.hypot(x - cx, dy))
        i = row + x * 3
        pixels[i:i + 3] = glow_lut[d] if d < len(glow_lut) else bytes(BG)


def blend(x, y, color, alpha):
    if alpha <= 0 or x < 0 or y < 0 or x >= S or y >= S:
        return
    i = (y * S + x) * 3
    a = min(1.0, alpha)
    for c in range(3):
        pixels[i + c] = int(pixels[i + c] * (1 - a) + color[c] * a)


def draw_segment(x1, y1, x2, y2, width, color):
    """带圆线帽的线段（距离场 + 1px 抗锯齿）。"""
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
            alpha = half + 0.5 - math.hypot(x - px, y - py)
            if alpha > 0:
                blend(x, y, color, alpha)


def draw_disc_and_ring(radius, ring_width):
    """中心墨盘 + 玫红环（环以半径为中心线）。"""
    outer = radius + ring_width / 2.0
    lo = int(cx - outer) - 2
    hi = int(cx + outer) + 2
    for y in range(lo, hi + 1):
        for x in range(lo, hi + 1):
            d = math.hypot(x - cx, y - cy)
            if d <= radius - ring_width / 2.0:
                blend(x, y, DISC, radius - ring_width / 2.0 + 0.5 - d)
            elif d <= outer:
                blend(x, y, ROSE, outer + 0.5 - d)


def draw_triangle(points, color, corner_width):
    """填充三角 + 同色描边做圆角。"""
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
            m = min(a, b, 1 - a - b)
            if m >= 0:
                blend(x, y, color, 1.0)
    for i in range(3):
        px, py = points[i]
        qx, qy = points[(i + 1) % 3]
        draw_segment(px, py, qx, qy, corner_width, color)


# 雪花：先枝杈后主臂（主臂盖住枝杈根部）
for k in range(6):
    ang = math.radians(-90 + k * 60)
    ux, uy = math.cos(ang), math.sin(ang)
    for root_r, length in ((0.50, 0.34), (0.74, 0.25)):
        rx, ry = cx + root_r * R * ux, cy + root_r * R * uy
        for sign in (-1, 1):
            bang = ang + sign * math.radians(46)
            draw_segment(rx, ry,
                         rx + length * R * math.cos(bang),
                         ry + length * R * math.sin(bang),
                         0.10 * R, BRANCH)
for k in range(6):
    ang = math.radians(-90 + k * 60)
    draw_segment(cx, cy,
                 cx + 0.94 * R * math.cos(ang),
                 cy + 0.94 * R * math.sin(ang),
                 0.15 * R, SNOW)

# 中心墨盘 + 玫红环 + 播放三角（光学居中，略左置）
draw_disc_and_ring(0.405 * R, 0.052 * R)
tx = cx - 0.155 * R
draw_triangle([(tx, cy - 0.22 * R), (tx, cy + 0.22 * R), (tx + 0.40 * R, cy)],
              ROSE, 0.07 * R)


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
