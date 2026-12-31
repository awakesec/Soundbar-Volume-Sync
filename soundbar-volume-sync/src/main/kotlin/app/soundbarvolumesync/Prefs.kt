package app.soundbarvolumesync

import android.content.Context

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = p.getBoolean("enabled", true)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    /** Loudest level the TV may ask the Sonos for. */
    var maxVolume: Int
        get() = p.getInt("maxVolume", 50)
        set(v) = p.edit().putInt("maxVolume", v).apply()

    var speakerId: String?
        get() = p.getString("speakerId", null)
        set(v) = p.edit().putString("speakerId", v).apply()

    var lastHost: String?
        get() = p.getString("lastHost", null)
        set(v) = p.edit().putString("lastHost", v).apply()
}
