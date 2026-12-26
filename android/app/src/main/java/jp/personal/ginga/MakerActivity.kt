package jp.personal.ginga

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * 物語メーカー。10作品の部品（乗り物・景色・空の姿・色・音）を選び、題と言葉をつけて自分の物語にする。
 * 上の見本は壁紙と同じページ（mix.html）をそのまま動かしている
 */
class MakerActivity : AppCompatActivity() {
    private val prefs by lazy { Settings.prefs(this) }
    private val main = Handler(Looper.getMainLooper())
    private lateinit var recipe: Recipe
    private var isNew = true
    private var web: WebView? = null
    private var stage: FrameLayout? = null
    private var note: TextView? = null
    private var drawn = false
    private var front = false
    private var url = ""
    private var title: EditText? = null
    private var words: EditText? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val now = Settings.work(prefs)
        val old = intent.getStringExtra("id")?.let { id -> Works.recipes.firstOrNull { it.id == id } }
        isNew = old == null
        // 新しくつくるときは、いま映している物語から始める
        val from = now.id.takeIf { id -> Parts.list.any { it.id == id } } ?: Parts.list[0].id
        val base = Works.recipe(now) ?: Recipe("", "", "", from, from, from, from, from)
        recipe = state?.getString("recipe")?.let { Recipe.of(JSONObject(it)) } ?: old ?: base.copy(id = "my" + UUID.randomUUID().toString().take(8), title = "", words = "")
        build()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("recipe", current().json().toString())
    }

    override fun onResume() { super.onResume(); front = true; web?.onResume(); play() }

    override fun onPause() {
        front = false
        web?.evaluateJavascript("window.Ginga&&Ginga.pause()", null)
        web?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        dropWeb()
        super.onDestroy()
    }

    /** 入力欄の中身も合わせた、いまの材料 */
    private fun current() = recipe.copy(title = title?.text?.toString() ?: recipe.title, words = words?.text?.toString()?.let(Recipe::tidyWords) ?: recipe.words)

    private fun build() {
        val wide = resources.configuration.screenWidthDp >= 600
        val box = FrameLayout(this).apply { setBackgroundColor(NIGHT) }
        stage = box
        note = label("見本を用意しています…", 13f, LINE).apply { gravity = Gravity.CENTER }
        box.addView(note, FrameLayout.LayoutParams(-1, -1))
        val list = column().apply { setPadding(dp(18), dp(8), dp(18), dp(24)) }
        val scroll = NestedScrollView(this).apply { addView(list) }
        list.addView(button("おまかせで混ぜる", false) {
            fun any() = Parts.list.random().id
            recipe = current().copy(vehicle = any(), scene = any(), figures = any(), colors = any(), sound = any())
            groups.forEach { it() }
            load()
        }, LinearLayout.LayoutParams(-1, dp(56)))
        list.parts("乗り物", { it.vehicle }, { recipe.vehicle }) { recipe = recipe.copy(vehicle = it) }
        list.parts("景色", { SCENES.getValue(it.id) }, { recipe.scene }) { recipe = recipe.copy(scene = it) }
        list.parts("空に浮かぶ姿", { it.short.take(3).joinToString("・") }, { recipe.figures }) { recipe = recipe.copy(figures = it) }
        list.parts("空と水の色", { COLORS.getValue(it.id) }, { recipe.colors }) { recipe = recipe.copy(colors = it) }
        list.parts("音", { SOUNDS.getValue(it.id) }, { recipe.sound }, reload = false) { recipe = recipe.copy(sound = it) }
        title = field(list, "題（${Recipe.TITLE}字まで）", recipe.title, "名のない物語", 1).apply { filters = arrayOf(InputFilter.LengthFilter(Recipe.TITLE)) }
        words = field(list, "言葉（1行16字、4行まで。書かなければ、元の物語の一節）", recipe.words.replace("/", "\n"), "", 4)
        list.addView(label("題と言葉は、設定の「題と物語の一節を表示する」をオンにすると、壁紙に出ます", 12.5f, DIM).apply { setPadding(0, dp(6), 0, dp(14)) })
        list.addView(button(if (isNew) "この物語を保存する" else "変更を保存する", true) { save() }, LinearLayout.LayoutParams(-1, dp(56)))
        if (!isNew) list.addView(button("この物語を削除する", false) {
            AlertDialog.Builder(this).setMessage("「${recipe.title}」を削除しますか？ 元には戻せません")
                .setPositiveButton("削除する") { _, _ -> remove() }.setNegativeButton("やめる", null).show()
        }, LinearLayout.LayoutParams(-1, dp(56)))
        val root = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setBackgroundColor(BASE)
            addView(box, if (wide) LinearLayout.LayoutParams(0, -1, 1f) else LinearLayout.LayoutParams(-1, 0, .85f))
            addView(scroll, if (wide) LinearLayout.LayoutParams(0, -1, 1.1f) else LinearLayout.LayoutParams(-1, 0, 1f))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            scroll.setPadding(0, if (wide) b.top else 0, b.right, b.bottom)
            scroll.clipToPadding = false
            insets
        }
        setContentView(root)
        main.postDelayed({ load() }, 200)
    }

    private val groups = ArrayList<() -> Unit>()

    /** 部品をひとつ選ぶ列。名前は元の作品ごとの呼び名 */
    private fun LinearLayout.parts(name: String, show: (Work) -> String, now: () -> String, reload: Boolean = true, set: (String) -> Unit) {
        addView(label(name, 15.5f, Color.WHITE).apply { setPadding(0, dp(14), 0, dp(2)); ViewCompat.setAccessibilityHeading(this, true) })
        val chips = Parts.list.map { w ->
            w.id to Chip(context).apply {
                id = View.generateViewId()
                text = show(w)
                isCheckable = true
                isCheckedIconVisible = false
                chipBackgroundColor = states(LAMP, SOFT)
                chipStrokeWidth = 0f
                setTextColor(states(NIGHT, LINE))
                isChecked = w.id == now()
                setOnClickListener { set(w.id); if (reload) load() }
            }
        }
        addView(ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(8)
            chipSpacingVertical = 0
            chips.forEach { addView(it.second) }
        })
        groups += { chips.first { it.first == now() }.second.isChecked = true }
    }

    private fun field(list: LinearLayout, name: String, text: String, hint: String, lines: Int): EditText {
        list.addView(label(name, 15.5f, Color.WHITE).apply { setPadding(0, dp(16), 0, dp(4)) })
        return EditText(this).apply {
            setText(text)
            this.hint = hint
            contentDescription = name
            inputType = InputType.TYPE_CLASS_TEXT or if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
            maxLines = lines
            setTextColor(Color.WHITE)
            setHintTextColor(DIM)
            typeface = WidgetArt.font(context)
            backgroundTintList = ColorStateList.valueOf(LAMP)
            list.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }

    /* ── 見本 ── */

    /** 続けて選んだときは、落ち着いてから1回だけ読み込む */
    private fun load() {
        main.removeCallbacks(loading)
        main.postDelayed(loading, 350)
    }

    private fun sample() = recipe.copy(title = "", words = "").work().page + "&q=4#wallpaper"

    private val loading = Runnable {
        val next = sample()
        if (next == url) return@Runnable
        url = next
        drawn = false
        note?.visibility = View.VISIBLE
        note?.bringToFront()
        try {
            (web ?: newWeb().also { web = it; stage?.addView(it, 0, FrameLayout.LayoutParams(-1, -1)) }).loadUrl(BASE_URL + next)
        } catch (e: Exception) {
            Log.e(TAG, "見本を用意できませんでした", e)
            note?.text = "見本を出せませんでした。選んだ内容は、このまま保存できます"
        }
    }

    private fun play() {
        if (front) web?.evaluateJavascript("window.Ginga&&(Ginga.wall({fps:30,sound:0}),Ginga.resume())", null)
    }

    @SuppressLint("SetJavaScriptEnabled") // 読み込むのは同梱のファイルだけ
    private fun newWeb() = WebView(this).apply {
        setBackgroundColor(NIGHT)
        settings.javaScriptEnabled = true
        settings.textZoom = 100
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                Log.i(TAG, "maker ${m.messageLevel()} ${m.message()}")
                if (m.message().startsWith("ginga:drawn")) this@MakerActivity.url.let { of -> main.postDelayed({ if (of == this@MakerActivity.url) { drawn = true; note?.visibility = View.INVISIBLE } }, 300) }
                return true
            }
        }
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, done: String) = play()
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                dropWeb()
                this@MakerActivity.url = ""
                note?.text = "見本を出せませんでした。選んだ内容は、このまま保存できます"
                note?.visibility = View.VISIBLE
                return true
            }
        }
    }

    private fun dropWeb() {
        val v = web ?: return
        web = null
        drawn = false
        (v.parent as? ViewGroup)?.removeView(v)
        v.destroy()
    }

    /* ── 保存・削除 ── */

    private fun save() {
        val r = current().let { it.copy(title = Recipe.tidyTitle(it.title)) }
        photo(r.id) {
            Works.save(prefs, r)
            Works.all.firstOrNull { it.id == r.id }?.let { Settings.choose(prefs, it) }
            ControlWidget.show(this, stop = 0)
            finish()
        }
    }

    private fun remove() {
        val was = Settings.work(prefs).id == recipe.id
        Works.remove(prefs, recipe.id)
        if (was) Settings.choose(prefs, Works.built[0])
        prefs.edit().putStringSet("favs", Settings.favs(prefs) - recipe.id).apply()
        picture(this, recipe.id).delete()
        ControlWidget.show(this, stop = 0)
        finish()
    }

    /** 見本の絵を、一覧の絵として写しておく。写せなければ景色の絵で代える */
    private fun photo(id: String, then: () -> Unit) {
        val file = picture(this, id)
        val v = web
        // 選び直した直後は、まだ前の組み合わせが映っている
        if (!drawn || sample() != url || v == null || v.width == 0) { file.delete(); return then() }
        val at = IntArray(2).also(v::getLocationInWindow)
        val w = 540
        val b = Bitmap.createBitmap(w, w * v.height / v.width, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(window, Rect(at[0], at[1], at[0] + v.width, at[1] + v.height), b, {
                if (it == PixelCopy.SUCCESS) {
                    file.parentFile?.mkdirs()
                    @Suppress("DEPRECATION") file.outputStream().use { o -> b.compress(Bitmap.CompressFormat.WEBP, 88, o) }
                } else file.delete()
                then()
            }, main)
        } catch (e: IllegalArgumentException) {
            file.delete()
            then()
        }
    }

    /* ── 部品 ── */

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(s: String, sp: Float, color: Int) = TextView(this).apply { text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color) }
    private fun states(on: Int, off: Int) = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(on, off))
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun button(s: String, strong: Boolean, act: () -> Unit) = MaterialButton(this).apply {
        text = s
        textSize = 15.5f
        cornerRadius = dp(28)
        insetTop = dp(4)
        insetBottom = dp(4)
        backgroundTintList = ColorStateList.valueOf(if (strong) LAMP else SOFT)
        setTextColor(if (strong) NIGHT else Color.WHITE)
        setOnClickListener { act() }
    }

    companion object {
        private const val TAG = "Ginga"
        private const val BASE_URL = "file:///android_asset/ginga/"
        private val NIGHT = Color.rgb(4, 8, 20)
        private val BASE = Color.rgb(9, 14, 34)
        private val LAMP = Color.rgb(255, 194, 122)
        private val LINE = Color.rgb(230, 238, 251)
        private val SOFT = ColorUtils.blendARGB(BASE, LINE, .15f)
        private val DIM = ColorUtils.blendARGB(BASE, LINE, .68f)

        fun picture(c: Context, id: String) = File(c.filesDir, "mine/$id.webp")

        val SCENES = mapOf("ginga" to "天の川の川原", "taketori" to "光る竹林", "tanabata" to "笹の岸辺", "urashima" to "珊瑚の海", "snowqueen" to "氷の森", "kaitei" to "深い海の底", "senya" to "砂漠の都", "ningyo" to "灯台の海", "alice" to "きのこの森", "peterpan" to "夜の町")
        val COLORS = mapOf("ginga" to "藍と青白", "taketori" to "竹の緑と金", "tanabata" to "群青と桃", "urashima" to "珊瑚と翡翠", "snowqueen" to "氷の青", "kaitei" to "深い藍", "senya" to "紫と橙", "ningyo" to "真珠と朝焼け", "alice" to "紅紫", "peterpan" to "紺と星の金")
        val SOUNDS = mapOf("ginga" to "線路と汽笛", "taketori" to "琴", "tanabata" to "琴と川波", "urashima" to "泡と琴", "snowqueen" to "橇の鈴", "kaitei" to "潜水艦の音", "senya" to "太鼓と弦", "ningyo" to "波と貝の笛", "alice" to "時計の針", "peterpan" to "鐘と風")
    }
}
