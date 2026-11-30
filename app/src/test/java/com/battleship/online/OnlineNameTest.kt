package com.battleship.online

import org.junit.Assert.assertEquals
import org.junit.Test

class OnlineNameTest {
    @Test
    fun settingsNameWins() = assertEquals("Capitana", onlineName("Capitana", "Ana Pérez", "Jugador"))

    @Test
    fun emptySettingsNameUsesGoogleName() = assertEquals("Ana Pérez", onlineName("  ", "Ana Pérez", "Jugador"))

    @Test
    fun noNameAnywhereUsesFallback() {
        assertEquals("Jugador", onlineName("", null, "Jugador"))
        assertEquals("Jugador", onlineName("", " ", "Jugador"))
    }

    @Test
    fun namesAreTrimmed() = assertEquals("Beto", onlineName(" Beto ", "Ana", "Jugador"))
}
