"""把字体里的某个字形轮廓按字体坐标直接画出来，判断朝向。"""
import sys
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import RecordingPen
from PIL import Image, ImageDraw

SRC = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
font = TTFont(SRC)
gs = font.getGlyphSet()
hmtx = font["hmtx"]

names = sys.argv[1:] or ["u182D.med", "u182D.medV3", "u1820.fin"]

for name in names:
    if name not in gs:
        print(name, "missing")
        continue
    pen = RecordingPen()
    gs[name].draw(pen)
    pts = []
    for op, args in pen.value:
        for p in args:
            pts.append(p)
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    print(name, "adv", hmtx[name][0], "bbox", (min(xs), min(ys), max(xs), max(ys)), "npts", len(pts))