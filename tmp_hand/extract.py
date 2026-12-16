"""从采集纸里取 8 个手写形的墨迹 mask。"""
import os
import cv2
import numpy as np

SRC = r"tmp_hand\sheet.png"
OUT = r"tmp_hand\out"
os.makedirs(OUT, exist_ok=True)

img = cv2.imread(SRC)
H, W = img.shape[:2]
S = W / 2480.0
top = 430
cw, ch = 1060, 570
gx, gy = 60, 42

CELLS = ["g_ini", "g_med", "g_fin", "g_mvs", "a_iso", "a_ini", "a_med", "a_fin"]

boxes = {}
for i, n in enumerate(CELLS):
    r, c = divmod(i, 2)
    x = 150 + c * (cw + gx)
    y = top + r * (ch + gy)
    bx0 = x + cw - 390
    bx1 = x + cw - 56
    by0 = y + 46
    by1 = y + ch - 46
    boxes[n] = tuple(int(v * S) for v in (bx0 + 6, by0 + 6, bx1 - 6, by1 - 6))

wy = top + 4 * (ch + gy) + 26
for i, n in enumerate(["w_baga", "w_bi"]):
    x = 150 + i * (cw + gx)
    y = wy
    boxes[n] = tuple(int(v * S) for v in (x + cw - 324, y + 42, x + cw - 62, y + 288))

gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)

for n, (x0, y0, x1, y1) in boxes.items():
    roi = gray[y0:y1, x0:x1]
    roi = cv2.resize(roi, None, fx=4, fy=4, interpolation=cv2.INTER_CUBIC)
    roi = cv2.GaussianBlur(roi, (3, 3), 0)
    _, mask = cv2.threshold(roi, 130, 255, cv2.THRESH_BINARY_INV)
    mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, np.ones((3, 3), np.uint8))
    nlab, lab, stats, _ = cv2.connectedComponentsWithStats(mask, 8)
    keep = np.zeros_like(mask)
    for k in range(1, nlab):
        if stats[k, cv2.CC_STAT_AREA] >= 200:
            keep[lab == k] = 255
    cv2.imwrite(os.path.join(OUT, n + ".png"), keep)
    ys, xs = np.where(keep > 0)
    if len(xs):
        print(n, "ink", keep.shape[::-1], "bbox", (xs.min(), ys.min(), xs.max(), ys.max()), "area", len(xs))
    else:
        print(n, "EMPTY")