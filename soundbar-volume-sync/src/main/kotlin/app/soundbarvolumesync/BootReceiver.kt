package app.soundbarvolumesync

import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log

/**
 * Starts sync at boot, after an app update, and from its own retry alarm.
 *
 * Android allows a background service start for only 20 seconds after sending
 * BOOT_COMPLETED, and this TV can deliver it later than that. An exact alarm
 * opens a new window, so keep retrying with one until the start is allowed.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs(context).enabled) startOrRetry(context, intent.action ?: "retry")
    }

    companion object {
        private const val RETRY_MS = 5_000L

        fun startOrRetry(context: Context, reason: String) = try {
            SyncService.start(context)
            Log.i("SoundbarVolumeSync", "Started from $reason")
            Unit
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w("SoundbarVolumeSync", "Start not allowed yet, retrying")
            val retry = PendingIntent.getBroadcast(
                context, 0, Intent(context, BootReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + RETRY_MS, retry,
            )
        }
    }
}
