"""用意完了の返事が永遠に来ない端末のまねをして、場面が進むかを見る（CPU描画。壁紙と同じ通常の再生）
使い方: python tools/stuck.py <作品のフォルダー> <作品> <負荷> [ok]   … ok を付けると、まねをしない（ふつうの端末）"""
import pathlib, re, shutil, subprocess, sys, tempfile
root, work, q = pathlib.Path(sys.argv[1]), sys.argv[2], sys.argv[3]; fake = 'ok' not in sys.argv[4:]
PRE = '''<script>window.requestAnimationFrame=f=>setTimeout(()=>f(performance.now()),33);window.cancelAnimationFrame=clearTimeout;window.__e=[];addEventListener('error',e=>__e.push(e.message));{const c=console.error;console.error=(...a)=>{__e.push(a.join(' ').slice(0,200));c(...a)}}
{const P=WebGL2RenderingContext.prototype;for(const k of ['drawArrays','drawElements','drawArraysInstanced','drawElementsInstanced','generateMipmap'])P[k]=()=>{}}
{const P=WebGL2RenderingContext.prototype,g=P.getProgramParameter,x=P.getExtension;P.getExtension=function(n){return n==='KHR_parallel_shader_compile'?{COMPLETION_STATUS_KHR:0x91B1}:x.call(this,n)};P.getProgramParameter=function(p,k){return k===0x91B1?!FAKE:g.call(this,p,k)}}</script>'''
POST = '''<pre id="r"></pre><script>Ginga.wall({speed:1});Ginga.resume();{const T=[],t0=performance.now();let n=0,seen=-1,asked=0;const f=()=>{n++;let i={};try{i=Ginga.info()}catch(e){}const t=(performance.now()-t0)/1000;
if(!asked&&n>20){asked=t;Ginga.go(1)}{const w=window.__w?__w():'?';if(w!==seen){seen=w;T.push(seen+' '+t.toFixed(1)+'秒 '+n+'コマ')}}
r.textContent=JSON.stringify({移動を頼んだ:asked,記録:T,今:i.cur,コマ:n,秒:t,誤り:__e.slice(0,3)});requestAnimationFrame(f)};requestAnimationFrame(f)}</script></body>'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t); shutil.copy(root / 'shell.js', t); shutil.copy(root / 'android/app/vendor/three.min.js', t)
    h = (root / f'{work}.html').read_text(encoding='utf-8'); h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', '<script src="three.min.js">', h)
    h = h.replace('<script src="three.min.js">', PRE.replace('FAKE', 'true' if fake else 'false') + '<script src="three.min.js">', 1).replace('</body>', POST)
    z = (t / 'shell.js').read_text(encoding='utf-8'); q0 = 'P.draw(); live = false; if (fresh)'; assert z.count(q0) == 1; (t / 'shell.js').write_text(z.replace(q0, 'window.__w=()=>(P.busy()?"途中":"とどまり")+cur;' + q0), encoding='utf-8')
    (t / 'p.html').write_text(h, encoding='utf-8')
    p = subprocess.run([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', f'--user-data-dir={t / "prof"}', '--allow-file-access-from-files', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--window-size=200,360', '--virtual-time-budget=40000', '--dump-dom', (t / 'p.html').as_uri() + f'?app&q={q}#wallpaper'], capture_output=True, timeout=110)
    m = re.search(r'<pre id="r">(.*?)</pre>', p.stdout.decode('utf-8', 'ignore'), re.S); sys.stdout.reconfigure(encoding='utf-8'); print(work, 'q' + q, 'まね' if fake else 'ふつう', root.name, m.group(1) if m else '結果なし ' + p.stderr.decode('utf-8', 'ignore')[-300:])
