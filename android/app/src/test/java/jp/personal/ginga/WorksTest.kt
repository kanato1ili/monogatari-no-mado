package jp.personal.ginga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** アプリの一覧の言葉が、3D 側（<id>.html と、物語メーカーの部品 works/<id>.js）と同じであること */
class WorksTest {
    private val dir = File("../../works")

    /** 独立した作品: 題と場面の名前がページの中にあり、場面の数だけ短い名がある */
    @Test
    fun sameScenes() = Works.built.filter { it.id != "ginga" && it.id != Works.ISLE }.forEach { w ->
        val html = File("../../${w.id}.html").readText()
        assertTrue(w.id, "<title>${w.title}</title>" in html)
        w.stops.forEach { assertTrue("${w.id} $it", it in html) }
        assertEquals(w.id, w.stops.size, w.short.size)
        Regex("""\bstops: ?(\d+)""").find(html)!!.let { assertEquals(w.id, it.groupValues[1].toInt(), w.stops.size) }
    }

    @Test
    fun sameFiles() = assertEquals(dir.listFiles()!!.filter { it.extension == "js" }.map { it.nameWithoutExtension }.toSet(), Parts.list.map { it.id }.toSet())

    @Test
    fun sameWords() = Parts.list.forEach { w ->
        val js = dir.resolve("${w.id}.js").readText()
        fun one(re: String) = Regex(re).find(js)!!.groupValues[1]
        val stops = Regex("""\{ n: '([^']*)', s: '([^']*)'""").findAll(js).toList()
        assertEquals(w.title, one("""\btitle: '([^']*)'"""))
        assertEquals(w.by, one("""\bby: '([^']*)'"""))
        assertEquals(w.go, one("""\], go: '([^']*)', next"""))
        assertEquals(w.touch, one("""hint: \['[^']*', '([^']*)'\]"""))
        assertEquals(w.views, one("""viewNames: \[([^]]*)]""").split(",").map { it.trim().trim('\'') })
        assertEquals(w.stops, stops.map { it.groupValues[1] })
        assertEquals(w.short, stops.map { it.groupValues[2] })
    }
}
