package jp.personal.ginga

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * アプリに入っている作品。言葉は <id>.html と同じもの（WorksTest が食い違いを見つける）。
 * look=ウィジェットの絵柄、page=読み込むページ（どちらも、自分でつくった物語のときだけ id と違う）。
 * vehicle は「○○の速さ」、water は触ったときの説明に使う。色は 0xRRGGBB で、lamp=主役の灯、line=線や文字、deep=背景
 */
class Work(
    val id: String, val title: String, val by: String, val go: String, val vehicle: String, val touch: String,
    val views: List<String>, val stops: List<String>, val short: List<String>,
    val lamp: Int, val line: Int, val deep: Int,
    val look: String = id, val page: String = "$id.html?app",
)

/** 物語メーカーでつくった物語の材料。どれも、もとの作品の id で表す（mix.js の ?v= &s= … と同じ） */
data class Recipe(val id: String, val title: String, val words: String, val vehicle: String, val scene: String, val figures: String, val colors: String, val sound: String) {
    fun work(): Work {
        val v = Parts[vehicle]
        val c = Parts[colors]
        val f = Parts[figures]
        val q = listOf("v" to vehicle, "s" to scene, "f" to figures, "c" to colors, "n" to sound, "t" to title, "b" to BY, "w" to words)
        return Work(
            id, title, BY, v.go, v.vehicle, Parts[scene].touch, v.views, f.stops, f.short, c.lamp, c.line, c.deep, vehicle,
            "mix.html?app&" + q.joinToString("&") { (k, s) -> k + "=" + URLEncoder.encode(s, "UTF-8") },
        )
    }

    fun json(): JSONObject = JSONObject().put("id", id).put("title", title).put("words", words).put("v", vehicle).put("s", scene).put("f", figures).put("c", colors).put("n", sound)

    companion object {
        private const val BY = "わたしの物語"
        const val MAX = 12       // つくれる数
        const val TITLE = 12     // 題の長さ
        fun of(o: JSONObject) = Recipe(o.getString("id"), o.getString("title"), o.optString("words"), o.getString("v"), o.getString("s"), o.getString("f"), o.getString("c"), o.getString("n"))

        /** 入力をそろえる。言葉は4行まで、1行16字まで（mix.js は / で行を分ける） */
        fun tidyTitle(s: String) = s.replace(Regex("\\s+"), " ").trim().take(TITLE).ifEmpty { "名のない物語" }
        fun tidyWords(s: String) = s.replace('/', '／').lines().map { it.trim().take(16) }.filter { it.isNotEmpty() }.take(4).joinToString("/")
    }
}

object Works {
    const val ISLE = "ukishima"

    /** 自分でつくった物語。設定が変わったときだけ読み直す（同じ物語は同じ物のまま） */
    @Volatile private var mine = emptyList<Pair<Recipe, Work>>()
    private var read = ""

    /** 並び順は、はじめからある作品、つくった順 */
    val all: List<Work> get() = built + mine.map { it.second }
    val recipes get() = mine.map { it.first }

    fun built(id: String) = built.firstOrNull { it.id == id } ?: built[0]
    fun recipe(w: Work) = mine.firstOrNull { it.second === w }?.first

    @Synchronized
    fun sync(p: SharedPreferences) {
        val s = p.getString("mine", null) ?: ""
        if (s == read) return
        read = s
        mine = try {
            JSONArray(s.ifEmpty { "[]" }).let { a -> List(a.length()) { Recipe.of(a.getJSONObject(it)) } }.map { r -> mine.firstOrNull { it.first == r } ?: (r to r.work()) }
        } catch (_: org.json.JSONException) {
            emptyList()
        }
    }

    /** 足す（同じ id があれば差し替える） */
    fun save(p: SharedPreferences, r: Recipe) = write(p) { l -> if (l.any { it.id == r.id }) l.map { if (it.id == r.id) r else it } else l + r }
    fun remove(p: SharedPreferences, id: String) = write(p) { l -> l.filter { it.id != id } }

    /** 先に読み直してから書く（読む前の空の一覧で、しまってある物語を消さないように） */
    @Synchronized
    private fun write(p: SharedPreferences, change: (List<Recipe>) -> List<Recipe>) {
        sync(p)
        val list = change(recipes)
        p.edit().putString("mine", JSONArray(list.map { it.json() }).toString()).apply()
        sync(p)
    }

