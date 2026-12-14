package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.nearby.Decoded
import com.battleship.nearby.Envelope
import com.battleship.nearby.Wire
import com.battleship.nearby.WireCodec
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas nuevas: lo guardado o enviado antes del cambio sigue cargando con los valores por defecto. */
class NewRulesCompatTest {
    // Mismo Json que usan RoomService y TournamentService para la regla `config`.
    private val json = Json { ignoreUnknownKeys = true }

    private val everything = GameConfig(
        repeatTurnOnHit = true, shipsCanTouch = true, salvo = true, hideUnfoundShips = true,
        boardSize = BoardSize.LARGE, specialShots = true, turnTimer = TurnTimer.SECONDS_30,
    )

    @Test
    fun aVersion2RoomOrTournamentConfigLoadsAsTenByTenWithNothingElse() {
        val v2 = """{"repeatTurnOnHit":true,"salvo":true}"""
        val config = json.decodeFromString(GameConfig.serializer(), v2)
        assertEquals(GameConfig(repeatTurnOnHit = true, salvo = true), config)
        assertEquals(10, config.boardSize.cells)
    }

    @Test
    fun aSavedLocalGameWithoutTheNewKeysLoadsWithDefaults() {
        val saved = LocalMatchCodec.encode(LocalMatch.start(GameConfig(salvo = true), listOf("Ana", "Beto")))!!
        val old = saved - "board_size" - "special_shots" - "turn_timer"
        val config = LocalMatchCodec.decode(old)!!.config
        assertEquals(GameConfig(salvo = true), config)
    }

    @Test
    fun anUnreadableNewKeyFallsBackToTheDefault() {
        val saved = LocalMatchCodec.encode(LocalMatch.start(GameConfig(), listOf("Ana", "Beto")))!!
        val broken = saved + mapOf("board_size" to "ENORME", "turn_timer" to "???")
        assertEquals(GameConfig(), LocalMatchCodec.decode(broken)!!.config)
    }

    @Test
    fun aSavedLocalGameKeepsEveryNewRule() {
        val match = LocalMatch.start(everything, listOf("Ana", "Beto"))
        assertEquals(everything, LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!.config)
    }

    @Test
    fun aVersion2ConfigMessageDecodesWithDefaults() {
        val text = """{"v":3,"seq":1,"ack":0,"body":{"type":"config","config":{"salvo":true}}}"""
        val decoded = WireCodec.decode(text) as Decoded.Ok
        assertEquals(GameConfig(salvo = true), (decoded.envelope.body as Wire.Config).config)
    }

    @Test
    fun everyNewFieldTravelsThroughTheProtocol() {
        val text = WireCodec.encode(Envelope(3, 1, 0, Wire.Config(everything)))
        val decoded = WireCodec.decode(text) as Decoded.Ok
        assertEquals(everything, (decoded.envelope.body as Wire.Config).config)
    }

    @Test
    fun everyNewFieldRoundTripsThroughTheRoomAndTournamentJsonUnderTheLimit() {
        val text = json.encodeToString(GameConfig.serializer(), everything)
        assertEquals(everything, json.decodeFromString(GameConfig.serializer(), text))
        assertTrue("database.rules.json limita config a 2000 caracteres", text.length < 2000)
    }
}
