package app.soundbarvolumesync

import app.soundbarvolumesync.Action.SetSonos
import app.soundbarvolumesync.Action.SetTv
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncEngineTest {
    private var now = 0L
    private val engine = SyncEngine(maxVolume = 50) { now }
    private fun level(v: Int, muted: Boolean = false) = Level(v, muted)
    private fun startAt(v: Int, muted: Boolean = false) { engine.onSonos(level(v, muted)) }

    @Test fun `TV adopts the Sonos level first and never pushes before that`() {
        assertEquals(emptyList<Action>(), engine.onTv(level(90)))
        assertEquals(listOf(SetTv(level(17))), engine.onSonos(level(17)))
    }

    @Test fun `echo of our own TV change is ignored`() {
        startAt(17)
        assertEquals(emptyList<Action>(), engine.onTv(level(17)))
    }

    @Test fun `TV change goes to Sonos`() {
        startAt(17)
        assertEquals(listOf(SetSonos(level(18))), engine.onTv(level(18)))
    }

    @Test fun `limit applies and pulls the TV back`() {
        startAt(49)
        assertEquals(listOf(SetSonos(level(50)), SetTv(level(50))), engine.onTv(level(80)))
        assertEquals(listOf(SetTv(level(50))), engine.onTv(level(51)))
        assertEquals(listOf(SetSonos(level(49))), engine.onTv(level(49)))
    }

    @Test fun `mute keeps the volume and unmute restores it`() {
        startAt(17)
        assertEquals(listOf(SetSonos(level(17, true))), engine.onTv(level(0, true)))
        assertEquals(listOf(SetSonos(level(17))), engine.onTv(level(17)))
    }

    @Test fun `stale Sonos reading right after a push is ignored`() {
        startAt(17)
        engine.onTv(level(20))
        now = 500
        assertEquals(emptyList<Action>(), engine.onSonos(level(17)))
        now = 1500
        assertEquals(listOf(SetTv(level(25))), engine.onSonos(level(25)))
    }

    @Test fun `level set past the limit in the Sonos app is kept and can only be lowered`() {
        startAt(70)
        assertEquals(emptyList<Action>(), engine.onTv(level(70)))
        assertEquals(listOf(SetTv(level(70))), engine.onTv(level(71)))
        assertEquals(listOf(SetSonos(level(69))), engine.onTv(level(69)))
    }

    @Test fun `reset waits for Sonos again`() {
        startAt(17)
        engine.reset()
        assertEquals(emptyList<Action>(), engine.onTv(level(40)))
    }
}