    /** ginga のほかは、1作品1ファイルの独立した3D（<id>.html と shell.js）。場面の数は作品ごとに違う */
    val built = listOf(
        Work("ginga", "銀河鉄道の夜", "宮沢賢治", "発車", "汽車", "川を押すと波紋、空を押すと流れ星",
            listOf("川原", "先頭", "車窓", "空"),
            listOf("銀河ステーション", "白鳥の停車場", "鳥を捕る人", "蝎の火", "サウザンクロス", "石炭袋"),
            listOf("銀河", "白鳥", "鷺", "蝎", "南十字", "石炭袋"), 0xFFC27A, 0xE6EEFB, 0x0A1430),
        Work("taketori", "竹取物語", "作者不詳", "昇る", "牛車", "触れると光の輪が広がり、竹や衣が揺れる",
            listOf("竹の庭", "かぶりつき", "葉隠れ", "雲の上"),
            listOf("もと光る竹", "蓬莱の玉の枝", "龍の頸の玉", "月の都", "富士の煙"),
            listOf("竹", "蓬莱", "龍", "月", "富士"), 0xFFD98A, 0xD6F0CE, 0x14142E),
        Work("tanabata", "七夕", "万葉・古今の歌より", "渡る", "舟", "触れると滝が割れ、かささぎが舞う",
            listOf("川辺", "衣の際", "雲間", "天上"),
            listOf("天の川の大瀑布", "機を織る姫", "かささぎの橋", "笹と願いの短冊", "逢瀬"),
            listOf("瀑布", "機", "鵲", "笹", "逢瀬"), 0xFFC4DC, 0xDCE4FF, 0x0C1C34),
        Work("urashima", "浦島太郎", "日本の昔話", "波間へ", "亀", "触れると魚や花びらが散り、渦をえがいて戻る",
            listOf("海の中", "正面", "近くへ", "見おろす"),
            listOf("大亀の背", "竜宮の門", "宴", "四季の間", "玉手箱"),
            listOf("大亀", "門", "宴", "四季", "玉手箱"), 0xFFAE98, 0xCFF6EE, 0x06262E),
        Work("snowqueen", "雪の女王", "アンデルセン", "先へ", "橇", "触れると光と風が広がり、雪や花びらが舞う",
            listOf("正面", "近く", "霜の窓", "高みから"),
            listOf("悪魔の鏡", "屋根の薔薇", "女王のそり", "北の光", "氷の宮殿"),
            listOf("鏡", "薔薇", "そり", "北光", "宮殿"), 0x9FE4FF, 0xEAF5FF, 0x0A1C34),
        Work("kaitei", "海底二万里", "ジュール・ヴェルヌ", "潜航", "潜水艦", "触れると夜光虫が弾け、渦を巻く",
            listOf("眺める", "正面", "近くへ", "見おろす"),
            listOf("出航", "珊瑚の森", "アトランティス", "大王烏賊", "サロンの大窓"),
            listOf("出航", "珊瑚", "古都", "烏賊", "大窓"), 0xF4BE6C, 0xCDEBEE, 0x0C1230),
        Work("senya", "千夜一夜物語", "アラビアの物語", "続き", "絨毯", "触れると光が広がり、灯や金貨がきらめく",
            listOf("正面", "まぢか", "ななめ", "見下ろし"),
            listOf("語りの夜", "空飛ぶ絨毯", "灯の魔神", "宝の洞窟", "ロック鳥"),
            listOf("語り", "絨毯", "魔神", "洞窟", "怪鳥"), 0xFFC860, 0xF0DEF8, 0x1C1030),
        Work("ningyo", "人魚姫", "アンデルセン", "くぐる", "帆船", "触れると水面に輪が広がり、虹色の泡が昇る",
            listOf("波間", "正面", "近くへ", "空から"),
            listOf("花火の夜", "嵐", "海の魔女", "銀の短剣", "泡になる朝"),
            listOf("花火", "嵐", "魔女", "短剣", "朝"), 0xFFC6C0, 0xE4F4FF, 0x0C1A3A),
        Work("alice", "不思議の国のアリス", "ルイス・キャロル", "落ちる", "茶器", "触れると物が跳ね、光の粒が渦を描く",
            listOf("落ちながら", "すぐそば", "鍵穴", "さかさま"),
            listOf("兎の穴", "茸の森", "お茶会", "笑う猫", "女王の法廷"),
            listOf("兎の穴", "茸", "お茶会", "笑い猫", "法廷"), 0xFF9CC0, 0xFAEBC4, 0x200C32),
        Work("peterpan", "ピーター・パン", "J・M・バリー", "翔ぶ", "海賊船", "触れると金の粉がはじけ、帆や布がふくらむ",
            listOf("眺める", "寄る", "見上げる", "見おろす"),
            listOf("子ども部屋の窓", "大時計", "雲の海", "空飛ぶ海賊船", "人魚の入り江"),
            listOf("窓", "大時計", "雲の海", "海賊船", "入り江"), 0xFFE292, 0xDCE6FF, 0x0E1432),
        Work(ISLE, "四季浮島", "春夏秋冬の歌", "巡る", "風", "海を押すと波紋、樹に触れると粒が舞う",
            listOf("沖", "樹のそば", "波間", "見おろす"),
            listOf("春 花と蝶", "夏 蛍と金魚", "秋 紅葉と赤とんぼ", "冬 雪と鶴"),
            listOf("春", "夏", "秋", "冬"), 0xFFB7CB, 0xF6F1EA, 0x0B1026),
    )

    operator fun get(id: String?): Work = all.firstOrNull { it.id == id } ?: built[0]
}
