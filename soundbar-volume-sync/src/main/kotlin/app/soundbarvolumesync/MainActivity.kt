package app.soundbarvolumesync

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var speaker: Button
    private lateinit var limit: TextView
    private lateinit var bar: Button
    private val main = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            main.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(58), dp(40), dp(58), dp(40))
        }
        root.addView(text("Soundbar Volume Sync", 32f))
        root.addView(text("Unofficial. Not affiliated with Sonos or TCL.", 14f))
        status = text("", 20f).also(root::addView)
        toggle = button("") {
            prefs.enabled = !prefs.enabled
            if (prefs.enabled) SyncService.start(this) else SyncService.stop(this)
        }.also(root::addView)
        speaker = button("") { nextSpeaker() }.also(root::addView)
        limit = text("", 20f).also(root::addView)
        root.addView(LinearLayout(this).apply {
            addView(button("Lower limit") { changeLimit(-5) })
            addView(button("Raise limit") { changeLimit(5) })
        })
        bar = button("") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.also(root::addView)
        setContentView(root)
        toggle.requestFocus()
        if (prefs.enabled) SyncService.start(this)
    }

    override fun onResume() {
        super.onResume()
        main.post(refresh)
    }

    override fun onPause() {
        main.removeCallbacks(refresh)
        super.onPause()
    }

    private fun render() {
        status.text = SyncService.status
        toggle.text = if (prefs.enabled) "Turn sync off" else "Turn sync on"
        val chosen = SyncService.speakers.find { it.id == prefs.speakerId }
        speaker.text = "Speaker: " + (chosen?.let { "${it.room} (${it.model})" } ?: "not chosen")
        limit.text = "Loudest Sonos volume from the TV: ${prefs.maxVolume}"
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("$packageName/")
        bar.text = "Volume bar: ${if (on) "on" else "off"} (change in Accessibility)"
    }

    private fun nextSpeaker() {
        val all = SyncService.speakers
        if (all.isEmpty()) return
        val next = all[(all.indexOfFirst { it.id == prefs.speakerId } + 1) % all.size]
        prefs.speakerId = next.id
        prefs.lastHost = next.host
        if (prefs.enabled) SyncService.start(this)
    }

    private fun changeLimit(by: Int) {
        prefs.maxVolume = (prefs.maxVolume + by).coerceIn(10, 100)
        if (prefs.enabled) SyncService.start(this)
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        )
        setOnClickListener { onClick(); render() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
