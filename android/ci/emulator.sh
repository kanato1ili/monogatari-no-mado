#!/usr/bin/env bash
# エミュレーターに入れて壁紙に設定し、ホーム画面を撮る。描画の中身は shots/ の画像を人が見て確かめる
set -eux
PART=${1:-screen}   # screen=画面の大きさ・消灯・操作 / works=残りの作品と設定画面。/ old=古い Android での開閉。別々のエミュレーターで同時に走らせる
rm -f shots/hung shots/started shots/works.txt
# エミュレーターが固まるか、途中で消えたら、台本ごと止める（apk.yml がもう一度だけやり直す）
adb() {
  local r=0; timeout 240 adb "$@" || r=$?
  if [ $r = 124 ] || { [ $r != 0 ] && [ -e shots/started ] && ! timeout 20 adb get-state >/dev/null 2>&1; }; then touch shots/hung; kill $$; fi
  return $r
}
pip install -q pillow --break-system-packages
mkdir -p shots
trap 'timeout 60 adb logcat -d -s Ginga:V AndroidRuntime:E chromium:W WallpaperService:W WallpaperManagerService:W > shots/logcat.txt; timeout 90 adb logcat -d -b all > shots/logcat-all.txt || true' EXIT

# エミュレーターごと落ちたときに原因をたどれるよう、動かしている側のメモリの残りと、エミュレーターの大きさを残す
host() { echo "$(date +%T) $1 空き $(free -m | awk 'NR==2{print $7}')MB エミュレーター $(ps -eo rss,comm | awk '/qemu/{s+=$1}END{print int(s/1024)}')MB" >> shots/host.txt; }
# GPU が無く描画がとても遅いので、絵が出るまで待つ（最長4分）。使い方: shot 名前
shot() {
  local t0=$SECONDS
  for i in $(seq 1 24); do
    host "$1"
    adb exec-out screencap -p > "shots/$1.png"
    if python3 ci/check.py "shots/$1.png"; then echo "$1: $((SECONDS - t0))秒以内に表示" >> shots/timing.txt; return 0; fi
    sleep 10
  done
  return 1
}
# 動き出すまで待つ（最長3分）
moving() {
  local t0=$SECONDS
  for i in $(seq 1 18); do
    sleep 5; adb exec-out screencap -p > "shots/$1-b.png"
    if python3 ci/check.py "shots/$1.png" "shots/$1-b.png"; then echo "$1: $((SECONDS - t0))秒以内に動いた" >> shots/timing.txt; return 0; fi
  done
  return 1
}
# 起動直後は接続が切れることがあるので、つながるまで繰り返す
for i in $(seq 1 10); do adb wait-for-device; adb root && sleep 3 && adb wait-for-device && [ "$(adb shell id -u | tr -d "\r")" = 0 ] && break; sleep 5; done
adb logcat -G 16M
# 起動直後の混雑が引くまで待つ（最長4分）
for i in $(seq 1 24); do l=$(adb shell cat /proc/loadavg | cut -d. -f1); [ "${l:-99}" -lt 4 ] && break; sleep 10; done

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell settings put global hidden_api_policy 1
# 落ちる直前まで残るよう、流しながらも記録する
timeout 2700 "$(command -v adb)" logcat -s Ginga:V AndroidRuntime:E chromium:W DEBUG:V > shots/logcat-live.txt 2>&1 &

if [ $PART = screen ]; then
adb shell am start -W -n jp.personal.ginga/.MainActivity
sleep 4
# はじめての案内。戻るボタンで閉じる
adb exec-out screencap -p > shots/0-guide.png
adb shell input keyevent BACK; sleep 2
adb exec-out screencap -p > shots/0-settings.png
adb shell input swipe 540 1900 540 500 300; sleep 2; adb exec-out screencap -p > shots/0-settings-b.png
adb shell input swipe 540 1900 540 300 300; sleep 2; adb exec-out screencap -p > shots/0-settings-c.png
adb shell input swipe 540 1900 540 300 300; sleep 2; adb exec-out screencap -p > shots/0-settings-d.png
adb shell wm size 1968x2184; sleep 6; adb exec-out screencap -p > shots/0-settings-wide.png; adb shell wm size reset; sleep 6

adb shell am instrument -w jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | tee shots/instrument.txt
touch shots/started
grep -q "OK (9 tests)" shots/instrument.txt
adb pull /sdcard/Android/data/jp.personal.ginga/files/. shots/widgets

adb shell input keyevent HOME
sleep 5
shot 1-home
moving 1-home

