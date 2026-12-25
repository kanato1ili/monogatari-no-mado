"""用意の途中で行き先を押し直す、往復する、触る、を続けても、最後に頼んだ場面へ着くかを見る。最後に、組んだ着色器が1本残らず成功しているかも確かめる（作品の側は失敗を黙って通すため）。CPU だけ（約70秒）
使い方: python tools/mash.py . 作品 [q=5] [par]   … ふだんは並行に組む仕組みが無い端末（Android の WebView）のまね。par を付けると、ある端末"""
import pathlib, re, shutil, subprocess, sys, tempfile, threading
sys.stdout.reconfigure(encoding='utf-8'); root = pathlib.Path(sys.argv[1]); w = sys.argv[2]; q = sys.argv[3] if len(sys.argv) > 3 else '5'; par = 'par' in sys.argv[4:]
PRE = '''<script>window.__e=[];addEventListener('error',e=>__e.push(e.message));{const c=console.error;console.error=(...a)=>{__e.push(a.join(' ').slice(0,300));c(...a)}}{const P=WebGL2RenderingContext.prototype,x=P.getExtension;for(const k of ['drawArrays','drawElements','drawArraysInstanced','drawElementsInstanced','generateMipmap'])P[k]=()=>{};if(!PAR)P.getExtension=function(n){return /parallel/.test(n)?null:x.call(this,n)};window.__g=[];const l=P.linkProgram;P.linkProgram=function(p){__g.push([this,p]);return l.call(this,p)};window.__bad=()=>{const o=[];for(const [g,p] of __g){if(!g.isProgram(p)||g.getProgramParameter(p,g.LINK_STATUS))continue;let e=g.getProgramInfoLog(p)||'';for(const h of g.getAttachedShaders(p)||[])e+=g.getShaderInfoLog(h)||'';o.push('組み立て失敗 '+e.slice(0,200))}return o}}</script>'''
POST = '''<script>Ginga.wall({speed:1,every:9999,fps:30});Ginga.resume();{let sd=7;const rnd=()=>(sd=(sd*16807)%2147483647)/2147483647,t0=performance.now(),N=+STOPS,first=[[.3,3],[.7,2],[1.1,0],[1.5,1],[1.9,3],[2.3,0],[2.8,2]],trips=[],waits=[];let k=0,next=4,was='',ask=0,to=-1,end=0,slow=0,last=0,n=0,done=0;
const go=i=>{const a=__w();if(a.busy)return;Ginga.go(i%N);const b=__w();if(b.want>=0&&b.want!==b.cur){ask=performance.now();to=b.want}};
const f=()=>{requestAnimationFrame(f);if(!window.__w)return;const p=performance.now(),t=(p-t0)/1000;n++;if(n>5)slow=Math.max(slow,p-last);last=p;const s=__w();if(s.busy&&was==='rest'){waits.push(+((p-ask)/1000).toFixed(1));trips.push(s.cur)}was=s.busy?'trip':'rest';
if(k<first.length){if(t>first[k][0])go(first[k++][1])}else if(t<45){if(t>next){next=t+.3+rnd()*2.4;const r=rnd();if(r<.6)go(Math.floor(rnd()*N));else if(r<.7)Ginga.view(['shore','front','window','air'][Math.floor(rnd()*4)]);else if(r<.85)Ginga.tap(rnd()*2-1,rnd()*2-1);else Ginga.event()}}
else if(!end){if(!s.busy&&s.want<0||t>70){end=(s.cur+2)%N;ask=p;Ginga.go(end)}}else if(!done&&(s.cur===end&&!s.busy||p-ask>25000)){done=1;__e.push(...__bad());console.log('SEE'+JSON.stringify({着いた:s.cur===end&&!s.busy,最後の移動の秒:+((p-ask)/1000).toFixed(1),移った回数:trips.length,通った場面:[...new Set(trips)].length+'/'+N,最長の待ち:Math.max(0,...waits),最長のコマ:Math.round(slow),着色器:__g.length,誤り:__e.slice(0,3)})+'END')}};requestAnimationFrame(f)}</script></body>'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t); shutil.copy(root / 'android/app/vendor/three.min.js', t)
    z = (root / 'shell.js').read_text(encoding='utf-8'); q0 = 'P.draw(); live = false; if (fresh)'; assert z.count(q0) == 1; (t / 'shell.js').write_text(z.replace(q0, 'window.__w=()=>({busy:!!P.busy(),cur,want});' + q0), encoding='utf-8')
    h = (root / f'{w}.html').read_text(encoding='utf-8'); h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', lambda m: PRE.replace('PAR', str(par).lower()) + '<script src="three.min.js">', h)
    h = h.replace('</body>', POST.replace('+STOPS', re.search(r'\bstops: ?(\d+)', h)[1])); h = h.replace('const s=__w()', 'if(!window.__w)return;const s=__w()')
    (t / 'p.html').write_text(h, encoding='utf-8')
    p = subprocess.Popen([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', '--enable-logging=stderr', f'--user-data-dir={t / "u"}', '--allow-file-access-from-files', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--window-size=200,360', (t / 'p.html').as_uri() + f'?app&q={q}#wallpaper'], stderr=subprocess.PIPE, stdout=subprocess.DEVNULL)
    k = threading.Timer(110, p.kill); k.start(); r = '結果なし（110秒で終わらない）'
    for l in p.stderr:
        l = l.decode('utf-8', 'ignore')
        if 'SEE{' in l: r = l[l.index('SEE{') + 3:l.index('END')]; break
    p.kill(); k.cancel(); print(w, 'par' if par else '', r)
