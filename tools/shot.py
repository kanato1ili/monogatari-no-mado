"""作品を決まった時刻まで進めて撮る（乱数の種は固定なので、同じコードなら同じ絵になる）
使い方: python tools/shot.py 作品 出力フォルダー [--stops 0,3] [--views shore,window] [--size 1100x700] [--q mid] [--page]"""
import argparse, base64, pathlib, re, shutil, subprocess, sys, tempfile
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent)); from lock import gpu
a = argparse.ArgumentParser(); a.add_argument('work'); a.add_argument('out'); a.add_argument('--stops', default='0,1,2,3,4,5'); a.add_argument('--views', default='shore')
a.add_argument('--size', default='1100x700'); a.add_argument('--q', default='5'); a.add_argument('--sec', default='12'); a.add_argument('--wall', default='', help='Ginga.wall に足す設定。例: clock:true,now:Date.parse("2026-12-24T12:00")'); a.add_argument('--tilt', default=''); a.add_argument('--mix', default='', help='物語メーカーの組み合わせ。例: "v=alice&s=kaitei&f=senya&c=ningyo"(作品名は出力の名前にだけ使う)'); a.add_argument('--js', default='', help='進めたあとに実行する JS'); a.add_argument('--root', default='.'); a = a.parse_args()
root, out = pathlib.Path(a.root).resolve(), pathlib.Path(a.out).resolve(); out.mkdir(parents=True, exist_ok=True)
here = pathlib.Path(__file__).resolve().parent.parent
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t)
    for f in root.glob('*.js'): shutil.copy(f, t)
    if (root / 'works').is_dir(): shutil.copytree(root / 'works', t / 'works')
    shutil.copy(here / 'android/app/vendor/three.min.js', t)
    own = root / f'{a.work}.html'
    h = (own if own.exists() else root / 'index.html').read_text(encoding='utf-8').replace('works/ginga.js', f'works/{a.work}.js')
    if a.mix: h = h.replace(f'<script src="works/{a.work}.js"></script>', '<script src="mix.js"></script>' + ''.join(f'<script src="works/{f.name}"></script>' for f in sorted((root / 'works').glob('*.js'))) + '<script>Mix.make()</script>')
    h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', '<script src="three.min.js">', h)
    w, hh = a.size.split('x')
    for v in a.views.split(','):
        for s in a.stops.split(','):
            js = f'<pre id="r"></pre><script>try{{Ginga.pause();Ginga.wall({{view:"{v}",{a.wall}}});Ginga.tilt({a.tilt or "0,0"});if({s})Ginga.depart({s});Ginga.seek({a.sec});{a.js};r.textContent=document.querySelector("canvas").toDataURL("image/png")}}catch(e){{r.textContent="ERR "+e.stack}}</script></body>'
            (t / 'p.html').write_text(h.replace('</body>', js), encoding='utf-8')
            with gpu(): p = subprocess.run([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', f'--user-data-dir={t / "prof"}', '--allow-file-access-from-files', '--enable-logging=stderr', f'--window-size={w},{hh}', '--dump-dom', (t / 'p.html').as_uri() + f'?q={a.q}&{a.mix}#wallpaper'], capture_output=True, timeout=180)
            e = p.stderr.decode('utf-8', 'ignore')
            for l in re.findall(r'ERROR: \d.*', e)[:4] or [l[:500] for l in e.splitlines() if 'CONSOLE' in l][:4]: print(l)
            m = re.search(r'<pre id="r">(.*?)</pre>', p.stdout.decode('utf-8', 'ignore'), re.S); d = m.group(1) if m else 'no result'
            if d.startswith('data:'): (out / f'{v}-{s}.png').write_bytes(base64.b64decode(d.split(',')[1])); print('ok', v, s)
            else: print('NG', v, s, d[:600])
