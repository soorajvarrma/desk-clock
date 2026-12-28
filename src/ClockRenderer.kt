package app.deskclock.personal

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Random

/** Everything a face needs to know to draw one frame. */
class Frame(
    val face: Face,
    val digits: IntArray,
    val previousDigits: IntArray,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val millis: Int,
    /** A steadily rising clock in milliseconds, for drifting stars and rain. */
    val uptime: Long,
    val moving: Boolean,
    val battery: Int,
    /** 0..1 while the minute card is turning, or 1 when it is still. */
    val flip: Float = 1f,
    val shift: Boolean = true
)

/** Draws every face on a 936 x 432 stage, the shape of the phone on its side. */
class ClockRenderer(digitLines: List<String>) {
    private val glyphs: List<Path> = digitLines.filter { it.isNotBlank() }.map(::parse)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f }
    private val lampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0.86f, 1.05f, 0.95f,
            intArrayOf(0xFF5E3A20.toInt(), 0xFF33211A.toInt(), 0xFF17110E.toInt()),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        ).apply { setLocalMatrix(Matrix().apply { setScale(W, H) }) }
    }

    private class Star(val x: Float, val y: Float, val r: Float, val alpha: Int)
    private class Drop(val x: Float, val len: Float, val period: Long, val phase: Long)

    private val farStars: List<Star>
    private val nearStars: List<Star>
    private val drops: List<Drop>

    init {
        require(glyphs.size == 90) { "Expected 90 digit shapes, found ${glyphs.size}" }
        val rnd = Random(5)
        fun stars(n: Int, r0: Float, r1: Float, a0: Int, a1: Int) = List(n) {
            Star(rnd.nextInt(936).toFloat(), rnd.nextInt(432).toFloat(),
                r0 + rnd.nextFloat() * (r1 - r0), a0 + rnd.nextInt(a1 - a0))
        }
        farStars = stars(45, 0.7f, 1.2f, 76, 153)
        nearStars = stars(16, 1.3f, 2.1f, 102, 191)
        drops = List(30) {
            val period = 3500L + rnd.nextInt(3000)
            Drop(8f + rnd.nextInt(920), 14f + rnd.nextInt(20), period, rnd.nextInt(period.toInt()).toLong())
        }
    }

    fun draw(canvas: Canvas, width: Int, height: Int, f: Frame) {
        canvas.drawColor(f.face.background)
        // Scenery covers the whole screen; the time always fits inside it.
        stage(canvas, width, height, maxOf(width / W, height / H)) { scenery(canvas, f) }
        stage(canvas, width, height, minOf(width / W, height / H)) {
            if (f.shift) {
                val m = f.hour * 60 + f.minute
                canvas.translate(Logic.shiftX(m), Logic.shiftY(m))
            }
            time(canvas, f)
        }
    }

    private inline fun stage(c: Canvas, w: Int, h: Int, scale: Float, body: () -> Unit) {
        c.save()
        c.translate((w - W * scale) / 2, (h - H * scale) / 2)
        c.scale(scale, scale)
        body()
        c.restore()
    }

    // ---- Scenery ---------------------------------------------------------

    private fun scenery(c: Canvas, f: Frame) {
        when (f.face) {
            Face.LAMP -> c.drawRect(0f, 0f, W, H, lampPaint)
            Face.SPACE -> space(c, f)
            Face.CAT -> hills(c)
            Face.RAIN -> rain(c, f)
            else -> {}
        }
    }

    private fun space(c: Canvas, f: Frame) {
        val t = if (f.moving) f.uptime else 0L
        layer(c, farStars, 0xAEB8CC, t, 420_000L)
        layer(c, nearStars, 0xD5CDBB, t, 240_000L)
        fill.color = 0xFF131C28.toInt()
        c.drawCircle(800f, 590f, 300f, fill)
        line.color = 0xFF3E566B.toInt()
        line.strokeWidth = 3f
        c.drawCircle(800f, 590f, 300f, line)
    }

    private fun layer(c: Canvas, stars: List<Star>, rgb: Int, t: Long, period: Long) {
        val drift = (t % period) / period.toFloat() * W
        for (s in stars) {
            var x = s.x - drift
            if (x < 0) x += W
            fill.color = (s.alpha shl 24) or rgb
            c.drawCircle(x, s.y, s.r, fill)
        }
    }

    private fun rain(c: Canvas, f: Frame) {
        for (b in BOKEH) {
            fill.color = b[3]
            c.drawCircle(b[0].toFloat(), b[1].toFloat(), b[2].toFloat(), fill)
        }
        line.color = 0x995D7382.toInt()
        line.strokeWidth = 2f
        line.strokeCap = Paint.Cap.ROUND
        val t = if (f.moving) f.uptime else 0L
        for (d in drops) {
            val y = -40f + ((t + d.phase) % d.period) / d.period.toFloat() * 500f
            c.drawLine(d.x, y, d.x, y + d.len, line)
        }
        line.strokeCap = Paint.Cap.BUTT
    }

    private fun hills(c: Canvas) {
        fill.color = 0xFF212436.toInt()
        c.drawPath(FAR_HILLS, fill)
        fill.color = 0xFF272B40.toInt()
        c.drawPath(NEAR_HILLS, fill)
        fill.color = 0xFF6F7187.toInt()
        for (s in PIXEL_STARS) c.drawRect(s[0] * 6f, s[1] * 6f, s[0] * 6f + 6, s[1] * 6f + 6, fill)
    }

    // ---- The time --------------------------------------------------------

    private fun time(c: Canvas, f: Frame) {
        when (f.face) {
            Face.FLIP -> flip(c, f)
            Face.BLACK -> black(c, f)
            Face.WATCH -> {
                ticks(c, f.minute)
                digits(c, WATCH, f.digits, 0xFFC9C0A2.toInt(), cx = WATCH_X)
            }
            Face.LAMP -> digits(c, LAMP, f.digits, 0xFFD3B08A.toInt())
            Face.SPACE -> digits(c, SPACE, f.digits, 0xFFC3C9D4.toInt())
            Face.CAT -> {
                digits(c, CAT, f.digits, 0xFFB0AA96.toInt())
                cat(c, f)
            }
            Face.RAIN -> digits(c, RAIN, f.digits, 0xFFA9B8C0.toInt())
            Face.TIDE -> tide(c, f)
            Face.SAVER -> saver(c, f)
            Face.NIGHT -> night(c, f)
        }
    }

    private fun digits(c: Canvas, font: Int, d: IntArray, color: Int, cx: FloatArray = CX, dy: Float = 0f) {
        fill.color = color
        for (i in 0..3) glyph(c, font, d[i], cx[i], dy, fill)
    }

    private fun glyph(c: Canvas, font: Int, digit: Int, x: Float, y: Float, p: Paint) {
        c.save()
        c.translate(x, y)
        c.drawPath(glyphs[font * 10 + digit], p)
        c.restore()
    }

    private fun flip(c: Canvas, f: Frame) {
        card(c, 20f, f.digits[0], f.digits[1], 0)
        if (f.flip >= 1f) {
            card(c, 478f, f.digits[2], f.digits[3], 0)
        } else {
            val new = f.digits
            val old = f.previousDigits
            // The new top and old bottom wait underneath while the flap falls.
            card(c, 478f, new[2], new[3], TOP)
            card(c, 478f, old[2], old[3], BOTTOM)
            val angle = f.flip * f.flip * Math.PI
            val squash = Math.abs(Math.cos(angle)).toFloat()
            c.save()
            c.translate(0f, 216f)
            c.scale(1f, maxOf(squash, 0.001f))
            c.translate(0f, -216f)
            if (angle < Math.PI / 2) card(c, 478f, old[2], old[3], TOP)
            else card(c, 478f, new[2], new[3], BOTTOM)
            c.restore()
        }
        fill.color = Face.FLIP.background
        c.drawRect(20f, 213.5f, 458f, 218.5f, fill)
        c.drawRect(478f, 213.5f, 916f, 218.5f, fill)
    }

    /** One card with two digits. half: 0 for both halves, TOP or BOTTOM for one. */
    private fun card(c: Canvas, x: Float, first: Int, second: Int, half: Int) {
        if (half != BOTTOM) half(c, x, first, second, 20f, 216f, 0xFF22262A.toInt())
        if (half != TOP) half(c, x, first, second, 216f, 412f, 0xFF292E32.toInt())
    }

    private fun half(c: Canvas, x: Float, first: Int, second: Int, top: Float, bottom: Float, color: Int) {
        c.save()
        c.clipRect(x, top, x + 438f, bottom)
        fill.color = color
        c.drawRoundRect(x, 20f, x + 438f, 412f, 24f, 24f, fill)
        fill.color = 0xFFCFCABE.toInt()
        glyph(c, FLIP, first, x + 116f, 0f, fill)
        glyph(c, FLIP, second, x + 322f, 0f, fill)
        c.restore()
    }

    private fun black(c: Canvas, f: Frame) {
        c.save()
        c.translate(-8f, 0f)
        line.strokeWidth = 9f
        for (step in 1..7) {
            // Six copies make the solid shadow; the last pass cuts the dark gap.
            val offset = if (step == 7) 0f else step * 3f
            val color = if (step == 7) 0xFF000000.toInt() else 0xFF50565A.toInt()
            line.color = color
            fill.color = color
            for (i in 0..3) {
                glyph(c, BLACK, f.digits[i], CX[i] + offset, offset, fill)
                glyph(c, BLACK, f.digits[i], CX[i] + offset, offset, line)
            }
        }
        for (i in 0..3) {
            fill.color = if (i < 2) 0xFFC9CCCE.toInt() else 0xFF9DA3A7.toInt()
            glyph(c, BLACK, f.digits[i], CX[i], 0f, fill)
        }
        c.restore()
    }

    /** Sixty marks around the edge, starting at the top centre like a watch. */
    private fun ticks(c: Canvas, minute: Int) {
        val w = 896f
        val h = 392f
        val around = 2 * (w + h)
        for (i in 0 until 60) {
            val big = i % 5 == 0
            val len = if (big) 18f else 10f
            line.strokeWidth = if (big) 5f else 3f
            line.color = if (i <= minute) 0xFFC9C0A2.toInt() else 0xFF3C4A42.toInt()
            val s = (i / 60f * around + w / 2) % around
            when {
                s < w -> c.drawLine(20 + s, 20f, 20 + s, 20 + len, line)
                s < w + h -> c.drawLine(20 + w, 20 + s - w, 20 + w - len, 20 + s - w, line)
                s < 2 * w + h -> { val x = 20 + w - (s - w - h); c.drawLine(x, 20 + h, x, 20 + h - len, line) }
                else -> { val y = 20 + h - (s - 2 * w - h); c.drawLine(20f, y, 20 + len, y, line) }
            }
        }
    }

    private fun tide(c: Canvas, f: Frame) {
        digits(c, TIDE, f.digits, 0xFF4D5F66.toInt(), dy = -18f)
        val seconds = f.minute * 60 + if (f.moving) f.second else 0
        val level = 46f + seconds / 3600f * 329f
        c.save()
        c.clipRect(0f, H - level, W, H)
        digits(c, TIDE, f.digits, 0xFFAFC3C4.toInt(), dy = -18f)
        c.restore()
    }

    private fun saver(c: Canvas, f: Frame) {
        digits(c, SAVER, f.digits, 0xFF6A7278.toInt())
        if (f.battery < 0) return
        val color = 0xFF7C848A.toInt()
        line.color = color
        line.strokeWidth = 2f
        c.drawRoundRect(428f, 396f, 454f, 410f, 4f, 4f, line)
        c.drawLine(458f, 400f, 458f, 406f, line)
        fill.color = color
        c.drawRect(431f, 399f, 431f + 20f * f.battery / 100f, 407f, fill)
        text.color = color
        c.drawText("${f.battery}%", 468f, 410f, text)
    }

    private fun cat(c: Canvas, f: Frame) {
        val to: Float
        var x: Float
        var y = 32f
        if (f.moving) {
            to = perch(Logic.catStop(f.second), f.digits)
            val from = perch(Logic.catStopBefore(f.second), f.digits)
            val p = Logic.hopProgress(f.second, f.millis)
            x = from + (to - from) * p
            y -= 26f * 4 * p * (1 - p)
        } else {
            x = perch(0, f.digits)
        }
        x -= 30f
        val tailUp = f.moving && f.second % 5 == 0
        val blink = f.moving && f.second % 7 == 0
        val rows = if (tailUp) CAT_TAIL_UP else CAT_SITTING
        for (r in rows.indices) for (col in rows[r].indices) {
            fill.color = when (rows[r][col]) {
                'o' -> 0xFFB87A4B.toInt()
                'w' -> 0xFFCFC6B0.toInt()
                'k' -> if (blink) 0xFF8E5B36.toInt() else 0xFF191B28.toInt()
                else -> continue
            }
            c.drawRect(x + col * 5f, y + r * 5f, x + col * 5f + 5.2f, y + r * 5f + 5.2f, fill)
        }
    }

    /** The top of a 4 is open in the middle, so the cat sits on its right arm. */
    private fun perch(stop: Int, digits: IntArray) = CX[stop] + if (digits[stop] == 4) 60f else 0f

    private fun night(c: Canvas, f: Frame) {
        fill.color = 0xFFA32A22.toInt()
        c.save()
        c.translate(0f, -43f)
        c.scale(1f, 1.2f)
        for (i in 0..3) {
            c.save()
            c.translate(NIGHT_X[i] + 16f, 58f)
            c.skew(-0.105f, 0f)
            for (s in SEGMENTS[f.digits[i]]) c.drawPath(SEGMENT_PATHS[s - 'a'], fill)
            c.restore()
        }
        c.drawCircle(459f, 156f, 15f, fill)
        c.drawCircle(447f, 276f, 15f, fill)
        c.restore()
    }

    companion object {
        const val W = 936f
        const val H = 432f
        private const val TOP = 1
        private const val BOTTOM = 2

        // Order of the digit sets in assets/digits.txt.
        private const val FLIP = 0
        private const val BLACK = 1
        private const val WATCH = 2
        private const val LAMP = 3
        private const val SPACE = 4
        private const val CAT = 5
        private const val RAIN = 6
        private const val TIDE = 7
        private const val SAVER = 8

        private val CX = floatArrayOf(141f, 347f, 589f, 795f)
        private val WATCH_X = floatArrayOf(159f, 355f, 581f, 777f)
        private val NIGHT_X = floatArrayOf(56f, 252f, 512f, 708f)

        private val BOKEH = arrayOf(
            intArrayOf(90, 350, 46, 0xFF2B2A27.toInt()), intArrayOf(205, 392, 34, 0xFF1F2B34.toInt()),
            intArrayOf(420, 372, 52, 0xFF2C2823.toInt()), intArrayOf(560, 405, 30, 0xFF22303A.toInt()),
            intArrayOf(700, 356, 44, 0xFF1F2B34.toInt()), intArrayOf(842, 388, 56, 0xFF2E2922.toInt())
        )
        private val PIXEL_STARS = arrayOf(
            intArrayOf(5, 8), intArrayOf(19, 3), intArrayOf(39, 9), intArrayOf(66, 4), intArrayOf(78, 11),
            intArrayOf(97, 5), intArrayOf(118, 9), intArrayOf(137, 3), intArrayOf(151, 12)
        )

        /** Steps are pairs of (x where the step ends, height of the step), in 6-unit pixels. */
        private fun steps(vararg s: Int) = Path().apply {
            moveTo(0f, H)
            var x = 0
            for (i in s.indices step 2) {
                lineTo(x * 6f, s[i + 1] * 6f)
                x = s[i]
                lineTo(x * 6f, s[i + 1] * 6f)
            }
            lineTo(W, H)
            close()
        }
        private val FAR_HILLS = steps(10, 50, 24, 46, 36, 43, 52, 48, 70, 52, 84, 47, 100, 44, 118, 49, 134, 53, 146, 47, 156, 44)
        private val NEAR_HILLS = steps(18, 62, 44, 59, 78, 63, 112, 60, 138, 64, 156, 61)

        private val CAT_SITTING = arrayOf(
            "o.....o.....", "oo...oo.....", "ooooooo.....", "okoooko.....", "ooowooo...o.", ".ooooo....oo",
            "..oooooo...o", "..ooooooo..o", "..wwoooooo.o", "..wwoooooooo", "..oooooooo..", "..wwowwooo.."
        )
        private val CAT_TAIL_UP = CAT_SITTING.copyOf().also {
            it[4] = "ooowooo....."; it[5] = ".ooooo...oo."; it[6] = "..oooooo..o."; it[7] = "..ooooooo.oo"
        }

        private val SEGMENTS = arrayOf("abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg")
        private val SEGMENT_PATHS: List<Path> = run {
            val w = 164f; val h = 316f; val t = 32f; val g = 4f; val k = t / 2
            fun shape(vararg p: Float) = Path().apply {
                moveTo(p[0], p[1])
                for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
                close()
            }
            fun across(y: Float) = shape(k + g, y, t + g, y - k, w - t - g, y - k, w - k - g, y, w - t - g, y + k, t + g, y + k)
            fun down(x: Float, a: Float, b: Float) =
                shape(x, a + g, x + k, a + k + g, x + k, b - k - g, x, b - g, x - k, b - k - g, x - k, a + k + g)
            listOf(across(k), down(w - k, k, h / 2), down(w - k, h / 2, h - k), across(h - k),
                down(k, h / 2, h - k), down(k, k, h / 2), across(h / 2))
        }

        /** Reads "M x y L x y Q .. C .. Z", with a space between every item. */
        fun parse(data: String): Path {
            val t = data.trim().split(' ')
            val p = Path()
            var i = 0
            fun n() = t[i++].toFloat()
            while (i < t.size) when (val op = t[i++]) {
                "M" -> p.moveTo(n(), n())
                "L" -> p.lineTo(n(), n())
                "Q" -> p.quadTo(n(), n(), n(), n())
                "C" -> p.cubicTo(n(), n(), n(), n(), n(), n())
                "Z" -> p.close()
                else -> throw IllegalArgumentException("Unknown path step $op")
            }
            return p
        }
    }
}
