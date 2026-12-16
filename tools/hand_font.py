"""把采集纸上的手写形矢量成字形，写进 BiqiyeSans（底座 Noto 2.001）。

坐标：纸面竖写 y 向下 = 字体 X（书写方向）；纸面 x 向右 = 字体 Y（字宽方向）
对齐：把每个字形自己那根“字干”落在 Noto 的字干线 Y=404 上
"""
import os
import copy
import cv2
import numpy as np
from fontTools.ttLib import TTFont
from fontTools.pens.ttGlyphPen import TTGlyphPen

SRC_FONT = r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf"
DST_FONT = r"app\src\main\assets\fonts\BiqiyeSans-Regular.ttf"
MASK_DIR = r"tmp_hand\out"

MAP = [
    ("g_ini", "u182D.ini"),
    ("g_med", "u182D.med"),
    ("g_fin", "u182D.fin"),
    ("g_mvs", "u182D.medV3"),
    ("a_iso", "u1820"),
    ("a_ini", "u1820.ini"),
    ("a_med", "u1820.med"),
    ("a_fin", "u1820.fin"),
]

SPINE = 404.0        # Noto 字干线（竖笔中心）的 Y
PICK_TOP = {"a_fin"}
DILATE = int(os.environ.get("DILATE", "0"))
EPS = float(os.environ.get("EPS", "1.2"))
ROUNDS = int(os.environ.get("ROUNDS", "1"))


def load_mask(name):
    m = cv2.imread(os.path.join(MASK_DIR, name + ".png"), 0)
    if m is None:
        raise SystemExit("missing mask " + name)
    return m


def pick_component(mask, top_only):
    n, lab, stats, _ = cv2.connectedComponentsWithStats(mask, 8)
    if n <= 1:
        return mask
    idx = [i for i in range(1, n) if stats[i, cv2.CC_STAT_AREA] >= 150]
    if not idx or not top_only:
        return mask
    idx.sort(key=lambda i: stats[i, cv2.CC_STAT_TOP])
    base = idx[0]
    bx0 = stats[base, cv2.CC_STAT_LEFT]
    by0 = stats[base, cv2.CC_STAT_TOP]
    bw = stats[base, cv2.CC_STAT_WIDTH]
    bh = stats[base, cv2.CC_STAT_HEIGHT]
    keep = [i for i in idx
            if abs(stats[i, cv2.CC_STAT_LEFT] - bx0) < bw * 2.2
            and stats[i, cv2.CC_STAT_TOP] < by0 + bh * 1.6]
    out = np.zeros_like(mask)
    for i in keep:
        out[lab == i] = 255
    return out


def chaikin(pts, rounds=1):
    pts = np.asarray(pts, dtype=np.float64)
    for _ in range(rounds):
        n = len(pts)
        if n < 3:
            break
        new = []
        for i in range(n):
            p = pts[i]
            q = pts[(i + 1) % n]
            new.append(0.75 * p + 0.25 * q)
            new.append(0.25 * p + 0.75 * q)
        pts = np.array(new)
    return pts


def stem_x(mask):
    """竖笔（字干）所在的 x：列墨量最大处。"""
    col = mask.sum(axis=0).astype(np.float64) / 255.0
    if col.max() <= 0:
        return mask.shape[1] / 2.0
    thr = col.max() * 0.75
    idx = np.where(col >= thr)[0]
    w = col[idx]
    return float((idx * w).sum() / w.sum())


