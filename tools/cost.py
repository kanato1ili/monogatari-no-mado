"""作品・場面ごとの1コマの重さを測り、上限（docs/SHELL.md）と比べる
使い方: python tools/cost.py [--works urashima,alice] [--q 5]
  --stops 0,2          その場面だけ測り、描く物を1つずつ外して、何に時間を使っているかを重い順に出す
  --stops 0 --noskip   内訳なし
  --ms 2 --lean        なめらかさ2倍・軽い色形式にしたらどうなるかを、作品を書き換えずに試す
「>n」は場面 n への移り変わり。「最大js」は用意で止まった時間。測るあいだは他の撮影・計測を待たせる"""
import argparse, pathlib, re, shutil, subprocess, tempfile, json, sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent)); from lock import gpu
a = argparse.ArgumentParser(); a.add_argument('--works', default='ginga,ukishima,taketori,tanabata,urashima,snowqueen,kaitei,senya,ningyo,alice,peterpan,yodaka,kumonoito,saiyuki,nutcracker,icarus,jack,ibarahime,takarajima,hakugei,getsusekai,chitei'); a.add_argument('--q', default='5'); a.add_argument('--size', default='560x1200'); a.add_argument('--dpr', default='2.6'); a.add_argument('--root', default='.'); a.add_argument('--soft', action='store_true'); a.add_argument('--stops', default=''); a.add_argument('--ms', type=int, default=0); a.add_argument('--lean', action='store_true'); a.add_argument('--noskip', action='store_true'); a = a.parse_args()
root = pathlib.Path(a.root).resolve()
HOOK = r'''<script>(()=>{const N=window.__n={on:0,call:0,v:0,px:0,ms:0,up:0,big:{}};const P=WebGL2RenderingContext.prototype;let fb=null,vp=[0,0];const sz=new Map(),ms=new Map(),rbs=new Map();let rb=null,tx={},u=0;
const w=(n,f)=>{const o=P[n];P[n]=function(...x){f.apply(this,x);return o.apply(this,x)}};
const F=__FMT__;if(F.ms){const o=P.renderbufferStorageMultisample;P.renderbufferStorageMultisample=function(t,s,i,a,b){return o.call(this,t,Math.min(s,F.ms),F.lean&&i===0x881A?0x8C3A:i,a,b)}}if(F.lean){const o=P.texImage2D;P.texImage2D=function(...x){if(x.length===9&&x[2]===0x881A&&!x[8]){x[2]=0x8C3A;x[6]=0x1907}return o.apply(this,x)}}w('useProgram',p=>{N.p=p});w('viewport',(x,y,a,b)=>{vp=[a,b]});w('bindFramebuffer',(t,f)=>{if(t!==0x8CA8)fb=f});w('bindRenderbuffer',(t,r)=>{rb=r});w('renderbufferStorageMultisample',(t,s)=>rbs.set(rb,s));w('framebufferRenderbuffer',(t,at,x,r)=>{if(at===0x8CE0&&rbs.get(r)>1)ms.set(fb,rbs.get(r))});
for(const k of['drawArrays','drawElements','drawArraysInstanced','drawElementsInstanced']){const o0=P[k];P[k]=function(...x){if(N.seq){const i=N.i++;if(N.seq.length!==undefined&&N.rec)N.seq.push([N.p,(k.includes('Arrays')?x[2]:x[1])*(k.includes('Instanced')?x[x.length-1]:1),vp.join('x'),fb&&ms.get(fb)||0]);if(i===N.skip)return}return o0.apply(this,x)};w(k,(...x)=>{if(!N.on)return;const c=(k.includes('Arrays')?x[2]:x[1]),n=c*(k.includes('Instanced')?x[x.length-1]:1);N.call++;N.v+=n;if(n<=6){const p=vp[0]*vp[1];N.px+=p;const q=vp.join('x');N.big[q]=(N.big[q]||0)+1}});}
w('bufferSubData',(t,o,d)=>{if(N.on&&d)N.up+=d.byteLength||0});w('bufferData',(t,d)=>{if(N.on&&d)N.up+=d.byteLength||0});w('texSubImage2D',(...x)=>{const d=x[8];if(N.on&&d)N.up+=d.byteLength||0});window.__ms=()=>[...ms.values()].join(',')})()</script>'''
JS = r'''<pre id="r"></pre><script>(()=>{const out=[];try{Ginga.pause();const cs=[...document.querySelectorAll('canvas')];let g;for(const c of cs){try{g=c.getContext('webgl2');if(g)break}catch(e){}}const px=new Uint8Array(4),fin=()=>g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,px),N=__n;
const run=(n)=>{let js=0,mx=0;fin();N.on=1;N.call=N.v=N.px=N.up=0;N.big={};const t=performance.now();for(let i=0;i<n;i++){const s=performance.now();Ginga.seek(1/30);const j=performance.now()-s;js+=j;mx=Math.max(mx,j);fin()}N.on=0;return{ms:(performance.now()-t)/n,js:js/n,mx,call:N.call/n,v:N.v/n/1000,px:N.px/n/1e6,up:N.up/n/1024,big:N.big,n}};
const abl=()=>{N.seq=[];N.rec=1;N.skip=-1;N.i=0;Ginga.seek(1/30);N.rec=0;const seq=N.seq,n=seq.length;const t1=(k,c)=>{N.skip=k;let b=1e9;for(let r=0;r<3;r++){fin();const t=performance.now();for(let i=0;i<c;i++){N.i=0;Ginga.seek(1/30);fin()}b=Math.min(b,(performance.now()-t)/c)}return b};t1(-1,10);const base=t1(-1,12);const L=[];for(let k=0;k<n;k++){L.push([base-t1(k,5),k])}N.seq=null;const nm=p=>{try{const f=g.getAttachedShaders(p).map(s=>g.getShaderSource(s)).find(s=>s.includes('gl_FragColor')||s.includes('pc_fragColor'))||'';const m=f.slice(f.lastIndexOf('#define SHADER_NAME'));return (f.match(/SHADER_NAME (\S+)/)||[])[1]+' '+f.length+'字 '+f.replace(/\s+/g,' ').slice(-150)}catch(e){return ''+e}};return{base,L:L.sort((a,b)=>b[0]-a[0]).slice(0,9).map(([d,k])=>[d,k,seq[k][1],seq[k][2],seq[k][3],nm(seq[k][0])])}};
const only=__ONLY__;if(only){for(const s of only){if(s)Ginga.depart(s);Ginga.seek(14);out.push([''+s,run(40),__SKIP__?null:abl()])}}else{const stops=__STOPS__;for(let s=0;s<stops;s++){if(s){Ginga.depart(s);out.push(['>'+s,run(150)])}Ginga.seek(14);out.push([''+s,run(40)])}}
const e=g.getExtension('WEBGL_debug_renderer_info');r.textContent=JSON.stringify({out,buf:g.drawingBufferWidth+'x'+g.drawingBufferHeight,ms:__ms(),gpu:g.getParameter(e.UNMASKED_RENDERER_WEBGL)})}catch(e){r.textContent='ERR '+e.stack}})()</script></body>'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t)
    for f in root.glob('*.js'): shutil.copy(f, t)
    shutil.copytree(root / 'works', t / 'works'); shutil.copy(root / 'android/app/vendor/three.min.js', t); first = True
    for k in a.works.split(','):
        own = root / f'{k}.html'; h = (own if own.exists() else root / 'index.html').read_text(encoding='utf-8')
        h = re.sub(r'<link [^>]*fonts\.[^>]*>\s*', '', h); h = re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>', '<script src="three.min.js">', h).replace('<script src="three.min.js">', HOOK.replace('__FMT__', json.dumps({'ms': a.ms, 'lean': a.lean})) + '<script src="three.min.js">', 1)
        n = {'ginga': 6, 'ukishima': 4}.get(k, 5); (t / 'p.html').write_text(h.replace('</body>', JS.replace('__STOPS__', str(n)).replace('__SKIP__', str(int(a.noskip))).replace('__ONLY__', '[' + a.stops + ']' if a.stops else 'null')), encoding='utf-8')
        for q in a.q.split(','):
            with gpu(): p = subprocess.run([r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', f'--user-data-dir={t / "prof"}', '--allow-file-access-from-files', '--window-size=' + a.size.replace('x', ','), f'--force-device-scale-factor={a.dpr}'] + (['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] if a.soft else []) + ['--dump-dom', (t / 'p.html').as_uri() + f'?q={q}#wallpaper'], capture_output=True, timeout=400)
            m = re.search(r'<pre id="r">(.*?)</pre>', p.stdout.decode('utf-8', 'ignore'), re.S)
            if not m or not m[1].startswith('{'): print(k, q, 'NG', m and m[1][:300]); continue
            d = json.loads(m[1].replace('&gt;', '>'))
            if first: print(d['gpu'][:70]); first = False
            print(f"── {k} q{q} {d['buf']} MSAA[{d['ms']}]")
            for s, r, *ab in d['out']: over = '超過' if r['ms'] > (9 if s[0] == '>' else 7) or r['mx'] > 12 else '    '; print(f"  {s:3} {over} {r['ms']:6.1f}ms js {r['js']:5.1f} 最大js {r['mx']:5.1f} 命令 {r['call']:4.0f} 頂点 {r['v']:6.0f}千 全面塗り {r['px']:5.2f}M画素 転送 {r['up']:6.0f}KB", flush=True)
            for s, r, *ab in d['out']:
                if ab and ab[0]:
                    print(f"  [{s}] 基準 {ab[0]['base']:.1f}ms")
                    for x in ab[0]['L']: print(f"     -{x[0]:4.1f}ms #{x[1]} 頂点{x[2]} {x[3]} ms{x[4]} {x[5][:190]}")
