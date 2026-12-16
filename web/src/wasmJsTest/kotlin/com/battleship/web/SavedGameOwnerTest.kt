@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

/** La primera pestaña es un iframe: tiene sus propios candados, y quitarlo equivale a cerrarla. */
class SavedGameOwnerTest {
    @Test
    fun aSecondTabOwnsTheGameOnlyAfterTheFirstTabCloses() = runTest {
        val firstTab = openTab("about:blank").await<JsAny>()
        val first = SavedGameOwner(tabLocks(firstTab))
        val second = SavedGameOwner()

        assertTrue(first.own("close"))
        assertTrue(first.own("close"), "la dueña la puede volver a pedir")
        assertFalse(first.takenByAnotherTab("close"))

        assertTrue(second.takenByAnotherTab("close"))
        assertFalse(second.own("close"))
        assertTrue(second.own("other"), "otra partida sigue libre")

        closeTab(firstTab)
        waitUntilFree(second, "close")
        assertTrue(second.own("close"))
    }

    @Test
    fun reloadingTheFirstTabFreesTheGame() = runTest {
        val firstTab = openTab("about:blank").await<JsAny>()
        assertTrue(SavedGameOwner(tabLocks(firstTab)).own("reload"))
        val second = SavedGameOwner()
        assertFalse(second.own("reload"))

        reloadTab(firstTab).await<JsAny?>()
        waitUntilFree(second, "reload")
        assertTrue(second.own("reload"))
        closeTab(firstTab)
    }

    /** El navegador libera el candado un instante después de cerrar la pestaña. */
    private suspend fun waitUntilFree(owner: SavedGameOwner, game: String) =
        withContext(kotlinx.coroutines.Dispatchers.Default) {
            var tries = 0
            while (owner.takenByAnotherTab(game) && tries++ < 100) delay(20)
        }
}

private fun openTab(url: String): Promise<JsAny> = js(
    """new Promise(function (resolve) {
        var frame = document.createElement("iframe");
        frame.onload = function () { resolve(frame); };
        frame.src = url;
        document.body.appendChild(frame);
    })"""
)

private fun tabLocks(tab: JsAny): JsAny = js("tab.contentWindow.navigator.locks")

private fun closeTab(tab: JsAny): Unit = js("tab.remove()")

private fun reloadTab(tab: JsAny): Promise<JsAny?> = js(
    """new Promise(function (resolve) {
        tab.onload = function () { resolve(null); };
        tab.contentWindow.location.reload();
    })"""
)
