package jp.personal.ginga

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 操作盤の絵。板や枠は描かず、作品の道のりをそのまま夜空に浮かべる。
 * 寸法は res/layout/widget*.xml の押しどころと揃える（右の GO_DP が出発、左は上から停車場・視点・物語）。
 * どの作品も「道・印・出発の輪」の3つだけを描き分け、文字の位置は同じにする
 */
object WidgetArt {
    const val GO_DP = 88f
    private const val TOP = 0.46f
    private const val MID = 0.73f
    private const val SCENE_TOP = 0.62f   // 場面と視点だけの操作盤（widget_scene.xml）
    private const val CLOCK = 0.4f        // 全部入りの時計の高さ（widget_full.xml）
    private const val MAX_PIXELS = 1_200_000f
    private const val TAU = (2 * PI).toFloat()
    private const val NIGHT = 0x040814
    private var face: Typeface? = null

    /** 同梱の書体は使う字だけの抜粋。無い字（つくった物語の題など）は、端末の明朝で補う */
    fun font(c: Context): Typeface = face ?: (
        if (Build.VERSION.SDK_INT >= 29) Typeface.CustomFallbackBuilder(FontFamily.Builder(Font.Builder(c.assets, "zen-antique.ttf").build()).build()).setSystemFallback("serif").build()
        else Typeface.createFromAsset(c.assets, "zen-antique.ttf")
    ).also { face = it }

    /** sample は設定画面の見本用。本物では端末が描く時刻も、絵の中に描く */
    fun draw(c: Context, kind: Panel, k: Work, wDp: Float, hDp: Float, at: Int, view: Int, share: Int = 1, sample: Boolean = false): Bitmap {
        // ホームへ渡せる絵の合計には上限（画面1.5枚分）がある。share 枚で分け合い、超えないように細かさを抑える
        val d = minOf(c.resources.displayMetrics.density, sqrt(MAX_PIXELS / share / (wDp * hDp)))
        val bmp = Bitmap.createBitmap((wDp * d).toInt(), (hDp * d).toInt(), Bitmap.Config.ARGB_8888)
        val g = Canvas(bmp).apply { scale(d, d) }
        val here = at.coerceIn(0, k.stops.size - 1)
        val f = font(c)
        when (kind) {
            Panel.CONTROL -> panel(g, f, k, wDp, hDp, here, view)
            Panel.FULL -> { // 上に時計、下に操作盤をそのまま
                val top = hDp * CLOCK
                shade(g, f, k, wDp, hDp)
                if (sample) clock(g, f, k, wDp, top)
                g.translate(0f, top)
                panel(g, f, k, wDp, hDp - top, here, view, shade = false)
            }
            Panel.SCENE -> panel(g, f, k, wDp, hDp, here, view, buttons = false)
            Panel.DATE -> {
                shade(g, f, k, wDp, hDp)
                if (sample) clock(g, f, k, wDp, hDp)
            }
            Panel.PLACE -> Pen(g, f, k, wDp, hDp, here, wDp, hDp * .52f, 12f, minOf(wDp / 6 * .15f, hDp * .14f, 12f)).small(kind, sample)
            Panel.CLOCK -> (wDp - GO_DP).let { l -> Pen(g, f, k, wDp, hDp, here, l, hDp * .635f, minOf(16f, hDp * .125f), minOf(l / 6 * .14f, hDp * .046f, 8f)).small(kind, sample) }
            else -> Pen(g, f, k, wDp, hDp, here, wDp, hDp * .28f, minOf(20f, hDp * .25f), minOf(wDp / 6 * .13f, hDp * .085f, 8f)).small(kind, sample)
        }
        return bmp
    }

    /** 縁の見えない淡い影。どんな景色の上でも文字が読めるように */
    private fun shade(g: Canvas, f: Typeface, k: Work, w: Float, h: Float) = Pen(g, f, k, w, h, 0, w, h / 2, 12f, 6f).glow(w / 2, h / 2, w / 2, h / 2, NIGHT, 120)

    /** 見本に描く時刻と日付（本物は端末が描く） */
    private fun clock(g: Canvas, f: Typeface, k: Work, w: Float, h: Float) = Pen(g, f, k, w, h, 0, w, h / 2, 12f, 6f).run {
        write("21:08", w / 2, h * .37f, minOf(h * .52f, w * .24f), 0xFFFFFF)
        write("12月25日 金曜日", w / 2, h * .82f, minOf(h * .19f, w * .085f), k.lamp)
    }

    /** 場面・視点・物語・出発の操作盤。buttons=false なら場面と視点だけで、幅も高さも使い切る */
    private fun panel(g: Canvas, f: Typeface, k: Work, w: Float, h: Float, here: Int, view: Int, buttons: Boolean = true, shade: Boolean = true) {
        val l = if (buttons) w - GO_DP else w
        val top = if (buttons) TOP else SCENE_TOP
        val mid = if (buttons) MID else 1f
        Pen(g, f, k, w, h, here, l, h * top * .36f, minOf(15f, l / 6 / 3.75f, h * top * .272f), minOf(l / 6 * .15f, h * top * .122f, 9f)).run {
            if (shade) glow(w / 2, h / 2, w / 2, h / 2, NIGHT, 120)
            road()
            k.short.forEachIndexed { i, s -> write(s, x(i), h * top * .76f, size, if (i == here) k.lamp else k.line) }
            val vs = left / k.views.size
            val vy = h * (top + (mid - top) * .48f)
            k.views.forEachIndexed { i, s ->
                write(s, vs * (i + .5f), vy, minOf(size * .94f, vs * .8f / s.length), if (i == view) k.lamp else dim(k.line))
                if (i > 0) glow(vs * i, vy, 2.2f, 2.2f, k.line, 130)
            }
            if (!buttons) return@run
            story(h * (mid + (1 - mid) * .46f), minOf(13f, h * .112f))
            go(w - GO_DP / 2, h / 2, minOf(GO_DP * .37f, h * .36f))
        }
    }

    private fun dim(rgb: Int) = Color.rgb((rgb shr 16 and 255) * 84 / 100, (rgb shr 8 and 255) * 86 / 100, (rgb and 255) * 92 / 100)
    private fun a(rgb: Int, alpha: Int) = (rgb and 0xFFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    /** left=道と題を描く幅、y=道の高さ、size=字の大きさ、u=印の大きさの単位 */
    private class Pen(val g: Canvas, val font: Typeface, val k: Work, val w: Float, val h: Float, val at: Int, val left: Float, val y: Float, val size: Float, val u: Float) {
        val slot = left / k.stops.size
        private val last = k.stops.size - 1   // 場面の数は作品ごとに違う
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; letterSpacing = .06f }
        private val box = Rect()

        fun x(i: Int) = slot * (i + .5f)

        fun glow(x: Float, y: Float, rx: Float, ry: Float, rgb: Int, alpha: Int) {
            if (alpha <= 0) return
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(
                0f, 0f, 1f, intArrayOf(a(rgb, alpha), a(rgb, alpha * 72 / 100), a(rgb, alpha / 4), a(rgb, 0)),
                floatArrayOf(0f, .45f, .78f, 1f), Shader.TileMode.CLAMP,
            ).apply { setLocalMatrix(Matrix().apply { setScale(rx, ry); postTranslate(x, y) }) }
            p.color = Color.WHITE
            g.drawRect(x - rx, y - ry, x + rx, y + ry, p)
            p.shader = null
        }

        fun write(s: String, x: Float, mid: Float, size: Float, rgb: Int) {
            text.textSize = size
            text.color = a(rgb, 255)
            text.setShadowLayer(size * .5f, 0f, 0f, a(NIGHT, 235))
            // 字の余白ではなく、見えている形の中心を合わせる（出発の輪の中でずれないように）
            text.getTextBounds(s, 0, s.length, box)
            repeat(2) { g.drawText(s, x - box.exactCenterX(), mid - box.exactCenterY(), text) }
        }

        private fun line(rgb: Int, alpha: Int, width: Float, path: Path) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = width
            p.color = a(rgb, alpha)
            g.drawPath(path, p)
        }

