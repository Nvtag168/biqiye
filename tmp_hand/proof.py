import uharfbuzz as hb
import freetype as ft
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

FONT = r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf"
CN = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 30)
CNB = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 34)

PAIRS = [("g_ini", "u182D.ini", "γ 词首"), ("g_med", "u182D.med", "γ 词中"),
         ("g_fin", "u182D.fin", "γ 词尾"), ("g_mvs", "u182D.medV3", "γ 分写"),
         ("a_iso", "u1820", "ᠠ 单独"), ("a_ini", "u1820.ini", "ᠠ 词首"),
         ("a_med", "u1820.med", "ᠠ 词中"), ("a_fin", "u1820.fin", "ᠠ 词尾")]

order = TTFont(FONT).getGlyphOrder()
ftf = ft.Face(FONT)
ftf.set_pixel_sizes(0, 260)


def glyph_img(name):
    ftf.load_glyph(order.index(name), ft.FT_LOAD_RENDER)
    g = ftf.glyph
    bm = g.bitmap
    im = Image.new("L", (700, 700), 255)
    if bm.width and bm.rows:
        bmp = Image.frombytes("L", (bm.width, bm.rows), bytes(bm.buffer))
        im.paste(0, (300 + g.bitmap_left, 520 - g.bitmap_top), bmp)
    im = im.point(lambda v: 0 if v < 128 else 255)
    b = im.getbbox() or (0, 0, 10, 10)
    im = im.crop(b)
    return im.rotate(-90, expand=True)


CW, CH = 300, 560
sheet = Image.new("RGB", (CW * 8, CH * 2 + 90), (250, 246, 238))
d = ImageDraw.Draw(sheet)
for i, (mask, gname, label) in enumerate(PAIRS):
    m = Image.open(f"tmp_hand/out/{mask}.png").convert("L")
    m = m.point(lambda v: 255 - v if v > 40 else 255)
    m = Image.eval(Image.open(f"tmp_hand/out/{mask}.png").convert("L"), lambda v: 0 if v > 60 else 255)
    b = m.getbbox() or (0, 0, 10, 10)
    m = m.crop(b)
    h = 400
    m = m.resize((int(m.width * h / m.height), h), Image.LANCZOS)
    sheet.paste(m, (i * CW + (CW - m.width) // 2, 60))
    d.text((i * CW + 10, 18), label, font=CNB, fill=(60, 50, 40))

    g = glyph_img(gname)
    hh = 400
    g = g.resize((int(g.width * hh / g.height), hh), Image.LANCZOS)
    sheet.paste(g, (i * CW + (CW - g.width) // 2, CH + 70))
d.text((10, CH + 30), "生成的字形", font=CN, fill=(150, 60, 40))
d.text((10, 20), "你画的", font=CN, fill=(150, 60, 40))
sheet.save(r"docs\biqiye-手写字形-第一批.png")
print(sheet.size)