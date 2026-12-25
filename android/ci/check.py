"""画面の写しに黒い所が残っていないこと、2枚の間に動きがあることを確かめる。使い方: check.py 画像 [もう1枚]"""
import sys
from PIL import Image, ImageChops, ImageStat

def body(p):  # 上下の時計・アイコンを避け、中央だけ見る
    im = Image.open(p).convert("RGB")
    w, h = im.size
    return im.crop((w // 10, h // 5, w * 9 // 10, h * 7 // 10))

a = body(sys.argv[1])
# アイコンの色に惑わされないよう、「ほぼ黒・無地の紺」の割合で見る。右端だけ黒い（大きさが追いついていない）場合も落とす
def dark(im):
    im = im.resize((60, 60))
    px = [im.getpixel((x, y)) for x in range(60) for y in range(60)]
    return sum(1 for r, g, b in px if r <= 8 and g <= 12 and b <= 24) / len(px)

w, h = a.size
parts = [dark(a.crop((w * i // 4, 0, w * (i + 1) // 4, h // 2))) for i in range(4)]
print(sys.argv[1], "空の暗い割合(左から)", [round(x, 2) for x in parts])
if max(parts) > 0.6:
    sys.exit("絵が出ていない所があります")
if len(sys.argv) > 2:
    b = body(sys.argv[2])
    d = max(ImageStat.Stat(ImageChops.difference(a, b)).mean)
    print("2枚の差", round(d, 2))
    if d < 0.3:
        sys.exit("動いていません")