        private fun fill(rgb: Int, alpha: Int, path: Path) {
            p.style = Paint.Style.FILL
            p.color = a(rgb, alpha)
            g.drawPath(path, p)
        }

        private fun dot(x: Float, y: Float, r: Float, rgb: Int, alpha: Int = 255) {
            p.style = Paint.Style.FILL
            p.color = a(rgb, alpha)
            g.drawCircle(x, y, r, p)
        }

        private fun ring(x: Float, y: Float, r: Float, rgb: Int, alpha: Int = 255, width: Float = 1f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = width
            p.color = a(rgb, alpha)
            g.drawCircle(x, y, r, p)
        }

        private fun poly(vararg xy: Float, close: Boolean = false) = Path().apply {
            moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
            if (close) close()
        }

        private fun curve(x0: Float, x1: Float, f: (Float) -> Float) = Path().apply {
            val n = 90
            for (i in 0..n) { val t = x0 + (x1 - x0) * i / n; if (i == 0) moveTo(t, f(t)) else lineTo(t, f(t)) }
        }

        /** 道。いま居る所までを灯の色にする */
        private fun trail(f: (Float) -> Float, alpha: Int = 120, width: Float = .9f, from: Float = x(0), to: Float = x(k.stops.size - 1)) {
            line(k.line, alpha, width, curve(from, to, f))
            if (at > 0) {
                line(k.lamp, 60, width + 3f, curve(from, x(at), f))
                line(k.lamp, 235, width, curve(from, x(at), f))
            }
        }

        /** 印の色と、いま居る印のまわりの灯り */
        private fun mark(i: Int, y: Float): Int {
            if (i == at) glow(x(i), y, u * 2.3f, u * 2.3f, k.lamp, 175)
            return if (i <= at) k.lamp else k.line
        }

        private fun star(x: Float, y: Float, r: Float, waist: Float = .24f, n: Int = 4, turn: Float = 0f) = Path().apply {
            for (i in 0 until n * 2) {
                val q = i * PI.toFloat() / n - PI.toFloat() / 2 + turn
                val l = if (i % 2 == 0) r else r * waist
                if (i == 0) moveTo(x + cos(q) * l, y + sin(q) * l) else lineTo(x + cos(q) * l, y + sin(q) * l)
            }
            close()
        }

        private fun leaf(x: Float, y: Float, angle: Float, len: Float) = Path().apply {
            val cx = cos(angle); val sy = sin(angle)
            moveTo(x, y)
            quadTo(x + cx * len * .4f - sy * len * .16f, y + sy * len * .4f + cx * len * .16f, x + cx * len, y + sy * len)
            quadTo(x + cx * len * .4f + sy * len * .16f, y + sy * len * .4f - cx * len * .16f, x, y)
        }

        private fun flake(x: Float, y: Float, r: Float) = Path().apply {
            for (i in 0 until 6) {
                val q = i * TAU / 6 - TAU / 4
                fun at(l: Float, side: Float) = floatArrayOf(x + cos(q) * l - sin(q) * side, y + sin(q) * l + cos(q) * side)
                moveTo(x, y); at(r, 0f).let { lineTo(it[0], it[1]) }
                for (s in listOf(-1, 1)) {
                    at(r * .85f, s * r * .26f).let { moveTo(it[0], it[1]) }
                    at(r * .56f, 0f).let { lineTo(it[0], it[1]) }
                }
            }
        }

        /** 葱花形の窓 */
        private fun arch(x: Float, y: Float, w: Float, h: Float) = Path().apply {
            moveTo(x - w, y + h)
            lineTo(x - w, y - h * .1f)
            cubicTo(x - w * 1.1f, y - h * .6f, x - w * .2f, y - h * .6f, x, y - h * 1.15f)
            cubicTo(x + w * .2f, y - h * .6f, x + w * 1.1f, y - h * .6f, x + w, y - h * .1f)
            lineTo(x + w, y + h)
            close()
        }

        private fun suit(kind: Int, x: Float, y: Float, r: Float) = Path().apply {
            fun heart(s: Float) { // s=1 でハート、-1 で上下を返す（スペードの葉）
                moveTo(x, y + s * r)
                cubicTo(x - r * 1.5f, y - s * r * .1f, x - r * .75f, y - s * r * 1.15f, x, y - s * r * .4f)
                cubicTo(x + r * .75f, y - s * r * 1.15f, x + r * 1.5f, y - s * r * .1f, x, y + s * r)
            }
            when (kind) {
                0 -> { heart(-1f); moveTo(x, y + r * .2f); lineTo(x - r * .38f, y + r); lineTo(x + r * .38f, y + r); close() }
                1 -> heart(1f)
                2 -> { moveTo(x, y - r); lineTo(x + r * .72f, y); lineTo(x, y + r); lineTo(x - r * .72f, y); close() }
                else -> {
                    addCircle(x, y - r * .5f, r * .44f, Path.Direction.CW)
                    addCircle(x - r * .5f, y + r * .18f, r * .44f, Path.Direction.CW)
                    addCircle(x + r * .5f, y + r * .18f, r * .44f, Path.Direction.CW)
                    moveTo(x, y - r * .1f); lineTo(x - r * .34f, y + r); lineTo(x + r * .34f, y + r); close()
                }
            }
        }

        /** 翼をひろげた夜鷹 */
        private fun bird(x: Float, y: Float, r: Float) = Path().apply {
            moveTo(x - r, y - r * .34f)
            quadTo(x - r * .45f, y - r * .46f, x - r * .1f, y - r * .1f)
            lineTo(x, y - r * .28f)
            lineTo(x + r * .1f, y - r * .1f)
            quadTo(x + r * .45f, y - r * .46f, x + r, y - r * .34f)
            quadTo(x + r * .4f, y - r * .06f, x + r * .13f, y + r * .18f)
            lineTo(x + r * .18f, y + r * .56f)
            lineTo(x - r * .18f, y + r * .56f)
            lineTo(x - r * .13f, y + r * .18f)
            quadTo(x - r * .4f, y - r * .06f, x - r, y - r * .34f)
            close()
        }

        /** 糸に下がる露 */
        private fun drop(x: Float, y: Float, r: Float) = Path().apply {
            moveTo(x, y - r * 1.3f)
            cubicTo(x + r * .2f, y - r * .6f, x + r * .8f, y - r * .2f, x + r * .8f, y + r * .3f)
            cubicTo(x + r * .8f, y + r * 1.15f, x - r * .8f, y + r * 1.15f, x - r * .8f, y + r * .3f)
            cubicTo(x - r * .8f, y - r * .2f, x - r * .2f, y - r * .6f, x, y - r * 1.3f)
            close()
        }

        /** 巻いた雲・蔓。turn から始めて、side の向きへ内に巻く */
        private fun curl(x: Float, y: Float, r: Float, turn: Float, side: Float) = Path().apply {
            for (i in 0..30) {
                val q = turn + side * i * .32f
                val l = r * (1f - i * .029f)
                if (i == 0) { moveTo(x + cos(q) * l, y + sin(q) * l) } else { lineTo(x + cos(q) * l, y + sin(q) * l) }
            }
        }

