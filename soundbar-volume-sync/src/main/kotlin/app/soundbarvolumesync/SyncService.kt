package app.soundbarvolumesync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import java.io.IOException

/**
 * Keeps the TV's media volume and a Sonos speaker at the same level.
 *
 * Everything runs on one worker thread. Volume events are only a hint to
 * re-read the TV's current level, so a burst of presses that arrives while a
 * request is in flight collapses into one update with the final value.
 */
class SyncService : Service() {
    private lateinit var prefs: Prefs
    private lateinit var audio: AudioManager
    private lateinit var worker: Handler
    private lateinit var engine: SyncEngine
    private var client: SonosClient? = null
    private var sentMute: Boolean? = null
    private var output = 0
    private lateinit var outputObserver: ContentObserver
    private val poll = Runnable { pollSonos() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> restart()
                Intent.ACTION_SCREEN_OFF -> worker.removeCallbacks(poll)
                else -> tvChanged()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        audio = getSystemService(AudioManager::class.java)
        engine = SyncEngine(prefs.maxVolume, SystemClock::elapsedRealtime)
        worker = Handler(HandlerThread("sync").apply { start() }.looper)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Volume sync", NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(
            1,
            Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Syncing volume with Sonos")
                .build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        val filter = IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(receiver, filter, null, worker, RECEIVER_NOT_EXPORTED)
        outputObserver = object : ContentObserver(worker) {
            override fun onChange(selfChange: Boolean) {
                if (currentOutput() != output) restart()
            }
        }
        contentResolver.registerContentObserver(Settings.System.getUriFor(OUTPUT_KEY), false, outputObserver)
    }

    /** Also called by the settings screen after a change. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        worker.post {
            engine.maxVolume = prefs.maxVolume
            client = null
            restart()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        contentResolver.unregisterContentObserver(outputObserver)
        worker.removeCallbacksAndMessages(null)
        worker.looper.quitSafely()
        status = "Off"
        super.onDestroy()
    }

    private fun show(fromTv: Boolean) {
        val level = engine.agreed ?: return
        if (output == OUTPUT_EXTERNAL) onLevel?.invoke(Change(level, prefs.maxVolume, room, fromTv))
    }

    private fun restart() {
        engine.reset()
        worker.removeCallbacks(poll)
        worker.post(poll)
    }

    private fun pollSonos() {
        var delay = POLL_MS
        try {
            val c = client ?: connect().also { client = it }
            if (c == null) {
                delay = RETRY_MS
            } else {
                val level = c.level()
                if (engine.agreed != null && currentOutput() != output) engine.reset()
                sentMute = level.muted
                val first = engine.agreed == null
                if (first) {
                    output = currentOutput()
                    Log.i(TAG, "Output mode $output")
                }
                val actions = engine.onSonos(level)
                apply(actions)
                if (!first && actions.isNotEmpty()) show(fromTv = false)
                status = "In sync with $speakerName at ${level.volume}" + if (level.muted) " (muted)" else ""
            }
        } catch (e: IOException) {
            lost(e)
            delay = RETRY_MS
        }
        worker.removeCallbacks(poll)
        if (getSystemService(PowerManager::class.java).isInteractive) worker.postDelayed(poll, delay)
    }

    private fun tvChanged() {
        // Each output has its own stored volume. Switching must not push it to the Sonos.
        if (currentOutput() != output) return restart()
        try {
            val actions = engine.onTv(tvLevel())
            // Show first: covering TCL's display quickly matters more than the request.
            if (actions.isNotEmpty()) show(fromTv = true)
            apply(actions)
        } catch (e: IOException) {
            lost(e)
            worker.removeCallbacks(poll)
            worker.postDelayed(poll, RETRY_MS)
        }
    }

    private fun apply(actions: List<Action>) {
        for (action in actions) {
            Log.i(TAG, action.toString())
            when (action) {
                is Action.SetTv -> setTv(action.level)
                is Action.SetSonos -> client?.let {
                    // Lower the volume before unmuting, never after.
                    it.setVolume(action.level.volume)
                    if (sentMute != action.level.muted) it.setMute(action.level.muted)
                    sentMute = action.level.muted
                }
            }
        }
    }

    private fun lost(e: IOException) {
        Log.w(TAG, "Lost the speaker: ${e.message}")
        client = null
        engine.reset()
        status = "Can't reach the speaker, retrying"
    }

    /** Tries the last address first, then searches in case it changed. */
    private fun connect(): SonosClient? {
        val wanted = prefs.speakerId
        val last = prefs.lastHost
        if (wanted != null && last != null) {
            val known = runCatching { SonosClient(last).describe() }.getOrNull()
            if (known?.id == wanted) return use(known)
        }
        status = "Looking for Sonos speakers"
        val found = SonosClient.discover()
        speakers = found
        val match = if (wanted != null) found.find { it.id == wanted } else found.singleOrNull()
        if (match != null) return use(match)
        status = when {
            found.isEmpty() -> "No Sonos speakers found, retrying"
            wanted != null -> "Your chosen speaker wasn't found, retrying"
            else -> "Choose a speaker"
        }
        return null
    }

    private fun use(speaker: Speaker): SonosClient {
        prefs.speakerId = speaker.id
        prefs.lastHost = speaker.host
        speakerName = "${speaker.room} (${speaker.model})"
        room = speaker.room
        if (speakers.none { it.id == speaker.id }) speakers = speakers + speaker
        return SonosClient(speaker.host)
    }

    private fun tvLevel() = Level(
        audio.getStreamVolume(AudioManager.STREAM_MUSIC),
        audio.isStreamMute(AudioManager.STREAM_MUSIC),
    )

    private fun setTv(level: Level) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level.volume, 0)
        val direction = if (level.muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
    }

    private fun currentOutput() = Settings.System.getInt(contentResolver, OUTPUT_KEY, 0)

    companion object {
        private const val TAG = "SoundbarVolumeSync"
        private const val CHANNEL = "sync"
        private const val POLL_MS = 2_000L
        private const val RETRY_MS = 10_000L

        // Android's public audio API reports "speaker" on this TV even when Optical is
        // selected, so read TCL's own setting: 1 = TV speakers, 3 = Optical (or ARC).
        private const val OUTPUT_KEY = "tcl_sys_audio_spdif_outmode"
        private const val OUTPUT_EXTERNAL = 3

        /** The volume bar, when it is turned on. Called off the main thread. */
        @Volatile var onLevel: ((Change) -> Unit)? = null

        // Read by the settings screen, which runs in the same process.
        @Volatile var status = "Off"
            private set
        @Volatile var speakers: List<Speaker> = emptyList()
            private set
        @Volatile private var speakerName = ""
        @Volatile private var room = ""

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SyncService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SyncService::class.java))
        }
    }
}
