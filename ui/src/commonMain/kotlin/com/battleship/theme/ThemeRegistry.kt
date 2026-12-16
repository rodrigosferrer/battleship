package com.battleship.theme

import com.battleship.theme.minimal.MinimalTheme
import com.battleship.theme.naval.NavalTheme
import com.battleship.theme.paper.PaperTheme

enum class ThemeId(val storageKey: String, val theme: BattleshipTheme) {
    Naval("naval", NavalTheme),
    Minimal("minimal", MinimalTheme),
    Paper("paper", PaperTheme);

    companion object {
        fun restore(key: String?): ThemeId = entries.firstOrNull { it.storageKey == key } ?: Naval
    }
}
