import uharfbuzz as hb
import freetype as ft
from PIL import Image, ImageDraw, ImageFont

NEW = r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf"
OLD = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
CN = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 30)

GLYPHS = [(0x182D, "g"), (0x1820, "a")]


def draw_glyph(im, d, path, name, ox, oy, px):
    data = open(path, "rb").read()
    face = hb.Face(data)
    font = hb.Font(face)
    font.scale = (1000, 1000)
    ftf = ft.Face(path)
    ftf.set_pixel_sizes(0, px)
    # 用 glyph 名找 index
    idx = None
    for i in range(face.glyph_count):
        pass
    return im


def render_glyph_by_name(path, name, px=200):
    from fontTools.ttLib import TTFont
    f = TTFont(path)
    order = f.getGlyphOrder()
    gi = order.index(name)
    ftf = ft.Face(path)
    ftf.set_pixel_sizes(0, px)
    ftf.load_glyph(gi, ft.FT_LOAD_RENDER)
    g = ftf.glyph
    bm = g.bitmap
    im = Image.new("RGB", (px * 2, px * 2), (246, 241, 231))
    if bm.width and bm.rows:
        bmp = Image.frombytes("L", (bm.width, bm.rows), bytes(bm.buffer))
        im.paste(0, (px // 2 + g.bitmap_left, px + 40 - g.bitmap_top), bmp)
    return im


NAMES = ["u182D.ini", "u182D.med", "u182D.fin", "u182D.medV3",
         "u1820", "u1820.ini", "u1820.med", "u1820.fin"]
W, H = 420, 420
sheet = Image.new("RGB", (W * 8, H * 2 + 40), (246, 241, 231))
d = ImageDraw.Draw(sheet)
for i, n in enumerate(NAMES):
    for r, path in enumerate([OLD, NEW]):
        im = render_glyph_by_name(path, n, 200)
        sheet.paste(im, (i * W, 40 + r * H))
    d.text((i * W + 10, 6), n, font=CN, fill=(30, 30, 30))
d.text((W * 7 + 20, 60), "上=Noto", font=CN, fill=(160, 60, 40))
d.text((W * 7 + 20, H + 60), "下=手写", font=CN, fill=(160, 60, 40))
sheet.save(r"tmp_hand\glyphs.png")
print(sheet.size)