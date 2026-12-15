package com.battleship.engine.ai

import com.battleship.engine.GameConfig
import kotlin.test.Test
import kotlin.test.assertTrue

class SimulatorTest {
    @Test
    fun `en reglas clásicas los tiros promedio bajan de nivel en nivel`() {
        val config = GameConfig.CLASSIC
        val fleets = (0 until 200).map { Simulator.fleet(config, 42, it) }
        val means = Difficulty.entries.map { Simulator.solo(it.strategy(config), config, 200, 42, fleets).shots.mean }
        for ((easier, harder) in means.zipWithNext()) assertTrue(harder < easier, "medias por nivel: $means")
    }
}
