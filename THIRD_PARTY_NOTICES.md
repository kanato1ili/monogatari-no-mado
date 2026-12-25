# 同梱している、ほかの人の作品

同梱している次の2つは、このリポジトリの MIT License ではなく、それぞれのライセンスに従います。

## three.js r128

- 場所: `android/app/vendor/three.min.js`
- 配布元: https://threejs.org/
- MIT License

```
The MIT License

Copyright © 2010-2021 three.js authors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Zen Antique

- 場所: `android/app/src/main/assets/zen-antique.ttf`（使う文字だけを抜き出したもの）
- 配布元: https://github.com/googlefonts/zen-antique
- SIL Open Font License 1.1。全文は `android/app/src/main/assets/zen-antique-OFL.txt`
- 書体だけを単独で売ることはできません。改変した書体を配るときも、同じライセンスにする必要があります。

## APK に組み込まれるもの

ファイルとしては同梱していませんが、ビルドすると次の部品が APK に入ります。どちらも Apache License 2.0（https://www.apache.org/licenses/LICENSE-2.0）です。

- AndroidX（core-ktx、appcompat など）と Material Components for Android（Google）
- Kotlin 標準ライブラリ（JetBrains）
