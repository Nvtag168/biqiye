"""直接把字形轮廓画成图，看它在字体坐标系里是什么朝向。"""
import sys
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import RecordingPen
from fontTools.pens.basePen import BasePen
from PIL import Image, ImageDraw

SRC = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
font = TTFont(SRC)
gs = font.getGlyphSet()
hmtx = font["hmtx"]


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


def contours_of(name):
    pen = Rec(gs)
    gs[name].draw(pen)
    return pen.done()


names = sys.argv[1:]
S = 0.6
CW, CH = 420, 620
sheet = Image.new("RGB", (CW * len(names), CH + 40), "white")
d = ImageDraw.Draw(sheet)

for i, name in enumerate(names):
    cs = contours_of(name)
    allp = [p for c in cs for p in c]
    if not allp:
        continue
    minx = min(p[0] for p in allp); maxx = max(p[0] for p in allp)
    miny = min(p[1] for p in allp); maxy = max(p[1] for p in allp)
    ox = i * CW + 40 - minx * S
    oy = 40 + maxy * S          # y 上为正 -> 屏幕 y 下为正
    for c in cs:
        poly = [(ox + x * S, oy - y * S) for x, y in c]
        if len(poly) > 2:
            d.polygon(poly, outline="black")
    # 基线 & 字宽
    d.line([(i * CW + ox, 80), (i * CW + ox, CH)], fill=(230, 120, 120))
    d.line([(i * CW + ox + hmtx[name][0] * S, 40), (i * CW + ox + hmtx[name][0] * S, CH)], fill=(120, 160, 230))
    d.text((i * CW + 12, 6), name, fill=(60, 60, 60))

sheet.save(r"tmp_hand\orient.png")
print("ok")