# 川を押す → なぞる → 2回押して発車
adb shell input tap 300 1500; sleep 2
adb exec-out screencap -p > shots/2-tap.png
adb shell input swipe 200 1000 850 1050 900; sleep 5
adb exec-out screencap -p > shots/3-drag.png
adb shell "input tap 540 1100 & input tap 540 1100; wait"; sleep 45
adb exec-out screencap -p > shots/4-double-tap.png

# 画面の大きさが変わる（折りたたみの開閉に相当）
adb shell wm size 1968x2184; sleep 10; adb shell input keyevent HOME; sleep 5
shot 5-fold7-main
moving 5-fold7-main
adb shell wm size 1248x1972; sleep 10; adb shell input keyevent HOME; sleep 5
shot 5b-fold8-cover
adb shell wm size 2448x1848; sleep 10; adb shell input keyevent HOME; sleep 5
shot 5c-fold8-main
moving 5c-fold8-main
adb shell wm size reset; sleep 25

# 画面を消して戻す
adb shell "run-as jp.personal.ginga sh -c 'rm -f cache/scene-*'"
adb shell input keyevent SLEEP; sleep 8
# 画面が消えている間に CPU を使っていないこと（10秒で1秒未満）
cpu() { adb shell 'for p in $(pgrep -f "jp.personal.ginga|webview"); do cat /proc/$p/stat; done' 2>/dev/null | awk '{s+=$14+$15} END{print s+0}'; }
c0=$(cpu); sleep 10; c1=$(cpu); echo "asleep cpu ticks: $c0 -> $c1" | tee shots/cpu.txt
[ "$c0" -gt 0 ] && [ $((c1 - c0)) -lt 100 ]
# 隠れている間は、壁紙の面へ何もつないでいないこと（つないだままだと、端末全体が固まることがある）
output() { adb logcat -d -s Ginga:I | grep -o 'output o[nf]*' | tail -1; }
[ "$(output)" = "output off" ]
adb shell run-as jp.personal.ginga ls cache | grep -q "^scene-.*jpg"   # 隠れる直前の景色が残っていること
adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 5
shot 6-resume
moving 6-resume
[ "$(output)" = "output on" ]

