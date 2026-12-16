import sys
import uharfbuzz as hb
import freetype as ft
from PIL import Image, ImageDraw, ImageFont

FONTS = [
    (r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf", "Noto 原样"),
    (r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf", "手写重画"),
]
WORDS = [
    ("baga 无MVS", "\u182A\u1820\u182D\u1820"),
    ("baga 有MVS", "\u182A\u1820\u182D\u180E\u1820"),
    ("gar 手", "\u182D\u1820\u1837"),
    ("mongol", "\u182E\u1823\u1829\u182D\u1823\u182F"),
    ("aba", "\u1820\u182A\u1820"),
    ("sara", "\u1830\u1820\u1837\u1820"),
]
PX = 220
CN = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 26)


def render(path, s):
    data = open(path, "rb").read()
    face = hb.Face(data)
    font = hb.Font(face)
    font.scale = (1000, 1000)
    ftf = ft.Face(path)
    ftf.set_pixel_sizes(0, PX)
    buf = hb.Buffer()
    buf.add_str(s)
    buf.guess_segment_properties()
    hb.shape(font, buf, {})
    im = Image.new("RGB", (760, 300), (246, 241, 231))
    pen = 40
    base = 200
    for gi, pos in zip(buf.glyph_infos, buf.glyph_positions):
        ftf.load_glyph(gi.codepoint, ft.FT_LOAD_RENDER)
        g = ftf.glyph
        bm = g.bitmap
        if bm.width and bm.rows:
            bmp = Image.frombytes("L", (bm.width, bm.rows), bytes(bm.buffer))
            im.paste(0, (int(pen + g.bitmap_left), int(base - g.bitmap_top)), bmp)
        pen += pos.x_advance * PX / 1000.0
    return im


rows = []
for label, s in WORDS:
    pair = Image.new("RGB", (1560, 320), (246, 241, 231))
    d = ImageDraw.Draw(pair)
    for i, (path, tag) in enumerate(FONTS):
        im = render(path, s)
        pair.paste(im, (i * 780, 10))
        d.text((i * 780 + 40, 4), tag, font=CN, fill=(150, 60, 40))
    d.text((1200, 4), label, font=CN, fill=(80, 80, 80))
    rows.append(pair)

W = 1560
H = sum(r.height for r in rows)
out = Image.new("RGB", (W, H), (246, 241, 231))
y = 0
for r in rows:
    out.paste(r, (0, y))
    y += r.height
out.save(r"tmp_hand\cmp.png")
# 转 90° 给人竖着看
out.rotate(90, expand=True).save(r"tmp_hand\cmp_rot.png")
print("ok", out.size)
