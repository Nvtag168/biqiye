import uharfbuzz as hb
import freetype as ft
from PIL import Image, ImageDraw, ImageFont

NEW = r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf"
OLD = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
CN = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 34)
CNB = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 40)
PX = 420


def render(path, s):
    data = open(path, "rb").read()
    font = hb.Font(hb.Face(data))
    ftf = ft.Face(path)
    ftf.set_pixel_sizes(0, PX)
    buf = hb.Buffer()
    buf.add_str(s)
    buf.guess_segment_properties()
    hb.shape(font, buf, {})
    W = int(sum(p.x_advance for p in buf.glyph_positions) * PX / 1000.0) + 200
    im = Image.new("RGB", (max(W, 300), 500), (255, 255, 255))
    pen = 100
    base = 330
    for gi, pos in zip(buf.glyph_infos, buf.glyph_positions):
        ftf.load_glyph(gi.codepoint, ft.FT_LOAD_RENDER)
        g = ftf.glyph
        bm = g.bitmap
        if bm.width and bm.rows:
            bmp = Image.frombytes("L", (bm.width, bm.rows), bytes(bm.buffer))
            im.paste(0, (int(pen + g.bitmap_left), int(base - g.bitmap_top)), bmp)
        pen += pos.x_advance * PX / 1000.0
    return im.crop(im.getbbox() or (0, 0, 10, 10))


hand = Image.open(r"tmp_hand\out\w_baga.png").convert("L")
inv = Image.eval(hand, lambda v: 255 - v)
bbox = inv.getbbox()
handimg = inv.crop(bbox)
handimg = handimg.resize((int(handimg.width * 2.2), int(handimg.height * 2.2)), Image.LANCZOS)
handimg = Image.eval(handimg, lambda v: 0 if v > 128 else 255)

new = render(NEW, "\u182A\u1820\u182D\u180E\u1820").rotate(-90, expand=True)
old = render(OLD, "\u182A\u1820\u182D\u180E\u1820").rotate(-90, expand=True)

cells = [(handimg, "你画的 小"), (old, "Noto 原样"), (new, "手写重画")]
pad = 60
H = max(c[0].height for c in cells) + 140
W = sum(c[0].width for c in cells) + pad * (len(cells) + 1)
out = Image.new("RGB", (W, H), (250, 246, 238))
d = ImageDraw.Draw(out)
x = pad
for im, lab in cells:
    out.paste(im, (x, 100 + (H - 140 - im.height) // 2))
    d.text((x, 30), lab, font=CNB, fill=(70, 60, 50))
    x += im.width + pad
out.save(r"docs\biqiye-手写版小字.png")
print(out.size)
