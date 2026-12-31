package app.soundbarvolumesync

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Hosts the volume bar. An accessibility service is used only because its overlay
 * can sit above TCL's volume display; ordinary app overlays are drawn below it.
 *
 * Capturing the volume keys instead doesn't work here: Android TV handles volume
 * up and down before accessibility services get key events.
 */
class BarService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var bar: VolumeBar? = null

    override fun onServiceConnected() {
        val view = VolumeBar(this).also { bar = it }
        SyncService.onLevel = { change -> main.post { view.show(change) } }
        if (Prefs(this).enabled) BootReceiver.startOrRetry(this, "volume bar")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        SyncService.onLevel = null
        main.removeCallbacksAndMessages(null)
        bar?.hide()
        super.onDestroy()
    }
}
