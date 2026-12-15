package com.battleship.online

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomCodeTest {
    @Test
    fun codesHaveSixDictableLetters() {
        val random = Random(1)
        repeat(2_000) {
            val code = RoomCode.random(random)
            assertEquals(6, code.length)
            assertTrue(code.all { it in 'A'..'Z' }, code)
            assertFalse(code.any { it in "IOL" }, code)
        }
    }

    @Test
    fun alphabetLeavesOutConfusableCharacters() {
        assertEquals(23, RoomCode.ALPHABET.length)
        assertEquals(RoomCode.ALPHABET.length, RoomCode.ALPHABET.toSet().size)
        for (c in "IOL0123456789") assertFalse(c in RoomCode.ALPHABET, c.toString())
    }

    @Test
    fun everyLetterShowsUp() {
        val random = Random(2)
        val seen = (1..2_000).flatMap { RoomCode.random(random).toList() }.toSet()
        assertEquals(RoomCode.ALPHABET.toSet(), seen)
    }

    @Test
    fun normalizeAcceptsWhatPeopleType() {
        assertEquals("ABCDEF", RoomCode.normalize("abcdef"))
        assertEquals("ABCDEF", RoomCode.normalize(" abc-def "))
        assertEquals("XYZXYZ", RoomCode.normalize("xyz xyz"))
    }

    @Test
    fun normalizeRejectsImpossibleCodes() {
        assertNull(RoomCode.normalize("ABCDE"))
        assertNull(RoomCode.normalize("ABCDEFG"))
        assertNull(RoomCode.normalize("ABCDE0"))
        assertNull(RoomCode.normalize("ABCDEO"))
        assertNull(RoomCode.normalize("ABCDEI"))
        assertNull(RoomCode.normalize(""))
    }
}
