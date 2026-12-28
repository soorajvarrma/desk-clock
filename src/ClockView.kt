package app.deskclock.personal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.SystemClock
import android.view.View
import java.util.Calendar

/** Saved choices. */
class Prefs(context: Context) {
    val store: SharedPreferences = context.getSharedPreferences("clock", Context.MODE_PRIVATE)
    var theme: Int by int("theme", 0)
    var nightMode: Int by int("night", Logic.AUTO)
    var saverMode: Int by int("saver", Logic.AUTO)
    var use24h: Boolean by bool("24h", false)
    var movement: Boolean by bool("movement", true)
    var seenHint: Boolean by bool("hint", false)

    /** Percent, or 0 to follow the phone's own brightness. */
    var brightness: Int by int("brightness", 0)
    var nightBrightness: Int by int("nightBrightness", 15)

    private fun int(key: String, default: Int) = object : kotlin.properties.ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = store.getInt(key, default)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Int) =
            store.edit().putInt(key, value).apply()
    }

    private fun bool(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = store.getBoolean(key, default)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) =
            store.edit().putBoolean(key, value).apply()
    }
}

object Digits {
    private var cached: ClockRenderer? = null
    fun renderer(context: Context): ClockRenderer = cached ?: ClockRenderer(
        context.assets.open("digits.txt").bufferedReader().use { it.readLines() }
    ).also { cached = it }
}

/** The live clock. Used by both the app and the phone screensaver. */
class ClockView(context: Context) : View(context) {
    val prefs = Prefs(context)
    val night = Overridable()
    val saver = Overridable()

    /** Told whenever night mode comes on or goes off, so the window can dim. */
    var onNightChanged: ((Boolean) -> Unit)? = null

    private val renderer = Digits.renderer(context)
    private val calendar = Calendar.getInstance()
    private var pluggedIn = true
    private var battery = -1
    private var running = false
    private var lastMinute = -1
    private var lastNight: Boolean? = null
    private var flipStart = 0L
    private var seenChoices: IntArray? = null

    private var message = ""
    private var messageUntil = 0L
    private val messagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val tick = Runnable { invalidate() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) readBattery(intent)
            else calendar.timeZone = java.util.TimeZone.getDefault()
            invalidate()
        }
    }

    private fun readBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        battery = if (level < 0 || scale <= 0) -1 else level * 100 / scale
        pluggedIn = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    fun start() {
        if (running) return
        running = true
        lastMinute = -1
        followSettings()
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        context.registerReceiver(receiver, filter)?.let(::readBattery)
        calendar.timeZone = java.util.TimeZone.getDefault()
        invalidate()
    }

    /** A choice just made in settings wins over an earlier swipe or double-tap. */
    private fun followSettings() {
        val now = intArrayOf(prefs.nightMode, prefs.saverMode, prefs.theme)
        val before = seenChoices
        seenChoices = now
        if (before == null) return
        if (before[0] != now[0]) night.reset()
        if (before[1] != now[1]) saver.reset()
        val modesSame = before[0] == now[0] && before[1] == now[1]
        if (modesSame && before[2] != now[2]) {
            isNight()
            isSaving()
            night.set(false)
            saver.set(false)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        seenChoices = intArrayOf(prefs.nightMode, prefs.saverMode, prefs.theme)
        removeCallbacks(tick)
        context.unregisterReceiver(receiver)
    }

    fun showMessage(text: String, millis: Long = 1400) {
        message = text
        messageUntil = SystemClock.uptimeMillis() + millis
        invalidate()
    }

    private fun hourNow(): Int {
        calendar.timeInMillis = System.currentTimeMillis()
        return calendar.get(Calendar.HOUR_OF_DAY)
    }

    fun isNight(): Boolean = night.update(Logic.nightWanted(prefs.nightMode, hourNow()))
    fun isSaving(): Boolean = saver.update(Logic.saverWanted(prefs.saverMode, pluggedIn))

    /** Swiping always shows a theme, even if night mode or battery saver was on. */
    fun changeTheme(step: Int) {
        val wasHidden = isNight() || isSaving()
        night.set(false)
        saver.set(false)
        // The first swipe out of a mode reveals the current theme; later ones move on.
        if (!wasHidden) prefs.theme = (prefs.theme + step).mod(Face.THEME_COUNT)
        showMessage(Face.theme(prefs.theme).label)
    }

    fun toggleNight() {
        val on = !isNight()
        night.set(on)
        showMessage(if (on) "Night mode on" else "Night mode off")
    }

    override fun onDraw(canvas: Canvas) {
        val hour = hourNow()
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)
        val millis = calendar.get(Calendar.MILLISECOND)
        val uptime = SystemClock.uptimeMillis()

        val isNight = isNight()
        val face = Logic.face(prefs.theme, isNight, isSaving())
        val moving = prefs.movement && face != Face.NIGHT && face != Face.SAVER

        if (lastNight != isNight) {
            lastNight = isNight
            post { onNightChanged?.invoke(isNight) }
        }
        if (minute != lastMinute) {
            if (lastMinute >= 0 && moving && face == Face.FLIP) flipStart = uptime
            lastMinute = minute
            contentDescription = String.format("%d:%02d", hour, minute)
        }
        val flipFor = uptime - flipStart
        val flip = if (flipStart > 0 && flipFor < FLIP_MS) flipFor / FLIP_MS.toFloat() else 1f

        val before = hour * 60 + minute + 1439
        renderer.draw(canvas, width, height, Frame(
            face = face,
            digits = Logic.digits(hour, minute, prefs.use24h),
            previousDigits = Logic.digits(before / 60 % 24, before % 60, prefs.use24h),
            hour = hour, minute = minute, second = second, millis = millis,
            uptime = uptime, moving = moving, battery = battery, flip = flip
        ))

        var wait = Logic.nextFrameDelay(face, moving, flip < 1f, second, millis)
        if (uptime < messageUntil) {
            drawMessage(canvas)
            wait = minOf(wait, messageUntil - uptime + 5)
        }
        removeCallbacks(tick)
        if (running) postDelayed(tick, wait)
    }

    private fun drawMessage(c: Canvas) {
        val d = resources.displayMetrics.density
        messagePaint.textSize = 16 * d
        val widest = width - 72 * d
        val natural = messagePaint.measureText(message)
        if (natural > widest) messagePaint.textSize *= widest / natural
        val half = messagePaint.measureText(message) / 2 + 18 * d
        val x = width / 2f
        val bottom = height - 18 * d
        messagePaint.color = 0xE6202428.toInt()
        c.drawRoundRect(x - half, bottom - 38 * d, x + half, bottom, 19 * d, 19 * d, messagePaint)
        messagePaint.color = 0xFFDDDDD8.toInt()
        c.drawText(message, x, bottom - 13.5f * d, messagePaint)
    }

    companion object {
        private const val FLIP_MS = 640L
    }
}
