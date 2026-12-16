import sys
sys.path.insert(0, r"tmp_hand")
from fontTools.ttLib import TTFont
from orient import contours_of

font = TTFont(r"app\src\main\assets\fonts\NotoSansMongolian-Regular.ttf")
gs = font.getGlyphSet()
for n in sys.argv[1:]:
    print("==", n)
    for c in contours_of(n):
        xs = [p[0] for p in c]; ys = [p[1] for p in c]
        print("  contour n=%d x[%d,%d] y[%d,%d]" % (len(c), min(xs), max(xs), min(ys), max(ys)))