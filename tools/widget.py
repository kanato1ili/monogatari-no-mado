"""ウィジェットの絵を PC で見る。WidgetArt.kt の Pen を JavaScript に読み替え、Chrome の canvas で描く（Kotlin の組み立ては要らない）
使い方: python tools/widget.py <出力.png> 作品,… [CONTROL|FULL|SCENE|DATE|CLOCK|STORY|GO|PLACE] [倍率] [列]
作品の言葉と色は Works.kt、無ければ port/<作品>.json から"""
import base64, json, pathlib, re, subprocess, sys, tempfile
sys.stdout.reconfigure(encoding='utf-8')
R = pathlib.Path(__file__).parent.parent; J = R / 'android/app/src/main/java/jp/personal/ginga'
src = (J / 'WidgetArt.kt').read_text(encoding='utf-8').replace('\r', '')

def close_of(s, i):   # s[i] の括弧に対応する位置
    n = 0; pair = {'(': ')', '{': '}', '[': ']'}; o = s[i]
    for j in range(i, len(s)):
        if s[j] == o: n += 1
        elif s[j] == pair[o]:
            n -= 1
            if n == 0: return j
    raise ValueError(s[i:i + 80])

def expr_if(s):   # 値として使う if (a) b else c → (a) ? b : c
    i = 0
    while True:
        m = re.compile(r'(?<=[(,=:?>] )if \(|(?<=\()if \(|(?<=return )if \(').search(s, i)
        if not m: return s
        a = m.end() - 1; b = close_of(s, a); rest = s[b + 1:]
        if rest.lstrip().startswith('{'): i = m.end(); continue
        n = 0; k = None
        for j in range(len(rest)):
            c = rest[j]
            if c in '([{': n += 1
            elif c in ')]}': n -= 1
            if n < 0 or (n == 0 and c in '\n;'): break
            if n == 0 and rest.startswith(' else ', j): k = j; break
        if k is None: i = m.end(); continue
        s = s[:m.start()] + s[a:b + 1] + ' ?' + rest[:k] + ' : ' + rest[k + 6:]

