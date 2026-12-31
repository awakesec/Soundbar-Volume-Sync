package app.soundbarvolumesync

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView

/** One level to display. [fromTv] means TCL is showing its own display too. */
data class Change(val level: Level, val limit: Int, val room: String, val fromTv: Boolean)

/**
 * Two opaque overlays placed over TCL's own volume bar (right edge) and its
 * "optical doesn't support volume adjustment" message (bottom). Main thread only.
 */
class VolumeBar(private val context: Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val hide = Runnable { hide() }
    private val meter = Meter(context)
    private val label = TextView(context).apply {
        textSize = 18f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = panel(33)
    }

    fun show(change: Change) {
        meter.level = change.level
        meter.invalidate()
        place(meter, 52, 210) {
            gravity = Gravity.TOP or Gravity.END
            x = dp(37)
            y = dp(165)
        }
        if (change.fromTv) {
            val (volume, muted) = change.level
            label.text = when {
                muted -> "${change.room} muted"
                volume >= change.limit -> "${change.room} volume $volume (limit)"
                else -> "${change.room} volume $volume"
            }
            place(label, 446, 66) {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(28)
            }
        }
        main.removeCallbacks(hide)
        main.postDelayed(hide, VISIBLE_MS)
    }

    fun hide() {
        main.removeCallbacks(hide)
        for (view in listOf(meter, label)) if (view.isAttachedToWindow) windows.removeViewImmediate(view)
    }

    private fun place(view: View, width: Int, height: Int, position: LayoutParams.() -> Unit) {
        if (view.isAttachedToWindow) return
        val params = LayoutParams(
            dp(width), dp(height),
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply(position)
        params.title = "SoundbarVolumeSync"
        windows.addView(view, params)
    }

    private fun panel(radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(PANEL)
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private inner class Meter(context: Context) : View(context) {
        var level = Level(0, false)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = dp(18).toFloat()
        }

        init { background = panel(10) }

        override fun onDraw(canvas: Canvas) {
            val center = width / 2f
            val half = dp(3).toFloat()
            val top = dp(16).toFloat()
            val bottom = height - dp(44).toFloat()
            paint.color = Color.DKGRAY
            canvas.drawRoundRect(center - half, top, center + half, bottom, half, half, paint)
            paint.color = if (level.muted) Color.GRAY else Color.WHITE
            val filled = bottom - (bottom - top) * level.volume / 100f
            canvas.drawRoundRect(center - half, filled, center + half, bottom, half, half, paint)
            canvas.drawText(if (level.muted) "Off" else "${level.volume}", center, height - dp(15).toFloat(), paint)
        }
    }

    private companion object {
        /** Slightly longer than TCL's display, so it never shows after ours goes. */
        const val VISIBLE_MS = 4_000L
        val PANEL = Color.rgb(31, 41, 51)
    }
}
