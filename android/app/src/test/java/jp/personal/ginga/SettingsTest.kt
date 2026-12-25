package jp.personal.ginga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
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

    @Test
    fun coverAndMain() {
        for ((w, h) in listOf(1080 to 2520, 1248 to 1972, 2520 to 1080, 1972 to 1248)) assertTrue("$w x $h", Settings.isCover(w, h))
        for ((w, h) in listOf(1968 to 2184, 1848 to 2448, 2448 to 1848, 2256 to 2504)) assertFalse("$w x $h", Settings.isCover(w, h))
    }
}
