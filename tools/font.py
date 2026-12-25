"""同梱の書体を作り直す。使い方: uv run --with fonttools python -I tools/font.py <元の ZenAntique-Regular.ttf> android/app/src/main/assets/zen-antique.ttf ."""
import sys, pathlib
from fontTools.ttLib import TTFont
from fontTools import subset
src, dst, root = map(pathlib.Path, sys.argv[1:4]); f = TTFont(src); cm = set(f.getBestCmap()); old = TTFont(dst)
print('family', f['name'].getDebugName(4), 'glyphs', len(cm), '| old', old['name'].getDebugName(4), old['head'].unitsPerEm, f['head'].unitsPerEm)
want = set(old.getBestCmap())
for r in range(0x21, 0x50):            # JIS の記号・かな・第1水準。利用者がつけた題も同じ書体で出るように
    for c in range(0x21, 0x7f):
        try: want.add(ord(bytes([r + 0x80, c + 0x80]).decode('euc_jp')))
        except UnicodeDecodeError: pass
for p in [*root.glob('*.html'), *root.glob('*.js'), *(root / 'works').glob('*.js'), *(root / 'android/app/src/main/java').rglob('*.kt')]: want |= {ord(c) for c in p.read_text(encoding='utf-8') if ord(c) > 0x2000}
o = subset.Options(); o.hinting = False; o.name_IDs = ['*']; o.notdef_outline = True
s = subset.Subsetter(o); s.populate(unicodes=want & cm); s.subset(f); f.save(dst); print('new', len(want & cm), dst.stat().st_size)
