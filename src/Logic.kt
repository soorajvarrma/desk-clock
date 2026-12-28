package app.deskclock.personal

/** Which face is on screen. The first eight are the themes, in swipe order. */
enum class Face(val label: String, val background: Int) {
    FLIP("Flip", 0xFF0E1012.toInt()),
    BLACK("Black", 0xFF000000.toInt()),
    WATCH("Watch", 0xFF18211D.toInt()),
    LAMP("Lamp", 0xFF17110E.toInt()),
    SPACE("Space", 0xFF07090F.toInt()),
    CAT("Cat", 0xFF191B28.toInt()),
    RAIN("Rain", 0xFF141B21.toInt()),
    TIDE("Tide", 0xFF0D1316.toInt()),
    SAVER("Battery saver", 0xFF000000.toInt()),
    NIGHT("Night mode", 0xFF000000.toInt());

    companion object {
        const val THEME_COUNT = 8
        fun theme(index: Int): Face = values()[index.mod(THEME_COUNT)]
    }
}

/** Rules with no Android in them, so they can be tested on their own. */
object Logic {
    const val OFF = 0
    const val AUTO = 1
    const val ALWAYS = 2

    /** Always four digits, so the time fills the screen: 6:20 is 0 6 2 0. */
    fun digits(hour: Int, minute: Int, use24h: Boolean): IntArray {
        val h = if (use24h) hour else if (hour % 12 == 0) 12 else hour % 12
        return intArrayOf(h / 10, h % 10, minute / 10, minute % 10)
    }

    /** Auto means 10 pm to 6 am. */
    fun nightWanted(mode: Int, hour: Int): Boolean =
        mode == ALWAYS || (mode == AUTO && (hour >= 22 || hour < 6))

    /** Auto means whenever the phone is unplugged. */
    fun saverWanted(mode: Int, pluggedIn: Boolean): Boolean =
        mode == ALWAYS || (mode == AUTO && !pluggedIn)

    fun face(theme: Int, night: Boolean, saver: Boolean): Face = when {
        night -> Face.NIGHT
        saver -> Face.SAVER
        else -> Face.theme(theme)
    }

    /** Small offset that changes each minute so nothing burns into the screen. */
    fun shiftX(minuteOfDay: Int): Float = SHIFT_X[minuteOfDay % SHIFT_X.size]
    fun shiftY(minuteOfDay: Int): Float = SHIFT_Y[(minuteOfDay / SHIFT_X.size) % SHIFT_Y.size]
    private val SHIFT_X = floatArrayOf(0f, 3f, 6f, 9f, 6f, 3f, 0f, -3f, -6f, -9f, -6f, -3f)
    private val SHIFT_Y = floatArrayOf(0f, 3f, 6f, 3f, 0f, -3f, -6f, -3f)

    private val CAT_STOPS = intArrayOf(0, 1, 2, 3, 2, 1)
    const val HOP_MS = 620L

    fun catStop(second: Int): Int = CAT_STOPS[(second % 60) / 10]
    fun catStopBefore(second: Int): Int = CAT_STOPS[((second % 60) / 10 + 5) % 6]

    /** 0..1 while the cat is in the air, or 1 when it is sitting. */
    fun hopProgress(second: Int, millis: Int): Float {
        val ms = (second % 10) * 1000L + millis
        return if (ms >= HOP_MS) 1f else ms / HOP_MS.toFloat()
    }

    /** How long the screen can stay as it is before it needs drawing again. */
    fun nextFrameDelay(face: Face, moving: Boolean, flipping: Boolean, second: Int, millis: Int): Long {
        val toMinute = 60_000L - second * 1000L - millis + 5
        if (flipping) return 16
        if (!moving) return toMinute
        return when (face) {
            Face.RAIN -> 33
            Face.SPACE -> 66
            Face.CAT -> if (hopProgress(second, millis) < 1f) 16 else 505L - millis % 500
            Face.TIDE -> minOf(5000L, toMinute)
            else -> toMinute
        }
    }
}

/**
 * A setting that follows its schedule until the person overrules it by hand.
 * The overrule lasts until the schedule itself next changes.
 */
class Overridable {
    private var scheduled: Boolean? = null
    private var manual: Boolean? = null

    fun update(wanted: Boolean): Boolean {
        if (scheduled != wanted) {
            scheduled = wanted
            manual = null
        }
        return manual ?: wanted
    }

    fun set(value: Boolean) { manual = value }
    fun reset() { manual = null }
}
