package app.deskclock.personal

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.service.dreams.DreamService

/** Fullscreen with no bars, which come back for a moment when swiped from an edge. */
@Suppress("DEPRECATION")
fun Window.goFullscreen() {
    decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
        View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
}

/** Zero percent means "leave it to the phone". */
fun Window.setClockBrightness(percent: Int) {
    val a = attributes
    a.screenBrightness =
        if (percent <= 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else percent / 100f
    attributes = a
}

class MainActivity : Activity() {
    private lateinit var clock: ClockView
    private lateinit var gestures: GestureDetector
    private var downX = 0f
    private var downY = 0f
    private var startBrightness = 0
    private var direction = NONE
    private var lastBack = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        clock = ClockView(this)
        clock.onNightChanged = { applyBrightness() }
        setContentView(clock)

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                clock.toggleNight()
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                if (direction == NONE) startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        })
        clock.setOnTouchListener { _, e -> onTouch(e) }

        if (!clock.prefs.seenHint) {
            clock.prefs.seenHint = true
            clock.showMessage("Swipe sideways: themes    Up or down: brightness    Double-tap: night mode    Hold: settings", 9000)
        }
    }

    override fun onResume() {
        super.onResume()
        window.goFullscreen()
        clock.start()
        applyBrightness()
    }

    override fun onPause() {
        clock.stop()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.goFullscreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // A sideways swipe from the edge counts as Back, so one alone doesn't close the clock.
        val now = SystemClock.uptimeMillis()
        if (now - lastBack < 2500) {
            finish()
        } else {
            lastBack = now
            clock.showMessage("Go back again to close", 2200)
        }
    }

    private fun applyBrightness() {
        val p = clock.prefs
        window.setClockBrightness(if (clock.isNight()) p.nightBrightness else p.brightness)
    }

    private fun onTouch(e: MotionEvent): Boolean {
        gestures.onTouchEvent(e)
        val slop = 24 * resources.displayMetrics.density
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                direction = NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                val dy = e.y - downY
                if (direction == NONE && maxOf(Math.abs(dx), Math.abs(dy)) > slop) {
                    direction = if (Math.abs(dx) > Math.abs(dy)) SIDEWAYS else UPDOWN
                    startBrightness = currentBrightness()
                    downY = e.y
                }
                if (direction == UPDOWN) {
                    val change = (downY - e.y) / clock.height * 100
                    setBrightness((startBrightness + change).toInt().coerceIn(1, 100))
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = e.x - downX
                if (direction == SIDEWAYS && Math.abs(dx) > slop * 2) {
                    clock.changeTheme(if (dx < 0) 1 else -1)
                    applyBrightness()
                }
            }
        }
        return true
    }

    private fun currentBrightness(): Int {
        val p = clock.prefs
        val saved = if (clock.isNight()) p.nightBrightness else p.brightness
        if (saved > 0) return saved
        val system = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return (system * 100 / 255).coerceIn(1, 100)
    }

    private fun setBrightness(percent: Int) {
        if (clock.isNight()) clock.prefs.nightBrightness = percent else clock.prefs.brightness = percent
        applyBrightness()
        clock.showMessage("Brightness $percent%")
    }

    companion object {
        private const val NONE = 0
        private const val SIDEWAYS = 1
        private const val UPDOWN = 2
    }
}

/** Lets the phone show the clock by itself as its screensaver while charging. */
class ClockDream : DreamService() {
    private var clock: ClockView? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val view = ClockView(this)
        view.onNightChanged = { night ->
            window?.setClockBrightness(if (night) view.prefs.nightBrightness else view.prefs.brightness)
        }
        setContentView(view)
        clock = view
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        window?.goFullscreen()
        clock?.start()
    }

    override fun onDreamingStopped() {
        clock?.stop()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        clock?.stop()
        super.onDetachedFromWindow()
    }
}
