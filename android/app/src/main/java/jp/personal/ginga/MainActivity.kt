package jp.personal.ginga

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 設定画面。上に選んでいる作品の絵、その下に作品の一覧と設定を並べる。色は作品に合わせて変わる。
 * 広い画面（折りたたみを開いたとき）では、絵を左、設定を右に分ける。
 * One UI の壁紙一覧には他社のライブ壁紙が出ないことがあるため、壁紙の設定もここから直接開く
 */
class MainActivity : AppCompatActivity() {
    private val prefs by lazy { Settings.prefs(this) }
    private var scroll: NestedScrollView? = null
    private var shelf: HorizontalScrollView? = null
    private var status: TextView? = null
    private lateinit var work: Work

    /** その作品の灯の色と、背景の濃淡 */
    private val lamp get() = opaque(work.lamp)
    private val base get() = ColorUtils.blendARGB(NIGHT, opaque(work.deep), .45f)
    private val card get() = ColorUtils.blendARGB(base, opaque(work.line), .07f)
    private val soft get() = ColorUtils.blendARGB(base, opaque(work.line), .15f)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        Settings.tidy(prefs)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val first = state == null && prefs.all.isEmpty()
        build(state?.getInt("y") ?: 0, state?.getInt("x") ?: -1)
        if (first) guide()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("y", scroll?.scrollY ?: 0)
        out.putInt("x", shelf?.scrollX ?: -1)
    }

    override fun onResume() {
        super.onResume()
        // 離れている間に、ローテーションや操作盤で設定が変わっていたら、画面も合わせる
        if (seen != null && seen != saved()) build(scroll?.scrollY ?: 0, -1) else showStatus()
    }

    private var seen: Map<String, Any?>? = null
    private fun saved(): Map<String, Any?> = prefs.all.filterKeys { it != "turnAt" && it != "guided" }

    override fun onPause() {
        super.onPause()
        // 見えている間に作品が替わっていたら、次に開いたときに必ず作り直す
        seen = if (Settings.work(prefs) === work) saved() else emptyMap()
    }

    private fun build(y: Int, x: Int) {
        work = Settings.work(prefs)
        val wide = resources.configuration.screenWidthDp >= 600
        val list = column().apply { setPadding(dp(16), if (wide) dp(20) else 0, dp(16), dp(28)) }
        val hero = hero(wide)
        val page = column()
        if (!wide) page.addView(hero, LinearLayout.LayoutParams(-1, dp(390)))
        page.addView(list)
        fill(list)
        val sv = NestedScrollView(this).apply { isFillViewport = true; addView(page) }
        scroll = sv
        // 送った中身が、時計や電池の表示と重ならないように
        val top = View(this).apply { setBackgroundColor(clear(base, 235)); alpha = 0f }
        val pane = FrameLayout(this).apply {
            addView(sv, FrameLayout.LayoutParams(-1, -1))
            addView(top, FrameLayout.LayoutParams(-1, 0))
        }
        val hide = if (wide) dp(12) else dp(300)
        sv.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, now, _, _ -> top.alpha = (now.toFloat() / hide).coerceIn(0f, 1f) })
        val root: View = if (wide) {
            LinearLayout(this).apply {
                addView(hero, LinearLayout.LayoutParams(0, -1, 1f))
                addView(pane, LinearLayout.LayoutParams(0, -1, 1.1f))
            }
        } else {
            pane
        }
        root.setBackgroundColor(base)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            sv.setPadding(if (wide) 0 else b.left, if (wide) b.top else 0, b.right, b.bottom)
            sv.clipToPadding = false
            top.layoutParams = FrameLayout.LayoutParams(-1, b.top)
            hero.findViewWithTag<View>("words").setPadding(dp(22) + (if (wide) b.left else 0), 0, dp(22), dp(22) + (if (wide) b.bottom else 0))
            insets
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        showStatus()
        sv.doOnLayout { sv.scrollTo(0, y) }
        shelf?.doOnLayout { v -> v.scrollTo(if (x >= 0) x else Works.all.indexOf(work) * dp(120) - (v.width - dp(108)) / 2, 0) }
    }

    /** 選んでいる作品の絵と題、主なボタン */
    private fun hero(wide: Boolean) = FrameLayout(this).apply {
        addView(ImageView(context).apply { picture(work)?.let { setImageBitmap(it) } ?: setImageResource(art(work)); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = dp(1) })   // ぼかしの層が下端の1列を覆いきれず、細い線が残るため
        addView(View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(clear(NIGHT, 70), clear(base, 0), clear(base, 150), base))
        }, FrameLayout.LayoutParams(-1, -1))
        addView(column().apply {
            tag = "words"
            gravity = Gravity.BOTTOM
            addView(label(work.title, if (wide) 38f else 34f, Color.WHITE).apply { typeface = WidgetArt.font(context); setShadowLayer(dp(10).toFloat(), 0f, 0f, clear(NIGHT, 200)); ViewCompat.setAccessibilityHeading(this, true) })
            addView(label(work.by, 14f, opaque(work.line)).apply { setPadding(0, dp(2), 0, dp(14)); setShadowLayer(dp(8).toFloat(), 0f, 0f, clear(NIGHT, 200)) })
            addView(button("壁紙に設定する", true) { openPreview() }, LinearLayout.LayoutParams(-1, dp(56)))
            addView(button("操作盤をホームに置く", false) { pinWidget(Panel.CONTROL) }, LinearLayout.LayoutParams(-1, dp(56)))
            addView(label("", 12.5f, dim()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0); status = this })
        }, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showStatus() {
        val mine = WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
        status?.text = if (mine) "設定中です。下で選ぶと、すぐ壁紙に反映されます" else "はじめに「壁紙に設定する」を押してください"
    }

    private fun fill(list: LinearLayout) {
        list.addView(heading("物語"))
        shelf = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), 0, dp(4), 0)
            addView(LinearLayout(context).apply { 
                Works.all.forEach { addView(cover(it), LinearLayout.LayoutParams(dp(108), -2).apply { marginEnd = dp(12) }) }
                if (Works.recipes.size < Recipe.MAX) addView(newStory(), LinearLayout.LayoutParams(dp(108), -2).apply { marginEnd = dp(12) })
            })
        }
        list.addView(shelf, LinearLayout.LayoutParams(-1, -2).apply { marginStart = -dp(16); marginEnd = -dp(16) })

        Works.recipe(work)?.let { r -> list.addView(button("この物語を直す", false) { make(r.id) }, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(8) }) }

        // 0. まとめて決める
        section(list, "おまかせ") {
            val now = Settings.preset(prefs)
            addView(ChipGroup(context).apply {
                isSingleSelection = true
                chipSpacingHorizontal = dp(8)
                setPadding(0, dp(8), 0, 0)
                Settings.Preset.entries.forEach { s -> addView(chip(s.label, s === now).apply { setOnClickListener { Settings.apply(prefs, s); build(scroll?.scrollY ?: 0, shelf?.scrollX ?: -1) } }) }
            })
            addView(label(now?.note ?: "じぶんで調整しています。選ぶと、画質・傾き・流れる光・電池の設定がまとめて替わります", 12.5f, dim()).apply { setPadding(0, dp(4), 0, dp(6)) })
        }
        // 1. 何を映すか（上の一覧の続き）
        section(list, null) {
            val note = label("", 12.5f, dim())
            fun refresh() {
                val on = Settings.text(prefs, "rotate", "0") != "0"
                val n = Settings.favs(prefs).size
                note.text = when {
                    !on -> "間隔を選ぶと、物語が順に替わります"
                    n == 0 -> "お気に入りを選んでいないので、すべての物語を順にめぐります"
                    n == 1 -> "もう1つ以上選ぶと、順にめぐります"
                    else -> Settings.playlist(Settings.favs(prefs)).joinToString(" → ") { it.title } + " → 最初へ"
                }
            }
            val steps = Settings.ROTATE
            val now = steps.indexOf(Settings.text(prefs, "rotate", "0").toIntOrNull() ?: 0).coerceAtLeast(0)
            slider("物語を替える間隔", 0, steps.size - 1, now, { Settings.rotateName(steps[it]) }, { if (steps[it] in 1..5) "替わるたびに読み込むので、電池を少し多く使います" else "1分から1日まで選べます" }) {
                prefs.edit().putString("rotate", "${steps[it]}").putLong("turnAt", 0).apply()
                refresh()
            }
            favorites { refresh() }
            addView(note.apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(label("操作盤の「前の物語・次の物語」も、お気に入りを2つ以上選ぶとその中を行き来します", 12.5f, dim()).apply { setPadding(0, 0, 0, dp(6)) })
            refresh()
        }
        // 2. どこから、どの場面を見るか
        section(list, "眺める場所と場面") {
            choice("カバー画面（閉じたとき）", "viewCover", "shore", work.views, Settings.VIEWS)
            choice("メイン画面（開いたとき）", "viewMain", "shore", work.views, Settings.VIEWS)
            choice("場面", "stop", "-1", listOf("順にめぐる") + work.stops, (-1 until work.stops.size).map { "$it" })
            choice("次の場面へ進む間隔", "every", "75", listOf("30秒", "1分15秒", "3分", "10分"), listOf("30", "75", "180", "600"))
        }
        // 3. ホームに置くもの
        section(list, "ホームに置く操作盤") { panels() }
        // 4. 滑らかさ・画質と電池
        section(list, "画質と電池") {
            slider("3Dの負荷", 1, 10, Settings.load(prefs), { "$it" }, ::loadNote) { prefs.edit().putString("load", "$it").apply() }
            toggle("電池が減ったら自動で控えめに", "残り30%で画質を下げ、15%で動かない1枚の絵にします。充電を始めると戻ります", "battery", true)
            toggle("省電力モード中は動きを控えめに", "その間は30コマに抑え、傾きにも反応しません", "saver", true)
            toggle("動きの計測を表示", "コマ数や描く時間を、壁紙の上に小さく出します（重い場面を調べるとき用）", "meter", false)
        }
        // 5. 聞こえ方
        section(list, "音") {
            var vol: View? = null
            toggle("音を鳴らす", "ホーム画面が見えている間だけ鳴ります。マナーモード中や、ほかの音楽の再生中・通話中は鳴りません", "sound", false) { on -> vol?.let { enable(it, on) } }
            vol = slider("音の大きさ", 5, 100, prefs.getInt("volume", 50), { "$it" }, null) { prefs.edit().putInt("volume", it).apply() }
            enable(vol!!, Settings.on(prefs, "sound", false))
        }
        // 6. 景色の見え方と動き方
        section(list, "見た目と動き") {
            slider("明るさ", 30, 100, prefs.getInt("bright", 90), { "$it%" }, { "アイコンの文字が読みにくいときは下げてください" }) { prefs.edit().putInt("bright", it).apply() }
            var dark: View? = null
            choice("アイコンの後ろを暗くする", "shadeAt", "0", listOf("しない", "下の段", "下半分", "上と下"), listOf("0", "1", "2", "3")) { v -> dark?.let { enable(it, v != "0") } }
            dark = slider("暗さ", 10, 90, prefs.getInt("shade", 50), { "$it%" }, null) { prefs.edit().putInt("shade", it).apply() }
            enable(dark!!, Settings.text(prefs, "shadeAt", "0") != "0")
            toggle("時刻と月に合わせる", "朝・昼・夕方・夜で色が移り、月は今夜と同じ形になります。端末の時計だけを使い、通信や位置情報は使いません", "clock", true)
            toggle("題と物語の一節を出す", null, "text", false)
            choice("${work.vehicle}の速さ", "speed", "1", listOf("ゆっくり", "ふつう", "はやい"), listOf("0.5", "1", "2.2"))
            choice("流れる光", "meteor", "1", listOf("触ったときだけ", "ふつう", "多い"), listOf("0", "1", "4"))
        }
        // 7. 触れたとき・傾けたときの反応
        section(list, "触ったとき・傾けたとき") {
            toggle("画面をつけたとき、景色へ入っていく", "ロックを解除するたびに、カメラが数秒かけて寄ります", "wake", true)
            toggle("開閉に合わせて動く", "折りたたみのスマホを開くと景色が広がり、閉じると寄ります", "fold", true)
            choice("傾けるとのぞける", "tilt", "${Settings.TILT}", listOf("なし", "ひかえめ", "はっきり"), listOf("0", "${Settings.TILT}", "1"))
            addView(label("端末を傾けると、窓の奥をのぞき込むように景色が動きます。壁紙が見えている間だけ働きます", 12.5f, dim()).apply { setPadding(0, 0, 0, dp(4)) })
            val sub = ArrayList<View>()
            toggle("触ると動く", "${work.touch}。なぞると光の粒がよけます", "touch", true) { on -> sub.forEach { enable(it, on) } }
            sub += toggle("なぞると景色が回る", null, "turn", true)
            sub.forEach { enable(it, Settings.on(prefs, "touch", true)) }
        }
        list.addView(label("はじめての案内をもう一度見る", 13f, lamp).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(0, dp(18), 0, 0); setOnClickListener { guide() } })
        list.addView(label("バージョン ${packageManager.getPackageInfo(packageName, 0).versionName}", 12f, dim()).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
    }

    private fun loadNote(n: Int) = when (n) {
        1, 2 -> "電池を優先。30コマに抑えます"
        3, 4 -> "60コマの滑らかさを保ち、画質を控えめにします"
        5 -> "おすすめ。60コマの滑らかさと画質のつり合い"
        6, 7 -> "60コマのまま、少し細かく描きます"
        else -> "60コマで、粒も線も細かく描きます。電池を多く使います"
    } + "\n動きが追いつかないときは、自動で画質を下げて滑らかさを守ります"

    private fun choose(w: Work) {
        if (w === work) return
        Settings.choose(prefs, w)
        ControlWidget.show(this, stop = 0)
        build(scroll?.scrollY ?: 0, shelf?.scrollX ?: -1)
    }

    private fun cover(w: Work) = column().apply {
        val on = w === work
        addView(ImageView(context).apply {
            picture(w)?.let { setImageBitmap(it) } ?: thumb(this, art(w))
            scaleType = ImageView.ScaleType.CENTER_CROP
            round(this, 20)
            if (on) foreground = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setStroke(dp(3), lamp) } else alpha = .78f
        }, LinearLayout.LayoutParams(-1, dp(136)))
        addView(label(w.title, 13f, if (on) lamp else opaque(w.line)).apply { typeface = WidgetArt.font(context); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(4)) })
        isClickable = true
        isFocusable = true
        isSelected = on
        contentDescription = w.title + if (on) "、選択中" else ""
        setOnClickListener { choose(w) }
    }

    /** 一覧の最後の「物語をつくる」 */
    private fun newStory() = column().apply {
        addView(label("＋", 34f, lamp).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(clear(soft, 120)); setStroke(dp(1), clear(lamp, 150), dp(5).toFloat(), dp(4).toFloat()) }
        }, LinearLayout.LayoutParams(-1, dp(136)))
        addView(label("物語をつくる", 13f, lamp).apply { typeface = WidgetArt.font(context); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(4)) })
        isClickable = true
        isFocusable = true
        contentDescription = "物語をつくる"
        setOnClickListener { make(null) }
    }

    private fun make(id: String?) = startActivity(Intent(this, MakerActivity::class.java).putExtra("id", id))

    /** つくった物語の絵（保存したときに写したもの） */
    private fun picture(w: Work): Bitmap? = Works.recipe(w)?.let { r -> MakerActivity.picture(this, r.id).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }

    /** はじめての案内。3枚だけ。戻るボタンでも閉じられる */
    private fun guide() {
        prefs.edit().putBoolean("guided", true).apply()
        val cards = listOf(
            Triple("物語を、窓辺に", "光の線と粒でできた物語が、ホーム画面の奥を静かに進みます。\n二十二の物語から、ひとつ選ぶところから。", "ginga"),
            Triple("壁紙にする", "物語を選んだら「壁紙に設定する」。\n次の画面で「壁紙に設定」を押すと、すぐに動き出します。設定はいつでも変えられます。", "taketori"),
            Triple("ふれる、すすめる", "水を押すと波紋、空を押すと流れ星。\n「操作盤」をホームに置くと、場面も物語もすぐ替えられます。", "peterpan"),
        )
        val d = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        fun show(i: Int) {
            val (title, words, id) = cards[i]
            val w = Works.built(id)
            val deep = ColorUtils.blendARGB(NIGHT, opaque(w.deep), .45f)
            d.setContentView(FrameLayout(this).apply {
                addView(ImageView(context).apply { setImageResource(art(w)); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1))
                addView(View(context).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(clear(NIGHT, 40), clear(deep, 0), clear(deep, 235), deep)) }, FrameLayout.LayoutParams(-1, -1))
                addView(column().apply {
                    gravity = Gravity.BOTTOM
                    setPadding(dp(28), 0, dp(28), dp(40))
                    addView(label(title, 32f, Color.WHITE).apply { typeface = WidgetArt.font(context); ViewCompat.setAccessibilityHeading(this, true) })
                    addView(label(words, 15.5f, opaque(w.line)).apply { setPadding(0, dp(12), 0, dp(20)); setLineSpacing(dp(5).toFloat(), 1f) })
                    addView(label(cards.indices.joinToString("  ") { if (it == i) "●" else "○" }, 12f, opaque(w.lamp)).apply { gravity = Gravity.CENTER; contentDescription = "${cards.size}枚のうち${i + 1}枚目"; setPadding(0, 0, 0, dp(12)) })
                    addView(button(if (i < cards.size - 1) "次へ" else "はじめる", true) { if (i < cards.size - 1) show(i + 1) else d.dismiss() }, LinearLayout.LayoutParams(-1, dp(56)))
                    addView(label(if (i < cards.size - 1) "飛ばす" else "", 14f, opaque(w.line)).apply { gravity = Gravity.CENTER; minHeight = dp(48); if (i < cards.size - 1) setOnClickListener { d.dismiss() } }, LinearLayout.LayoutParams(-1, -2))
                }, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels, dp(560)), -1, Gravity.CENTER_HORIZONTAL))
            })
        }
        show(0)
        d.show()
        guide = d
    }

    private var guide: android.app.Dialog? = null

    override fun onDestroy() {
        guide?.dismiss()
        super.onDestroy()
    }

    /** 一覧の絵は小さく読み、画面を待たせないよう裏で用意する */
    private fun thumb(v: ImageView, id: Int) {
        thumbs[id]?.let { return v.setImageBitmap(it) }
        val res = applicationContext.resources
        pool.execute {
            val b = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inSampleSize = 2 }) ?: return@execute
            thumbs[id] = b
            v.post { v.setImageBitmap(b) }
        }
    }

    /* ── 部品 ── */

    private fun section(list: LinearLayout, title: String?, body: LinearLayout.() -> Unit) {
        if (title != null) list.addView(heading(title))
        list.addView(column().apply {
            background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(card) }
            setPadding(dp(18), dp(8), dp(18), dp(12))
            body()
        }, LinearLayout.LayoutParams(-1, -2).apply { if (title == null) topMargin = dp(14) })
    }

    private fun heading(s: String) = label(s, 14f, lamp).apply { setPadding(dp(6), dp(26), 0, dp(10)); letterSpacing = .08f; ViewCompat.setAccessibilityHeading(this, true) }

    private fun LinearLayout.choice(title: String, key: String, default: String, names: List<String>, values: List<String>, then: (String) -> Unit = {}) {
        addView(label(title, 15.5f, Color.WHITE).apply { setPadding(0, dp(12), 0, dp(4)) })
        val now = Settings.text(prefs, key, default)
        addView(ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(8)
            chipSpacingVertical = 0
            names.forEachIndexed { i, s ->
                addView(chip(s, values[i] == now).apply { setOnClickListener { prefs.edit().putString(key, values[i]).apply(); then(values[i]) } })
            }
        })
    }

    private fun chip(s: String, on: Boolean) = Chip(this).apply {
        id = View.generateViewId()
        text = s
        isCheckable = true
        isCheckedIconVisible = false
        chipBackgroundColor = states(lamp, soft)
        chipStrokeWidth = 0f
        setTextColor(states(NIGHT, opaque(work.line)))
        rippleColor = ColorStateList.valueOf(clear(lamp, 60))
        isChecked = on
    }

    /** 操作盤の種類。見本は、いま選んでいる物語の絵 */
    private fun LinearLayout.panels() {
        addView(label("押すとホームに置けます。どれも、選んだ物語に合わせて絵柄が変わります", 12.5f, dim()).apply { setPadding(0, dp(8), 0, dp(4)) })
        fun one(k: Panel, w: Float, h: Float) = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            addView(ImageView(context).apply {
                setImageBitmap(WidgetArt.draw(context, k, work, w, h, 0, 0, 2, sample = true))
                adjustViewBounds = true
                background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(ColorUtils.blendARGB(NIGHT, base, .5f)) }
            }, LinearLayout.LayoutParams(-1, -2))
            addView(label(k.label, 13f, opaque(work.line)).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
            isClickable = true
            isFocusable = true
            contentDescription = "${k.label}をホームに置く"
            setOnClickListener { pinWidget(k) }
        }
        addView(one(Panel.CONTROL, 340f, 110f), LinearLayout.LayoutParams(-1, -2))
        addView(one(Panel.FULL, 340f, 184f), LinearLayout.LayoutParams(-1, -2))
        addView(one(Panel.CLOCK, 340f, 130f), LinearLayout.LayoutParams(-1, -2))
        addView(LinearLayout(context).apply {
            addView(one(Panel.SCENE, 230f, 76f), LinearLayout.LayoutParams(0, -2, 1.6f))
            addView(one(Panel.DATE, 144f, 76f), LinearLayout.LayoutParams(0, -2, 1f))
        }, LinearLayout.LayoutParams(-1, -2))
        addView(LinearLayout(context).apply {
            addView(one(Panel.STORY, 260f, 76f), LinearLayout.LayoutParams(0, -2, 2.6f))
            addView(one(Panel.GO, 76f, 76f), LinearLayout.LayoutParams(0, -2, .82f))
        }, LinearLayout.LayoutParams(-1, -2))
    }

    /** お気に入りの物語（いくつでも選べる） */
    private fun LinearLayout.favorites(then: () -> Unit) {
        addView(column().apply {
            addView(label("お気に入りの物語", 15.5f, Color.WHITE).apply { setPadding(0, dp(12), 0, dp(4)) })
            addView(ChipGroup(context).apply {
                chipSpacingHorizontal = dp(8)
                chipSpacingVertical = 0
                Works.all.forEach { w ->
                    addView(chip(w.title, w.id in Settings.favs(prefs)).apply {
                        setOnClickListener {
                            val now = Settings.favs(prefs)
                            prefs.edit().putStringSet("favs", if (isChecked) now + w.id else now - w.id).apply()
                            then()
                        }
                    })
                }
            })
        })
    }

    private fun LinearLayout.toggle(title: String, note: String?, key: String, default: Boolean, then: (Boolean) -> Unit = {}): View {
        val row = column().apply {
            setPadding(0, dp(4), 0, dp(4))
            addView(MaterialSwitch(context).apply {
                text = title
                textSize = 15.5f
                setTextColor(Color.WHITE)
                minHeight = dp(48)
                isSaveEnabled = false
                isChecked = Settings.on(prefs, key, default)
                thumbTintList = states(NIGHT, opaque(work.line))
                trackTintList = states(lamp, soft)
                trackDecorationTintList = states(Color.TRANSPARENT, clear(opaque(work.line), 120))
                setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply(); then(on) }
            }, LinearLayout.LayoutParams(-1, -2))
            note?.let { addView(label(it, 12.5f, dim()).apply { setPadding(0, 0, dp(64), dp(4)) }) }
        }
        addView(row)
        return row
    }

    private fun LinearLayout.slider(title: String, from: Int, to: Int, now: Int, show: (Int) -> String, note: ((Int) -> String)?, save: (Int) -> Unit): View {
        val number = label(show(now), 15.5f, lamp)
        val hint = note?.let { label(it(now), 12.5f, dim()) }
        val row = column().apply {
            setPadding(0, dp(12), 0, dp(4))
            addView(LinearLayout(context).apply {
                addView(label(title, 15.5f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
                addView(number)
            })
            addView(Slider(context).apply {
                isSaveEnabled = false
                valueFrom = from.toFloat()
                valueTo = to.toFloat()
                stepSize = 1f
                isTickVisible = to - from <= 12
                this.value = now.coerceIn(from, to).toFloat()
                contentDescription = title
                setLabelFormatter { show(it.toInt()) }
                trackActiveTintList = ColorStateList.valueOf(lamp)
                trackInactiveTintList = ColorStateList.valueOf(soft)
                thumbTintList = ColorStateList.valueOf(lamp)
                tickActiveTintList = ColorStateList.valueOf(clear(NIGHT, 150))
                tickInactiveTintList = ColorStateList.valueOf(clear(opaque(work.line), 130))
                haloTintList = ColorStateList.valueOf(clear(lamp, 50))
                addOnChangeListener { _, v, _ -> number.text = show(v.toInt()); if (note != null) hint?.text = note(v.toInt()) }
                // 動かしている間は保存しない（負荷は変えるたびに作り直しになるため）
                addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                    override fun onStartTrackingTouch(s: Slider) { dragging = true }
                    override fun onStopTrackingTouch(s: Slider) { dragging = false; save(s.value.toInt()) }
                })
                // 読み上げやキーボードでの操作は、触った合図が来ないのでここで保存する
                addOnChangeListener { _, v, user -> if (user && !dragging) save(v.toInt()) }
            })
            hint?.let { addView(it) }
        }
        addView(row)
        return row
    }

    private var dragging = false

    private fun button(s: String, main: Boolean, act: () -> Unit) = MaterialButton(this).apply {
        text = s
        textSize = 15.5f
        cornerRadius = dp(28)
        insetTop = dp(4)
        insetBottom = dp(4)
        if (!main) {
            strokeWidth = dp(1)
            strokeColor = ColorStateList.valueOf(clear(lamp, 130))
        }
        backgroundTintList = ColorStateList.valueOf(if (main) lamp else clear(soft, 215))
        setTextColor(if (main) NIGHT else Color.WHITE)
        rippleColor = ColorStateList.valueOf(clear(if (main) NIGHT else lamp, 50))
        setOnClickListener { act() }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(s: String, sp: Float, color: Int) = TextView(this).apply { text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color) }
    private fun enable(v: View, on: Boolean) {
        v.alpha = if (on) 1f else .4f
        fun walk(x: View) { x.isEnabled = on; if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i)) }
        walk(v)
    }

    private fun round(v: View, r: Int) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, o: Outline) = o.setRoundRect(0, 0, view.width, view.height, dp(r).toFloat())
        }
        v.clipToOutline = true
    }

    private fun states(on: Int, off: Int) = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(on, off))
    private fun dim() = ColorUtils.blendARGB(base, opaque(work.line), .68f)
    private fun opaque(rgb: Int) = rgb or (0xFF shl 24)
    private fun clear(c: Int, alpha: Int) = ColorUtils.setAlphaComponent(c, alpha)
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    /* ── 端末の画面を開く ── */

    private fun pinWidget(kind: Panel) {
        val m = AppWidgetManager.getInstance(this)
        val ok = m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(this, kind.provider), null, null)
        if (!ok) Toast.makeText(this, R.string.no_pin, Toast.LENGTH_LONG).show()
    }

    private fun openPreview() {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, GingaWallpaper::class.java))
        for (intent in listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))) {
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // 次の開き方を試す
            }
        }
        Toast.makeText(this, R.string.no_picker, Toast.LENGTH_LONG).show()
    }

    companion object {
        private val NIGHT = Color.rgb(4, 8, 20)
        private val pool = Executors.newSingleThreadExecutor()
        private val thumbs = ConcurrentHashMap<Int, Bitmap>()

        /** 作品の見本の絵。自分でつくった物語は、材料にした景色の絵 */
        fun art(w: Work) = Works.recipe(w)?.let { part(it.scene) } ?: when (w.id) {
            "taketori" -> R.drawable.work_taketori
            "tanabata" -> R.drawable.work_tanabata
            "urashima" -> R.drawable.work_urashima
            "snowqueen" -> R.drawable.work_snowqueen
            "kaitei" -> R.drawable.work_kaitei
            "senya" -> R.drawable.work_senya
            "ningyo" -> R.drawable.work_ningyo
            "alice" -> R.drawable.work_alice
            "peterpan" -> R.drawable.work_peterpan
            Works.ISLE -> R.drawable.work_ukishima
            "saiyuki" -> R.drawable.work_saiyuki
            "chitei" -> R.drawable.work_chitei
            "hakugei" -> R.drawable.work_hakugei
            "kumonoito" -> R.drawable.work_kumonoito
            "takarajima" -> R.drawable.work_takarajima
            "getsusekai" -> R.drawable.work_getsusekai
            "nutcracker" -> R.drawable.work_nutcracker
            "icarus" -> R.drawable.work_icarus
            "ibarahime" -> R.drawable.work_ibarahime
            "yodaka" -> R.drawable.work_yodaka
            "jack" -> R.drawable.work_jack
            else -> R.drawable.work_ginga
        }

        /** 物語メーカーの景色の絵 */
        private fun part(scene: String) = when (scene) {
            "taketori" -> R.drawable.part_taketori
            "tanabata" -> R.drawable.part_tanabata
            "urashima" -> R.drawable.part_urashima
            "snowqueen" -> R.drawable.part_snowqueen
            "kaitei" -> R.drawable.part_kaitei
            "senya" -> R.drawable.part_senya
            "ningyo" -> R.drawable.part_ningyo
            "alice" -> R.drawable.part_alice
            "peterpan" -> R.drawable.part_peterpan
            else -> R.drawable.work_ginga
        }
    }
}
