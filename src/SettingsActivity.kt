package app.deskclock.personal

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.goFullscreen()
        build()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.goFullscreen()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun build() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36), dp(14), dp(36), dp(20))
        }
        val header = LinearLayout(this).apply { setGravity(Gravity.CENTER_VERTICAL) }
        header.addView(label("Settings", 22f, TEXT), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        header.addView(label("Back to clock", 16f, ACCENT).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPadding(dp(16), 0, 0, 0)
            setOnClickListener { finish() }
        })
        page.addView(header)
        page.addView(themes())
        page.addView(row("Time format", listOf("12-hour", "24-hour"), if (prefs.use24h) 1 else 0) { prefs.use24h = it == 1 })
        page.addView(row("Movement", listOf("On", "Off"), if (prefs.movement) 0 else 1) { prefs.movement = it == 0 })
        page.addView(row("Night mode", listOf("Off", "10 pm to 6 am", "Always"), prefs.nightMode) { prefs.nightMode = it })
        page.addView(row("Battery saver", listOf("Off", "When unplugged", "Always"), prefs.saverMode) { prefs.saverMode = it })
        page.addView(row("Daytime brightness", listOf("Match phone"), if (prefs.brightness == 0) 0 else -1) { prefs.brightness = 0 })
        page.addView(row("Start by itself while charging", listOf("Open phone settings"), -1) { openScreensaverSettings() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(PAGE)
            isVerticalScrollBarEnabled = false
            addView(page, MATCH_PARENT, WRAP_CONTENT)
        })
    }

    private fun openScreensaverSettings() {
        try {
            startActivity(Intent("android.settings.DREAM_SETTINGS"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "This phone doesn't have a screensaver setting. Open the clock from its icon instead.", Toast.LENGTH_LONG).show()
        }
    }

    private fun label(s: String, size: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = size
        typeface = medium
        setTextColor(color)
    }

    private fun box(color: Int, radius: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color)
        setCornerRadius(dp(radius).toFloat())
        if (stroke != 0) setStroke(dp(2), stroke)
    }

    private fun themes(): View {
        val line = LinearLayout(this).apply { setPadding(0, dp(2), 0, dp(10)) }
        val tiles = ArrayList<LinearLayout>()
        fun highlight() = tiles.forEachIndexed { i, t ->
            t.background = box(Face.theme(i).background, 10, if (i == prefs.theme) SELECTED else BORDER)
            t.isSelected = i == prefs.theme
        }
        for (i in 0 until Face.THEME_COUNT) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setGravity(Gravity.CENTER_HORIZONTAL)
                setPadding(dp(5), dp(5), dp(5), dp(5))
                contentDescription = Face.theme(i).label + " theme"
                setOnClickListener { prefs.theme = i; highlight() }
            }
            tile.addView(Preview(this, Face.theme(i)), MATCH_PARENT, WRAP_CONTENT)
            tile.addView(label(Face.theme(i).label, 12f, TEXT))
            tiles.add(tile)
            line.addView(tile, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (i > 0) leftMargin = dp(8)
            })
        }
        highlight()
        return line
    }

    private fun row(title: String, options: List<String>, selected: Int, pick: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(View(this).apply { setBackgroundColor(BORDER) }, MATCH_PARENT, 1)
        val line = LinearLayout(this).apply {
            setGravity(Gravity.CENTER_VERTICAL)
            minimumHeight = dp(58)
        }
        line.addView(label(title, 16f, TEXT), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val buttons = ArrayList<TextView>()
        fun highlight(chosen: Int) = buttons.forEachIndexed { i, b ->
            val on = i == chosen
            b.background = box(if (on) ACCENT else BUTTON, 10)
            b.setTextColor(if (on) PAGE else TEXT)
            b.isSelected = on
        }
        options.forEachIndexed { i, name ->
            val b = label(name, 14f, TEXT).apply {
                gravity = Gravity.CENTER
                minHeight = dp(48)
                setPadding(dp(16), 0, dp(16), 0)
                setOnClickListener {
                    pick(i)
                    // A row that starts with nothing chosen is a plain button.
                    if (options.size > 1 || title.startsWith("Daytime")) highlight(i)
                }
            }
            buttons.add(b)
            line.addView(b, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                if (i > 0) leftMargin = dp(6)
            })
        }
        highlight(selected)
        box.addView(line, MATCH_PARENT, WRAP_CONTENT)
        return box
    }

    /** A small still picture of a theme, drawn by the same code as the clock. */
    private class Preview(context: Context, private val face: Face) : View(context) {
        private val renderer = Digits.renderer(context)
        override fun onMeasure(w: Int, h: Int) {
            val width = MeasureSpec.getSize(w)
            setMeasuredDimension(width, (width * ClockRenderer.H / ClockRenderer.W).toInt())
        }
        override fun onDraw(canvas: Canvas) = renderer.draw(canvas, width, height, Frame(
            face, intArrayOf(1, 0, 4, 2), intArrayOf(1, 0, 4, 1), 10, 42, 9, 900, 0L,
            moving = false, battery = -1, shift = false))
    }

    companion object {
        private val PAGE = 0xFF14171A.toInt()
        private val TEXT = 0xFFDDDDD8.toInt()
        private val ACCENT = 0xFFC9C0A2.toInt()
        private val BUTTON = 0xFF24292D.toInt()
        private val BORDER = 0xFF33393E.toInt()
        private val SELECTED = 0xFFFFFFFF.toInt()
    }
}
