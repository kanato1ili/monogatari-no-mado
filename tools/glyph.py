"""同梱の書体（zen-antique.ttf は使う文字だけを抜き出したもの）に無い文字を洗い出す。言葉を足したら必ず通す
使い方: uv run --with fonttools python tools/glyph.py ."""
import sys, pathlib, re
from fontTools.ttLib import TTFont
R = pathlib.Path(sys.argv[1]); have = set(TTFont(R / 'android/app/src/main/assets/zen-antique.ttf').getBestCmap()); print(len(have))
J = R / 'android/app/src/main/java/jp/personal/ginga'
jp = lambda s: {c for c in s if ord(c) > 0x2fff and c.isprintable() and not c.isspace()}
def strip(s):   # 注釈は除く
    return re.sub(r'/\*.*?\*/|(?<![:"\'])//[^\n]*|<!--.*?-->', '', s, flags=re.S)
for f in sorted(R.glob('*.html')) + sorted((R / 'works').glob('*.js')) + [J / 'Works.kt', J / 'Parts.kt', J / 'WidgetArt.kt', J / 'Veil.kt']:
    m = sorted(c for c in jp(strip(f.read_text(encoding='utf-8'))) if ord(c) not in have)
    if m: print(f.name, len(m), ''.join(m))
