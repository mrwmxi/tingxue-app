#!/usr/bin/env python3
"""生成听雪 App 图标 1024x1024 PNG（慕容选定音乐方案三，1.0.12）：
白底 + 浅粉色块/雪花点缀 + 墨色音符 + 玫红播放圆盘（白三角顶点圆点）。
与 Android adaptive 前景同一套几何。纯标准库，CI 无 PIL 也能跑。
用法: generate-icon.py <输出路径>"""
import math, struct, sys, zlib
S = 1024
INK=(24,27,36); ROSE=(244,63,94); PALE=(253,231,238); SNOWP=(249,168,190); WHITE=(255,255,255)
px = bytearray([255]) * (S*S*3)
def blend(x,y,color,a):
    if a<=0 or x<0 or y<0 or x>=S or y>=S: return
    i=(y*S+x)*3; a=min(1.0,a)
    for c in range(3): px[i+c]=int(px[i+c]*(1-a)+color[c]*a)
def U(v): return v/100*S
def disc(cx,cy,r,color):
    lox,hix=int(U(cx-r))-2,int(U(cx+r))+2; loy,hiy=int(U(cy-r))-2,int(U(cy+r))+2
    for y in range(max(0,loy),min(S,hiy)):
        for x in range(max(0,lox),min(S,hix)):
            d=math.hypot(x-U(cx),y-U(cy))
            blend(x,y,color,U(r)+0.5-d)
def ellipse(cx,cy,rx,ry,rot,color):
    R=max(rx,ry); lox,hix=int(U(cx-R))-2,int(U(cx+R))+2; loy,hiy=int(U(cy-R))-2,int(U(cy+R))+2
    ca,sa=math.cos(rot),math.sin(rot)
    for y in range(max(0,loy),min(S,hiy)):
        for x in range(max(0,lox),min(S,hix)):
            dx,dy=(x-U(cx))/S*100,(y-U(cy))/S*100
            u,v=dx*ca+dy*sa,-dx*sa+dy*ca
            if (u/rx)**2+(v/ry)**2<=1: blend(x,y,color,1)
def seg(x1,y1,x2,y2,w,color):
    half=U(w)/2; pad=half+2
    lox,hix=int(min(U(x1),U(x2))-pad),int(max(U(x1),U(x2))+pad)
    loy,hiy=int(min(U(y1),U(y2))-pad),int(max(U(y1),U(y2))+pad)
    dx,dy=U(x2-x1),U(y2-y1); l2=dx*dx+dy*dy or 1
    for y in range(max(0,loy),min(S,hiy)):
        for x in range(max(0,lox),min(S,hix)):
            t=max(0,min(1,((x-U(x1))*dx+(y-U(y1))*dy)/l2))
            d=math.hypot(x-(U(x1)+t*dx),y-(U(y1)+t*dy))
            blend(x,y,color,half+0.5-d)
def tri(pts,color):
    lox=int(U(min(p[0] for p in pts)))-2; hix=int(U(max(p[0] for p in pts)))+2
    loy=int(U(min(p[1] for p in pts)))-2; hiy=int(U(max(p[1] for p in pts)))+2
    (ax,ay),(bx,by),(cx,cy)=[(U(x),U(y)) for x,y in pts]
    den=(by-cy)*(ax-cx)+(cx-bx)*(ay-cy)
    for y in range(max(0,loy),min(S,hiy)):
        for x in range(max(0,lox),min(S,hix)):
            a=((by-cy)*(x-cx)+(cx-bx)*(y-cy))/den
            b=((cy-ay)*(x-cx)+(ax-cx)*(y-cy))/den
            if a>=0 and b>=0 and a+b<=1: blend(x,y,color,1)
# pale blobs
disc(6,4,32,PALE); disc(90,94,32,PALE)
def asterisk(cx,cy,r,w):
    for k in range(6):
        a=math.radians(k*60+90)
        seg(cx,cy,cx+r*math.cos(a),cy-r*math.sin(a),w,SNOWP)
asterisk(18,24,9,2.6); asterisk(84,22,7,2.4); asterisk(17,76,7.5,2.5); asterisk(84,76,10,2.8)
# note head + stem + flag
ellipse(47,78,17,12,math.radians(-18),INK)
seg(62,78,62,24,8,INK)
prev=None
for i in range(41):
    t=i/40
    x=(1-t)**3*62+3*(1-t)**2*t*84+3*(1-t)*t*t*92+t**3*88
    y=(1-t)**3*24+3*(1-t)**2*t*22+3*(1-t)*t*t*34+t**3*52
    if prev: seg(prev[0],prev[1],x,y,9,INK)
    prev=(x,y)
# rose disc + play
disc(37,55,21,ROSE)
pts=[(32,45),(32,65),(49,55)]; tri(pts,WHITE)
for x,y in pts: disc(x,y,3.4,WHITE)
raw=b"".join(b"\x00"+bytes(px[y*S*3:(y+1)*S*3]) for y in range(S))
def chunk(t,data):
    c=t+data; return struct.pack(">I",len(data))+c+struct.pack(">I",zlib.crc32(c)&0xffffffff)
png=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",S,S,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(raw,6))+chunk(b"IEND",b"")
open(sys.argv[1],"wb").write(png)
print("icon written",sys.argv[1],len(png))
