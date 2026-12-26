package jp.personal.ginga

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** 壁紙の設定。設定画面（MainActivity）と壁紙（GingaWallpaper）で共有する */
object Settings {
    const val FILE = "wall"

    /** 傾きの強さの初期値（ひかえめ） */
    const val TILT = 0.45

    /** アイコンの後ろの影の範囲（画面の高さに対する%）の初期値。3.2 までの「下の段」「下半分」「上」と同じ見た目になる */
    const val LOW = 32
    const val HALF = 70
    const val HIGH = 34

    /** main.js の VIEWS と同じ名前 */
    val VIEWS = listOf("shore", "front", "window", "air")

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun on(p: SharedPreferences, key: String, default: Boolean) = p.getBoolean(key, default)
    fun text(p: SharedPreferences, key: String, default: String): String = p.getString(key, null) ?: default
    fun work(p: SharedPreferences): Work { Works.sync(p); return Works[p.getString("work", null)] }

    /** 前の版で選んだ停車場が、いまの作品に無ければ「順にめぐる」へ戻す（場面の数は版によって変わる） */
    fun tidy(p: SharedPreferences) {
        if (text(p, "shadeAt", "0") == "2") p.edit().putString("shadeAt", "1").putInt("shadeLow", HALF).apply()   // 3.2 までの「下半分」
        if ((text(p, "stop", "-1").toIntOrNull() ?: 0) >= work(p).stops.size) p.edit().putString("stop", "-1").apply()
    }

    /** めぐらせる作品。何も選んでいなければ全部 */
    fun playlist(favs: Set<String>) = Works.all.filter { it.id in favs }.ifEmpty { Works.all }
    fun favs(p: SharedPreferences): Set<String> = p.getStringSet("favs", null)?.toSet() ?: emptySet()

    /** 次（dir=-1 なら前）の作品。めぐる先が無ければ null。今の作品が選ばれていなければ、並び順で隣にあたるものへ */
    fun next(now: Work, favs: Set<String>, dir: Int = 1): Work? {
        val list = playlist(favs)
        val at = Works.all.indexOf(now)
        val to = if (dir > 0) list.firstOrNull { Works.all.indexOf(it) > at } ?: list.first()
        else list.lastOrNull { Works.all.indexOf(it) < at } ?: list.last()
        return to.takeIf { it !== now }
    }

    /** 作品を選ぶ。停車場は作品ごとに違うので「順にめぐる」へ戻し、ローテーションの時間も数え直す */
    fun choose(p: SharedPreferences, w: Work) = p.edit().putString("work", w.id).putString("stop", "-1").putLong("turnAt", 0).apply()

    /** 操作盤の「前の物語・次の物語」。お気に入りが2つ以上あればその中を、無ければ全部を行き来する */
    fun step(p: SharedPreferences, dir: Int) {
        next(work(p), favs(p).takeIf { it.size > 1 } ?: emptySet(), dir)?.let { choose(p, it) }
    }

    /**
     * 時間が来ていたら次の作品へ替え、その次までのミリ秒を返す。めぐらないときは null。
     * 壁紙が見えている間だけ呼ぶ（端末は起こさない）。長く見ていなくても進むのは1作品だけ
     */
    fun turn(p: SharedPreferences, now: Long): Long? {
        val every = (text(p, "rotate", "0").toLongOrNull() ?: 0) * 60_000
        val to = next(work(p), favs(p))
        if (every <= 0 || to == null) return null
        val due = p.getLong("turnAt", 0)
        if (now < due && due <= now + every) return due - now
        // 初めて・時計が戻った・間隔を縮めたときは、替えずに数え直す
        val first = due == 0L || due > now + every
        p.edit().putLong("turnAt", now + every).apply { if (!first) putString("work", to.id).putString("stop", "-1") }.apply()
        return every
    }

    /** 物語を替える間隔（分）。0 は替えない */
    val ROTATE = listOf(0, 1, 3, 5, 10, 15, 30, 60, 120, 180, 360, 720, 1440)

    fun rotateName(min: Int) = when {
        min == 0 -> "替えない"
        min < 60 -> "${min}分"
        min < 1440 -> "${min / 60}時間"
        else -> "1日"
    }

    /** 負荷 1〜10。1.0 の頃の「低・中・高」も読み替える */
    fun load(p: SharedPreferences): Int = when (val v = text(p, "load", "5")) {
        "low" -> 2
        "mid" -> 5
        "high" -> 9
        else -> (v.toIntOrNull() ?: 5).coerceIn(1, 10)
    }

    /** コマ数を抑えるのは 1・2 だけ。3 から上は 60 コマのまま、main.js が画質で重さを合わせる */
    fun fps(load: Int) = if (load <= 2) 30 else 60

    /** 読み込むページ。作品か負荷が変わると変わる（＝作り直しが要る） */
    fun page(p: SharedPreferences) = "${work(p).page}&q=${load(p)}#wallpaper"

