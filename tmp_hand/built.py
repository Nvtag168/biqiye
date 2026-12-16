from fontTools.ttLib import TTFont
from fontTools.pens.basePen import BasePen
from PIL import Image, ImageDraw

F = r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf"
font = TTFont(F)
gs = font.getGlyphSet()


class Rec(BasePen):
    def __init__(self, gs_):
        super().__init__(gs_)
        self.cs, self.cur = [], []

    def _moveTo(self, p):
        if self.cur:
            self.cs.append(self.cur)
        self.cur = [p]

    def _lineTo(self, p):
        self.cur.append(p)

    def _curveToOne(self, p1, p2, p3):
        self.cur.append(p3)

    def _closePath(self):
        if self.cur:
            self.cs.append(self.cur)
            self.cur = []

    def done(self):
        if self.cur:
            self.cs.append(self.cur)
            self.cur = []
        return self.cs


names = ["u182D.medV3", "u182D.med", "u1820.fin"]
S = 400 / 1000.0
W, H = 700, 700
sheet = Image.new("RGB", (W * len(names), H), "white")
d = ImageDraw.Draw(sheet)
for i, n in enumerate(names):
    pen = Rec(gs)
    gs[n].draw(pen)
    cs = pen.done()
    ox = i * W + 40
    oy = H - 120
    for c in cs:
        poly = [(ox + x * S, oy - y * S) for x, y in c]
        d.polygon(poly, fill="black")
    d.line([(i * W, oy), (i * W + W, oy)], fill=(200, 200, 255))
    d.text((i * W + 10, 10), n, fill=(0, 0, 0))
sheet.save(r"tmp_hand\built.png")
print("ok")