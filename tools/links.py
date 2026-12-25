"""並行に組む仕組みが無い端末（Android の WebView）のまねで、1コマに着色器を何本組むかを数える。CPU だけで動く（約45秒）。
使い方: python tools/links.py . 作品 [q=5]。2本以上まとめて組むコマは、実機で 0.2〜1秒の停止になる"""
import pathlib, re, shutil, subprocess, sys, tempfile, threading
sys.stdout.reconfigure(encoding='utf-8'); root = pathlib.Path(sys.argv[1]); w = sys.argv[2]; q = sys.argv[3] if len(sys.argv) > 3 else '5'
PRE = '''<script>window.__e=[];addEventListener('error',e=>__e.push(e.message));window.__n=0;{const P=WebGL2RenderingContext.prototype,x=P.getExtension,l=P.linkProgram;for(const k of ['drawArrays','drawElements','drawArraysInstanced','drawElementsInstanced','generateMipmap'])P[k]=()=>{};P.getExtension=function(n){return /parallel/.test(n)?null:x.call(this,n)};P.linkProgram=function(p){__n++;return l.call(this,p)}}</script>'''
POST = '''<script>Ginga.wall({speed:1,every:9999,fps:60});Ginga.resume();{const M=[],B=[0,0,0],t0=performance.now();let n=0,last=__n,hops=0,was=0,next=12;const boot=__n;const f=()=>{requestAnimationFrame(f);n++;const d=__n-last,t=(performance.now()-t0)/1000;last=__n;let i={};try{i=Ginga.info()}catch(e){}
if(n===3)was=__n;if(n>3){B[Math.min(d,2)]++;if(d>1)M.push([+t.toFixed(1),d,hops?'移動'+hops:'開いて'])}if(t>next&&hops<3){hops++;next=t+9;Ginga.next()}
if(t>next&&!window.__z){__z=1;console.log('SEE'+JSON.stringify({開くまで:boot,最初の絵:was-boot,全部:__n,一本のコマ:B[1],まとめて組んだコマ:M.slice(0,12),最多:M.reduce((a,m)=>Math.max(a,m[1]),0),場面:i.cur,コマ:n,誤り:__e.slice(0,3)})+'END')}};requestAnimationFrame(f)}</script></body>'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t); shutil.copy(root / 'shell.js', t); shutil.copy(root / 'android/app/vendor/three.min.js', t)
    h = (root / f'{w}.html').read_text(encoding='utf-8'); h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', lambda m: PRE + '<script src="three.min.js">', h).replace('</body>', POST)
    (t / 'p.html').write_text(h, encoding='utf-8')
    p = subprocess.Popen([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', '--enable-logging=stderr', f'--user-data-dir={t / "u"}', '--allow-file-access-from-files', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--window-size=200,360', (t / 'p.html').as_uri() + f'?app&q={q}#wallpaper'], stderr=subprocess.PIPE, stdout=subprocess.DEVNULL)
    k = threading.Timer(80, p.kill); k.start(); r = '結果なし（80秒で終わらない）'
    for l in p.stderr:
        l = l.decode('utf-8', 'ignore')
        if 'SEE{' in l: r = l[l.index('SEE{') + 3:l.index('END')]; break
    p.kill(); k.cancel(); print(w, r)
