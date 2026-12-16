"""找 Noto 蒙古文字形的“字干线”（所有字母共同附着的那条线）的 Y 值。"""
import numpy as np
from fontTools.ttLib import TTFont
from fontTools.pens.basePen import BasePen
from PIL import Image, ImageDraw

SRC = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
font = TTFont(SRC)
gs = font.getGlyphSet()

GLYPHS = ["u1820.med", "u182D.med", "u182A.med", "u1828.med", "u1830.med",
          "u182F.med", "u1837.med", "u182E.med", "u1835.med", "u1834.med",
          "u1823.med", "u1824.med", "u1820.ini", "u182D.ini", "u182A.ini"]


class Rec(BasePen):
    def __init__(self, gs_):
        super().__init__(gs_)
        self.contours = []
        self.cur = []

    def _moveTo(self, p):
        if self.cur:
            self.contours.append(self.cur)
        self.cur = [p]

    def _lineTo(self, p):
        self.cur.append(p)

    def _curveToOne(self, p1, p2, p3):
        self.cur.append(p3)

    def _closePath(self):
        if self.cur:
            self.contours.append(self.cur)
            self.cur = []

    def done(self):
        if self.cur:
            self.contours.append(self.cur)
            self.cur = []
        return self.contours


W, H = 1200, 1000          # font X 0..1200 -> 竖, font Y -200..800 -> 横
img = Image.new("L", (W, H), 0)
d = ImageDraw.Draw(img)
for n in GLYPHS:
    pen = Rec(gs)
    gs[n].draw(pen)
    for c in pen.done():
        poly = [(p[1] + 200, p[0]) for p in c]     # (Y+200) 作为 x, X 作为 y
        if len(poly) > 2:
            d.polygon(poly, fill=255)
arr = np.array(img)
col = arr.sum(axis=0) / 255.0
top = np.argsort(col)[-8:][::-1]
print("Y bins with most ink (x = Y+200):", [(int(t - 200), int(col[t])) for t in top])
print("total pixels", arr.sum() / 255)

# 只统计“长横条”所在的 y：看每个 y 处连续墨迹的长度
img2 = Image.new("L", (W, H), 0)
d2 = ImageDraw.Draw(img2)
for n in GLYPHS:
    pen = Rec(gs)
    gs[n].draw(pen)
    for c in pen.done():
        poly = [(p[1] + 200, p[0]) for p in c]
        if len(poly) > 2:
            d2.polygon(poly, fill=255)
arr2 = np.array(img2)
best = 0
besty = 0
for x in range(W):
    colm = arr2[:, x] > 0
    # 最长连续段
    run = 0; mx = 0
    for v in colm:
        run = run + 1 if v else 0
        mx = max(mx, run)
    if mx > best:
        best = mx; besty = x
print("longest vertical run at Y =", besty - 200, "len", best)