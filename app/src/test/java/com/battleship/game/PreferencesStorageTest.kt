package com.battleship.game

import android.content.SharedPreferences
import com.battleship.Language
import com.battleship.PlayerSettings
import com.battleship.Settings
import com.battleship.theme.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Las preferencias que dejó la app anterior se leen igual, y se siguen guardando con los mismos tipos. */
class PreferencesStorageTest {
    private val saved = mutableMapOf<String, Any?>()
    private val commits = mutableListOf<String>()

    private val editor: SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = apply { saved[key] = value }
        override fun putInt(key: String, value: Int) = apply { saved[key] = value }
        override fun remove(key: String) = apply { saved.remove(key) }
        override fun commit(): Boolean = commits.add("commit")
        override fun apply() { commits += "apply" }
        override fun putStringSet(key: String, values: MutableSet<String>?) = error("sin uso")
        override fun putLong(key: String, value: Long) = error("sin uso")
        override fun putFloat(key: String, value: Float) = error("sin uso")
        override fun putBoolean(key: String, value: Boolean) = apply { saved[key] = value }
        override fun clear() = error("sin uso")
    }

    private val prefs: SharedPreferences = object : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = saved
        override fun edit(): SharedPreferences.Editor = editor
        override fun getString(key: String, default: String?) = error("sin uso")
        override fun getStringSet(key: String, default: MutableSet<String>?) = error("sin uso")
        override fun getInt(key: String, default: Int) = error("sin uso")
        override fun getLong(key: String, default: Long) = error("sin uso")
        override fun getFloat(key: String, default: Float) = error("sin uso")
        override fun getBoolean(key: String, default: Boolean) = error("sin uso")
        override fun contains(key: String) = error("sin uso")
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    }

    @Test
    fun theCampaignKeepsItsIntegerProgress() {
        saved["won"] = 3
        val storage = PreferencesStorage(prefs, ints = setOf(CampaignStore.KEY_WON))
        assertEquals(3, CampaignStore(storage).progress.won)
        storage.write(mapOf(CampaignStore.KEY_WON to "4"))
        assertEquals(mapOf<String, Any?>("won" to 4), saved)
    }

    @Test
    fun theSettingsKeepTheirBooleans() {
        saved["theme"] = "paper"
        saved["sound"] = false
        val settings = Settings(PreferencesStorage(prefs, booleans = setOf(Settings.KEY_SOUND, Settings.KEY_VIBRATION)))
        assertEquals(PlayerSettings(ThemeId.Paper, sound = false, vibration = true, playerName = ""), settings.current)
        settings.update(settings.current.copy(sound = true, playerName = "Ana"))
        assertEquals(mapOf<String, Any?>("theme" to "paper", "sound" to true, "vibration" to true, "player_name" to "Ana", "language" to "en"), saved)
    }

    @Test
    fun theLanguageStartsInEnglishAndIsKept() {
        fun open() = Settings(PreferencesStorage(prefs, booleans = setOf(Settings.KEY_SOUND, Settings.KEY_VIBRATION)))
        val settings = open()
        assertEquals(Language.EN, settings.current.language)
        settings.update(settings.current.copy(language = Language.ES))
        assertEquals("es", saved["language"])
        assertEquals(Language.ES, open().current.language)
    }

    @Test
    fun textsAreReplacedRemovedAndWrittenSynchronouslyWhenAsked() {
        saved["match"] = "una partida"
        val storage = PreferencesStorage(prefs)
        assertEquals("una partida", storage.read("match"))
        storage.write(mapOf("match" to null, "alive_at" to "5"), sync = true)
        assertEquals(mapOf<String, Any?>("alive_at" to "5"), saved)
        storage.write(mapOf("alive_at" to "6"))
        assertEquals(listOf("commit", "apply"), commits)
    }
}
