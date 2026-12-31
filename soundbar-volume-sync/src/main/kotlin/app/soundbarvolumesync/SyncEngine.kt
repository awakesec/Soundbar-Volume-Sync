package app.soundbarvolumesync

data class Level(val volume: Int, val muted: Boolean)

sealed interface Action {
    data class SetSonos(val level: Level) : Action
    data class SetTv(val level: Level) : Action
}

/**
 * Decides which side to update. Both sides use a 0-100 scale.
 *
 * Nothing is sent to the Sonos until its own level has been read once, so
 * starting up or switching audio outputs can never make it jump.
 */
class SyncEngine(var maxVolume: Int, private val clock: () -> Long) {
    /** The level both sides are believed to be at; null until Sonos is read. */
    var agreed: Level? = null
        private set
    private var lastPush: Long? = null

    fun reset() {
        agreed = null
        lastPush = null
    }

    fun onTv(tv: Level): List<Action> {
        val current = agreed ?: return emptyList()
        if (tv == current) return emptyList()
        // The Sonos app may go past the limit; the TV may then only lower it.
        val cap = maxOf(maxVolume, current.volume)
        // Android reports volume 0 while muted, so keep the real volume.
        val target =
            if (tv.muted) Level(current.volume, true)
            else Level(tv.volume.coerceIn(0, cap), false)
        val actions = mutableListOf<Action>()
        if (target != current) {
            agreed = target
            lastPush = clock()
            actions += Action.SetSonos(target)
        }
        // Pull the TV back to the cap so the next press down takes effect.
        if (!tv.muted && tv.volume != target.volume) actions += Action.SetTv(target)
        return actions
    }

    fun onSonos(sonos: Level): List<Action> {
        if (sonos == agreed) return emptyList()
        if (lastPush?.let { clock() - it < SETTLE_MS } == true) return emptyList()
        agreed = sonos
        return listOf(Action.SetTv(sonos))
    }

    private companion object { const val SETTLE_MS = 1_000L }
}