        /** 羽根。先が細く、軸のまわりがふくらむ */
        private fun feather(x: Float, y: Float, angle: Float, len: Float) = Path().apply {
            val c = cos(angle)
            val s = sin(angle)
            moveTo(x - c * len * .5f, y - s * len * .5f)
            quadTo(x - c * len * .2f - s * len * .34f, y - s * len * .2f + c * len * .34f, x + c * len * .5f, y + s * len * .5f)
            quadTo(x + c * len * .1f + s * len * .26f, y + s * len * .1f - c * len * .26f, x - c * len * .5f, y - s * len * .5f)
            close()
        }

        /** 海から上がる鯨の尾 */
        private fun fluke(x: Float, y: Float, r: Float) = Path().apply {
            moveTo(x - r * .2f, y + r * .95f)
            quadTo(x - r * .06f, y + r * .15f, x - r * .3f, y - r * .05f)
            quadTo(x - r * .8f, y - r * .18f, x - r * 1.15f, y - r * .78f)
            quadTo(x - r * .5f, y - r * .86f, x, y - r * .4f)
            quadTo(x + r * .5f, y - r * .86f, x + r * 1.15f, y - r * .78f)
            quadTo(x + r * .8f, y - r * .18f, x + r * .3f, y - r * .05f)
            quadTo(x + r * .06f, y + r * .15f, x + r * .2f, y + r * .95f)
            close()
        }

        /** 満ち欠けする月の、照らされた側。full=0 で新月、1 で満月 */
        private fun moon(x: Float, y: Float, r: Float, full: Float) = Path().apply {
            val e = (1f - full * 2f) * r * 1.333f
            moveTo(x, y - r)
            cubicTo(x + r * 1.333f, y - r, x + r * 1.333f, y + r, x, y + r)
            cubicTo(x + e, y + r, x + e, y - r, x, y - r)
            close()
        }

        /** 水晶。turn=0 で先が上 */
        private fun gem(x: Float, y: Float, r: Float) = Path().apply {
            moveTo(x, y - r)
            lineTo(x + r * .55f, y - r * .35f)
            lineTo(x + r * .4f, y + r * .7f)
            lineTo(x, y + r)
            lineTo(x - r * .4f, y + r * .7f)
            lineTo(x - r * .55f, y - r * .35f)
            close()
            moveTo(x, y - r)
            lineTo(x, y + r)
            moveTo(x - r * .55f, y - r * .35f)
            lineTo(x, y - r * .1f)
            lineTo(x + r * .55f, y - r * .35f)
        }

        /** 薔薇: 花びらの重なりを渦で */
        private fun rose(x: Float, y: Float, r: Float, rgb: Int, alpha: Int) {
            for (j in 0 until 5) dot(x + cos(j * TAU / 5) * r * .42f, y + sin(j * TAU / 5) * r * .42f, r * .56f, rgb, alpha / 2)
            line(rgb, alpha, .9f, curl(x, y, r * .86f, 0f, 1f))
        }

        /** 地面から伸びる茎。bend だけ左右にくねる */
        private fun stem(x: Float, y0: Float, y1: Float, bend: Float) = Path().apply {
            val h = y1 - y0
            moveTo(x, y0)
            cubicTo(x + bend, y0 + h * .3f, x - bend, y0 + h * .65f, x, y1)
        }

