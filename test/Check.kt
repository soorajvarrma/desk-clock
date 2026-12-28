import app.deskclock.personal.*
import android.graphics.Canvas
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
var n = 0
fun <T> eq(what: String, got: T, want: T) { n++; check(got == want) { "$what: got $got, wanted $want" } }
fun main(a: Array<String>) {
    fun d(h: Int, m: Int, f: Boolean) = Logic.digits(h, m, f).joinToString("")
    eq("midnight 12h", d(0, 5, false), "1205"); eq("midnight 24h", d(0, 5, true), "0005")
    eq("noon", d(12, 0, false), "1200"); eq("evening", d(18, 20, false), "0620"); eq("evening 24h", d(23, 59, true), "2359"); eq("1pm", d(13, 4, false), "0104")
    eq("night hours", (0..23).filter { Logic.nightWanted(Logic.AUTO, it) }, listOf(0, 1, 2, 3, 4, 5, 22, 23))
    eq("night off", Logic.nightWanted(Logic.OFF, 23), false); eq("night always", Logic.nightWanted(Logic.ALWAYS, 12), true)
    eq("saver", listOf(true, false).map { Logic.saverWanted(Logic.AUTO, it) }, listOf(false, true))
    eq("night beats saver", Logic.face(3, true, true), Face.NIGHT); eq("wrap", Face.theme(-1), Face.TIDE); eq("wrap2", Face.theme(8), Face.FLIP)
    val o = Overridable()
    eq("follows", o.update(true), true); o.set(false); eq("overruled", o.update(true), false); eq("schedule off", o.update(false), false); eq("schedule returns", o.update(true), true)
    for (f in Face.values()) for (mv in listOf(true, false)) for (s in 0..59) for (ms in 0..999 step 37) {
        val w = Logic.nextFrameDelay(f, mv, false, s, ms); n++
        check(w in 1..60_005) { "$f $s $ms -> $w" }
        check(s * 1000L + ms + w <= 60_100) { "late for the minute: $f $s $ms -> $w" }
    }
    eq("cat hops", (0..59).map { Logic.catStop(it) }.windowed(2).all { (x, y) -> Math.abs(x - y) <= 1 }, true); eq("cat loop", Logic.catStopBefore(0), Logic.catStop(59))
    println("$n checks passed")
    val r = ClockRenderer(File(a[0]).readLines())
    fun shot(f: Face, h: Int, m: Int, s: Int, ms: Int, flip: Float = 1f, w: Int = 1170, hh: Int = 540): BufferedImage {
        val i = BufferedImage(w, hh, BufferedImage.TYPE_INT_ARGB); val b = h * 60 + m + 1439
        r.draw(Canvas(i), w, hh, Frame(f, Logic.digits(h, m, false), Logic.digits(b / 60 % 24, b % 60, false), h, m, s, ms, 9_000_000L + s * 1000 + ms, true, 34, flip)); return i
    }
    fun sheet(name: String, l: List<BufferedImage>, cols: Int) {
        val w = 600; val h = 277; val o2 = BufferedImage(cols * (w + 8), (l.size + cols - 1) / cols * (h + 8), 1); val g = o2.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.color = java.awt.Color.GRAY; g.fillRect(0, 0, 9999, 9999)
        l.forEachIndexed { k, i -> g.drawImage(i, k % cols * (w + 8), k / cols * (h + 8), w, h, null) }; ImageIO.write(o2, "png", File(a[1], name))
    }
    sheet("faces.png", Face.values().map { shot(it, 18, 30, 15, 900) } + listOf(shot(Face.FLIP, 18, 30, 0, 200, .4f), shot(Face.FLIP, 18, 30, 0, 200, .85f)), 3)
    sheet("more.png", listOf(shot(Face.CAT, 16, 47, 20, 310), shot(Face.CAT, 4, 44, 35, 0), shot(Face.TIDE, 10, 58, 50, 0), shot(Face.LAMP, 12, 48, 0, 0), shot(Face.BLACK, 12, 59, 0, 0), shot(Face.RAIN, 7, 23, 0, 0), shot(Face.WATCH, 10, 0, 0, 0), shot(Face.NIGHT, 21, 57, 0, 0), shot(Face.SPACE, 2, 15, 0, 0, w = 1000, hh = 540)), 3)
}
