"""6場面と、指定した場面の他の視点を1枚に並べる: python tools/sheet.py 作品 出力.png [--other 0,3] [--tall]"""
import argparse, pathlib, subprocess, sys, tempfile
a = argparse.ArgumentParser(); a.add_argument('work'); a.add_argument('out'); a.add_argument('--other', default=''); a.add_argument('--only', default='0,1,2,3,4,5'); a.add_argument('--tall', action='store_true'); a = a.parse_args()
t = pathlib.Path(tempfile.mkdtemp()); S = str(pathlib.Path(__file__).with_name('shot.py')); fs = []
def go(views, stops, size, sub):
    p = subprocess.run([sys.executable, S, a.work, str(t / sub), '--views', views, '--stops', stops, '--size', size], capture_output=True, text=True, encoding='utf-8')
    e = [l for l in p.stdout.splitlines() if not l.startswith('ok')]; print('\n'.join(e[:12]), p.stderr[-600:])
    return [t / sub / f'{v}-{s}.png' for s in stops.split(',') for v in views.split(',')]
if a.only: fs += go('shore', a.only, '1000x640', 'a')
if a.other: fs += go('front,window,air', a.other, '1000x640', 'b')
fs = [f for f in fs if f.exists()]
if fs:
    n, inp = len(fs), sum([['-i', str(f)] for f in fs], [])
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', *inp, '-filter_complex', ''.join(f'[{i}]scale=660:-1[s{i}];' for i in range(n)) + ''.join(f'[s{i}]' for i in range(n)) + f'xstack=inputs={n}:fill=black:layout=' + '|'.join('+'.join(['w0'] * (i % 3)) .replace('', '', 1) + ('0' if i % 3 == 0 else '') + '_' + ('+'.join(['h0'] * (i // 3)) if i // 3 else '0') for i in range(n)) if n > 1 else 'null', a.out], check=True)
    print('sheet', n)
