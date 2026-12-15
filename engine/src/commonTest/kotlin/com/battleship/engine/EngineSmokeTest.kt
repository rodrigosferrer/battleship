package com.battleship.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineSmokeTest {
    @Test
    fun kotlinRunsOnEveryTarget() {
        assertEquals(100, (1..10).flatMap { row -> (1..10).map { row to it } }.size)
    }
}