        fun road() {
            when (k.look) {
                "taketori" -> { // 横に渡した竹。節が停車場で、いま居る節の中が光る
                    val t = u * .42f
                    for (s in listOf(-t, t)) trail({ y + s }, 130)
                    glow(x(at), y, slot * .46f, t * 2.4f, k.lamp, 200)
                    for (i in 0..last) {
                        val c = mark(i, y)
                        for (e in listOf(-1.1f, 1.1f)) line(c, 210, 1f, poly(x(i) + e, y - t * 1.5f, x(i) + e, y + t * 1.5f))
                        if (i < last) {
                            val up = if (i % 2 == 0) -1f else 1f
                            for (q in listOf(.35f, .75f, 1.15f)) fill(0xA8DDA0, 150, leaf(x(i) + slot * .5f, y + up * t, up * q, u * 1.7f))
                        }
                    }
                }
                "tanabata" -> { // 笹の枝から下がる短冊
                    val inks = intArrayOf(0xFF9DB0, 0x9FD8FF, 0xFFE08A, 0xD0B4FF, 0x9CEBC0, 0xFFFFFF)
                    val top = { t: Float -> y - u * 1.75f + sin(t / slot * 1.3f) * u * .28f }
                    trail(top, 150, from = slot * .15f, to = left - slot * .15f)
                    for (i in 0..last) {
                        val cx = x(i)
                        val ty = top(cx)
                        for (s in listOf(-1f, 1f)) fill(0xA8E0B4, 165, leaf(cx + s * u * .5f, top(cx + s * u * .5f), PI.toFloat() / 2 - s * .95f, u * 1.35f))
                        mark(i, y)
                        line(k.line, 150, .7f, poly(cx, ty, cx, y - u * .7f))
                        val strip = Path().apply { addRect(cx - u * .42f, y - u * .7f, cx + u * .42f, y + u * 1.25f, Path.Direction.CW) }
                        fill(inks[i], if (i == at) 245 else 135, strip)
                        line(if (i == at) 0xFFFFFF else inks[i], 230, .7f, strip)
                    }
                }
                "urashima" -> { // うねる潮の筋と、泡
                    val f = { t: Float -> y + sin(t / slot * PI.toFloat()) * u * .55f }
                    trail(f)
                    line(k.line, 60, .8f, curve(x(0), x(last)) { f(it) + u * .75f })
                    for (i in 0..last) {
                        val c = mark(i, f(x(i)))
                        val r = u * (if (i == at) .92f else .62f)
                        dot(x(i), f(x(i)), r, c, if (i == at) 120 else 45)
                        ring(x(i), f(x(i)), r, c)
                        dot(x(i) - r * .36f, f(x(i)) - r * .4f, r * .2f, 0xFFFFFF)
                        ring(x(i) + u * 1.1f, f(x(i)) - u * 1.05f, u * .22f, k.line, 150, .8f)
                        ring(x(i) + u * .75f, f(x(i)) - u * 1.7f, u * .13f, k.line, 120, .8f)
                    }
                }
                "snowqueen" -> { // 雪の結晶をつなぐ霜の線
                    trail({ y }, 80)
                    for (i in 0..last) {
                        val c = mark(i, y)
                        glow(x(i), y, u * 1.3f, u * 1.3f, NIGHT, 120)
                        line(c, 240, if (i == at) 1.2f else .8f, flake(x(i), y, u * (if (i == at) 1.5f else 1.05f)))
                        if (i < last) for (q in listOf(.36f, .5f, .64f)) line(k.line, 130, .7f, star(x(i) + slot * q, y + sin(q * 40 + i) * u * .5f, u * .2f))
                    }
                }
                "kaitei" -> { // 深度計の目盛りと針
                    trail({ y + u * .7f }, 170)
                    for (i in 0..last * 10) {
                        val t = x(0) + slot * i / 10f
                        val l = when { i % 10 == 0 -> 1.5f; i % 5 == 0 -> 1f; else -> .55f }
                        line(if (t <= x(at) + .1f) k.lamp else k.line, if (i % 10 == 0) 240 else 130, if (i % 10 == 0) 1.2f else .7f, poly(t, y + u * .7f, t, y + u * (.7f - l)))
                    }
                    mark(at, y)
                    fill(k.lamp, 255, poly(x(at), y - u * .75f, x(at) - u * .48f, y - u * 1.75f, x(at) + u * .48f, y - u * 1.75f, close = true))
                    for (i in 0..last) if (i != at) ring(x(i), y - u * 1.3f, u * .26f, if (i < at) k.lamp else k.line, 220, .9f)
                }
                "senya" -> { // 砂丘の稜線と、灯のともる窓
                    val f = { t: Float -> y + u * (.95f + .42f * sin(t / slot * 2.1f) + .2f * sin(t / slot * 4.7f + 1)) }
                    trail(f, 150)
                    line(k.line, 55, .8f, curve(x(0), x(last)) { f(it + slot * .4f) + u * .5f })
                    for (i in 0..last) {
                        val c = mark(i, y)
                        val win = arch(x(i), y - u * .1f, u * .58f, u * (if (i == at) 1.15f else .92f))
                        fill(if (i <= at) k.lamp else NIGHT, if (i == at) 235 else if (i < at) 110 else 90, win)
                        line(c, 240, .9f, win)
                        line(if (i == at) NIGHT else c, 150, .7f, poly(x(i), y - u * .8f, x(i), y + u * .8f))
                    }
                }
                "ningyo" -> { // たるんだ糸に連なる真珠
                    val f = { t: Float -> val q = ((t - x(0)) / slot).let { it - kotlin.math.floor(it) }; y - u * .5f + u * 1.5f * 4 * q * (1 - q) * .55f }
                    trail(f, 110, .7f)
                    for (i in 0..last) {
                        if (i < last) for (j in 1..5) { val t = x(i) + slot * j / 6f; dot(t, f(t), u * (.17f + .07f * (1 - kotlin.math.abs(j - 3) / 3f)), if (i < at) k.lamp else k.line, 215) }
                        mark(i, f(x(i)))
                        val r = u * (if (i == at) .92f else .6f)
                        dot(x(i), f(x(i)), r, if (i <= at) k.lamp else k.line, 235)
                        glow(x(i) + r * .3f, f(x(i)) + r * .35f, r * .8f, r * .8f, 0x7E8FD0, 110)
                        dot(x(i) - r * .32f, f(x(i)) - r * .34f, r * .26f, 0xFFFFFF)
                    }
                }
                "alice" -> { // トランプの印と、点々の道
                    for (i in 0 until last) for (j in 2..6) dot(x(i) + slot * j / 8f, y, .9f, if (i < at) k.lamp else k.line, if (i < at) 235 else 140)
                    for (i in 0..last) {
                        val c = mark(i, y)
                        val s = suit(i % 4, x(i), y, u * (if (i == at) 1.2f else .92f))
                        if (i <= at) fill(c, if (i == at) 255 else 150, s)
                        line(c, 235, .9f, s)
                    }
                }
                "peterpan" -> { // 町の屋根の上に並ぶ星
                    val roofs = Path().apply {
                        var t = slot * .1f
                        var i = 0
                        moveTo(t, y + u * 1.7f)
                        while (t < left - slot * .35f) {
                            val b = slot * (.2f + .07f * (i * 7 % 3))
                            val top = y + u * (1.05f - .3f * (i * 5 % 3))
                            lineTo(t, top)
                            if (i % 5 == 3) lineTo(t + b / 2, top - u * 1.1f) else lineTo(t + b / 2, top - u * .45f)
                            lineTo(t + b, top)
                            t += b
                            i++
                        }
                        lineTo(t, y + u * 1.7f)
                    }
                    line(k.line, 95, .8f, roofs)
                    for (i in 0..last) {
                        val sy = y - u * (.75f + .35f * (i * 3 % 2))
                        val c = mark(i, sy)
                        val s = star(x(i), sy, u * (if (i == at) 1.6f else .85f))
                        fill(c, if (i == at) 255 else 220, s)
                        if (i == at) dot(x(i), sy, u * .3f, 0xFFFFFF)
                        dot(x(i) - slot * .2f, y + u * 1.4f, .8f, 0xFFC27A, 210)
                    }
                }
                Works.ISLE -> { // 花・蛍・紅葉・雪をつなぐ、季節の弧
                    val f = { t: Float -> y - u * .35f + (t / left - .5f).let { it * it } * u * 5f }
                    trail(f, 110)
                    val inks = intArrayOf(0xFFB7CB, 0xC8F79A, 0xFF9A5E, 0xCFE8FF)
                    for (i in 0..3) {
                        val cy = f(x(i))
                        val r = u * (if (i == at) 1.45f else 1.05f)
                        glow(x(i), cy, r * 1.7f, r * 1.7f, NIGHT, 130)
                        if (i == at) glow(x(i), cy, u * 2.6f, u * 2.6f, inks[i], 170)
                        val alpha = if (i == at) 255 else 205
                        when (i) {
                            0 -> { for (q in 0 until 5) { val b = q * TAU / 5 - TAU / 4; dot(x(i) + cos(b) * r * .56f, cy + sin(b) * r * .56f, r * .4f, inks[i], alpha) }; dot(x(i), cy, r * .2f, 0xFFF3D0) }
                            1 -> { for ((ex, ey, s) in listOf(Triple(-.6f, .35f, .24f), Triple(.55f, -.45f, .3f), Triple(.35f, .6f, .16f))) { glow(x(i) + r * ex, cy + r * ey, r * s * 3.2f, r * s * 3.2f, inks[i], 200); dot(x(i) + r * ex, cy + r * ey, r * s, 0xF6FFE0, alpha) } }
                            2 -> { fill(inks[i], alpha, star(x(i), cy, r * 1.05f, .42f, 5)); line(inks[i], alpha, 1f, poly(x(i), cy, x(i) + r * .25f, cy + r * 1.15f)) }
                            else -> line(inks[i], alpha, if (i == at) 1.3f else .9f, flake(x(i), cy, r))
                        }
                    }
                }
                "yodaka" -> { // 空へ昇っていく道と星。いま居る所を夜鷹が飛ぶ
                    val f = { t: Float -> y + u * (1.15f - 2.3f * t / left) + sin(t / slot * 2.2f) * u * .2f }
                    trail(f, 110)
                    for (i in 0..last) {
                        val cy = f(x(i))
                        val c = mark(i, cy)
                        glow(x(i), cy, u * 1.2f, u * 1.2f, NIGHT, 110)
                        if (i == at) { fill(k.lamp, 255, bird(x(i), cy, u * 1.7f)) } else { fill(c, 225, star(x(i), cy, u * .85f)) }
                        if (i < last) dot(x(i) + slot * .4f, f(x(i) + slot * .4f) - u * .95f, .8f, k.line, 190)
                        if (i < last) dot(x(i) + slot * .62f, f(x(i) + slot * .62f) + u * .8f, .6f, k.line, 150)
                    }
                }
                "kumonoito" -> { // 天から下りた糸をつなぐ巣と、露の玉
                    val f = { t: Float -> y - u * .9f + abs(sin((t / slot - .5f) * PI.toFloat())) * u * .85f }
                    trail(f, 120, .7f)
                    line(k.line, 65, .6f, curve(x(0), x(last)) { f(it) * 1.6f - (y - u * .9f) * .6f })
                    for (i in 0..last) {
                        val c = mark(i, y + u * .35f)
                        line(c, 150, .7f, poly(x(i), y - u * 2.4f, x(i), y - u * .4f))
                        val d = drop(x(i), y + u * .45f, u * (if (i == at) 1f else .66f))
                        fill(c, if (i == at) 235 else 70, d)
                        line(c, 240, .9f, d)
                        dot(x(i) - u * .2f, y + u * .35f, u * .17f, 0xFFFFFF, 235)
                        if (i < last) dot(x(i) + slot * .5f, f(x(i) + slot * .5f), u * .2f, if (i < at) k.lamp else k.line, 220)
                    }
                }
                "saiyuki" -> { // 筋斗雲のたなびく道。いま居る雲に如意棒が立つ
                    val f = { t: Float -> y + u * .95f + sin(t / slot * TAU) * u * .16f }
                    trail(f, 130)
                    for (i in 0..last) {
                        val c = mark(i, y + u * .1f)
                        val r = u * (if (i == at) .98f else .72f)
                        glow(x(i), y + u * .2f, r * 1.5f, r * 1.3f, NIGHT, 120)
                        line(c, 240, if (i == at) 1.3f else .9f, curl(x(i) - r * .55f, y + u * .95f - r * .75f, r * .75f, PI.toFloat() / 2, 1f))
                        line(c, 240, if (i == at) 1.3f else .9f, curl(x(i) + r * .6f, y + u * .95f - r * .6f, r * .6f, PI.toFloat() / 2, -1f))
                        if (i == at) {
                            line(k.lamp, 255, 2.4f, poly(x(i) - u * .7f, y + u * .25f, x(i) + u * .95f, y - u * 1.75f))
                            line(0xFFFFFF, 235, 2.4f, poly(x(i) + u * .72f, y - u * 1.47f, x(i) + u * .95f, y - u * 1.75f))
                        }
                    }
                }
                "nutcracker" -> { // よじれたリボンと、樅の木の飾り玉
                    for (s in listOf(-1f, 1f)) trail({ y - u * .95f + sin(it / slot * TAU) * u * .3f * s }, 130)
                    for (i in 0..last) {
                        val c = mark(i, y + u * .2f)
                        val r = u * (if (i == at) 1f else .7f)
                        line(c, 200, .8f, poly(x(i), y - u * .95f, x(i), y + u * .25f - r))
                        dot(x(i), y + u * .25f, r, c, if (i == at) 235 else 60)
                        ring(x(i), y + u * .25f, r, c, 240, .9f)
                        line(if (i == at) NIGHT else c, 170, .8f, curve(x(i) - r * .92f, x(i) + r * .92f) { y + u * .32f + sin((it - x(i)) / r * 4.7f) * r * .2f })
                        dot(x(i) - r * .38f, y + u * .25f - r * .45f, r * .17f, 0xFFFFFF, 235)
                        line(c, 230, 1.6f, poly(x(i) - r * .22f, y + u * .2f - r, x(i) + r * .22f, y + u * .2f - r))
                        if (i < last) line(k.line, 170, .7f, flake(x(i) + slot * .5f, y + u * .45f, u * .42f))
                    }
                }
                "icarus" -> { // 太陽へ昇り、落ちていく飛びの跡と羽根
                    val f = { t: Float -> y + u * (1.05f - 2.1f * sin(PI.toFloat() * (t / left).pow(1.3f))) }
                    trail(f, 110)
                    for (i in 0..last) {
                        val cy = f(x(i))
                        val c = mark(i, cy)
                        val q = atan2(f(x(i) + 4f) - f(x(i) - 4f), 8f) - .75f
                        val r = u * (if (i == at) 2.7f else 1.75f)
                        glow(x(i), cy, r * .6f, r * .6f, NIGHT, 110)
                        fill(c, if (i == at) 245 else 90, feather(x(i), cy, q, r))
                        line(c, 235, .8f, feather(x(i), cy, q, r))
                        line(if (i == at) NIGHT else c, 170, .8f, poly(x(i) - cos(q) * r * .66f, cy - sin(q) * r * .66f, x(i) + cos(q) * r * .34f, cy + sin(q) * r * .34f))
                    }
                }
                "jack" -> { // 豆の芽が、場面ごとに育っていく
                    val f = { t: Float -> y + u * 1.35f + sin(t / slot * 2.6f) * u * .1f }
                    trail(f, 130)
                    for (i in 0..last) {
                        val h0 = u * (.9f + 1.7f * i / last)
                        val top = y + u * 1.35f - h0
                        val c = mark(i, top + u * .3f)
                        line(c, 235, if (i == at) 1.4f else 1f, stem(x(i), y + u * 1.35f, top, u * .28f))
                        for (s in listOf(-1f, 1f)) fill(if (i == at) k.lamp else 0xA8DDA0, if (i <= at) 235 else 150, leaf(x(i), top, -PI.toFloat() / 2 + s * 1.05f, u * (if (i == at) 1.35f else 1.05f)))
                        if (i > 1) fill(0xA8DDA0, if (i <= at) 200 else 130, leaf(x(i), top + h0 * .5f, -.45f, u * .95f))
                        if (i > 2) fill(0xA8DDA0, if (i <= at) 200 else 130, leaf(x(i), top + h0 * .68f, PI.toFloat() + .45f, u * .95f))
                    }
                }
                "ibarahime" -> { // 棘のある茨と、ひらく薔薇
                    val f = { t: Float -> y + sin(t / slot * PI.toFloat()) * u * .6f }
                    trail(f, 150)
                    line(k.line, 70, .8f, curve(x(0), x(last)) { y * 2 - f(it) })
                    for (i in 0..last) {
                        if (i < last) for (j in 1..4) {
                            val t = x(i) + slot * (.14f + j * .144f)
                            val s = if (j % 2 == 0) 1f else -1f
                            fill(if (i < at) k.lamp else k.line, 210, poly(t - u * .16f, f(t), t + u * .16f, f(t), t + u * .26f, f(t) + s * u * .52f, close = true))
                        }
                        val c = mark(i, f(x(i)))
                        val r = u * (if (i == at) 1.25f else .82f)
                        glow(x(i), f(x(i)), r * 1.5f, r * 1.5f, NIGHT, 190)
                        for (s in listOf(-1f, 1f)) fill(0xA8DDA0, 170, leaf(x(i) + s * r * .5f, f(x(i)) + r * .5f, PI.toFloat() / 2 - s * 1.1f, r * 1.1f))
                        rose(x(i), f(x(i)), r, c, if (i == at) 255 else 200)
                    }
                }
                "takarajima" -> { // 地図の点線と、宝のしるし
                    val f = { t: Float -> y + sin(t / slot * 1.9f + .6f) * u * .75f }
                    for (j in 0..last * 7) {
                        val t = x(0) + slot * j / 7f
                        line(if (t < x(at)) k.lamp else k.line, if (t < x(at)) 235 else 150, 1.2f, poly(t, f(t), t + slot * .075f, f(t + slot * .075f)))
                    }
                    for (i in 0..last) {
                        val cy = f(x(i))
                        glow(x(i), cy, u * 1.5f, u * 1.5f, NIGHT, 215)
                        val c = mark(i, cy)
                        val r = u * (if (i == at) .85f else .5f)
                        if (i == at) { for (s in listOf(-1f, 1f)) line(k.lamp, 255, 2.4f, poly(x(i) - r, cy - s * r, x(i) + r * 1.05f, cy + s * r * .92f)) }
                        if (i != at) ring(x(i), cy, r, c, 235, 1f)
                        if (i != at) dot(x(i), cy, r * .36f, c, 235)
                        if (i < last) line(k.line, 120, .8f, poly(x(i) + slot * .42f, cy - u * 1.1f, x(i) + slot * .5f, cy - u * 1.75f, x(i) + slot * .58f, cy - u * 1.1f))
                    }
                }
                "hakugei" -> { // うねる波と、浮かぶ銛のしるし。いま居る所に鯨の尾
                    val f = { t: Float -> y + u * 1.15f - abs(sin((t - x(0)) / slot * TAU)) * u * .42f }
                    trail(f, 140)
                    line(k.line, 65, .8f, curve(x(0), x(last)) { f(it + slot * .25f) + u * .5f })
                    for (i in 0..last) {
                        val c = mark(i, y)
                        if (i == at) { fill(k.lamp, 245, fluke(x(i), y + u * .15f, u * 1.25f)) }
                        if (i == at) for (s in listOf(-1f, 1f)) for (j in 1..3) dot(x(i) + s * u * (.35f + j * .3f), y + u * (.75f - (j % 2) * .3f), u * .1f, 0xFFFFFF, 220)
                        if (i != at) line(c, 235, 1f, poly(x(i), y + u * 1f, x(i), y - u * .7f))
                        if (i != at) fill(c, 235, poly(x(i) - u * .34f, y - u * .35f, x(i), y - u * 1.1f, x(i) + u * .34f, y - u * .35f, x(i), y - u * .6f, close = true))
                    }
                }
                "getsusekai" -> { // 打ち上げの弧に、満ちていく月
                    val f = { t: Float -> y + u * (.55f - 1.1f * sin(PI.toFloat() * t / left)) }
                    for (j in 0..last * 8) {
                        val t = x(0) + slot * j / 8f
                        dot(t, f(t), .75f, if (t < x(at)) k.lamp else k.line, if (t < x(at)) 235 else 140)
                    }
                    for (i in 0..last) {
                        val cy = f(x(i))
                        val r = u * (if (i == at) 1.15f else .78f)
                        glow(x(i), cy, r * 1.5f, r * 1.5f, NIGHT, 220)
                        val c = mark(i, cy)
                        dot(x(i), cy, r, NIGHT, 170)
                        fill(c, if (i == at) 250 else 200, moon(x(i), cy, r, .16f + .84f * i / last))
                        ring(x(i), cy, r, c, 170, .8f)
                        if (i > 1) dot(x(i) + r * .3f, cy - r * .25f, r * .16f, NIGHT, 90)
                        if (i > 1) dot(x(i) + r * .42f, cy + r * .35f, r * .11f, NIGHT, 90)
                    }
                }
                "chitei" -> { // 下りていく地層と、水晶
                    val f = { t: Float -> y + u * (-.6f + 1.5f * t / left) + abs((t / slot * 2.5f) % 1f - .5f) * u * .5f }
                    trail(f, 130)
                    for (s in listOf(.65f, 1.15f)) line(k.line, 60, .8f, curve(x(0), x(last)) { f(it + slot * s * .3f) + u * s })
                    for (i in 0..last) {
                        val cy = f(x(i)) - u * .25f
                        val c = mark(i, cy)
                        val r = u * (if (i == at) 1.5f else 1f)
                        glow(x(i), cy, r * 1.1f, r * 1.2f, NIGHT, 160)
                        fill(c, if (i == at) 150 else 55, gem(x(i), cy, r))
                        line(c, 240, if (i == at) 1.1f else .8f, gem(x(i), cy, r))
                        if (i == at) line(0xFFFFFF, 220, .8f, star(x(i) + r * .5f, cy - r * .75f, u * .4f))
                    }
                }
                else -> { // 線路と停車場
                    trail({ y })
                    for (i in 0..last) {
                        val c = mark(i, y)
                        if (i != at) glow(x(i), y, 7f, 7f, k.line, 110)
                        dot(x(i), y, if (i == at) 3.6f else 1.9f, if (i == at) 0xFFE8C8 else c)
                    }
                }
            }
        }

