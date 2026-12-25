"""移植した作品の合否。全部「よし」になるまで直す（CPU だけで動く。約4分）
使い方: python tools/portcheck.py 作品"""
import concurrent.futures as C, json, pathlib, re, subprocess, sys
sys.stdout.reconfigure(encoding='utf-8'); R = pathlib.Path(__file__).parent.parent; w = sys.argv[1]; bad = []
def ok(name, good, why=''):
    print('よし' if good else 'だめ', name, '' if good else why, flush=True)
    if not good: bad.append(name)
h = (R / f'{w}.html').read_text(encoding='utf-8'); js = max(re.findall(r'<script>(.*?)</script>', h, re.S), key=len)
r = subprocess.run(['node', '--check', '-'], input=js.encode(), capture_output=True); ok('構文', r.returncode == 0, r.stderr.decode('utf-8', 'ignore')[:300])
ok('部品', h.count('<script src="shell.js"></script>') == 1 and "location.hash === '#wallpaper'" not in h, 'shell.js は1行で読み込む。中身を埋め込まない')
ok('外部の読み込み', not re.findall(r'https://(?!cdnjs\.cloudflare\.com/ajax/libs/three\.js/r128/three\.min\.js|fonts\.g)[^"\' )]+', h))
ok('時計', not re.search(r'Date\.now|new Date', js), 'Date を使わない')
ok('縦書き', 'vertical-rl' in h, '題と一節は縦書き'); ok('zoom', len(re.findall(r'zoom\(k, free\) \{ ([\w.]+) =', h)) == 1, 'zoom(k, free) { 変数 = … の形で1つだけ')
ok('用意', bool(re.search(r'\bready\b', js)) and 'Shell.' in js and bool(re.search(r'Shell\.(rush|turn)|\b(rush|turn)\(', js)), 'ready(i) と Shell.turn / Shell.rush を使う')
p = R / 'port' / f'{w}.json'
if p.exists():
    j = json.loads(p.read_text(encoding='utf-8')); n = int(re.search(r'\bstops: ?(\d+)', js)[1]) if re.search(r'\bstops: ?(\d+)', js) else -1
    ok('stops を数字で', n > 0, 'begin に stops: 5 のように数字で書く（試験が読む）'); ok('題', f"<title>{j['title']}</title>" in h, j['title']); ok('場面の名', len(j['stops']) == len(j['short']) == n and all(s in h for s in j['stops']), str([s for s in j['stops'] if s not in h]))
    ok('眺めの名', len(j['views']) == 4 and all(1 < len(v) <= 5 for v in j['views'])); ok('短い名', all(0 < len(s) <= 4 for s in j['short'])); ok('出発の言葉', 1 <= len(j['go']) <= 3); ok('色', all(re.fullmatch(r'[0-9A-F]{6}', j[k]) for k in ('lamp', 'line', 'deep')))
else: ok('port/<作品>.json', False, '無い')
def run(*a): return subprocess.run([sys.executable, *a], cwd=R, capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=400).stdout.strip()
with C.ThreadPoolExecutor(4) as e:
    n = e.submit(run, 'tools/links.py', '.', w); a, b, g = e.submit(run, 'tools/stuck.py', '.', w, '5'), e.submit(run, 'tools/stuck.py', '.', w, '5', 'ok'), e.submit(run, 'tools/greet.py', '.', w)
    for name, x in (('返事が来ない端末', a.result()), ('ふつうの端末', b.result())): ok(name, 'とどまり1' in x and '"誤り":[]' in x, x[-600:]); print('   ', x[-300:])
    x = run('tools/drawn.py', w); ok('知らせたとき絵が出ている', x.startswith('よし'), x[-300:])
    for name, m in (('連打と往復・着色器', []), ('連打と往復（並行に組める端末）', ['5', 'par'])): x = run('tools/mash.py', '.', w, *m); ok(name, '"着いた":true' in x and '"誤り":[]' in x, x[-600:]); print('   ', x[-300:])
    x = g.result(); ok('寄り引き', '"動かない":[],"ずれ":[],"誤り":[]' in x, x[-600:])
x = n.result(); late = [m for m in json.loads(x[x.index('{'):])['まとめて組んだコマ'] if m[0] > 3] if '{' in x else [[0, 99, '結果なし']]
ok('1コマに組む数', all(m[1] <= 3 for m in late) and '"誤り":[]' in x, x[-600:]); print('   ', x[-300:])
print('合格' if not bad else '不合格 ' + '・'.join(bad)); sys.exit(bool(bad))