def contours_font_units(mask, kx, ky, y0, x_stem):
    cs, hier = cv2.findContours(mask, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    out = []
    if hier is None:
        return out
    for i, c in enumerate(cs):
        if cv2.contourArea(c) < 30:
            continue
        approx = cv2.approxPolyDP(c, EPS, True).reshape(-1, 2)
        if len(approx) < 3:
            continue
        sm = chaikin(approx, ROUNDS)
        pts = np.stack([(sm[:, 1] - y0) * kx, (sm[:, 0] - x_stem) * ky + SPINE], axis=1)
        area = 0.0
        for a in range(len(pts)):
            b = (a + 1) % len(pts)
            area += pts[a, 0] * pts[b, 1] - pts[b, 0] * pts[a, 1]
        out.append((pts, area / 2.0, hier[0][i][3] == -1))
    return out


def build():
    font = TTFont(SRC_FONT)
    glyf = font["glyf"]
    hmtx = font["hmtx"]
    gs = font.getGlyphSet()

    hand_h = {}
    noto_x = {}
    for name, gname in MAP:
        m = pick_component(load_mask(name), name in PICK_TOP)
        ys, _ = np.where(m > 0)
        hand_h[name] = int(ys.max() - ys.min() + 1)
        g = glyf[gname]
        noto_x[gname] = g.xMax - g.xMin

    k = sum(noto_x[g] for _, g in MAP) / sum(hand_h.values())
    print("scale k = %.4f units/px" % k)
    FIT = os.environ.get("FIT", "0") == "1"
    YSHRINK = float(os.environ.get("YSHRINK", "1.0"))
    print("FIT", FIT, "YSHRINK", YSHRINK)

    # 快照原始字形，供被引用的复合形继续使用
    targets = dict((v, 1) for _, v in MAP)
    for name, gname in MAP:
        snap = "orig." + gname
        if snap in glyf or gname not in glyf:
            continue
        glyf[snap] = copy.deepcopy(glyf[gname])
        glyf[snap].expand(glyf)
        hmtx[snap] = hmtx[gname]
        if "vmtx" in font:
            font["vmtx"][snap] = font["vmtx"][gname]

    changed = 0
    for gn in list(glyf.keys()):
        if gn.startswith("orig."):
            continue
        g = glyf[gn]
        if g.numberOfContours != -1:
            continue
        g.expand(glyf)
        hit = False
        for c in g.components:
            if c.glyphName in targets:
                c.glyphName = "orig." + c.glyphName
                hit = True
        if hit:
            changed += 1
            ng = copy.deepcopy(g)
            ng.compile(glyf)
            glyf[gn] = ng
    print("froze composite refs:", changed)

    for name, gname in MAP:
        m = pick_component(load_mask(name), name in PICK_TOP)
        ys, xs = np.where(m > 0)
        hy0 = ys.min()
        h = ys.max() - hy0 + 1
        sx = stem_x(m)
        if DILATE > 0:
            m = cv2.dilate(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * DILATE + 1, 2 * DILATE + 1)))
        w = xs.max() - xs.min() + 1
        if FIT:
            kx = noto_x[gname] / float(h)
            gy0, gy1 = int(glyf[gname].yMin), int(glyf[gname].yMax)
            ky = (gy1 - gy0) * YSHRINK / float(w)
        else:
            kx = ky = k
        adv = int(round(h * kx))

        polys = contours_font_units(m, kx, ky, hy0, sx)
        if not polys:
            print("!! no contours", name)
            continue
        pen = TTGlyphPen(gs)
        for pts, area, outer in polys:
            pts = np.asarray(pts)
            if (area < 0) != outer:
                pts = pts[::-1]
            pen.moveTo((float(pts[0][0]), float(pts[0][1])))
            for p in pts[1:]:
                pen.lineTo((float(p[0]), float(p[1])))
            pen.closePath()
        g = pen.glyph()
        glyf[gname] = g
        glyf[gname].recalcBounds(glyf)
        lsb = int(min(p[0] for pts, _, _ in polys for p in pts))
        hmtx[gname] = (adv, lsb)
        print("wrote %-12s adv=%4d stem(px)=%.0f Y[%d,%d]"
              % (gname, adv, sx, glyf[gname].yMin, glyf[gname].yMax))

    font.save(DST_FONT)


if __name__ == "__main__":
    build()
