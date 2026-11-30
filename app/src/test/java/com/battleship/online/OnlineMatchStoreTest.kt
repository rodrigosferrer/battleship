package com.battleship.online

import com.battleship.engine.GameConfig
import com.battleship.nearby.Outgoing
import com.battleship.nearby.Role
import com.battleship.nearby.SavedStage
import com.battleship.nearby.SessionSnapshot
import com.battleship.nearby.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La partida en línea guardada en el dispositivo y el plazo para volver a ella. */
class OnlineMatchStoreTest {

    private class MemoryStorage : OnlineMatchStore.Storage {
        val values = mutableMapOf<String, String>()
        val syncWrites = mutableListOf<Set<String>>()

        override fun read(key: String): String? = values[key]

        override fun write(values: Map<String, String?>, sync: Boolean) {
            if (sync) syncWrites += values.keys
            for ((key, value) in values) if (value == null) this.values.remove(key) else this.values[key] = value
        }
    }

    private val config = GameConfig.CLASSIC
    private val room = Room("ABCDEF", Role.GUEST, "uid-host", "uid-guest", config)

    private fun snapshot(sentSeq: Long = 3, received: Long = 4) = SessionSnapshot(
        role = Role.GUEST,
        myName = "Beto",
        rivalName = "Ana",
        config = config,
        game = 1,
        rivalReady = true,
        token = "abc12345",
        sentSeq = sentSeq,
        received = received,
        outbox = listOf(Outgoing(sentSeq, Wire.Ready(1))),
        stage = SavedStage.Rules,
    )

    @Test
    fun whatIsSavedComesBackInANewProcessWithTheReliableLink() {
        val storage = MemoryStorage()
        val store = OnlineMatchStore(storage)
        store.save(room, snapshot(), nowMs = 1_000)
        // Se escribe enseguida (antes de que salga lo que la sesión envía).
        assertEquals(listOf(setOf("match", "alive_at")), storage.syncWrites)

        val restored = OnlineMatchStore(storage).saved!!
        assertEquals(room, restored.room)
        assertEquals("uid-guest", restored.myUid)
        assertEquals("Ana", restored.rivalName)
        assertEquals(snapshot(), restored.snapshot)
        assertEquals(3L, restored.snapshot.sentSeq)
        assertEquals(4L, restored.snapshot.received)
        assertEquals(listOf(Outgoing(3, Wire.Ready(1))), restored.snapshot.outbox)
    }

    @Test
    fun onlyBeingInFrontKeepsItAlive() {
        val storage = MemoryStorage()
        val store = OnlineMatchStore(storage)
        store.save(room, snapshot(), nowMs = 1_000)
        store.touch(nowMs = 9_000)
        // Lo que cambia en segundo plano (cuando el otro ya está esperando) no adelanta el plazo.
        store.save(room, snapshot(sentSeq = 5), nowMs = 60_000)
        assertEquals(9_000L, store.saved!!.aliveAt)
        assertEquals(9_000L, OnlineMatchStore(storage).saved!!.aliveAt)
        // Guardar lo mismo no vuelve a escribir.
        val writes = storage.syncWrites.size
        store.save(room, snapshot(sentSeq = 5), nowMs = 70_000)
        assertEquals(writes, storage.syncWrites.size)
    }

    @Test
    fun endingOrDiscardingClearsIt() {
        val storage = MemoryStorage()
        val store = OnlineMatchStore(storage)
        store.save(room, snapshot(), nowMs = 1_000)
        store.save(room, null, nowMs = 2_000)
        assertNull(store.saved)
        assertNull(OnlineMatchStore(storage).saved)

        store.save(room, snapshot(), nowMs = 3_000)
        store.discard()
        assertNull(OnlineMatchStore(storage).saved)
        assertEquals(emptyMap<String, String>(), storage.values)
    }

    @Test
    fun brokenDataIsDiscarded() {
        val storage = MemoryStorage()
        storage.values["match"] = "{roto"
        storage.values["alive_at"] = "5"
        assertNull(OnlineMatchStore(storage).saved)
        assertEquals(emptyMap<String, String>(), storage.values)

        // Una instantánea de otro rol que la sala no se lee.
        val store = OnlineMatchStore(storage)
        store.save(room, snapshot(), nowMs = 1)
        storage.values["match"] = storage.values["match"]!!.replace("\"role\":\"GUEST\",\"myName\"", "\"role\":\"HOST\",\"myName\"")
        assertNull(OnlineMatchStore(storage).saved)
    }

    @Test
    fun theWaitEndsAtExactlyFiveMinutes() {
        val store = OnlineMatchStore(MemoryStorage())
        store.save(room, snapshot(), nowMs = 1_000_000)
        val saved = store.saved!!
        assertEquals(ResumeStatus.Resumable(ONLINE_RECONNECT_WINDOW_MS), resumeStatus(saved, 1_000_000))
        assertEquals(ResumeStatus.Resumable(3 * 60_000L), resumeStatus(saved, 1_000_000 + 2 * 60_000))
        assertEquals(ResumeStatus.Resumable(1L), resumeStatus(saved, 1_000_000 + ONLINE_RECONNECT_WINDOW_MS - 1))
        assertEquals(ResumeStatus.Expired, resumeStatus(saved, 1_000_000 + ONLINE_RECONNECT_WINDOW_MS))
        assertEquals(ResumeStatus.Expired, resumeStatus(saved, 1_000_000 + 6 * 60_000))
        // Un reloj que retrocedió no da más que el plazo entero.
        assertEquals(ResumeStatus.Expired, resumeStatus(saved, 1_000_000 - 1))
    }
}