        /** 小さい操作盤と、時計つき */
        fun small(kind: Panel, sample: Boolean) {
            if (kind == Panel.GO) return go(w / 2, h / 2, minOf(w, h) * .35f)
            glow(w / 2, h / 2, w / 2, h / 2, NIGHT, 120)
            road()
            if (kind == Panel.PLACE) return
            if (kind == Panel.STORY) return story(h * .72f, minOf(15f, h * .17f))
            if (sample) {
                write("21:08", left / 2, h * .19f, h * .27f, 0xFFFFFF)
                write("12月25日 金曜日", left / 2, h * .43f, h * .095f, k.lamp)
            }
            story(h * .86f, minOf(13f, h * .10f))
            go(w - GO_DP / 2, h / 2, minOf(GO_DP * .37f, h * .36f))
        }

        /** 物語の題と、前後へ替える丸いボタン */
        fun story(y: Float, r: Float) {
            val s = minOf(size, (left - r * 4 - 32f) / k.title.length)
            val half = s * k.title.length * .53f + r + 10f
            write(k.title, left / 2, y, s, k.line)
            for (e in listOf(-1f, 1f)) {
                val x = left / 2 + e * half
                // 出発の輪と同じ、灯の色の丸。押せるものだと分かるように
                glow(x, y, r * 1.45f, r * 1.45f, k.lamp, 70)
                dot(x, y, r, NIGHT, 120)
                dot(x, y, r, k.lamp, 34)
                ring(x, y, r, k.lamp, 235, 1.1f)
                val a = r * .4f
                line(k.lamp, 255, 1.7f, poly(x - e * a * .4f, y - a, x + e * a * .6f, y, x - e * a * .4f, y + a))
            }
        }

