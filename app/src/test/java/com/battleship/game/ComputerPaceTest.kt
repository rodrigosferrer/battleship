package com.battleship.game

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComputerPaceTest {
    private class Run(scope: TestScope, val watching: MutableStateFlow<Boolean>, pause: Long = 1000) {
        var thinks = 0
        val shots = mutableListOf<Long>()
        val job = scope.launch {
            playWhenWatched(watching, { pause }, { thinks++ }) { shots += scope.currentTime }
        }
    }

    @Test
    fun `mirando, piensa la pausa entera y dispara una sola vez`() = runTest {
        val run = Run(this, MutableStateFlow(true))
        advanceTimeBy(999)
        assertEquals(1, run.thinks)
        assertEquals(emptyList<Long>(), run.shots)
        advanceUntilIdle()
        assertEquals(listOf(1000L), run.shots)
        assertEquals(true, run.job.isCompleted)
    }

    @Test
    fun `si no esta mirando no piensa ni dispara hasta que vuelve`() = runTest {
        val run = Run(this, MutableStateFlow(false))
        advanceTimeBy(8000)
        runCurrent()
        assertEquals(0, run.thinks)
        assertEquals(emptyList<Long>(), run.shots)
        run.watching.value = true
        advanceUntilIdle()
        assertEquals(1, run.thinks)
        assertEquals(listOf(9000L), run.shots)
    }

    @Test
    fun `si abre Recientes durante la pausa, al volver piensa otra pausa entera y dispara una vez`() = runTest {
        val run = Run(this, MutableStateFlow(true))
        advanceTimeBy(600)
        run.watching.value = false // Recientes a mitad de la pausa
        advanceTimeBy(8000)
        runCurrent()
        assertEquals("en Recientes no dispara", emptyList<Long>(), run.shots)
        run.watching.value = true // vuelve a los 8,6 s
        advanceTimeBy(999)
        runCurrent()
        assertEquals("al volver muestra que piensa y todavía no disparó", 2, run.thinks)
        assertEquals(emptyList<Long>(), run.shots)
        advanceUntilIdle()
        assertEquals(listOf(9600L), run.shots)
    }

    @Test
    fun `entrar y salir varias veces nunca dispara mas de una vez`() = runTest {
        val run = Run(this, MutableStateFlow(true))
        repeat(5) {
            advanceTimeBy(300)
            run.watching.value = false
            advanceTimeBy(300)
            run.watching.value = true
        }
        advanceUntilIdle()
        assertEquals(6, run.thinks)
        assertEquals(1, run.shots.size)
    }
}
