package jp.personal.ginga

import android.app.PendingIntent
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast

/** ホームに置ける操作盤の種類。どれも同じ作品・同じ停車場を映し、いっしょに変わる */
enum class Panel(val provider: Class<out ControlWidget>, val layout: Int, val label: String, val minW: Float, val minH: Float) {
    CONTROL(ControlWidget::class.java, R.layout.widget, "場面・視点・物語", 200f, 60f),
    CLOCK(ClockWidget::class.java, R.layout.widget_clock, "時計と物語", 200f, 80f),
    STORY(StoryWidget::class.java, R.layout.widget_story, "物語の切り替え", 110f, 40f),
    GO(GoWidget::class.java, R.layout.widget_go, "次の場面へ", 40f, 40f),
    FULL(FullWidget::class.java, R.layout.widget_full, "全部入り", 200f, 140f),
    SCENE(SceneWidget::class.java, R.layout.widget_scene, "場面と視点", 160f, 48f),
    DATE(DateWidget::class.java, R.layout.widget_date, "日付と時刻", 100f, 40f),
    PLACE(PlaceWidget::class.java, R.layout.widget_place, "いまの場面", 100f, 30f);   // 見るだけ。押しどころは無い

    /** その部品がある種類か（無い部品へ書き込むと、ホームで操作盤ごと表示されなくなる） */
    val hasGo get() = this == CONTROL || this == CLOCK || this == GO || this == FULL
    val hasStory get() = this == CONTROL || this == CLOCK || this == STORY || this == FULL
    val hasTime get() = this == CLOCK || this == FULL || this == DATE
    val hasScenes get() = this == CONTROL || this == FULL || this == SCENE
}

class ClockWidget : ControlWidget() { override val kind get() = Panel.CLOCK }
class StoryWidget : ControlWidget() { override val kind get() = Panel.STORY }
class GoWidget : ControlWidget() { override val kind get() = Panel.GO }
class FullWidget : ControlWidget() { override val kind get() = Panel.FULL }
class SceneWidget : ControlWidget() { override val kind get() = Panel.SCENE }
class DateWidget : ControlWidget() { override val kind get() = Panel.DATE }
class PlaceWidget : ControlWidget() { override val kind get() = Panel.PLACE }