        /** 出発の輪 */
        fun go(cx: Float, cy: Float, r: Float) {
            glow(cx, cy, r * 1.32f, r * 1.32f, k.lamp, 60)
            glow(cx, cy, r * .96f, r * .96f, NIGHT, 110)
            fun around(n: Int, f: (Float, Float, Int) -> Unit) { for (i in 0 until n) { val q = i * TAU / n - TAU / 4; f(cos(q), sin(q), i) } }
            when (k.look) {
                "taketori" -> { // 満月と、たなびく雲
                    dot(cx, cy, r, k.lamp, 34)
                    ring(cx, cy, r, k.lamp, 235, 1.1f)
                    for ((e, l, s) in listOf(Triple(.62f, 1.05f, -.35f), Triple(.80f, .8f, .4f), Triple(-.66f, .55f, .75f)))
                        line(k.line, 170, 1f, curve(cx + r * (s - l / 2), cx + r * (s + l / 2)) { cy + r * e + sin((it - cx) / r * 5) * r * .035f })
                }
                "tanabata" -> { // 三日月に、星ひとつ
                    ring(cx, cy, r, k.lamp, 110, .8f)
                    val moon = Path().apply { addCircle(cx, cy, r * 1.08f, Path.Direction.CW) }
                    moon.op(Path().apply { addCircle(cx + r * .16f, cy - r * .16f, r * 1.02f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
                    fill(k.lamp, 235, moon)
                    fill(0xFFFFFF, 245, star(cx + r * .78f, cy - r * .78f, r * .26f))
                    fill(k.line, 210, star(cx + r * 1.08f, cy - r * .3f, r * .12f))
                }
                "urashima" -> { // 大きな泡
                    ring(cx, cy, r, k.lamp, 235, 1.1f)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.color = a(0xFFFFFF, 200)
                    g.drawArc(cx - r * .84f, cy - r * .84f, cx + r * .84f, cy + r * .84f, 195f, 48f, false, p)
                    for ((ex, ey, s) in listOf(Triple(.95f, -.80f, .15f), Triple(1.16f, -.42f, .08f), Triple(-.98f, .82f, .11f))) ring(cx + r * ex, cy + r * ey, r * s, k.line, 210, .9f)
                }
                "snowqueen" -> { // 六角の結晶
                    around(6) { c, s, i ->
                        val q = (i + 1) * TAU / 6 - TAU / 4
                        line(k.lamp, 235, 1.1f, poly(cx + c * r, cy + s * r, cx + cos(q) * r, cy + sin(q) * r))
                        line(k.lamp, 220, 1f, poly(cx + c * r, cy + s * r, cx + c * r * 1.26f, cy + s * r * 1.26f))
                        for (e in listOf(-1f, 1f)) line(k.line, 200, .9f, poly(cx + c * r * 1.08f, cy + s * r * 1.08f, cx + c * r * 1.2f - s * e * r * .12f, cy + s * r * 1.2f + c * e * r * .12f))
                    }
                }
                "kaitei" -> { // 鋲を打った丸窓
                    ring(cx, cy, r * .98f, k.lamp, 235, 1.1f)
                    ring(cx, cy, r * 1.2f, k.lamp, 190, 1f)
                    around(12) { c, s, _ -> dot(cx + c * r * 1.09f, cy + s * r * 1.09f, 1.3f, k.lamp, 235) }
                }
                "senya" -> { // 八芒の星
                    for (t in listOf(0f, TAU / 8)) {
                        val q = FloatArray(8) { i -> val b = t + (i / 2) * TAU / 4; if (i % 2 == 0) cx + cos(b) * r * 1.2f else cy + sin(b) * r * 1.2f }
                        line(k.lamp, 235, 1.1f, poly(*q, close = true))
                    }
                    around(8) { c, s, _ -> dot(cx + c * r * 1.28f, cy + s * r * 1.28f, 1f, k.line, 220) }
                }
                "ningyo" -> { // 貝の縁どりと真珠
                    val edge = Path()
                    for (i in 0..120) { val q = i * TAU / 120; val l = r * (.98f + .12f * kotlin.math.abs(sin(q * 7))).toFloat(); if (i == 0) edge.moveTo(cx + cos(q) * l, cy + sin(q) * l) else edge.lineTo(cx + cos(q) * l, cy + sin(q) * l) }
                    line(k.lamp, 235, 1.1f, edge)
                    ring(cx, cy, r * .92f, k.line, 90, .7f)
                    dot(cx, cy + r * 1.08f, r * .13f, k.line)
                    dot(cx - r * .04f, cy + r * 1.04f, r * .04f, 0xFFFFFF)
                }
                "alice" -> { // 時計の文字盤
                    ring(cx, cy, r * 1.16f, k.lamp, 235, 1.1f)
                    around(12) { c, s, i -> val e = if (i % 3 == 0) .92f else 1.02f; line(if (i % 3 == 0) k.lamp else k.line, 230, if (i % 3 == 0) 1.5f else .8f, poly(cx + c * r * e, cy + s * r * e, cx + c * r * 1.1f, cy + s * r * 1.1f)) }
                }
                "peterpan" -> { // 妖精の粉がひと回り
                    for (i in 0..46) {
                        val t = i / 46f
                        val q = -TAU / 8 + t * TAU * .94f
                        dot(cx + cos(q) * r * (1.02f + .1f * t * sin(i * 2.4f)), cy + sin(q) * r * (1.02f + .1f * t * sin(i * 1.7f)), 1.5f * (1 - t).pow(.6f) + .35f, k.lamp, (245 * (1 - t * .75f)).toInt())
                    }
                    fill(0xFFFFFF, 250, star(cx + r * .74f, cy - r * .74f, r * .32f))
                    glow(cx + r * .74f, cy - r * .74f, r * .42f, r * .42f, k.lamp, 150)
                }
                Works.ISLE -> { // 四つの季節をめぐる輪
                    ring(cx, cy, r, k.lamp, 235, 1.1f)
                    val inks = intArrayOf(0xFFB7CB, 0xC8F79A, 0xFF9A5E, 0xCFE8FF)
                    around(48) { c, s, i -> if (i % 12 != 0) dot(cx + c * r * 1.17f, cy + s * r * 1.17f, .6f, k.line, 150) }
                    around(4) { c, s, i -> glow(cx + c * r * 1.17f, cy + s * r * 1.17f, r * .26f, r * .26f, inks[i], if (i == at) 220 else 90); dot(cx + c * r * 1.17f, cy + s * r * 1.17f, r * (if (i == at) .11f else .075f), inks[i]) }
                }
                "yodaka" -> { // 燃えて昇る星の輪と、夜鷹
                    ring(cx, cy, r, k.lamp, 235, 1.1f)
                    around(40) { c, s, i -> line(k.lamp, 70 + i * 37 % 120, .9f, poly(cx + c * r * 1.05f, cy + s * r * 1.05f, cx + c * r * (1.1f + i * 7 % 5 * .035f), cy + s * r * (1.1f + i * 7 % 5 * .035f))) }
                    glow(cx + r * .8f, cy - r * .8f, r * .5f, r * .5f, NIGHT, 230)
                    fill(k.lamp, 255, bird(cx + r * .8f, cy - r * .8f, r * .42f))
                }
                "kumonoito" -> { // 蜘蛛の巣と、したたる露
                    around(10) { c, s, _ -> line(k.line, 170, .7f, poly(cx + c * r * .92f, cy + s * r * .92f, cx + c * r * 1.3f, cy + s * r * 1.3f)) }
                    for (e in listOf(.96f, 1.11f, 1.25f)) {
                        val web = Path()
                        around(10) { c, s, i -> if (i == 0) { web.moveTo(cx + c * r * e, cy + s * r * e) } else { web.quadTo(cx + cos((i - .5f) * TAU / 10 - TAU / 4) * r * e * .9f, cy + sin((i - .5f) * TAU / 10 - TAU / 4) * r * e * .9f, cx + c * r * e, cy + s * r * e) } }
                        web.quadTo(cx + cos(-.5f * TAU / 10 - TAU / 4) * r * e * .9f, cy + sin(-.5f * TAU / 10 - TAU / 4) * r * e * .9f, cx, cy - r * e)
                        line(k.lamp, if (e < 1f) 240 else 150, if (e < 1f) 1.1f else .8f, web)
                    }
                    fill(0xFFFFFF, 235, drop(cx, cy + r * 1.12f, r * .13f))
                }
                "saiyuki" -> { // 頭の金の輪。先が巻いて向き合う
                    val band = Path()
                    for (i in 0..60) { val q = -TAU / 4 + .2f + i / 60f * (TAU - .4f); if (i == 0) { band.moveTo(cx + cos(q) * r, cy + sin(q) * r) } else { band.lineTo(cx + cos(q) * r, cy + sin(q) * r) } }
                    line(k.lamp, 90, 4.2f, band)
                    line(k.lamp, 245, 1.5f, band)
                    for (s in listOf(-1f, 1f)) line(k.lamp, 245, 1.5f, curl(cx + s * r * .2f, cy - r * 1.14f, r * .17f, TAU / 4, -s))
                    for (s in listOf(-1f, 1f)) line(k.line, 200, 1f, curl(cx + s * r * .74f, cy + r * .86f, r * .2f, TAU / 4, s))
                }
                "nutcracker" -> { // 樅の輪飾りと赤い実
                    ring(cx, cy, r * 1.06f, 0x9CCB9A, 120, 1f)
                    around(54) { c, s, i -> fill(0x9CCB9A, 150 + i % 3 * 35, leaf(cx + c * r * 1.05f, cy + s * r * 1.05f, i * TAU / 54 - TAU / 4 + (if (i % 2 == 0) .95f else 2.2f), r * .3f)) }
                    around(6) { c, s, i -> if (i > 0) { dot(cx + c * r * 1.07f, cy + s * r * 1.07f, r * .085f, 0xFF7A6E); dot(cx + c * r * 1.07f - .6f, cy + s * r * 1.07f - .6f, r * .025f, 0xFFFFFF) } }
                    glow(cx, cy - r * 1.05f, r * .4f, r * .3f, k.lamp, 160)
                    fill(k.lamp, 255, star(cx, cy - r * 1.05f, r * .26f, .45f, 5))
                }
                "icarus" -> { // 灼ける太陽
                    glow(cx, cy, r * 1.32f, r * 1.32f, k.lamp, 70)
                    ring(cx, cy, r * .98f, k.lamp, 245, 1.2f)
                    around(24) { c, s, i -> fill(k.lamp, if (i % 2 == 0) 240 else 150, poly(cx + c * r * 1.05f - s * r * .05f, cy + s * r * 1.05f + c * r * .05f, cx + c * r * (if (i % 2 == 0) 1.32f else 1.18f), cy + s * r * (if (i % 2 == 0) 1.32f else 1.18f), cx + c * r * 1.05f + s * r * .05f, cy + s * r * 1.05f - c * r * .05f, close = true)) }
                }
                "jack" -> { // 巻きついた蔓と葉
                    val vine = Path()
                    for (i in 0..120) { val q = i * TAU / 120; val l = r * (1.04f + .045f * sin(q * 8)); if (i == 0) { vine.moveTo(cx + cos(q) * l, cy + sin(q) * l) } else { vine.lineTo(cx + cos(q) * l, cy + sin(q) * l) } }
                    line(k.lamp, 235, 1.2f, vine)
                    ring(cx, cy, r * .95f, k.line, 100, .7f)
                    around(8) { c, s, i -> fill(0xA8DDA0, 215, leaf(cx + c * r * 1.05f, cy + s * r * 1.05f, i * TAU / 8 - TAU / 4 + (if (i % 2 == 0) .9f else -.9f), r * .3f)) }
                    line(0xA8DDA0, 220, .9f, curl(cx + r * .98f, cy - r * .78f, r * .15f, PI.toFloat() * .75f, 1f))
                }
                "ibarahime" -> { // 茨の輪に、薔薇が二輪
                    for (e in listOf(-1f, 1f)) {
                        val stem = Path()
                        for (i in 0..120) { val q = i * TAU / 120; val l = r * (1.05f + e * .055f * sin(q * 6)); if (i == 0) { stem.moveTo(cx + cos(q) * l, cy + sin(q) * l) } else { stem.lineTo(cx + cos(q) * l, cy + sin(q) * l) } }
                        line(if (e > 0f) k.lamp else k.line, if (e > 0f) 235 else 130, 1f, stem)
                    }
                    around(18) { c, s, i -> fill(k.line, 200, poly(cx + c * r * 1.1f - s * r * .035f, cy + s * r * 1.1f + c * r * .035f, cx + c * r * 1.1f + s * r * .035f, cy + s * r * 1.1f - c * r * .035f, cx + c * r * 1.24f + s * r * .06f, cy + s * r * 1.24f - c * r * .06f, close = true)) }
                    for (e in listOf(-1f, 1f)) {
                        glow(cx + e * r * .76f, cy + e * r * .76f, r * .42f, r * .42f, NIGHT, 235)
                        fill(0xA8DDA0, 200, leaf(cx + e * r * .76f, cy + e * r * .76f, if (e > 0f) -.5f else 2.6f, r * .4f))
                        rose(cx + e * r * .76f, cy + e * r * .76f, r * (if (e > 0f) .25f else .18f), k.lamp, 255)
                    }
                }
                "takarajima" -> { // 羅針盤
                    ring(cx, cy, r * .97f, k.lamp, 235, 1.1f)
                    ring(cx, cy, r * 1.14f, k.line, 130, .7f)
                    around(32) { c, s, i -> if (i % 8 != 0) line(k.line, if (i % 4 == 0) 230 else 150, if (i % 4 == 0) 1.1f else .7f, poly(cx + c * r * (if (i % 4 == 0) 1f else 1.07f), cy + s * r * (if (i % 4 == 0) 1f else 1.07f), cx + c * r * 1.14f, cy + s * r * 1.14f)) }
                    around(4) { c, s, i -> fill(if (i == 0) k.lamp else k.line, if (i == 0) 255 else 210, poly(cx + c * r * 1.32f, cy + s * r * 1.32f, cx + c * r * 1.04f - s * r * .11f, cy + s * r * 1.04f + c * r * .11f, cx + c * r * .98f, cy + s * r * .98f, cx + c * r * 1.04f + s * r * .11f, cy + s * r * 1.04f - c * r * .11f, close = true)) }
                }
                "hakugei" -> { // 撚った綱の輪と、鯨の尾
                    ring(cx, cy, r * .97f, k.lamp, 235, 1f)
                    ring(cx, cy, r * 1.13f, k.lamp, 235, 1f)
                    around(44) { c, s, _ -> line(k.lamp, 170, .8f, poly(cx + c * r * .98f, cy + s * r * .98f, cx + c * r * 1.12f - s * r * .13f, cy + s * r * 1.12f + c * r * .13f)) }
                    glow(cx, cy + r * 1.05f, r * .5f, r * .36f, NIGHT, 245)
                    fill(k.line, 250, fluke(cx, cy + r * 1.08f, r * .3f))
                }
                "getsusekai" -> { // クレーターのある月と、まわる砲弾
                    dot(cx, cy, r, k.lamp, 30)
                    ring(cx, cy, r, k.lamp, 240, 1.1f)
                    for (j in 0..6) { val q = 2.2f + j * .9f; ring(cx + cos(q) * r * .84f, cy + sin(q) * r * .84f, r * (.05f + j * 3 % 4 * .02f), k.lamp, 130, .8f) }
                    for (j in 0..40) { val q = -2.9f + j * .055f; dot(cx + cos(q) * r * 1.2f, cy + sin(q) * r * 1.2f, .4f + j * .022f, k.line, 40 + j * 5) }
                    fill(0xFFFFFF, 250, feather(cx + cos(-.62f) * r * 1.2f, cy + sin(-.62f) * r * 1.2f, .95f, r * .34f))
                }
                "chitei" -> { // 晶洞: 水晶が外へ生える輪
                    ring(cx, cy, r * .98f, k.lamp, 235, 1.1f)
                    around(22) { c, s, i ->
                        val l = r * (1.13f + i * 5 % 7 * .03f)
                        line(if (i % 3 == 0) k.lamp else k.line, if (i % 3 == 0) 240 else 170, .9f, poly(cx + c * r * 1.02f - s * r * .09f, cy + s * r * 1.02f + c * r * .09f, cx + c * l - s * r * .03f, cy + s * l + c * r * .03f, cx + c * r * 1.02f + s * r * .09f, cy + s * r * 1.02f - c * r * .09f))
                    }
                    line(0xFFFFFF, 235, .9f, star(cx + r * .82f, cy - r * .82f, r * .16f))
                }
                else -> ring(cx, cy, r, k.lamp, 255, 1.1f)
            }
            write(k.go, cx, cy, r * floatArrayOf(.58f, .58f, .48f, .385f)[(k.go.length - 1).coerceIn(0, 3)], k.lamp)
        }
    }
}
