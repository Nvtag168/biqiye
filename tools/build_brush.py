"""Biqiye Brush. Run from repo root with fonttools + uharfbuzz."""
from pathlib import Path
from math import hypot
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import Glyph
from fontTools.ttLib.tables.ttProgram import Program
from copy import deepcopy
import json,uharfbuzz as hb
root=Path('app/src/main/assets')
src=root/'fonts/NotoSansMongolian-Regular.ttf'
dst=root/'fonts/BiqiyeBrush.ttf'
font=TTFont(src)
orig=TTFont(src)
glyf=orig['glyf']
def unit(x,y):
    d=hypot(x,y) or 1
    return x/d,y/d
def brush(pts,adv):
    # Clockwise outer contours. A slanted nib expands downstrokes,
    # lightens crossing strokes and lifts off at free ends.
    out=[]
    for i,(x,y) in enumerate(pts):
        a,b=pts[i-1]
        c,d=pts[(i+1)%len(pts)]
        u,v=unit(x-a,y-b)
        r,s=unit(c-x,d-y)
        tx,ty=unit(u+r,v+s)
        width=31*(.91*tx+.414*ty)**2-10
        dx,dy=-ty*width,tx*width
        # Keep a shared baseline and constant ink width through joins.
        join=(x<=4 or x>=adv-4) and abs(y-404)<55
        if join:
            dx=0
            dy=(12 if y>404 else -12) if abs(y-404)==40 else 0
        elif u*s-v*r<-.58 and abs(y-404)>65:
            if 57<hypot(c-x,d-y)<102 and hypot(x-a,y-b)>50:
                dx,dy=24*r+31*u,24*s+31*v
            elif 57<hypot(x-a,y-b)<102 and hypot(c-x,d-y)>50:
                dx,dy=-19*u+12*r,-19*v+12*s
        out.append((round(x+dx+.055*(y-404)),round(y+dy)))
    return out
count=0
for name in font.getGlyphOrder():
    if not name.startswith(('u18','uni18','u1166','u1167')):continue
    coords,ends,flags=glyf[name].getCoordinates(glyf)
    if not ends:continue
    g=Glyph()
    g.coordinates=deepcopy(coords)
    g.endPtsOfContours=list(ends)
    g.flags=deepcopy(flags)
    g.numberOfContours=len(ends)
    g.program=Program()
    g.program.fromBytecode([])
    adv=font['hmtx'][name][0]
    start=0
    for end in ends:
        for i,p in enumerate(brush(coords[start:end+1],adv),start):g.coordinates[i]=p
        start=end+1
    font['glyf'][name]=g
    g.recalcBounds(font['glyf'])
    font['hmtx'][name]=(adv,g.xMin)
    count+=1
for k in [7,8,9,10,11,12]:font['name'].removeNames(nameID=k)
for k,v in {1:'Biqiye Brush',2:'Regular',3:'Biqiye Brush 1.0',4:'Biqiye Brush Regular',5:'Version 1.000',6:'BiqiyeBrush-Regular',10:'Brush adaptation of Noto Sans Mongolian 3.103 for Biqiye.'}.items():
    font['name'].setName(v,k,3,1,1033)
font.save(dst)
def shaper(path):
    face=hb.Font(hb.Face(path.read_bytes()))
    def shape(text):
        buf=hb.Buffer();buf.add_str(text);buf.guess_segment_properties();hb.shape(face,buf)
        return [(g.codepoint,p.x_advance) for g,p in zip(buf.glyph_infos,buf.glyph_positions)]
    return shape
a,b=shaper(src),shaper(dst)
words=json.loads((root/'words.json').read_text('utf8'))
for word in words:
    assert a(word)==b(word),word
print(count,'outlines;',len(words),'words matched')
# Key legends use the same source outlines, with independent optical correction
# for small sizes. Coordinates are local to keycaps, never inserted in text.
from fontTools.pens.basePen import BasePen
class KeyPen(BasePen):
    def __init__(self):
        super().__init__(None)
        self.cmd=[]
    def put(self,code,*points):
        self.cmd.append(code)
        for x,y in points:self.cmd.extend((round(y),round(x)))
    def _moveTo(self,p): self.put(0,p)
    def _lineTo(self,p): self.put(1,p)
    def _qCurveToOne(self,c,p): self.put(2,c,p)
    def _closePath(self): self.put(3)
legends={}
for item in json.loads((root/'translit.json').read_text('utf8')):
    key=item['glyph']
    name=orig.getGlyphOrder()[a(key+'\u200d')[0][0]]
    source=glyf[name]
    g=deepcopy(font['glyf'][name])
    xy,ends,flags=source.getCoordinates(glyf)
    sx=min(1.10,925/(source.xMax-source.xMin))
    sy=min(1.20,685/(source.yMax-source.yMin))
    # Preserve 100-unit main stems at every width. Avoid applying the same
    # squeeze to stroke weight as to the counter space inside a wide loop.
    start=0
    for end in ends:
        pts=xy[start:end+1]
        for idx,(x,y) in enumerate(pts):
            ox,oy=g.coordinates[start+idx]
            l,t=pts[idx-1]
            r,bottom=pts[(idx+1)%len(pts)]
            u,v=unit(x-l,y-t);m,n=unit(r-x,bottom-y)
            tx,ty=unit(u+m,v+n)
            X=(x-source.xMin)*sx+(ox-x)*.69-ty*39*(1-sx)
            Y=(y-404)*sy+(oy-y)*.69+tx*39*(1-sy)
            if y in (444,364) and abs(oy-y)<30:
                Y=50 if y==444 else -50
            g.coordinates[start+idx]=(round(X),round(Y))
        start=end+1
    g.recalcBounds(font['glyf'])
    pen=KeyPen()
    g.draw(pen,font['glyf'])
    join=(source.xMax-source.xMin)*sx
    pen._moveTo((join-16,50))
    pen._lineTo((985,50))
    pen._qCurveToOne((1080,50),(1110,-72))
    pen._qCurveToOne((1070,-46),(990,-50))
    pen._lineTo((join-16,-50))
    pen._closePath()
    legends[key]=[(g.yMin+g.yMax)//2,g.xMin, *pen.cmd]
assert len(legends)==27
(root/'legends.json').write_text(json.dumps(legends,separators=(',',':')),'utf8')
