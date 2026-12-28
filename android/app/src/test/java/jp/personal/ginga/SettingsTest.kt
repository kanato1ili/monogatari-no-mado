package jp.personal.ginga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    /** 読み込み直した理由のまとめ: 多い順に数え、新しい3回の日時を出す */
    @Test
    fun loadReasons() {
        assertEquals("", Loads.sum(emptyList()))
        val log = listOf("12/27 9:00|アプリの起動", "12/27 9:10|3Dの途切れ", "12/27 9:20|3Dの途切れ", "12/27 9:30|物語か負荷の変更")
        assertEquals("読み込み直し（最近の4回）\n 2回 3Dの途切れ\n 1回 アプリの起動\n 1回 物語か負荷の変更\n最後 12/27 9:30、12/27 9:20、12/27 9:10", Loads.sum(log))
    }

    @Test
    fun nextWork() {
        fun go(from: String, vararg favs: String) = Settings.next(Works[from], favs.toSet())?.id
        val three = arrayOf("ginga", "taketori", "alice")
        assertEquals("taketori", go("ginga", *three))
        assertEquals("alice", go("taketori", *three))
        assertEquals("ginga", go("alice", *three))
        assertEquals("alice", go("kaitei", *three))   // 選んでいない作品からは、並び順の次へ
        assertEquals(null, go("ginga", "ginga"))
        assertEquals("ukishima", go("peterpan"))
        assertEquals("yodaka", go("ukishima"))         // 何も選ばなければ全部をめぐる
        assertEquals("ginga", go("chitei"))
    }

    @Test
    fun previousWork() {
        fun back(from: String, vararg favs: String) = Settings.next(Works[from], favs.toSet(), -1)?.id
        assertEquals("ginga", back("taketori", "ginga", "taketori", "alice"))
        assertEquals("alice", back("ginga", "ginga", "taketori", "alice"))
        assertEquals("taketori", back("kaitei", "ginga", "taketori", "alice"))
        assertEquals("chitei", back("ginga"))
    }

    @Test
    fun batterySteps() {
        fun at(percent: Int, charging: Boolean = false, auto: Boolean = true) = Settings.power(auto, percent, charging)
        assertEquals(listOf(Settings.Power.NORMAL, Settings.Power.THRIFT, Settings.Power.THRIFT, Settings.Power.STILL), listOf(31, 30, 16, 15).map { at(it) })
        assertEquals(Settings.Power.NORMAL, at(5, charging = true))
        assertEquals(Settings.Power.NORMAL, at(5, auto = false))
        assertEquals(Settings.Power.NORMAL, at(-1))   // 残りが分からない端末
    }

    /** 傾き: 始めた持ち方が正面。右を下げると x が負、しばらく保つと正面に戻る */
    @Test
    fun tiltFollowsHand() {
        val t = Tilt()
        val s = 1_000_000_000L
        t.feed(0f, 7f, 7f, 0, s)
        assertEquals(0f, t.x, .01f); assertEquals(0f, t.y, .01f)
        t.feed(-2f, 7f, 6.6f, 0, s + 33_000_000)
        assertTrue("${t.x}", t.x < -.3f)
        for (i in 1..3000) t.feed(-2f, 7f, 6.6f, 0, s + 33_000_000L * (i + 1))
        assertEquals(0f, t.x, .05f)
        t.feed(9.8f, 0f, .1f, 0, s * 200)             // 真横。値を変えない
        assertEquals(0f, t.x, .05f)
        t.reset(); t.feed(0f, 9f, 3f, 0, s); t.feed(0f, 0f, 9.8f, 0, s + 33_000_000)
        assertEquals(-1f, t.y, .01f)                  // 大きく傾けても端で止まる
        // 横向きに持っても、画面から見た右下がりは同じ向き
        t.reset(); t.feed(7f, 0f, 7f, 1, s); t.feed(7f, 2f, 6.6f, 1, s + 33_000_000)
        assertTrue("${t.x}", t.x < -.3f)
    }

    @Test
    fun greeting() {
        assertEquals("open", Settings.greet(true, false, false, true, true))
        assertEquals("close", Settings.greet(false, true, false, true, true))
        assertEquals("open", Settings.greet(true, false, true, true, true))     // 開いて解除したときは、開いたほうを見せる
        assertEquals("wake", Settings.greet(true, false, true, true, false))
        assertEquals("wake", Settings.greet(null, true, true, true, true))
        assertNull(Settings.greet(null, true, false, true, true))               // 初めて見えたとき
        assertNull(Settings.greet(true, true, false, true, true))               // アプリからホームへ戻っただけ
        assertNull(Settings.greet(true, true, true, false, true))
    }

    /** 影: 下から low%・上から high% で消え、外側ほど濃い。初期値は 3.2 までの見た目に近い */
    @Test
    fun shadow() {
        fun at(y: Float, low: Int, high: Int = 0) = Settings.shadow(y, low, high)
        assertEquals(listOf(0f, 0f, 0f), listOf(0f, .5f, 1f).map { at(it, 0) })
        for (low in 10..90 step 10) {
            assertEquals(1f, at(0f, low), .001f)
            assertEquals(0f, at(low / 100f + .001f, low), .001f)
            assertTrue((0..99).all { at(it / 100f, low) >= at((it + 1) / 100f, low) })
            for (y in 0..10) assertEquals(at(y / 10f, low), at(1 - y / 10f, 0, low), .001f)
        }
        assertEquals(1f, at(.11f, Settings.LOW), .02f)
        assertEquals(1f, at(.39f, Settings.HALF), .02f)
        assertEquals(1f, at(1f, Settings.LOW, Settings.HIGH), .001f)
        assertEquals(0f, at(.5f, Settings.LOW, Settings.HIGH), .001f)
    }

    @Test
    fun coverAndMain() {
        for ((w, h) in listOf(1080 to 2520, 1248 to 1972, 2520 to 1080, 1972 to 1248)) assertTrue("$w x $h", Settings.isCover(w, h))
        for ((w, h) in listOf(1968 to 2184, 1848 to 2448, 2448 to 1848, 2256 to 2504)) assertFalse("$w x $h", Settings.isCover(w, h))
    }
}
