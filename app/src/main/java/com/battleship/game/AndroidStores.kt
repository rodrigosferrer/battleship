package com.battleship.game

import android.content.Context
import android.content.SharedPreferences
import com.battleship.Settings
import com.battleship.online.OnlineMatchStore
import com.battleship.online.TournamentMatchStore

/**
 * [Storage] sobre SharedPreferences. Las claves de [ints] se guardan como enteros, que es como las
 * escribe la app desde antes de compartir este código con la web, y las de [booleans], como booleanos.
 */
class PreferencesStorage(
    private val prefs: SharedPreferences,
    private val ints: Set<String> = emptySet(),
    private val booleans: Set<String> = emptySet(),
) : Storage {
    override fun readAll(): Map<String, String> = prefs.all.mapValues { it.value.toString() }

    override fun write(values: Map<String, String?>, sync: Boolean) {
        val editor = prefs.edit()
        for ((key, value) in values) when {
            value == null -> editor.remove(key)
            key in ints -> editor.putInt(key, value.toInt())
            key in booleans -> editor.putBoolean(key, value.toBoolean())
            else -> editor.putString(key, value)
        }
        if (sync) editor.commit() else editor.apply()
    }
}

private fun storage(context: Context, name: String, ints: Set<String> = emptySet(), booleans: Set<String> = emptySet()): Storage =
    PreferencesStorage(context.getSharedPreferences(name, Context.MODE_PRIVATE), ints, booleans)

/** Un objeto por proceso, creado la primera vez que se pide. */
private class PerProcess<T : Any>(private val create: (Context) -> T) {
    @Volatile private var instance: T? = null

    fun get(context: Context): T = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }
}

private val campaign = PerProcess { CampaignStore(storage(it, "campaign", ints = setOf(CampaignStore.KEY_WON))) }
private val computerStats = PerProcess { ComputerStatsStore(storage(it, "computer_stats")) }
private val localMatch = PerProcess { LocalMatchStore(storage(it, "local_match")) }
private val onlineMatch = PerProcess { OnlineMatchStore(storage(it, "online_match")) }
private val tournamentMatch = PerProcess { TournamentMatchStore(storage(it, "tournament_match")) }

fun CampaignStore.Companion.get(context: Context): CampaignStore = campaign.get(context)
fun ComputerStatsStore.Companion.get(context: Context): ComputerStatsStore = computerStats.get(context)
fun LocalMatchStore.Companion.get(context: Context): LocalMatchStore = localMatch.get(context)
fun OnlineMatchStore.Companion.get(context: Context): OnlineMatchStore = onlineMatch.get(context)
fun TournamentMatchStore.Companion.get(context: Context): TournamentMatchStore = tournamentMatch.get(context)
fun RulesStore.Companion.of(context: Context): RulesStore = RulesStore(storage(context.applicationContext, "remembered_rules"))
fun Settings.Companion.of(context: Context): Settings =
    Settings(storage(context, "player_settings", booleans = setOf(Settings.KEY_SOUND, Settings.KEY_VIBRATION)))
