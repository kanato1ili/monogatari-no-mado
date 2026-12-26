package jp.personal.ginga

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class SetWallpaperTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext

    /** 設定が main.js に渡る形へ正しく変わるか */
    @Test
    fun settingsToJson() {
        val p = ctx.getSharedPreferences("test", Context.MODE_PRIVATE)
        p.edit().clear().commit()
        JSONObject(Settings.toJson(p, 1080, 2520, powerSave = false, sound = false)).run {
            assertEquals("shore", getString("view"))
            assertEquals(60, getInt("fps"))
            assertEquals(-1, getInt("stop"))
            assertEquals(75.0, getDouble("every"), 0.0)
            assertEquals(0.0, getDouble("sound"), 0.0)
        }
        assertEquals("ginga.html?app&q=5#wallpaper", Settings.page(p))
        JSONObject(Settings.toJson(p, 1080, 2520, powerSave = false, sound = false, power = Settings.Power.STILL)).run {
            assertEquals(.45, getDouble("tilt"), 0.0)
            assertTrue(getBoolean("clock") && getBoolean("still") && !getBoolean("eco"))
            assertEquals(0.0, getDouble("shade"), 0.0)
        }
        p.edit().putString("viewCover", "window").putString("viewMain", "front").putString("load", "2").putString("work", "alice")
            .putString("stop", "4").putString("speed", "0.5").putInt("volume", 80).commit()
        JSONObject(Settings.toJson(p, 1248, 1972, powerSave = false, sound = true)).run {
            assertEquals("window", getString("view"))
            assertEquals(30, getInt("fps"))
            assertEquals(4, getInt("stop"))
            assertEquals(0.5, getDouble("speed"), 0.0)
            assertEquals(0.8, getDouble("sound"), 0.0)
        }
        assertEquals("alice.html?app&q=2#wallpaper", Settings.page(p))
        p.edit().putString("load", "10").commit()
        JSONObject(Settings.toJson(p, 2448, 1848, powerSave = true, sound = true)).run {
            assertEquals("front", getString("view"))
            assertEquals(30, getInt("fps"))
        }
        // アイコンの後ろの影。3.2 までの「下半分」(2) は、見た目を変えずに「下」の70%へ移る
        fun shade() = JSONObject(Settings.toJson(p, 1080, 2520, powerSave = false, sound = false)).run { listOf(getInt("shadeLow"), getInt("shadeHigh"), (getDouble("shade") * 100).roundToInt()) }
        for ((at, want) in listOf("0" to listOf(0, 0, 0), "1" to listOf(32, 0, 50), "2" to listOf(70, 0, 50), "3" to listOf(32, 34, 50), "4" to listOf(0, 34, 50))) {
            p.edit().putString("shadeAt", at).commit()
            assertEquals(at, want, shade())
        }
        p.edit().putString("shadeAt", "2").commit()
        Settings.tidy(p)
        assertEquals("1", Settings.text(p, "shadeAt", ""))
        assertEquals(listOf(70, 0, 50), shade())
        p.edit().putString("shadeAt", "3").putInt("shadeLow", 55).putInt("shadeHigh", 20).putInt("shade", 80).commit()
        assertEquals(listOf(55, 20, 80), shade())
        // 1.0 の頃の設定と、知らない値
        for ((old, new) in listOf("low" to 2, "mid" to 5, "high" to 9, "99" to 10, "?" to 5)) {
            p.edit().putString("load", old).commit()
            assertEquals(new, Settings.load(p))
        }
    }

    /** どの作品も、大きく広げた4つの大きさの合計が、ホームへ渡せる上限（画面1.5枚分）に収まること */
    @Test
    fun widgetFitsLimit() {
        val m = ctx.resources.displayMetrics
        for (k in Works.all) for (kind in Panel.entries) {
            val total = listOf(340f to 700f, 700f to 300f, 680f to 520f, 520f to 680f).sumOf { (w, h) -> WidgetArt.draw(ctx, kind, k, w, h, 0, 0, 4).byteCount }
            assertTrue("${k.id} $kind $total", total < m.widthPixels * m.heightPixels * 4 * 1.5)
        }
    }

    /** 操作盤が崩れずに描けるか（画像は人が見る） */
    @Test
    fun drawWidget() = ins.runOnMainSync {
        val d = ctx.resources.displayMetrics.density
        for ((n, k) in Works.all.withIndex()) for ((kind, wd, hd) in listOf(Triple(Panel.CONTROL, 360, 110), Triple(Panel.CLOCK, 360, 150), Triple(Panel.STORY, 340, 76), Triple(Panel.GO, 76, 76), Triple(Panel.FULL, 360, 200), Triple(Panel.SCENE, 360, 76), Triple(Panel.DATE, 220, 76), Triple(Panel.PLACE, 340, 56))) {
            val v = ControlWidget.views(ctx, wd.toFloat(), hd.toFloat(), 1, k, kind = kind).apply(ctx, FrameLayout(ctx))
            val w = (wd * d).toInt()
            val h = (hd * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            // 出発の輪のあたり（輪の無い種類は全体）に、灯の色が見えていること（透明なままになっていないか）
            val lit = ((if (kind.hasGo) w * 3 / 4 else 0) until w).sumOf { x -> (h / 3 until h * 5 / 6).count { Color.alpha(bmp.getPixel(x, it)) > 200 } }
            if (kind.hasScenes) assertEquals(k.stops.size, listOf(R.id.stop0, R.id.stop1, R.id.stop2, R.id.stop3, R.id.stop4, R.id.stop5).count { v.findViewById<View>(it).visibility == View.VISIBLE })
            if (kind != Panel.DATE) assertTrue("${k.id} $kind の絵が見えない $lit", lit > 20)
            // 時刻の文字は、ホームに付くまで入らない。部品と書式、場所があることを見る
            // 時計と日付のあたりを押しても、受け取る部品が無い（アプリが開かない）。次の場面へのボタンは受け取る
            fun takes(x: Float, y: Float) = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0).let { e -> v.dispatchTouchEvent(e).also { e.recycle() } }
            if (kind.hasTime) {
                val right = if (kind == Panel.CLOCK) w - 88 * d else w.toFloat()   // 時計つきは、右端の88dpがボタン
                val low = if (kind == Panel.DATE) h * .98f else if (kind == Panel.FULL) h * .39f else h * .49f
                for (x in 1..9) for (y in 1..5) assertFalse("$kind の時計が押せる $x,$y", takes(right * x / 10, low * y / 5))
            }
            if (kind == Panel.PLACE) {   // 見るだけの種類は、どこを押しても何も受け取らない
                for (x in 1..9) for (y in 1..5) assertFalse("$kind が押せる $x,$y", takes(w * x / 10f, h * y / 6f))
            }
            if (kind.hasGo) assertTrue("$kind の次へのボタンが押せない", takes(w - minOf(w, h, (88 * d).toInt()) / 2f, h * .7f))
            if (kind.hasTime) for ((id, f) in listOf(R.id.time0 to "H:mm", R.id.time1 to "H:mm", R.id.date0 to "M月d日 EEEE", R.id.date1 to "M月d日 EEEE")) v.findViewById<android.widget.TextClock>(id).let {
                assertEquals(f, it.format24Hour.toString())
                assertTrue("${k.id} $kind の時計に場所が無い", id == R.id.time1 || id == R.id.date1 || it.width > 0 && it.height > 0)   // 裏の1枚は並べられない
            }
            File(ctx.getExternalFilesDir(null), "widget-${kind.name.lowercase()}-$n-${k.id}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** 物語が替わると、置いてある操作盤が別の作品の絵へ溶け合って替わること */
    @Test
    fun widgetCrossfades() = ins.runOnMainSync {
        val box = FrameLayout(ctx)
        val v = ControlWidget.views(ctx, 360f, 110f, 1, Works["taketori"], 0).apply(ctx, box)
        val flip = v.findViewById<android.widget.ViewFlipper>(R.id.art)
        assertEquals(0, flip.displayedChild)
        ControlWidget.views(ctx, 360f, 110f, 1, Works["alice"], 1).reapply(ctx, v)
        assertEquals(1, flip.displayedChild)
        assertTrue(flip.getChildAt(0).animation != null && flip.getChildAt(1).animation != null)
        assertEquals("次の場面へ（落ちる）", v.findViewById<View>(R.id.go).contentDescription)
    }

    /** 見るだけの種類も、場面が進むと絵と読み上げが変わること */
    @Test
    fun placeFollows() = ins.runOnMainSync {
        val k = Works["taketori"]
        try {
            ControlWidget.show(ctx, stop = 1)
            val v = ControlWidget.views(ctx, 340f, 56f, 1, k, 0, Panel.PLACE).apply(ctx, FrameLayout(ctx))
            val flip = v.findViewById<android.widget.ViewFlipper>(R.id.art)
            assertEquals("いまの場面、" + k.stops[1], flip.contentDescription.toString())
            ControlWidget.show(ctx, stop = 2)
            ControlWidget.views(ctx, 340f, 56f, 1, k, 1, Panel.PLACE).reapply(ctx, v)
            assertEquals("いまの場面、" + k.stops[2], flip.contentDescription.toString())
            assertEquals(1, flip.displayedChild)
            fun art(id: Int) = (v.findViewById<android.widget.ImageView>(id).drawable as android.graphics.drawable.BitmapDrawable).bitmap
            assertFalse("場面が進んでも絵が同じ", art(R.id.art0).sameAs(art(R.id.art1)))
        } finally {
            ControlWidget.show(ctx, stop = 0)
        }
    }

    /** 物語の切り替えの幕（画像は人が見る） */
    @Test
    fun drawVeil() = ins.runOnMainSync {
        val v = Veil(ctx).apply { cover(Works["taketori"], Works["alice"]) }
        for ((i, s) in listOf(.35f to 0f, .8f to .3f, 1f to .8f, .5f to 1f).withIndex()) {
            val bmp = Bitmap.createBitmap(540, 1260, Bitmap.Config.ARGB_8888)
            Canvas(bmp).apply { drawColor(0xFF4A6070.toInt()); v.paint(this, 540f, 1260f, s.first, s.second, 3f + i) }
            File(ctx.getExternalFilesDir(null), "veil-$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** 時間が来たら次の作品へ。長く空いても進むのは1つだけ */
    @Test
    fun rotation() {
        val p = ctx.getSharedPreferences("test2", Context.MODE_PRIVATE)
        val hour = 3_600_000L
        val t = 1_800_000_000_000L
        p.edit().clear().putString("work", "taketori").putStringSet("favs", setOf("ginga", "taketori", "alice")).commit()
        assertEquals(null, Settings.turn(p, t))
        p.edit().putString("rotate", "60").putString("stop", "3").commit()
        assertEquals(hour, Settings.turn(p, t))
        assertEquals(1000L, Settings.turn(p, t + hour - 1000))
        assertEquals("taketori", Settings.work(p).id)
        assertEquals(hour, Settings.turn(p, t + hour * 5))
        assertEquals("alice", Settings.work(p).id)
        assertEquals("-1", Settings.text(p, "stop", ""))
        assertEquals(hour, Settings.turn(p, t + hour * 6))
        assertEquals("ginga", Settings.work(p).id)
        assertEquals(hour, Settings.turn(p, t))   // 時計が戻ったら数え直すだけ
        assertEquals("ginga", Settings.work(p).id)
    }

    /** つくった物語: しまう・選ぶ・直す・消す。壊れた記録でも落ちない */
    @Test
    fun recipes() {
        val p = ctx.getSharedPreferences("test3", Context.MODE_PRIVATE)
        p.edit().clear().commit()
        try {
            assertEquals("ginga", Settings.work(p).id)
            val r = Recipe("my1", Recipe.tidyTitle("  海の 汽車  "), Recipe.tidyWords("一行目\n\n二/行目"), "ginga", "kaitei", "alice", "senya", "ningyo")
            Works.save(p, r)
            Settings.choose(p, Works["my1"])
            val w = Settings.work(p)
            assertEquals(listOf("海の 汽車", "発車", "懐中時計", "ginga"), listOf(w.title, w.go, w.stops[0], w.look))
            assertEquals("一行目/二／行目", r.words)
            assertTrue(Settings.page(p), Settings.page(p).startsWith("mix.html?app&v=ginga&s=kaitei&f=alice&c=senya&n=ningyo&t=") && Settings.page(p).endsWith("&q=5#wallpaper"))
            assertEquals("my1", Settings.next(Works["ukishima"], emptySet())?.id)   // ローテーションにも並ぶ
            assertTrue(Settings.work(p) === w)
            // 前の版で6番目の場面に固定していた端末: つくった物語ではそのまま、5場面になった作品では「順にめぐる」へ
            p.edit().putString("stop", "5").commit()
            Settings.tidy(p)
            assertEquals("5", Settings.text(p, "stop", ""))
            p.edit().putString("work", "taketori").commit()
            Settings.tidy(p)
            assertEquals("-1", Settings.text(p, "stop", ""))
            Settings.choose(p, w)
            Works.save(p, r.copy(title = "夜の汽車"))
            assertEquals("夜の汽車", Settings.work(p).title)
            assertEquals(23, Works.all.size)
            Works.remove(p, "my1")
            assertEquals("ginga", Settings.work(p).id)
            p.edit().putString("mine", "[{こわれた").commit()
            assertEquals(22, Settings.work(p).let { Works.all.size })
        } finally {
            Works.sync(Settings.prefs(ctx))
        }
    }

    /** 作品を選ぶ。-e work <id> で呼ばれたときだけ働く（試験の台本 emulator.sh から使う） */
    @Test
    fun chooseWork() {
        InstrumentationRegistry.getArguments().getString("sound")?.let { Settings.prefs(ctx).edit().putBoolean("sound", it == "on").commit(); Thread.sleep(SETTLE); return }
        InstrumentationRegistry.getArguments().getString("mix")?.split(",")?.let { (v, s, f, c) -> Settings.work(Settings.prefs(ctx)); Works.save(Settings.prefs(ctx), Recipe("mytest", "混ぜた物語", "ひとつめの行/ふたつめの行", v, s, f, c, v)) }
        val id = InstrumentationRegistry.getArguments().getString("work") ?: return
        assertEquals(id, Works[id].id)
        Settings.prefs(ctx).edit().putString("work", id).putString("load", InstrumentationRegistry.getArguments().getString("load") ?: "1").putString("viewCover", "shore").putString("viewMain", "shore").commit()
        Thread.sleep(SETTLE)
    }

    /** 試験の始まりと終わりでアプリは落とされる。10秒以内に2回落ちると、Android が標準の壁紙に戻してしまう */
    private val SETTLE = 14_000L

    /** 確認画面を通さずに壁紙へ設定し、動いている最中に負荷と音を切り替える（作り直しで落ちないか） */
    @Test
    fun setWallpaperAndChangeLoad() {
        val wm = WallpaperManager.getInstance(ctx)
        val name = ComponentName(ctx, GingaWallpaper::class.java)
        ins.uiAutomation.adoptShellPermissionIdentity()
        try {
            WallpaperManager::class.java.getMethod("setWallpaperComponent", ComponentName::class.java).invoke(wm, name)
        } finally {
            // すぐ返す。借りたまま WebView が起動すると、通信状態を見る権限があると誤認し、返した後に落ちる
            ins.uiAutomation.dropShellPermissionIdentity()
        }
        Thread.sleep(15000)
        assertEquals(name, wm.wallpaperInfo?.component)
        val p = Settings.prefs(ctx)
        for (load in listOf("9", "5", "2")) {
            p.edit().putString("load", load).putBoolean("sound", load == "2").commit()
            Thread.sleep(8000)
        }
    }
}
