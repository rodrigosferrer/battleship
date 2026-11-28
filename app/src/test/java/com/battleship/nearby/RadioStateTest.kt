package com.battleship.nearby

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioStateTest {
    private val allOn = RadioState(bluetoothPresent = true, bluetoothOn = true, wifiPresent = true, wifiOn = true, locationOn = true)

    @Test
    fun everythingOnNeedsNoNotice() {
        for (sdk in listOf(26, 31, 32, 33, 37)) assertEquals(emptyList<Radio>(), allOn.missing(sdk))
    }

    @Test
    fun eachRadioOffIsNamed() {
        assertEquals(listOf(Radio.BLUETOOTH), allOn.copy(bluetoothOn = false).missing(33))
        assertEquals(listOf(Radio.WIFI), allOn.copy(wifiOn = false).missing(33))
        assertEquals(
            listOf(Radio.BLUETOOTH, Radio.WIFI, Radio.LOCATION),
            allOn.copy(bluetoothOn = false, wifiOn = false, locationOn = false).missing(30),
        )
    }

    @Test
    fun systemLocationOnlyMattersUpToAndroid12() {
        val off = allOn.copy(locationOn = false)
        assertEquals(listOf(Radio.LOCATION), off.missing(26))
        assertEquals(listOf(Radio.LOCATION), off.missing(32))
        assertEquals(emptyList<Radio>(), off.missing(33))
        assertEquals(emptyList<Radio>(), off.missing(37))
    }

    @Test
    fun aMissingRadioDoesNotBlock() {
        // Emulador sin Bluetooth: Nearby prueba con lo que haya.
        val emulator = allOn.copy(bluetoothPresent = false, bluetoothOn = false, wifiPresent = false, wifiOn = false)
        assertEquals(emptyList<Radio>(), emulator.missing(26))
    }
}
