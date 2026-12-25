"""画面をつけたとき・開閉の寄り引きのあと、カメラが元の位置へ戻るかを、全部の眺め方で確かめる（絵は描かない・CPU）
使い方: python tools/greet.py <作品のフォルダー> 作品,…"""
import concurrent.futures as C, pathlib, re, shutil, subprocess, sys, tempfile
root = pathlib.Path(sys.argv[1])
PRE = '''<script>window.requestAnimationFrame=f=>setTimeout(()=>f(performance.now()),33);window.cancelAnimationFrame=clearTimeout;window.__e=[];addEventListener('error',e=>__e.push(e.message));
{const P=WebGL2RenderingContext.prototype;for(const k of ['drawArrays','drawElements','drawArraysInstanced','drawElementsInstanced','generateMipmap'])P[k]=()=>{}}</script>'''
HOOK = '<script>{const b=Shell.begin;Shell.begin=p=>{window.__P=p;return b(p)}}</script>'
POST = '''<pre id="r"></pre><script>(async()=>{const o=[],nap=m=>new Promise(f=>setTimeout(f,m)),step=n=>{for(let i=0;i<n;i++)__P.step(1/30,1/30)};Ginga.wall({speed:1});Ginga.resume();await nap(300);
for(const v of ['shore','front','window','air'])for(const k of ['wake','open','close']){Ginga.view(v,true);const a=__P.zoom();Ginga.greet(k);const m=__P.zoom();Ginga.greet('wake');Ginga.greet(k);const t=performance.now();while(__P.zoom()!==a&&Math.abs(__P.zoom()/a-1)>1e-9&&performance.now()-t<9000)await nap(30);const z=__P.zoom();o.push([v,k,a,+(m/a).toFixed(3),Math.abs(z/a-1)<1e-6?'戻る':'ずれ '+z])}
r.textContent=JSON.stringify({n:o.length,動かない:o.filter(x=>x[3]===1),ずれ:o.filter(x=>x[4]!=='戻る'),誤り:__e.slice(0,3)});document.title='END'})()</script></body>'''
def one(w):
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        t = pathlib.Path(t); shutil.copy(root / 'shell.js', t); shutil.copy(root / 'android/app/vendor/three.min.js', t)
        h = (root / f'{w}.html').read_text(encoding='utf-8'); h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', '<script src="three.min.js">', h)
        h, n = re.subn(r'zoom\(k, free\) \{ ([\w.]+) =', r'zoom(k, free) { if (k === undefined) return \1; \1 =', h); assert n == 1, w
        h, n = re.subn(r'(<script src="shell\.js"[^>]*></script>)', lambda m: m[1] + HOOK, h); assert n == 1, w
        (t / 'p.html').write_text(h.replace('<script src="three.min.js">', PRE + '<script src="three.min.js">', 1).replace('</body>', POST), encoding='utf-8')
        p = subprocess.run([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', f'--user-data-dir={t / "u"}', '--allow-file-access-from-files', '--window-size=300,650', '--virtual-time-budget=70000', '--dump-dom', (t / 'p.html').as_uri() + '?app&q=1#wallpaper'], capture_output=True, timeout=120)
    m = re.search(r'<pre id="r">([^<]*)', p.stdout.decode('utf-8', 'ignore')); return w + ' ' + ((m[1] if m else '') or 'NG 答えが無い')
with C.ThreadPoolExecutor(3) as e: [print(r, flush=True) for r in e.map(one, sys.argv[2].split(','))]
