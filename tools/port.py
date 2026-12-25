"""Artifact の1枚（shell.js の中身が埋め込まれている）から、アプリ用の <作品>.html の素を作る
使い方: python tools/port.py <art-new のフォルダー> 作品,…"""
import pathlib, re, sys
A = pathlib.Path(sys.argv[1]); R = pathlib.Path(__file__).parent.parent
for w in sys.argv[2].split(','):
    h = (A / w / 'index.html').read_text(encoding='utf-8').replace('\r', '')
    hit = [m for m in re.finditer(r'<script>(.*?)</script>', h, re.S) if len(m[1]) < 40000 and "location.hash === '#wallpaper'" in m[1]]
    assert len(hit) == 1, (w, len(hit)); m = hit[0]
    h = h[:m.start()] + '<script src="shell.js"></script>' + h[m.end():]
    (R / f'{w}.html').write_text(h, encoding='utf-8', newline='\n'); print(w, len(h))