# 音を鳴らしたまま別のアプリを開いても、裏で CPU を使わないこと（10秒で0.5秒未満）
sound() { adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#chooseWork -e sound $1 jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep -q "OK (1 test)"; }
sound on; adb shell input keyevent HOME; sleep 70   # 起動し直して読み込み終わるまで
c0=$(cpu); sleep 10; c1=$(cpu); echo "home cpu ticks: $c0 -> $c1" | tee -a shots/cpu.txt
[ $((c1 - c0)) -gt 50 ]   # 壁紙が動いていること（外れていたら、裏の測定に意味がない）
adb shell am start -W -a android.settings.SETTINGS; sleep 10
c0=$(cpu); sleep 10; c1=$(cpu); echo "other app cpu ticks: $c0 -> $c1" | tee -a shots/cpu.txt
[ "$c0" -gt 0 ] && [ $((c1 - c0)) -lt 50 ]
sound off; adb shell input keyevent HOME; sleep 70

# 隠れている間に大きさが変わっても、すぐ戻っても、絵が出て動くこと
adb shell am start -W -a android.settings.SETTINGS; sleep 4
adb shell wm size 1968x2184; sleep 6; [ "$(output)" = "output off" ]
adb shell input keyevent HOME; sleep 8; shot 6s-hidden-size; moving 6s-hidden-size
adb shell wm size reset; sleep 25
for gap in 0.3 0.7 0.9 1.2; do
  adb shell "am start -W -a android.settings.SETTINGS; sleep $gap; input keyevent HOME"; sleep 6
  shot 6q-gap$gap; moving 6q-gap$gap
done

# 大きさの切り替えの直後に画面を消しても、点けたら動き出すこと（間隔を変えて4回）
for gap in 0 0 0 1 3 7; do
  adb shell wm size 2448x1848; sleep 6
  adb shell wm size reset; sleep $gap
  adb shell input keyevent SLEEP; sleep 6
  adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 5
  shot 6x-gap$gap
  moving 6x-gap$gap
  adb logcat -d -s Ginga:W | grep "picture:" | tail -4 || true
done
# 出力先との接続が切れていないこと（切れると黒いまま・止まったままになる）
adb logcat -d | grep -c 'has no connected producer' | tee shots/broken.txt || true
[ "$(cat shots/broken.txt)" -lt 20 ]

# 操作盤のボタンと同じ合図で、蝎の火へ・車窓へ切り替わること
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.GO --ei n 3; sleep 60
adb logcat -d -s Ginga:I | grep 'ginga:stop=3'
shot 6c-scorpion
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.VIEW --ei n 2; sleep 25
shot 6d-window
adb shell run-as jp.personal.ginga cat shared_prefs/wall.xml | grep 'viewCover">window'

# 傾けると景色が動くこと（絵は人が見る）。センサーは、画面を消している間は使わない
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.VIEW --ei n 0; sleep 20
adb exec-out screencap -p > shots/a-tilt-0.png
adb emu sensor set acceleration 4:8:4; sleep 4; adb exec-out screencap -p > shots/a-tilt-1.png
adb emu sensor set acceleration -4:8:4; sleep 4; adb exec-out screencap -p > shots/a-tilt-2.png
adb emu sensor set acceleration 0:9.8:0
adb logcat -d -s Ginga:I | grep 'tilt sensor' | tee shots/tilt.txt
grep -q 'tilt sensor true' shots/tilt.txt; grep -q 'tilt sensor false' shots/tilt.txt

# 電池: 25%で画質を下げ、12%で1枚の絵にして止まり、充電で動き出すこと
adb logcat -c
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 25; sleep 15
adb logcat -d -s Ginga:I | grep 'power THRIFT'
adb shell dumpsys battery set level 12; sleep 40
adb logcat -d -s Ginga:I | grep 'power STILL'; adb logcat -d -s Ginga:I | grep 'ginga:drawn.* still'
c0=$(cpu); sleep 10; c1=$(cpu); echo "still cpu ticks: $c0 -> $c1" | tee -a shots/cpu.txt
[ "$c0" -gt 0 ] && [ $((c1 - c0)) -lt 60 ]
shot b-still
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.GO --ei n 4; sleep 40
adb logcat -d -s Ginga:I | grep 'ginga:stop=4'
shot b-still-go
adb shell wm size 1968x2184; sleep 10; adb shell input keyevent HOME; sleep 30
shot b-still-main
adb shell wm size reset; sleep 25
adb shell dumpsys battery reset; sleep 15
adb logcat -d -s Ginga:I | grep 'power NORMAL'
shot b-charged
moving b-charged

# 描画プロセスをわざと落とし、自動で作り直されて絵が戻ること
adb shell 'pkill -9 -f "sandboxe[d]_process"' || true
# 作り直している間に押した操作も、戻ってから効くこと
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.GO --ei n 1
sleep 12
adb logcat -d -s Ginga:W | grep "描画プロセスが終了"
# 作り直す間は、隠れる直前の景色で覆うこと
adb logcat -d -s Ginga:I | sed -n '/描画プロセスが終了/,$p' > shots/recover.txt
grep 'hold picture=true' shots/recover.txt; grep 'fresh load: 描画係' shots/recover.txt
shot 7-recovered
moving 7-recovered
adb logcat -d -s Ginga:I | grep 'ginga:stop=1'

fi

if [ $PART = works ]; then
adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#setWallpaperAndChangeLoad jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep "OK (1 test)"
touch shots/started; sleep 15
# 残りの作品も、1つずつ選んで絵が出て動くこと
WORKS="tanabata urashima snowqueen kaitei senya ningyo alice ukishima yodaka kumonoito saiyuki nutcracker icarus jack ibarahime takarajima hakugei getsusekai chitei taketori peterpan"
for w in $WORKS; do
  adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#chooseWork -e work $w -e load $([ $w = kaitei ] && echo 5 || echo 1) jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep -q "OK (1 test)"
  adb logcat -c; adb shell input keyevent HOME
  for i in $(seq 1 30); do sleep 4; adb logcat -d -s Ginga:I | grep -q 'ginga:drawn' && break; done
  shot 8-$w
  moving 8-$w
  adb logcat -d -s AndroidRuntime:E Ginga:I >> shots/works.txt
done
# 操作盤の「次の物語」を続けて3回（ピーター・パン → 四季浮島 → 銀河鉄道の夜 → 竹取物語）
adb logcat -c
for i in 1 2 3; do adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.STORY --ei n 1; done
for i in $(seq 10 40); do adb exec-out screencap -p > shots/veil-$i.png; done
# 最後に選んだ作品が読み込まれ、描かれて、幕が外れるまで
for i in $(seq 1 45); do sleep 4; adb logcat -d -s Ginga:I > shots/story-now.txt; grep -q 'veil off' shots/story-now.txt && grep -q 'ginga:drawn' shots/story-now.txt && break; done
adb logcat -d -s Ginga:I | tee shots/story.txt | grep -q 'load taketori.html'
grep -q 'veil off' shots/story.txt; grep -q 'ginga:drawn' shots/story.txt
# 新しい作品が描けてから幕が外れること（先に外れると、黒い画面が見える）
# ただし試験機が混んで90秒を超えたときは、アプリが時間切れで幕を外す（決めたとおりの動き）。そのときは順番を問わない
python3 ci/veil.py shots/story.txt
adb shell run-as jp.personal.ginga cat shared_prefs/wall.xml | tee shots/story.xml | grep -q '>taketori<'
shot 8-story-next
moving 8-story-next
adb shell am broadcast -n jp.personal.ginga/.ControlWidget -a jp.personal.ginga.STORY --ei n -1; sleep 40
adb shell run-as jp.personal.ginga cat shared_prefs/wall.xml | grep -q '>ginga<'
adb logcat -c
adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#chooseWork -e work peterpan jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep -q "OK (1 test)"
# つくった物語も、壁紙として出て動くこと
# 試験の道具は、始めと終わりにアプリを止める。10秒以内に2回止まると、Android が標準の壁紙へ戻してしまう。
# 止まる前に出た古い知らせを拾わないよう、記録を消してから、つながり直して描けるまで待つ
adb logcat -c
for i in $(seq 1 30); do sleep 4; adb logcat -d -s Ginga:I | grep -q 'ginga:drawn' && break; done
sleep 12
adb logcat -c
adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#chooseWork -e work mytest -e mix kaitei,senya,urashima,ningyo jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep -q "OK (1 test)"
adb shell input keyevent HOME
for i in $(seq 1 30); do sleep 4; adb logcat -d -s Ginga:I | grep -q 'ginga:drawn' && break; done
shot 8-mix
moving 8-mix
adb logcat -d -s AndroidRuntime:E Ginga:I >> shots/works.txt
# 物語メーカーの画面（見本が描かれるまで待つ）
adb logcat -c
adb root; sleep 3; adb wait-for-device
adb shell am start -W -n jp.personal.ginga/.MakerActivity
for i in $(seq 1 30); do sleep 4; adb logcat -d -s Ginga:I | grep -q 'maker.*ginga:drawn' && break; done
adb logcat -d -s Ginga:I | grep 'maker.*ginga:drawn'
sleep 5; adb exec-out screencap -p > shots/9-maker.png
adb shell input swipe 540 2100 540 1300 300; sleep 3; adb exec-out screencap -p > shots/9-maker-b.png
adb shell input swipe 540 2100 540 1100 300; sleep 3; adb exec-out screencap -p > shots/9-maker-c.png
adb shell input keyevent BACK; sleep 2
adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#chooseWork -e work peterpan jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | grep -q "OK (1 test)"
# 設定画面の色が作品に合わせて変わること（最後に選んだピーター・パン）
adb shell am start -W -n jp.personal.ginga/.MainActivity; sleep 4
adb exec-out screencap -p > shots/9-settings-peterpan.png
fi

if [ $PART = old ]; then
adb shell am instrument -w -e class jp.personal.ginga.SetWallpaperTest#setWallpaperAndChangeLoad jp.personal.ginga.test/androidx.test.runner.AndroidJUnitRunner | tee shots/instrument.txt
touch shots/started; grep -q "OK (1 test)" shots/instrument.txt
adb shell settings put global hide_error_dialogs 1   # 試験機が遅くてホームアプリに出る「応答していません」を隠す
adb shell dumpsys package com.google.android.webview | grep versionName | tee shots/webview.txt || true
adb shell input keyevent HOME; sleep 15
shot o-home
moving o-home
for s in 1968x2184 1248x1972 2448x1848; do
  adb shell wm size $s; sleep 10; adb shell input keyevent HOME; sleep 5
  shot o-$s
  moving o-$s
done
adb shell wm size reset; sleep 3
adb shell input keyevent SLEEP; sleep 6
adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 5
shot o-resume
moving o-resume
# 窓が閉じられたあとの作り直しを本当に通り、しかも繰り返していないこと（大きさの変更は4回）
adb logcat -d -s Ginga:I | grep -c 'window closed, remake' | tee shots/closed.txt
[ "$(cat shots/closed.txt)" -le 12 ]
adb logcat -d | grep -c 'has no connected producer' | tee shots/broken.txt || true
[ "$(cat shots/broken.txt)" -lt 20 ]
fi

adb shell dumpsys wallpaper | grep -i "ginga" | head -5
adb shell pidof jp.personal.ginga
(cat shots/works.txt || true; adb logcat -d -s AndroidRuntime:E Ginga:I) | tee shots/errors.txt
# 落ちたのがこのアプリのときだけ失敗にする（電池の残量を変えると、エミュレーターの SystemUI が自分で落ちることがある）
! grep -E "Process: jp\.personal\.ginga|できませんでした|js ERROR" shots/errors.txt
