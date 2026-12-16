import os, cv2, numpy as np
OUT = r"tmp_hand\out"
names = ["g_ini","g_med","g_fin","g_mvs","a_iso","a_ini","a_med","a_fin","w_baga","w_bi"]
tiles = []
for n in names:
    m = cv2.imread(os.path.join(OUT, n + ".png"), 0)
    m = cv2.copyMakeBorder(m, 8, 8, 8, 8, cv2.BORDER_CONSTANT, value=128)
    tiles.append((n, m))
h = max(t.shape[0] for _, t in tiles)
w = sum(t.shape[1] for _, t in tiles) + 10 * len(tiles)
sheet = np.full((h + 30, w, 3), 255, np.uint8)
x = 5
for n, t in tiles:
    sheet[25:25 + t.shape[0], x:x + t.shape[1]] = cv2.cvtColor(t, cv2.COLOR_GRAY2BGR)
    cv2.putText(sheet, n, (x + 2, 18), cv2.FONT_HERSHEY_SIMPLEX, 0.6, (0, 0, 0), 1)
    x += t.shape[1] + 10
cv2.imwrite(r"tmp_hand\masks.png", sheet)
print(sheet.shape)