# -*- coding: utf-8 -*-
r"""从 Noto Sans Mongolian (OFL) 派生 Biqiye 自己的字体：给 γ 的收尾形补上两个点。

用法：python tools\make_biqiye_font.py <间距档位 0/1/2> <输出路径>
原则：
  - 只抄本字体内部的点（u182D.medV2 / u182D.med），不碰任何外部字体文件
  - 改完必须改名，保留 Copyright 与 OFL 文本（见 docs/fonts/OFL.txt）
"""
import sys, array
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import GlyphCoordinates
from fontTools.ttLib.tables.ttProgram import Program

SRC = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
DOT_SRC = "u182D.med"           # 同字体里现成的“标准位”点
TARGETS = ["u182D.finV1"]
DECOMPOSE = ["u182D.fin"]        # 现在是 u182C.fin 的复合引用，先分解再补点

SPACINGS = [(41.5, -41.5), (19.0, -19.0), (-3.5, 3.5)]   # 紧 / 中 / 松
DY = -54            # 点相对笔画的纵向位移，可用第三个命令行参数覆盖
DOT_DY = -170         # 拱形下面两点的高低
DOT_SCALE = 1.25      # 点相对原型的放大倍数
ADV_MVS = 600        # 拱形后面留空隙：字宽


def contours(g):
    start = 0
    out = []
    for e in g.endPtsOfContours:
        out.append(([tuple(map(int, p)) for p in g.coordinates[start:e+1]],
                    [int(f) for f in g.flags[start:e+1]]))
        start = e + 1
    return out


def write_contours(g, conts):
    coords, flags, ends = [], [], []
    for pts, fl in conts:
        coords.extend(pts); flags.extend(fl); ends.append(len(coords) - 1)
    g.numberOfContours = len(ends)
    g.coordinates = GlyphCoordinates(coords)
    g.flags = array.array("B", flags)
    g.endPtsOfContours = ends
    g.program = Program()


def main(idx, out, dy=None):
    global DY
    if dy is not None:
        DY = dy
    f = TTFont(SRC); glyf = f["glyf"]
    dot = contours(glyf[DOT_SRC])
    dots = [c for c in dot[1:] if len(c[0]) == 7]          # 只有两个 7 点的小方块是“点”
    assert len(dots) >= 2, "没找到两个点轮廓"
    dots = dots[:2]
    dx1, dx2 = SPACINGS[idx]

    # 1) 复合字形先分解成独立轮廓
    for name in DECOMPOSE:
        g = glyf[name]
        if g.numberOfContours == -1:
            base = glyf[g.components[0].glyphName]
            write_contours(g, contours(base))
            g.recalcBounds(glyf)

    # 2) 给目标字形追加两点
    for name in TARGETS + DECOMPOSE:
        g = glyf[name]
        conts = contours(g)
        for (pts, fl), dx in zip(dots, (dx1, dx2)):
            conts.append(([(x + round(dx), y + DY) for x, y in pts], fl))
        write_contours(g, conts)
        g.recalcBounds(glyf)

    # 2.5) 后接 MVS（U+180E）时，Noto 让 γ 走 medV3 —— 那是一个「小拱形」，但一个点都没有。
    #      打“小 ᠪᠠᠭ᠎ᠠ”正好落在这里。做法：拱形保留，从 γ 的中段形里借两个点，按拱的宽度
    #      摆在 34% / 66% 处、拱底下；字宽再放宽到 ADV_MVS，让后面那个 ᠠ 与之拉开空隙。
    def take(src, dst, extra=0):
        base = glyf[src]
        assert base.numberOfContours > 0, f"{src} 是复合字形，先分解"
        write_contours(glyf[dst], contours(base))
        glyf[dst].recalcBounds(glyf)
        f["hmtx"][dst] = (f["hmtx"].metrics[src][0] + extra, f["hmtx"].metrics[dst][1])

    arch = glyf["u182D.medV3"]
    ac = contours(arch)
    axs = [p[0] for p in ac[0][0]]
    ays = [p[1] for p in ac[0][0]]
    ax0, ax1, ay0 = min(axs), max(axs), min(ays)
    aw = ax1 - ax0
    for (pts, fl), frac in zip(dots, (0.20, 0.80)):
        dsx = [p[0] for p in pts]
        dsy = [p[1] for p in pts]
        cx = (min(dsx) + max(dsx)) / 2.0
        cy = (min(dsy) + max(dsy)) / 2.0
        tx = ax0 + aw * frac
        ac.append(([(round(tx + (x - cx) * DOT_SCALE),
                     round(ay0 + DOT_DY + (y - cy) * DOT_SCALE)) for x, y in pts], fl))
    write_contours(arch, ac)
    arch.recalcBounds(glyf)
    f["hmtx"]["u182D.medV3"] = (ADV_MVS, f["hmtx"].metrics["u182D.medV3"][1])

    # 拱形后面那个 ᠠ 原本走 finV1（一个“2”），换成 ᠠ 的孤立形（前面带一个勾），
    # 和纸面、和手机系统字体对得上。
    take("u1820.V1", "u1820.finV1")

    # 3) 改名，保留版权与许可（OFL 要求）
    nm = f["name"]
    for rec in nm.names:
        if rec.nameID == 1:   rec.string = "Biqiye Sans"
        elif rec.nameID == 4: rec.string = "Biqiye Sans Regular"
        elif rec.nameID == 6: rec.string = "BiqiyeSans-Regular"
        elif rec.nameID == 16: rec.string = "Biqiye Sans"
        elif rec.nameID == 0:
            rec.string = ("Copyright 2018 Google Inc. Modified for Biqiye (add dots to gamma final forms), 2026. "
                          "Licensed under the SIL Open Font License 1.1.")
    f.save(out)
    print("saved", out, "spacing", (dx1, dx2))


if __name__ == "__main__":
    main(int(sys.argv[1]), sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else None)


