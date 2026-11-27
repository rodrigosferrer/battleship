package com.battleship.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineSmokeTest {
    @Test
    fun kotlinRunsOnJvm() {
        assertEquals(100, (1..10).flatMap { row -> (1..10).map { row to it } }.size)
    }
}