/** ホームに置く操作盤。絵柄は選んでいる作品に合わせて変わる。押すと、動いている壁紙へ出発や視点の切り替えを伝える */
open class ControlWidget : AppWidgetProvider() {
    protected open val kind get() = Panel.CONTROL

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { update(c, m, kind, it) }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = update(c, m, kind, id)

    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            GO -> tell(c) { GingaWallpaper.command("go(${i.getIntExtra(ARG, NEXT)})") }
            VIEW -> Settings.VIEWS.getOrNull(i.getIntExtra(ARG, 0))?.let { v -> tell(c) { GingaWallpaper.setView(v) } }
            STORY -> tell(c) {
                Settings.step(Settings.prefs(c), i.getIntExtra(ARG, 1))
                show(c, stop = 0)
            }
            else -> super.onReceive(c, i)
        }
    }

    private fun tell(c: Context, send: () -> Unit) {
        if (WallpaperManager.getInstance(c).wallpaperInfo?.packageName == c.packageName) send()
        else Toast.makeText(c.applicationContext, R.string.widget_no_wallpaper, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val GO = "jp.personal.ginga.GO"
        private const val VIEW = "jp.personal.ginga.VIEW"
        private const val STORY = "jp.personal.ginga.STORY"
        private const val ARG = "n"
        private const val FADE = 560L   // res/anim/widget_in・out の長さより少し長く
        private const val NEXT = -1
        private val STOPS = listOf(R.id.stop0, R.id.stop1, R.id.stop2, R.id.stop3, R.id.stop4, R.id.stop5)
        private val VIEWS = listOf(R.id.w_shore, R.id.w_front, R.id.w_window, R.id.w_air)
        private var at = 0
        private var view = 0
        private var work = ""
        private val main = Handler(Looper.getMainLooper())
        private var drawnAt = -FADE
        private val side = HashMap<Int, Int>()   // 操作盤ごとに、いま表に出ている絵（0 か 1）
        private var shown = false   // このプロセスで一度でも壁紙の状態を描いたか（前の絵がホームに残っていることがある）

        /** 汽車が着いた駅や視点が変わったら、灯の位置を描き直す */
        fun show(c: Context, stop: Int = at, viewName: String? = null) {
            val v = viewName?.let { Settings.VIEWS.indexOf(it) } ?: view
            val id = Settings.work(Settings.prefs(c)).page   // つくった物語は、直しても id が同じなので
            if (shown && stop == at && v == view && id == work) return
            work = id
            shown = true
            at = stop.coerceIn(0, STOPS.size - 1)
            view = v.coerceIn(0, VIEWS.size - 1)
            // 作品と停車場は続けて変わるので1回にまとめ、前の動きが終わってから次を渡す（途中で替えると絵が飛ぶ）
            main.removeCallbacksAndMessages(null)
            val app = c.applicationContext
            main.postDelayed({
                drawnAt = SystemClock.uptimeMillis()
                val m = AppWidgetManager.getInstance(app)
                for (kind in Panel.entries) m.getAppWidgetIds(ComponentName(app, kind.provider)).forEach { update(app, m, kind, it) }
            }, (drawnAt + FADE - SystemClock.uptimeMillis()).coerceIn(40, FADE))
        }

        private fun update(c: Context, m: AppWidgetManager, kind: Panel, id: Int) {
            val o = m.getAppWidgetOptions(id)
            val next = 1 - (side[id] ?: 1)
            side[id] = next
            // Fold はカバーとメインで大きさが違うので、それぞれの大きさの絵を渡す
            @Suppress("DEPRECATION")
            val sizes = if (Build.VERSION.SDK_INT >= 31) o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) else null
            if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
                val all = sizes.distinct().take(8)
                m.updateAppWidget(id, RemoteViews(all.associateWith { views(c, it.width, it.height, all.size, side = next, kind = kind) }))
            } else {
                fun dp(key: String, or: Int) = (o.getInt(key, 0).takeIf { it > 0 } ?: or).toFloat()
                val tall = views(c, dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, kind.minW.toInt()), dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110), 2, side = next, kind = kind)
                val wide = views(c, dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, kind.minW.toInt()), dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110), 2, side = next, kind = kind)
                m.updateAppWidget(id, RemoteViews(wide, tall))
            }
        }

        fun views(c: Context, w: Float, h: Float, share: Int = 1, k: Work = Settings.work(Settings.prefs(c)), side: Int = 0, kind: Panel = Panel.CONTROL) = RemoteViews(c.packageName, kind.layout).apply {
            setImageViewBitmap(if (side == 0) R.id.art0 else R.id.art1, WidgetArt.draw(c, kind, k, w.coerceAtLeast(kind.minW), h.coerceAtLeast(kind.minH), at, view, share))
            setDisplayedChild(R.id.art, side)
            fun bind(id: Int, action: String, n: Int) {
                val intent = Intent(action).setComponent(ComponentName(c, ControlWidget::class.java)).putExtra(ARG, n)
                setOnClickPendingIntent(
                    id,
                    PendingIntent.getBroadcast(c, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
            }
            if (kind == Panel.PLACE) setContentDescription(R.id.art, "いまの場面、" + k.stops[at.coerceIn(0, k.stops.size - 1)])
            if (kind.hasGo) {
                setContentDescription(R.id.go, "次の場面へ（${k.go}）")
                bind(R.id.go, GO, NEXT)
            }
            if (kind.hasStory) {
                bind(R.id.story_prev, STORY, -1)
                bind(R.id.story_next, STORY, 1)
            }
            if (kind.hasTime) {   // 時計と日付は、押しても何も起きない（誤って触れてもアプリを開かない）
                setTextColor(if (side == 0) R.id.time0 else R.id.time1, k.line or (0xFF shl 24))
                setTextColor(if (side == 0) R.id.date0 else R.id.date1, k.lamp or (0xFF shl 24))
            }
            if (kind.hasScenes) {
                // 場面の数だけ押しどころを残す（残りは詰めて、絵の印と位置を合わせる）
                STOPS.forEachIndexed { n, id ->
                    setViewVisibility(id, if (n < k.stops.size) View.VISIBLE else View.GONE)
                    if (n < k.stops.size) { setContentDescription(id, "場面、" + k.stops[n]); bind(id, GO, n) }
                }
                VIEWS.forEachIndexed { n, id -> setContentDescription(id, "視点、" + k.views[n]); bind(id, VIEW, n) }
            }
        }
    }
}
