package com.battleship.theme

import com.battleship.theme.realistic.RealisticTheme
import com.battleship.theme.realistic.Mark
import com.battleship.theme.realistic.SPECIAL_MS
import com.battleship.theme.realistic.ShipImage
import com.battleship.theme.realistic.effectImages
import com.battleship.theme.realistic.markImages
import com.battleship.theme.realistic.shipImages
import com.battleship.theme.realistic.shotDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RealisticThemeTest {
    @Test
    fun theSavedChoiceComesBack() {
        assertEquals(ThemeId.Realistic, ThemeId.restore(ThemeId.Realistic.storageKey))
    }

    @Test
    fun everyShipHasItsOwnImageAfloatAndSunkInBothOrientations() {
        val expected = ShipKind.entries.flatMap { kind ->
            ShipOrientation.entries.flatMap { listOf(ShipImage(kind, it, sunk = false), ShipImage(kind, it, sunk = true)) }
        }
        assertEquals(expected.toSet(), shipImages.keys)
        assertEquals(expected.size, shipImages.values.toSet().size)
    }

    @Test
    fun everyMarkHasItsOwnImage() {
        assertEquals(Mark.entries.toSet(), markImages.keys)
        assertEquals(Mark.entries.size, markImages.values.toSet().size)
    }

    @Test
    fun theAppWaitsForEveryImageBeforeShowingTheTheme() {
        assertTrue(RealisticTheme.images.containsAll(shipImages.values))
        assertTrue(RealisticTheme.images.containsAll(markImages.values))
        assertTrue(RealisticTheme.images.containsAll(effectImages.values))
    }

    @Test
    fun everyEventHasItsOwnRecordedSound() {
        val sounds = FeedbackEvent.entries.map { RealisticTheme.sound(it) }
        assertEquals(FeedbackEvent.entries.size, sounds.toSet().size)
        assertTrue(sounds.all { it.startsWith("files/realistic_") && it.endsWith(".mp3") })
    }

    @Test
    fun theWinningShotEffectEndsBeforeTheFinalScreen() {
        // El efecto empieza 280 ms después del tiro y la pantalla final llega a los 2600 ms.
        val longest = ShotOutcome.entries.maxOf { shotDuration(it) }
        assertTrue(longest <= 2_300)
        assertTrue(SPECIAL_MS <= longest)
    }

    @Test
    fun theOtherThemesDoNotLoadItsImages() {
        (ThemeId.entries - ThemeId.Realistic).forEach { assertEquals(emptyList(), it.theme.images) }
    }
}
