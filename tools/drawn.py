"""「描けた」（ginga:drawn）と知らせた瞬間に、本当に絵が出ているかを見る。出ていないと、物語を切り替えたとき黒い画面が見える。
使い方: python tools/drawn.py 作品,…   … 並行に組む仕組みが無い端末のまね。CPU 描画"""
import pathlib,re,shutil,subprocess,sys,tempfile,threading
sys.stdout.reconfigure(encoding='utf-8'); root=pathlib.Path('.')
PRE='''<script>{const P=WebGL2RenderingContext.prototype,x=P.getExtension;P.getExtension=function(n){return /parallel/.test(n)?null:x.call(this,n)};const g=HTMLCanvasElement.prototype.getContext;HTMLCanvasElement.prototype.getContext=function(k,o){return g.call(this,k,Object.assign({},o,{preserveDrawingBuffer:true}))};const i=console.info;console.info=(...a)=>{i(...a);if(String(a[0]).startsWith('ginga:drawn')){const c=document.createElement('canvas');c.width=24;c.height=40;const d=c.getContext('2d');let S=0,m=1e9,M=0;for(const s of document.querySelectorAll('canvas'))try{d.drawImage(s,0,0,24,40)}catch(e){}const p=d.getImageData(0,0,24,40).data;for(let j=0;j<p.length;j+=4){const l=p[j]+p[j+1]+p[j+2];S+=l;m=Math.min(m,l);M=Math.max(M,l)}console.log('SEE'+Math.round(performance.now())+'ms 明るさ平均'+Math.round(S/960/3)+' 幅'+Math.round((M-m)/3)+'END')}}}</script>'''
for w in sys.argv[1].split(','):
  with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t=pathlib.Path(t); [shutil.copy(f,t) for f in root.glob('*.js')]; shutil.copytree(root/'works',t/'works'); shutil.copy('android/app/vendor/three.min.js',t)
    h=(root/f'{w}.html').read_text(encoding='utf-8'); h=re.sub(r'<link [^>]*fonts\.[^>]*>\s*','',h); h=re.sub(r'<script src="https://[^"]*three\.min\.js"[^>]*>',lambda m:PRE+'<script src="three.min.js">',h,count=1).replace('</body>','<script>Ginga.wall({speed:1,every:9999,fps:30});Ginga.resume()</script></body>')
    (t/'p.html').write_text(h,encoding='utf-8')
    p=subprocess.Popen([r'C:\Program Files\Google\Chrome\Application\chrome.exe','--headless=new','--enable-logging=stderr',f'--user-data-dir={t/"u"}','--allow-file-access-from-files','--use-angle=swiftshader','--enable-unsafe-swiftshader','--window-size=200,360',(t/'p.html').as_uri()+'?app&q=5#wallpaper'],stderr=subprocess.PIPE,stdout=subprocess.DEVNULL)
    k=threading.Timer(80,p.kill); k.start(); r='結果なし'
    for l in p.stderr:
        l=l.decode('utf-8','ignore')
        if 'SEE' in l and 'END' in l: r=l[l.index('SEE')+3:l.index('END')]; break
    p.kill(); k.cancel(); m=re.search(r' 幅(\d+)',r); print('よし' if m and int(m[1])>30 else 'だめ',w,r,flush=True)
