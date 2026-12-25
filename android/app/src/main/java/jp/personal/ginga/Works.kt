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
            listOf("正面", "間近", "斜め", "見下ろし"),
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
        // 3.2 で足した作品
        Work("yodaka", "よだかの星", "宮沢賢治", "昇る", "よだか", "触れると羽毛が舞い、星くずが渦を巻く",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("夕雲", "鷹の影", "山焼け", "川せみの谷", "星の巨人", "よだかの星"),
            listOf("夕雲", "鷹", "山焼け", "川せみ", "巨人", "星"), 0x9FDCFF, 0xF4EFE4, 0x0A0B14),
        Work("kumonoito", "蜘蛛の糸", "芥川龍之介", "降りる", "蜘蛛の糸", "触れると糸がふるえ、光が走る",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("朝の蓮池", "翡翠の葉の蜘蛛", "水の底", "血の池と針の山", "蟻の行列", "午に近い蓮池"),
            listOf("朝", "蜘蛛", "水底", "血の池", "蟻の列", "午"), 0xF0CF87, 0xFBF8EF, 0x0B1614),
        Work("saiyuki", "西遊記", "呉承恩", "翔ける", "筋斗雲", "触れると風の輪が広がり、雲や炎が揺れる",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("石の卵", "筋斗雲", "五本の柱", "火焔山", "西へ"),
            listOf("石の卵", "筋斗雲", "五本柱", "火焔山", "西へ"), 0xFFBE55, 0xFBF1DC, 0x1A1016),
        Work("nutcracker", "くるみ割り人形", "ホフマンの童話", "割る", "胡桃の舟", "触れると灯がゆれ、粒が舞う",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("伸びてゆく樅の木", "十二時の床の上", "胡桃の殻の舟", "砂糖菓子の都", "月の窓辺"),
            listOf("樅の木", "戦い", "胡桃舟", "菓子の都", "窓辺"), 0xFFC860, 0xFFF3DD, 0x140A12),
        Work("icarus", "イカロスの翼", "ギリシャ神話", "飛ぶ", "翼", "触れると風が立ち、翼や鳥や波が応える",
            listOf("正面", "間近", "斜め", "遠望"),
            listOf("迷宮", "工房", "断崖", "海原", "太陽", "青い海"),
            listOf("迷宮", "工房", "断崖", "海原", "太陽", "青海"), 0xFFB43C, 0xFFFAF0, 0x07284A),
        Work("jack", "ジャックと豆の木", "イギリスの昔話", "登る", "豆の木", "触れると葉や光が応え、竪琴が鳴る",
            listOf("正面", "間近", "斜め", "見上げ"),
            listOf("豆の芽", "雲の上へ", "巨人の扉", "巨人の食卓", "斧の朝"),
            listOf("芽", "雲", "扉", "卓", "斧"), 0xFFCF5E, 0xF7F3DC, 0x07100C),
        Work("ibarahime", "いばら姫", "グリム童話", "進む", "茨", "触れると灯や糸車がめぐり、茨や花がいっそう開く",
            listOf("全景", "間近", "斜め", "見下ろし"),
            listOf("十二の皿", "塔の糸車", "百年", "止まった庭", "道がひらく", "目ざめ"),
            listOf("金の皿", "糸車", "百年", "眠る庭", "花の道", "目ざめ"), 0xF3A7A0, 0xFBF3E6, 0x18101A),
        Work("takarajima", "宝島", "R・L・スティーヴンソン", "探す", "帆船", "触れると灯や波が揺れ、林檎や金貨が跳ねる",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("霧の宿", "島の地図", "林檎の樽", "夜明けの島", "丸太の砦", "金貨の洞窟"),
            listOf("宿", "地図", "樽", "島", "砦", "金貨"), 0xF0C566, 0xFBF3E2, 0x0B0D12),
        Work("hakugei", "白鯨", "ハーマン・メルヴィル", "追う", "捕鯨船", "触れると水がはね、輪としぶきが立つ",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("霧の港", "檣の上", "三つの灯", "白い山", "深みの目", "渦のあと"),
            listOf("港", "檣", "灯", "鯨", "目", "渦"), 0xF0C27A, 0xF4EEDC, 0x0C0F10),
        Work("getsusekai", "月世界旅行", "ジュール・ヴェルヌ", "放つ", "砲弾", "触れると鉄が鳴り、火花や煙や波が応える",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("大砲クラブ", "鋳込みの夜", "発射", "砲弾のなか", "月の裏側", "帰還"),
            listOf("大砲", "鋳込み", "発射", "砲弾", "裏側", "帰還"), 0xFFB35A, 0xF8F0DE, 0x100C0C),
        Work("chitei", "地底旅行", "ジュール・ヴェルヌ", "潜る", "筏", "触れると灯りがゆれ、石や茸が応える",
            listOf("正面", "間近", "斜め", "見下ろし"),
            listOf("暗号の羊皮紙", "火口の影", "水晶の回廊", "茸の森", "地底の海", "空へ"),
            listOf("羊皮紙", "火口", "回廊", "茸", "海", "空"), 0xFFC074, 0xF7EFE0, 0x0B0705),
    )

    operator fun get(id: String?): Work = all.firstOrNull { it.id == id } ?: built[0]
}
