"""描画の重さを測る。使い方: python tools/bench.py [--works ginga,alice] [--q mid,high] [--size 720x1680] [--soft]
頂点と線・粒の数と、1コマの描画にかかった時間（gl.finish 相当まで待つ）を出す。--soft は CPU 描画（塗りの量の比較用）"""
import argparse, pathlib, re, shutil, subprocess, tempfile
a = argparse.ArgumentParser(); a.add_argument('--works', default='ginga'); a.add_argument('--q', default='5'); a.add_argument('--size', default='720x1680'); a.add_argument('--root', default='.'); a.add_argument('--top', action='store_true'); a.add_argument('--soft', action='store_true'); a = a.parse_args()
root, here = pathlib.Path(a.root).resolve(), pathlib.Path(__file__).resolve().parent.parent
JS = '''<pre id="r"></pre><script>try{Ginga.pause();Ginga.seek(6);const c=document.getElementById("sky"),g=c.getContext("webgl2"),px=new Uint8Array(4),P=WebGL2RenderingContext.prototype;
const fin=()=>g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,px);let n={v:0,call:0};for(const k of["drawArrays","drawElements","drawArraysInstanced","drawElementsInstanced"]){const o=g[k];g[k]=function(...a){n.call++;const z=(k.includes("Arrays")?a[2]:a[1])*(k.includes("Instanced")?a[a.length-1]:1);n.t=n.t||{};n.t[a[0]+':'+z]=(n.t[a[0]+':'+z]||0)+1;n.v+=(k.includes("Arrays")?a[2]:a[1])*(k.includes("Instanced")?a[a.length-1]:1);return o.apply(g,a)}}
fin();const N=__N__;const t=performance.now();for(let i=0;i<N;i++){Ginga.seek(1/30,true);fin()}const ms=(performance.now()-t)/N;const I=Ginga.info();
const e=g.getExtension("WEBGL_debug_renderer_info");r.textContent=`${__T__?Object.entries(n.t).map(([k,c])=>[k,k.split(':')[1]*c/N/1000|0]).sort((a,b)=>b[1]-a[1]).slice(0,14).join(' ')+' | ':''}${I.W}x${I.H}${I.lean?'':' (8バイト)'} 頂点 ${(n.v/N/1000).toFixed(0)}千 描画命令 ${(n.call/N).toFixed(0)} ${ms.toFixed(1)}ms  [${g.getParameter(e.UNMASKED_RENDERER_WEBGL).slice(0,60)}]`}catch(e){r.textContent="ERR "+e.stack}</script></body>'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t)
    for f in root.glob('*.js'): shutil.copy(f, t)
    shutil.copytree(root / 'works', t / 'works'); shutil.copy(here / 'android/app/vendor/three.min.js', t)
    h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', (root / 'index.html').read_text(encoding='utf-8')); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', '<script src="three.min.js">', h)
    w, hh = a.size.split('x')
    for k in a.works.split(','):
        (t / 'p.html').write_text(h.replace('works/ginga.js', f'works/{k}.js').replace('</body>', JS.replace('__T__', str(int(a.top))).replace('__N__', '6' if a.soft else '60')), encoding='utf-8')
        for q in a.q.split(','):
            p = subprocess.run([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', f'--user-data-dir={t / "prof"}', '--allow-file-access-from-files', f'--window-size={w},{hh}', '--force-device-scale-factor=2'] + (['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] if a.soft else []) + ['--dump-dom', (t / 'p.html').as_uri() + f'?q={q}#wallpaper'], capture_output=True, timeout=300)
            m = re.search(r'<pre id="r">(.*?)</pre>', p.stdout.decode('utf-8', 'ignore'), re.S); print(f'{k:10} q={q:5}', m.group(1) if m else 'no result', flush=True)
