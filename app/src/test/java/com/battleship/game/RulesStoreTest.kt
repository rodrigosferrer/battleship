package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.engine.ai.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Test

class RulesStoreTest {
    private class Memory : RulesStore.Storage {
        val values = mutableMapOf<String, String>()
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    private val chosen = GameConfig(salvo = true, shipsCanTouch = true)

    @Test
    fun rulesSavedForAModeComeBackAndTheOtherModesKeepTheDefaults() {
        val storage = Memory()
        RulesStore(storage).save(RulesMode.ONE_DEVICE, chosen)
        val reopened = RulesStore(storage)
        assertEquals(chosen, reopened.load(RulesMode.ONE_DEVICE))
        for (mode in RulesMode.entries - RulesMode.ONE_DEVICE) assertEquals(GameConfig.CLASSIC, reopened.load(mode))
    }

    @Test
    fun anUnreadableStoredValueOpensWithTheDefaults() {
        val storage = Memory()
        for (garbage in listOf("", "no es json", "{\"salvo\":\"quizás\"}", "[1,2]", "{\"boardSize\":\"ENORME\"}")) {
            storage.values["rules_online"] = garbage
            assertEquals(garbage, GameConfig.CLASSIC, RulesStore(storage).load(RulesMode.ONLINE))
        }
    }

    @Test
    fun theComputerLevelIsRememberedAndFallsBackToNormal() {
        val storage = Memory()
        assertEquals(Difficulty.NORMAL, RulesStore(storage).loadLevel())
        RulesStore(storage).saveLevel(Difficulty.HARD)
        assertEquals(Difficulty.HARD, RulesStore(storage).loadLevel())
        storage.values["computer_level"] = "LEGENDARIO"
        assertEquals(Difficulty.NORMAL, RulesStore(storage).loadLevel())
    }

    @Test
    fun aRuleWhoseControlIsNotAvailableIsAlwaysAppliedAtItsDefault() {
        val storage = Memory()
        val everything = chosen.copy(boardSize = BoardSize.LARGE, specialShots = true, turnTimer = TurnTimer.SECONDS_30)
        // Escrito a mano, como si lo hubiera guardado una versión que ya ofrecía los controles.
        storage.values["rules_tournament"] = RulesStore.encode(everything)
        // El tiempo por turno ya está disponible; el tamaño y los tiros especiales todavía no.
        val offered = chosen.copy(turnTimer = TurnTimer.SECONDS_30)
        assertEquals(offered, RulesStore(storage).load(RulesMode.TOURNAMENT))
        // Y con los controles disponibles, vuelven tal cual.
        assertEquals(everything, RulesStore(storage, AvailableRules(true, true, true)).load(RulesMode.TOURNAMENT))
        // Guardar tampoco deja pasar lo no disponible.
        RulesStore(storage).save(RulesMode.NEARBY, everything)
        assertEquals(offered, RulesStore(storage, AvailableRules(true, true, true)).load(RulesMode.NEARBY))
    }
}