    /**
     * 折りたたみのカバー画面かどうか。機種名ではなく縦横比（短辺÷長辺）で見分ける。
     * カバー: Fold7・Fold8 Ultra 0.43 / Fold8 0.63、メイン: Fold8 0.75 / Fold7・Fold8 Ultra 0.90
     */
    fun isCover(w: Int, h: Int) = minOf(w, h) < maxOf(w, h) * 0.69f

    fun view(p: SharedPreferences, w: Int, h: Int): String = text(p, if (isCover(w, h)) "viewCover" else "viewMain", VIEWS[0])

    /** おまかせ。関わる設定をまとめて替える。どれとも違えば null（個別に調整した設定） */
    enum class Preset(val label: String, val note: String, val load: Int, val tilt: String, val meteor: String, val battery: Boolean) {
        BEAUTY("きれい優先", "細かく描き、傾きにもはっきり反応します。電池を多めに使います", 8, "1", "1", true),
        BALANCE("バランス", "滑らかさ・画質・電池のつり合いを取ります。最初の設定です", 5, "$TILT", "1", true),
        SAVING("電池優先", "30コマに抑え、傾きには反応しません。流れる光は触ったときだけです", 2, "0", "0", true),
    }

    /** 影の場所 shadeAt: 0=しない 1=下 3=上と下 4=上（2 は 3.2 までの「下半分」） */
    fun shadeLow(p: SharedPreferences) = when (text(p, "shadeAt", "0")) { "1", "3" -> p.getInt("shadeLow", LOW); "2" -> HALF; else -> 0 }
    fun shadeHigh(p: SharedPreferences) = when (text(p, "shadeAt", "0")) { "3", "4" -> p.getInt("shadeHigh", HIGH); else -> 0 }

    /** 画面の下から y（0〜1）の所の、影のかかり方（0〜1）。shell.js の FIN と同じ式 */
    fun shadow(y: Float, low: Int, high: Int): Float {
        fun side(d: Float, to: Float): Float {
            if (to <= 0) return 0f
            val from = (to * .74f - .12f).coerceAtLeast(0f)
            val t = ((d - from) / (to - from)).coerceIn(0f, 1f)
            return 1 - t * t * (3 - 2 * t)
        }
        return maxOf(side(y, low / 100f), side(1 - y, high / 100f))
    }

    fun preset(p: SharedPreferences) = Preset.entries.firstOrNull {
        load(p) == it.load && text(p, "tilt", "$TILT") == it.tilt && text(p, "meteor", "1") == it.meteor && on(p, "battery", true) == it.battery && on(p, "saver", true)
    }

    fun apply(p: SharedPreferences, s: Preset) = p.edit().putString("load", "${s.load}").putString("tilt", s.tilt).putString("meteor", s.meteor).putBoolean("battery", s.battery).putBoolean("saver", true).apply()

    /** 電池の残りに合わせた動かし方。NORMAL=そのまま、THRIFT=画質を下げる、STILL=1枚だけ描いて止める */
    /** 壁紙が見えたときの演出。was は前に見えていた画面がカバーだったか（初めてなら null）、woke は画面を消してから解除した直後か */
    fun greet(was: Boolean?, now: Boolean, woke: Boolean, wake: Boolean, fold: Boolean) = when {
        fold && was != null && was != now -> if (now) "close" else "open"
        wake && woke -> "wake"
        else -> null
    }

    enum class Power { NORMAL, THRIFT, STILL }

    fun power(auto: Boolean, percent: Int, charging: Boolean) = when {
        !auto || charging || percent < 0 -> Power.NORMAL
        percent <= 15 -> Power.STILL
        percent <= 30 -> Power.THRIFT
        else -> Power.NORMAL
    }

    /** main.js の Ginga.wall() に渡す */
    fun toJson(p: SharedPreferences, w: Int, h: Int, powerSave: Boolean, sound: Boolean, power: Power = Power.NORMAL): String {
        fun num(key: String, d: Double) = p.getString(key, null)?.toDoubleOrNull() ?: d
        return JSONObject()
            .put("view", view(p, w, h))
            .put("fps", if (powerSave && on(p, "saver", true)) 30 else fps(load(p)))
            .put("stop", num("stop", -1.0).toInt())
            .put("every", num("every", 75.0))
            .put("speed", num("speed", 1.0))
            .put("meteor", num("meteor", 1.0))
            .put("bright", p.getInt("bright", 90) / 100.0)
            .put("tilt", num("tilt", TILT))
            .put("clock", on(p, "clock", true))
            .put("shadeLow", shadeLow(p))
            .put("shadeHigh", shadeHigh(p))
            .put("shade", if (shadeLow(p) + shadeHigh(p) > 0) p.getInt("shade", 50) / 100.0 else 0.0)
            .put("eco", power == Power.THRIFT)
            .put("still", power == Power.STILL)
            .put("text", on(p, "text", false))
            .put("turn", on(p, "turn", true))
            .put("meter", on(p, "meter", false))
            .put("sound", if (sound) p.getInt("volume", 50) / 100.0 else 0.0)
            .toString()
    }
}
