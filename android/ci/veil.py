"""切り替えの記録を見る: 新しい作品が描けてから幕が外れたか。90秒の時間切れで外れたときだけは、順番が逆でもよい"""
import re, sys

at = {}
for line in open(sys.argv[1], encoding='utf-8', errors='replace'):
    m = re.search(r'(\d\d):(\d\d):(\d\d\.\d+).*?(load taketori|ginga:drawn|veil off)', line)
    if m:
        at[m[4]] = int(m[1]) * 3600 + int(m[2]) * 60 + float(m[3])
load, drawn, veil = (at[k] for k in ('load taketori', 'ginga:drawn', 'veil off'))
drawn, veil = (drawn - load) % 86400, (veil - load) % 86400
print(f'読み込みから 描けるまで {drawn:.1f}秒 幕が外れるまで {veil:.1f}秒')
if drawn >= veil and veil < 90:
    sys.exit('描ける前に幕が外れた')
