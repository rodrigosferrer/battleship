package com.battleship

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.LifecycleOwner
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatchStore
import com.battleship.game.RulesStore
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import com.battleship.online.TournamentMatchStore
import com.battleship.theme.BattleshipTheme

/** Los modos de juego del menú. */
enum class GameMode { Local, Computer, Campaign, Nearby, Online, Tournaments }

/** Lo que la web ofrece sobre la app de Android: bajarla o, en un iPhone o iPad, el aviso de que se juega en el navegador. */
enum class AndroidApp { Download, UseBrowser }

/**
 * Lo que la app de Android o la web le da a las pantallas compartidas. Las pantallas lo leen de
 * [LocalHost] y no preguntan en cuál de las dos están.
 */
class Host(
    val settings: Settings,
    val matches: LocalMatchStore,
    val stats: ComputerStatsStore,
    val campaign: CampaignStore,
    val online: OnlineMatchStore,
    val tournament: TournamentMatchStore,
    val rules: RulesStore,
    /** Los modos que muestra el menú. En false, el modo se ve pero avisa que todavía no está disponible. */
    val modes: Map<GameMode, Boolean>,
    /** La opción del menú para bajar la app de Android. Null en esa app, que no la muestra. */
    val androidApp: AndroidApp? = null,
    val onlineSetup: () -> OnlineSetup,
    /**
     * En la web, lo que hace falta antes de leer la partida en línea guardada o la del torneo: recuperar la
     * sesión y ser la pestaña dueña. Da false si la tiene otra pestaña. Null en Android, donde no hace falta nada.
     */
    val openOnline: (suspend () -> Boolean)? = null,
    /** Primer y segundo plano de la app entera: la actividad en Android, la pestaña en la web. */
    val lifecycle: LifecycleOwner,
    /** Android está recreando la actividad (por ejemplo, al girar): la app no se fue a segundo plano. */
    val recreating: () -> Boolean = { false },
    /** El sistema está cerrando la app o recreándola: la partida queda guardada para volver. */
    val closing: () -> Boolean = { false },
    /**
     * Pide la partida guardada con ese nombre antes de leerla o escribirla. En la web da false si
     * otra pestaña la tiene abierta; en Android no hay otra y siempre da true.
     */
    val ownSavedGame: suspend (game: String) -> Boolean = { true },
    /**
     * En la web, baja las letras, las imágenes y los sonidos de un tema antes de usarlo, y falla si alguno
     * no llega. Null en Android, donde vienen con la app.
     */
    val loadTheme: (suspend (BattleshipTheme) -> Unit)? = null,
    /** La pantalla del modo de dos dispositivos cercanos, donde exista. */
    val nearby: @Composable (playerName: String, onExit: () -> Unit) -> Unit = { _, _ -> },
)

val LocalHost = staticCompositionLocalOf<Host> { error("Host is missing") }

/**
 * Si la actividad es la que está al frente (Android 10+). Con navegación por gestos, al abrir
 * Recientes la app sigue RESUMED y conserva el foco hasta soltar el dedo, pero esto pasa a false
 * apenas empieza el gesto. En Android 9 o anterior queda siempre en true: ahí Recientes pausa la
 * actividad. En la web también queda en true.
 */
val LocalTopResumed = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }
