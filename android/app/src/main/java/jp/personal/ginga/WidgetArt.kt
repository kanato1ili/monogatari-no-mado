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
        val pen = when (kind) {
            Panel.CONTROL -> (wDp - GO_DP).let { l -> Pen(g, font(c), k, wDp, hDp, here, l, hDp * TOP * .36f, minOf(15f, l / 6 / 3.75f, hDp * .125f), minOf(l / 6 * .15f, hDp * .056f, 9f)) }
            Panel.CLOCK -> (wDp - GO_DP).let { l -> Pen(g, font(c), k, wDp, hDp, here, l, hDp * .635f, minOf(16f, hDp * .125f), minOf(l / 6 * .14f, hDp * .046f, 8f)) }
            else -> Pen(g, font(c), k, wDp, hDp, here, wDp, hDp * .28f, minOf(20f, hDp * .25f), minOf(wDp / 6 * .13f, hDp * .085f, 8f))
        }
        if (kind != Panel.CONTROL) return bmp.also { pen.small(kind, sample) }
        pen.run {
            // 縁の見えない淡い影。どんな景色の上でも文字が読めるように
            glow(wDp / 2, hDp / 2, wDp / 2, hDp / 2, NIGHT, 120)
            road()
            k.short.forEachIndexed { i, s -> write(s, x(i), hDp * TOP * .76f, size, if (i == here) k.lamp else k.line) }
            val vs = left / k.views.size
            val vy = hDp * (TOP + (MID - TOP) * .48f)
            k.views.forEachIndexed { i, s ->
                write(s, vs * (i + .5f), vy, minOf(size * .94f, vs * .8f / s.length), if (i == view) k.lamp else dim(k.line))
                if (i > 0) glow(vs * i, vy, 2.2f, 2.2f, k.line, 130)
            }
            story(hDp * (MID + (1 - MID) * .46f), minOf(13f, hDp * .112f))
            go(wDp - GO_DP / 2, hDp / 2, minOf(GO_DP * .37f, hDp * .36f))
        }
        return bmp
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
                else -> ring(cx, cy, r, k.lamp, 255, 1.1f)
            }
            write(k.go, cx, cy, r * floatArrayOf(.58f, .58f, .48f, .385f)[(k.go.length - 1).coerceIn(0, 3)], k.lamp)
        }
    }
}
