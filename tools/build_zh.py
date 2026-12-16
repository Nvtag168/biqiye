"""Offline index from jieba 0.42.1 + pypinyin 0.53.0. No Python runtime on the phone."""
from pathlib import Path
import jieba,pypinyin,re
from collections import defaultdict
from pypinyin import lazy_pinyin,Style,pinyin
assets=Path("app/src/main/assets")
freq={}
for line in Path(jieba.__file__).with_name('dict.txt').read_text('utf8').splitlines():
    w,f,_=line.split()
    if re.fullmatch('[一-龥]{1,6}',w): freq[w]=int(f)
data=defaultdict(list)
for i in range(0x4e00,0x9fa6):
    c=chr(i)
    for k in pinyin(c,style=Style.NORMAL,heteronym=True,errors='ignore')[:1]:
        for s in k:
            if re.fullmatch('[a-z]+',s):data[s].append((freq.get(c,1),c))
for w,f in sorted(freq.items(),key=lambda x:-x[1]):
    if len(w)>1 and f>=45:
        s=''.join(lazy_pinyin(w))
        if re.fullmatch('[a-z]+',s): data[s].append((f,w))
with (assets/'zh.txt').open('w',encoding='utf8',newline='\n') as out:
    for k,vals in sorted(data.items()):
        print(k,*[w+':'+str(f) for f,w in sorted(vals,reverse=True)],file=out)
print(len(data),sum(map(len,data.values())))
