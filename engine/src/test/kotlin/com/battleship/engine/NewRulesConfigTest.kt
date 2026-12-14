package com.battleship.engine

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NewRulesConfigTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun aConfigWrittenByVersion2DecodesWithTheNewRulesAtTheirDefaults() {
        val v2 = """{"repeatTurnOnHit":true,"shipsCanTouch":false,"salvo":true,"hideUnfoundShips":true}"""
        val config = json.decodeFromString(GameConfig.serializer(), v2)
        assertEquals(GameConfig(repeatTurnOnHit = true, salvo = true, hideUnfoundShips = true), config)
        assertEquals(BoardSize.CLASSIC, config.boardSize)
        assertFalse(config.specialShots)
        assertEquals(TurnTimer.OFF, config.turnTimer)
    }

    @Test
    fun theDefaultsAreNotWrittenSoOldReadersSeeTheSameJson() {
        assertEquals("{}", json.encodeToString(GameConfig.serializer(), GameConfig.CLASSIC))
    }

    @Test
    fun everyNewFieldRoundTrips() {
        val config = GameConfig(
            repeatTurnOnHit = true, shipsCanTouch = true, salvo = true, hideUnfoundShips = true,
            boardSize = BoardSize.LARGE, specialShots = true, turnTimer = TurnTimer.SECONDS_60,
        )
        val text = json.encodeToString(GameConfig.serializer(), config)
        assertEquals(config, json.decodeFromString(GameConfig.serializer(), text))
    }

    @Test
    fun theSimulationsKeepTheSameEightCombinationsAtDefault() {
        assertEquals(8, GameConfig.ALL.size)
        assertEquals(8, GameConfig.ALL.map { it.copy() }.toSet().size)
        assertEquals(true, GameConfig.ALL.all { it.boardSize == BoardSize.CLASSIC && !it.specialShots && it.turnTimer == TurnTimer.OFF })
    }
}