def js(s):
    s = re.sub(r'\n *fun around\([^\n]*', '', s)   # 型の書き方が特別なので、下の page に手で書いてある
    s = re.sub(r'(?<![:"\'])//[^\n]*', '', s); s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    s = re.sub(r'(?<![\w.])(\d*\.?\d+)f\b', r'\1', s).replace('PI.toFloat()', 'Math.PI').replace('.toFloat()', '').replace('close = true', '"close"')
    s = re.sub(r'intArrayOf\(|floatArrayOf\(|listOf\(', 'arr(', s)
    s = re.sub(r'(\([^()]*(?:\([^()]*\))?[^()]*\))\.pow\(([\d.]+)\)', r'Math.pow(\1, \2)', s)
    s = re.sub(r'for \((\w+) in (arr\([^)]*\))\)', r'for (const \1 of \2)', s)
    s = re.sub(r'for \((\w+) in ((?:(?! in | until )[^\n])+?)\.\.([^\n)]+(?:\([^)]*\))?[^\n)]*)\)', r'for (let \1 = \2; \1 <= \3; \1++)', s)
    s = re.sub(r'for \((\w+) in ((?:(?! in )[^\n])+?) until ([^\n)]+?)(?: step (\d+))?\)', lambda m: f'for (let {m[1]} = {m[2]}; {m[1]} < {m[3]}; {m[1]} += {m[4] or 1})', s)
    s = re.sub(r'\bva[lr] \((\w+), (\w+), (\w+)\)', r'let [\1, \2, \3]', s); s = re.sub(r'\bva[lr] (\w+)', r'let \1', s)
    s = re.sub(r'\bfun (\w+)\(([^)]*)\) = ', lambda m: f'const {m[1]} = ({re.sub(r": [A-Za-z]+", "", m[2])}) => ', s)
    s = re.sub(r'\bfun (\w+)\(([^)]*)\) \{', lambda m: f'function {m[1]}({re.sub(r": [A-Za-z]+", "", m[2])}) {{', s)
    s = re.sub(r'\{ (\w+): Float -> ([^\n]*?) \}(?=\n)', lambda m: f'{m[1]} => ' + (m[2] if ';' not in m[2] else '{ ' + m[2].rsplit(';', 1)[0] + '; return ' + m[2].rsplit(';', 1)[1] + ' }'), s).replace('kotlin.math.', 'Math.')
    def trail(s):   # 末尾のラムダ f(…) { a, b -> … } / f(…) { it … } / f({ it … })
        i = 0
        while True:
            m = re.compile(r'\b(around|curve|trail)\(').search(s, i)
            if not m: return s
            a = m.end() - 1; b = close_of(s, a); inner = s[a + 1:b]
            if m[1] == 'trail' and inner.startswith('{'):
                e = close_of(inner, 0); inner = 'it => (' + inner[1:e].strip() + ')' + inner[e + 1:]; s = s[:a + 1] + inner + s[b:]
            elif s[b + 1:b + 3] == ' {':
                e = close_of(s, b + 2); body = s[b + 3:e]; h = re.match(r'\s*([\w, ]+) ->', body)
                if h: n = iter('xyz'); f = '(' + ', '.join(p.strip() if p.strip() != '_' else '_' + next(n) for p in h[1].split(',')) + ') => {' + body[h.end():] + '}'
                else: f = 'it => (' + body.strip() + ')'
                s = s[:b] + ', ' + f + ')' + s[e + 1:]
            i = a + 1
    while 'Path().apply {' in s:   # その場で作る形
        a = s.index('Path().apply {'); e = close_of(s, a + 13); s = s[:a] + 'path((moveTo, lineTo, quadTo, cubicTo, close, addCircle, addRect, addArc, addOval, addPath) => {' + s[a + 14:e] + '})' + s[e + 1:]
    s = trail(s)
    while True:   # 値.let { … it … }
        q = s.find('.let {')
        if q < 0: break
        z = q
        if s[z - 1] == ')':
            n = 0
            while True:
                z -= 1; n += (s[z] == ')') - (s[z] == '(')
                if n == 0: break
        while re.match(r'[\w.]', s[z - 1]): z -= 1
        e = close_of(s, q + 5); b = s[q + 6:e]; h = re.match(r'\s*(\w+) ->', b)
        s = s[:z] + (';' if s[:z].rstrip(' ')[-1:] == '\n' else '') + f'(({h[1] if h else "it"}) => {'{' + b + '}' if not h and 'To(' in b else '(' + b + ')' if not h else '{' + b[h.end():] + '}'})({s[z:q]})' + s[e + 1:]
    def cases(s):   # when (…) { "a" -> { … } else -> … }
        while True:
            m = re.search(r'(= )?when \(([^()]*(?:\([^()]*\))?)\) \{|(= )?when \{', s)
            if not m: return s
            a = s.index('{', m.end() - 1); b = close_of(s, a); body = s[a + 1:b]; val = bool(m[1] or m[3]); o = ''; p = 0; first = True
            while True:
                h = re.compile(r'\s*;?\s*([^\n]+?) -> ').match(body, p)
                if not h: break
                p = h.end()
                if body[p] == '{': e = close_of(body, p); act = body[p + 1:e]; p = e + 1
                else:
                    n = 0; e = p
                    while e < len(body) and not (n == 0 and body[e] in '\n;'): n += body[e] in '([{'; n -= body[e] in ')]}'; e += 1
                    act = body[p:e]; p = e
                key = h[1].strip(); c = None if key == 'else' else (' || '.join(f'({m[2]}) === {x.strip()}' for x in key.split(',')) if m[2] else key)
                if val: o += f'({c}) ? ({act.strip()}) : ' if c else f'({act.strip()})'
                else: o += ('' if first else ' else ') + (f'if ({c}) ' if c else '') + '{' + act + '}'
                first = False
            s = s[:m.start()] + ('= ' if val else '') + o + s[b + 1:]
    s = re.sub(r'([^\s};]) else ', r'\1; else ', expr_if(cases(s)))
    s = re.sub(r'\b(let \w+) = Path\(\)', r'\1 = new P()', s)
    s = re.sub(r'\b(abs|sin|cos|atan2|sqrt|pow)\(', r'Math.\1(', s).replace('Math.Math.', 'Math.')
    return s.replace('minOf(', 'Math.min(').replace('maxOf(', 'Math.max(')

pen = src[src.index('private class Pen('):]
def fn(name):   # Pen の中の関数の中身
    m = re.search(rf'\n        (?:private )?fun {name}\(([^\n]*?)\)(?:: \w+)? (= Path\(\)\.apply )?\{{', pen); assert m, name
    a = m.end() - 1; return re.sub(r': (?:Float|Int|Boolean|String)\b', '', m[1]).replace('f)', ')'), pen[a + 1:close_of(pen, a)], bool(m[2])
def only(b):   # 見る作品の分だけ残す（古い作品には読み替えられない書き方もある）
    for m in reversed(list(re.finditer(r'\n                (?:"(\w+)"|Works\.ISLE) -> \{', b))):
        if m[1] not in sys.argv[2].split(','): b = b[:m.start()] + b[close_of(b, m.end() - 1) + 1:]
    return b
num = lambda p: re.sub(r'(\d*\.?\d+)f\b', r'\1', p)
F = ''
shapes = [m[1] for m in re.finditer(r'\n        private fun (\w+)\([^\n]*= Path\(\)\.apply \{', pen) if m[1] not in ('poly', 'curve')]
for n in shapes:
    p, b, _ = fn(n); F += f'function {n}({num(p)}){{const __=new P();const moveTo=(a,b)=>__.moveTo(a,b),lineTo=(a,b)=>__.lineTo(a,b),quadTo=(a,b,c,d)=>__.quadTo(a,b,c,d),cubicTo=(...a)=>__.cubicTo(...a),close=()=>__.close(),addCircle=(x,y,r)=>__.circle(x,y,r);{js(b)}\nreturn __}}\n'
for n in ('rose', 'road', 'story', 'go'):
    p, b, _ = fn(n); F += f'function {n}({num(p)}){{{js(only(b))}\n}}\n'

works = {}
for m in re.finditer(r'Work\(\s*"(\w+)", "([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)",\s*listOf\(([^)]*)\),\s*listOf\(([^)]*)\),\s*listOf\(([^)]*)\),\s*0x(\w+), 0x(\w+), 0x(\w+)', (J / 'Works.kt').read_text(encoding='utf-8')):
    q = lambda s: re.findall(r'"([^"]*)"', s); works[m[1]] = dict(id=m[1], title=m[2], go=m[4], views=q(m[7]), stops=q(m[8]), short=q(m[9]), lamp=m[10], line=m[11], deep=m[12])
for f in (R / 'port').glob('*.json'): works.setdefault(f.stem, json.loads(f.read_text(encoding='utf-8')))
out, ids = sys.argv[1], sys.argv[2].split(','); kinds = (sys.argv[3] if len(sys.argv) > 3 else 'CONTROL').split(','); S = float(sys.argv[4]) if len(sys.argv) > 4 else 2; cols = int(sys.argv[5]) if len(sys.argv) > 5 else 2
size = dict(CONTROL=(360, 110), FULL=(360, 200), SCENE=(300, 76), DATE=(220, 76), CLOCK=(360, 150), STORY=(260, 76), GO=(76, 76), PLACE=(340, 56))
miss = [i for i in ids if i not in works]
if miss: print('言葉がまだ無い', miss); ids = [i for i in ids if i in works]
font = base64.b64encode((R / 'android/app/src/main/assets/zen-antique.ttf').read_bytes()).decode()
page = '''<!DOCTYPE html><meta charset="utf-8"><style>@font-face{font-family:Z;src:url(data:font/ttf;base64,FONT)}body{margin:0;background:#141a2c}</style><canvas id="c"></canvas><pre id="e" style="color:#f88"></pre><script>
Number.prototype.coerceIn=function(a,b){return Math.max(a,Math.min(b,+this))};const TAU=Math.PI*2,NIGHT=0x040814,GO_DP=88,TOP=.46,MID=.73,SCENE_TOP=.62,CLOCK=.4,arr=(...a)=>a,S=SCALE;
class P{constructor(){this.p=new Path2D()}moveTo(a,b){this.p.moveTo(a,b)}lineTo(a,b){this.p.lineTo(a,b)}quadTo(a,b,c,d){this.p.quadraticCurveTo(a,b,c,d)}cubicTo(...a){this.p.bezierCurveTo(...a)}close(){this.p.closePath()}circle(x,y,r){this.p.moveTo(x+r,y);this.p.arc(x,y,r,0,TAU)}}
const C=document.getElementById('c'),g=C.getContext('2d');let k,w,h,at,left,y,size,u,slot,last;
const around=(n,f)=>{for(let i=0;i<n;i++){const q=i*TAU/n-TAU/4;f(Math.cos(q),Math.sin(q),i)}};const path=f=>{const q=new P;f((a,b)=>q.moveTo(a,b),(a,b)=>q.lineTo(a,b),(...a)=>q.quadTo(...a),(...a)=>q.cubicTo(...a),()=>q.close(),(x,y,r)=>q.circle(x,y,r),(a,b,c,d)=>q.p.rect(a,b,c-a,d-b),(a,b,c,d,s,z)=>{s*=Math.PI/180;q.p.moveTo((a+c)/2+Math.cos(s)*(c-a)/2,(b+d)/2+Math.sin(s)*(d-b)/2);q.p.ellipse((a+c)/2,(b+d)/2,(c-a)/2,(d-b)/2,0,s,s+z*Math.PI/180,z<0)},(a,b,c,d)=>q.p.ellipse((a+c)/2,(b+d)/2,(c-a)/2,(d-b)/2,0,0,TAU),o=>q.p.addPath(o.p));return q},Path={Direction:{CW:0,CCW:1}};
const rgba=(c,a)=>`rgba(${c>>16&255},${c>>8&255},${c&255},${Math.max(0,Math.min(255,a))/255})`,x=i=>slot*(i+.5),dim=c=>((c>>16&255)*.84<<16)|((c>>8&255)*.86<<8)|(c&255)*.92;
const set=(W,H,A,L,Y,Z,U)=>{w=W;h=H;at=A;left=L;y=Y;size=Z;u=U;slot=left/k.stops.length;last=k.stops.length-1};
function glow(X,Y,rx,ry,c,a){if(a<=0)return;g.save();g.translate(X,Y);g.scale(rx,ry);const q=g.createRadialGradient(0,0,0,0,0,1);q.addColorStop(0,rgba(c,a));q.addColorStop(.45,rgba(c,a*.72));q.addColorStop(.78,rgba(c,a/4));q.addColorStop(1,rgba(c,0));g.fillStyle=q;g.fillRect(-1,-1,2,2);g.restore()}
function write(s,X,m,z,c){g.font=z+'px Z';g.letterSpacing=z*.06+'px';g.textBaseline='alphabetic';g.fillStyle=rgba(c,255);g.shadowColor=rgba(NIGHT,235);g.shadowBlur=z*.5*S;const b=g.measureText(s),cx=(b.actualBoundingBoxRight-b.actualBoundingBoxLeft)/2,cy=(b.actualBoundingBoxDescent-b.actualBoundingBoxAscent)/2;for(let i=0;i<2;i++)g.fillText(s,X-cx,m-cy);g.shadowBlur=0;g.shadowColor='transparent'}
const line=(c,a,W,p)=>{g.lineCap=g.lineJoin='round';g.lineWidth=W;g.strokeStyle=rgba(c,a);g.stroke(p.p)},fill=(c,a,p)=>{g.fillStyle=rgba(c,a);g.fill(p.p)},dot=(X,Y,r,c,a=255)=>{g.fillStyle=rgba(c,a);g.beginPath();g.arc(X,Y,Math.max(0,r),0,TAU);g.fill()},ring=(X,Y,r,c,a=255,W=1)=>{g.lineWidth=W;g.strokeStyle=rgba(c,a);g.beginPath();g.arc(X,Y,r,0,TAU);g.stroke()};
const poly=(...a)=>{const z=a[a.length-1]==='close';if(z)a.pop();const p=new P;p.moveTo(a[0],a[1]);for(let i=2;i<a.length;i+=2)p.lineTo(a[i],a[i+1]);if(z)p.close();return p},curve=(a,b,f)=>{const p=new P;for(let i=0;i<=90;i++){const t=a+(b-a)*i/90;i?p.lineTo(t,f(t)):p.moveTo(t,f(t))}return p};
const trail=(f,a=120,W=.9,from=x(0),to=x(last))=>{line(k.line,a,W,curve(from,to,f));if(at>0){line(k.lamp,60,W+3,curve(from,x(at),f));line(k.lamp,235,W,curve(from,x(at),f))}},mark=(i,Y)=>{if(i===at)glow(x(i),Y,u*2.3,u*2.3,k.lamp,175);return i<=at?k.lamp:k.line};
FUNCS
const clock=(W,H)=>{write('21:08',W/2,H*.37,Math.min(H*.52,W*.24),0xFFFFFF);write('12月25日 金曜日',W/2,H*.82,Math.min(H*.19,W*.085),k.lamp)};
const panel=(W,H,A,V,B=true,D=true)=>{const l=B?W-GO_DP:W,T=B?TOP:SCENE_TOP,M=B?MID:1;set(W,H,A,l,H*T*.36,Math.min(15,l/6/3.75,H*T*.272),Math.min(l/6*.15,H*T*.122,9));if(D)glow(W/2,H/2,W/2,H/2,NIGHT,120);road();k.short.forEach((s,i)=>write(s,x(i),H*T*.76,size,i===A?k.lamp:k.line));const vs=left/4,vy=H*(T+(M-T)*.48);k.views.forEach((s,i)=>{write(s,vs*(i+.5),vy,Math.min(size*.94,vs*.8/s.length),i===V?k.lamp:dim(k.line));if(i)glow(vs*i,vy,2.2,2.2,k.line,130)});if(!B)return;story(H*(M+(1-M)*.46),Math.min(13,H*.112));go(W-GO_DP/2,H/2,Math.min(GO_DP*.37,H*.36))};
const draw=(K,W,H,A)=>{if(K==='CONTROL')panel(W,H,A,0);else if(K==='SCENE')panel(W,H,A,0,false);else if(K==='DATE'){glow(W/2,H/2,W/2,H/2,NIGHT,120);clock(W,H)}else if(K==='FULL'){glow(W/2,H/2,W/2,H/2,NIGHT,120);clock(W,H*CLOCK);g.translate(0,H*CLOCK);panel(W,H*(1-CLOCK),A,0,true,false)}
else if(K==='CLOCK'){const l=W-GO_DP;set(W,H,A,l,H*.635,Math.min(16,H*.125),Math.min(l/6*.14,H*.046,8));glow(W/2,H/2,W/2,H/2,NIGHT,120);road();write('21:08',l/2,H*.19,H*.27,0xFFFFFF);write('12月25日 金曜日',l/2,H*.43,H*.095,k.lamp);story(H*.86,Math.min(13,H*.1));go(W-GO_DP/2,H/2,Math.min(GO_DP*.37,H*.36))}
else if(K==='PLACE'){set(W,H,A,W,H*.52,12,Math.min(W/6*.15,H*.14,12));glow(W/2,H/2,W/2,H/2,NIGHT,120);road()}
else{set(W,H,A,W,H*.28,Math.min(20,H*.25),Math.min(W/6*.13,H*.085,8));if(K==='GO')return go(W/2,H/2,Math.min(W,H)*.35);glow(W/2,H/2,W/2,H/2,NIGHT,120);road();story(H*.72,Math.min(15,H*.17))}};
document.fonts.load('20px Z').then(()=>{const L=LIST,cols=COLS,err=[];let X=0,Y=0,row=0,wid=0;const pos=L.map((q,i)=>{if(i%cols===0){Y+=row;row=0;X=0}const o=[X,Y];X+=q.w+8;row=Math.max(row,q.h+8);wid=Math.max(wid,X);return o});C.width=wid*S;C.height=(Y+row)*S;
L.forEach((q,i)=>{k=q.k;g.setTransform(S,0,0,S,pos[i][0]*S,pos[i][1]*S);const b=g.createLinearGradient(0,0,0,q.h);b.addColorStop(0,rgba(k.deep,255));b.addColorStop(1,'#31425e');g.fillStyle=b;g.fillRect(0,0,q.w,q.h);g.save();try{draw(q.kind,q.w,q.h,q.at)}catch(e){err.push(k.id+' '+q.kind+': '+e.message)}g.restore()});document.getElementById('e').textContent=err.join('\\n')||'誤りなし '+C.width+'x'+C.height;document.title='END'})
</script>'''
L = [dict(kind=K, w=size[K][0], h=size[K][1], at=(2 if n % 2 else 1) if len(works[i]['stops']) > 2 else 0, k={**works[i], 'look': i, **{c: int(works[i][c], 16) for c in ('lamp', 'line', 'deep')}}) for n, i in enumerate(ids) for K in kinds]
page = page.replace('FUNCS', F).replace('SCALE', str(S)).replace('LIST', json.dumps(L, ensure_ascii=False)).replace('COLS', str(cols)).replace('FONT', font)
rows = [L[i:i + cols] for i in range(0, len(L), cols)]; W = int(max(sum(q['w'] + 8 for q in r) for r in rows) * S); H = int(sum(max(q['h'] + 8 for q in r) for r in rows) * S)
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    p = pathlib.Path(t) / 'p.html'; p.write_text(page, encoding='utf-8'); pathlib.Path(out).with_suffix('.html').write_text(page, encoding='utf-8')
    base = [r'C:\Program Files\Google\Chrome\Application\chrome.exe', '--headless=new', '--disable-gpu', f'--user-data-dir={t}/u', f'--window-size={W},{H + 60}', '--virtual-time-budget=4000']
    subprocess.run([*base, f'--screenshot={pathlib.Path(out).resolve()}', p.as_uri()], capture_output=True, timeout=60)
    d = subprocess.run([*base, '--dump-dom', p.as_uri()], capture_output=True, timeout=60).stdout.decode('utf-8', 'ignore'); m = re.search(r'<pre id="e"[^>]*>([^<]*)', d); print(out, m[1] if m and m[1] else '描けていない（読み替えた JS の構文を見る: ' + str(pathlib.Path(out).with_suffix('.html')) + '）')
