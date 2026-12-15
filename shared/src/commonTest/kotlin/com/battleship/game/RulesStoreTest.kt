package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.engine.ai.Difficulty
import kotlin.test.Test
import kotlin.test.assertEquals

class RulesStoreTest {
    private val chosen = GameConfig(salvo = true, shipsCanTouch = true)

    @Test
    fun rulesSavedForAModeComeBackAndTheOtherModesKeepTheDefaults() {
        val storage = MemoryStorage()
        RulesStore(storage).save(RulesMode.ONE_DEVICE, chosen)
        val reopened = RulesStore(storage)
        assertEquals(chosen, reopened.load(RulesMode.ONE_DEVICE))
        for (mode in RulesMode.entries - RulesMode.ONE_DEVICE) assertEquals(GameConfig.CLASSIC, reopened.load(mode))
    }

    @Test
    fun anUnreadableStoredValueOpensWithTheDefaults() {
        val storage = MemoryStorage()
        for (garbage in listOf("", "no es json", "{\"salvo\":\"quizás\"}", "[1,2]", "{\"boardSize\":\"ENORME\"}")) {
            storage.values["rules_online"] = garbage
            assertEquals(GameConfig.CLASSIC, RulesStore(storage).load(RulesMode.ONLINE), garbage)
        }
    }

    @Test
    fun theComputerLevelIsRememberedAndFallsBackToNormal() {
        val storage = MemoryStorage()
        assertEquals(Difficulty.NORMAL, RulesStore(storage).loadLevel())
        RulesStore(storage).saveLevel(Difficulty.HARD)
        assertEquals(Difficulty.HARD, RulesStore(storage).loadLevel())
        storage.values["computer_level"] = "LEGENDARIO"
        assertEquals(Difficulty.NORMAL, RulesStore(storage).loadLevel())
    }

    @Test
    fun aRuleWhoseControlIsNotAvailableIsAlwaysAppliedAtItsDefault() {
        val storage = MemoryStorage()
        val everything = chosen.copy(boardSize = BoardSize.LARGE, specialShots = true, turnTimer = TurnTimer.SECONDS_30)
        // Escrito a mano, como si lo hubiera guardado una versión que ya ofrecía los controles.
        storage.values["rules_tournament"] = RulesStore.encode(everything)
        assertEquals(chosen, RulesStore(storage, AvailableRules()).load(RulesMode.TOURNAMENT))
        // Y con los controles disponibles, vuelven tal cual.
        assertEquals(everything, RulesStore(storage, AvailableRules(true, true, true)).load(RulesMode.TOURNAMENT))
        // Guardar tampoco deja pasar lo no disponible.
        RulesStore(storage, AvailableRules()).save(RulesMode.NEARBY, everything)
        assertEquals(chosen, RulesStore(storage, AvailableRules(true, true, true)).load(RulesMode.NEARBY))
    }
}
