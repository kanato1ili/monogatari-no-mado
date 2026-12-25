"""GPU を使う計測と撮影を1つずつにする（並行で動かすと、計測の値が狂う）。来た順に通す"""
import contextlib, os, pathlib, tempfile, time
@contextlib.contextmanager
def gpu(wait=2400):
    d = pathlib.Path(tempfile.gettempdir()); f = d / 'ginga-gpu.lock'; t = time.time()
    me = d / f'ginga-gpu.{int(t * 1000):015d}.{os.getpid()}.wait'; me.touch(); beat = t
    def first():
        for p in sorted(d.glob('ginga-gpu.*.wait')):
            if p == me: return True
            try:
                if time.time() - p.stat().st_mtime < 20: return False   # 前に生きている人がいる
                p.unlink()                                              # 途中で止められた人の札
            except OSError: pass
        return True
    try:
        while True:
            if time.time() - beat > 4:
                beat = time.time()
                try: me.touch()
                except OSError: pass
            try:
                if first(): h = os.open(f, os.O_CREAT | os.O_EXCL | os.O_WRONLY); break
            except (FileExistsError, PermissionError):
                try:
                    if time.time() - f.stat().st_mtime > 420: f.unlink()   # 途中で止められた計測の残り
                except OSError: pass
            if time.time() - t > wait: raise SystemExit('ほかの計測が終わりません')
            time.sleep(.25)
    finally:
        try: me.unlink(missing_ok=True)
        except OSError: pass
    try: yield
    finally: os.close(h); f.unlink(missing_ok=True)
