package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.battleship.LocalFeedback
import com.battleship.res.*
import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.SalvoReport
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement
import com.battleship.theme.SpecialKind
import com.battleship.ui.BattleBoard
import com.battleship.ui.BoardOverlayScope
import com.battleship.ui.NameText
import com.battleship.ui.SoundButton
import com.battleship.ui.isLandscape
import com.battleship.ui.usableInPause
import kotlinx.coroutines.delay

private const val RESULT_DELAY_MS = 280L

/**
 * Batalla vista por un jugador: el tablero rival (solo lo descubierto) como objetivo y la flota
 * propia en chico. No sabe si el rival está en el mismo dispositivo: lo reutiliza el modo dos
 * dispositivos.
 *
 * @param reportKey identifica a [lastReport] (por ejemplo, el largo del historial) para mostrar
 *   su efecto y sonido una sola vez.
 * @param onPass si no es null, los resultados ya se mostraron y el turno pasa al rival.
 * @param title reemplaza el «Turno de…» del encabezado.
 * @param incoming tiros recibidos del rival (modo dos dispositivos): su efecto se muestra sobre la
 *   flota propia una vez por cada [incomingKey].
 * @param status texto en lugar del botón de disparo cuando no se puede disparar.
 * @param selectionKey las celdas elegidas se borran cuando cambia. Por defecto [reportKey]: con
 *   cada jugada, para que en un solo dispositivo el otro jugador no vea la selección.
 * @param canQueue si se pueden marcar los próximos disparos aunque no se pueda disparar (partida
 *   remota, durante el turno del rival). Las marcas se ven «en espera» hasta que se pueda disparar.
 * @param myShots tiros que le tocarían a este jugador en su turno: es el tope de las marcas. Si
 *   baja de las marcas hechas, valen las primeras y se avisa cuáles se descartaron.
 * @param secondsLeft segundos que le quedan al turno en curso (tiempo por turno); null: sin reloj.
 *   Se ve grande si [ownClock] (el turno es de este jugador) y discreto si no.
 * @param notice aviso que se agrega a los mensajes (por ejemplo, que el tiro salió por tiempo).
 * @param onSelection recibe las celdas elegidas o marcadas cada vez que cambian.
 * @param specials los tiros especiales que le quedan a este jugador; null si la regla está
 *   apagada. Con la regla se ve el kit, y en el turno propio se elige uno y su centro.
 * @param onSpecial usa el tiro especial elegido.
 */
@Composable
fun BattleScreen(
    playerName: String,
    opponentName: String,
    target: BoardView,
    own: BoardView,
    ownFleet: Fleet,
    canFire: Boolean,
    salvo: Boolean,
    shotsAllowed: Int,
    rivalAfloat: Int,
    lastReport: SalvoReport?,
    reportKey: Int,
    keepsTurn: Boolean,
    onFire: (List<Coordinate>) -> Unit,
    onPass: (() -> Unit)?,
    onAbandon: () -> Unit,
    title: String? = null,
    incoming: SalvoReport? = null,
    incomingKey: Int = -1,
    status: String? = null,
    selectionKey: Int = reportKey,
    canQueue: Boolean = false,
    myShots: Int = shotsAllowed,
    secondsLeft: Int? = null,
    ownClock: Boolean = false,
    notice: String? = null,
    onSelection: ((List<Coordinate>) -> Unit)? = null,
    specials: List<Special>? = null,
    onSpecial: (SpecialShot) -> Unit = {},
) {
    val feedback = LocalFeedback.current
    val landscape = isLandscape()
    val currentLandscape by rememberUpdatedState(landscape)
    var selection by remember(selectionKey) { mutableStateOf(listOf<Coordinate>()) }
    // Marcas descartadas porque al jugador le quedaron menos tiros, y cuántos le quedan.
    var dropped by remember(selectionKey) { mutableStateOf<Pair<List<Coordinate>, Int>?>(null) }
    // Si el tope baja (el rival me hundió barcos, también con la salva que me pasa el turno), valen
    // las primeras marcas y se avisa cuáles se descartaron. En un solo dispositivo nunca pasa: la
    // selección se borra con cada jugada.
    val canMark = canQueue || canFire
    val cap = if (canFire) shotsAllowed else myShots
    LaunchedEffect(cap, canMark, selectionKey) {
        if (!canMark || cap <= 0 || selection.size <= cap) return@LaunchedEffect
        val trimmed = trimMarks(selection, cap)
        selection = trimmed.kept
        dropped = trimmed.dropped to cap
    }
    val queued = canQueue && !canFire
    // Tiro especial elegido en el kit y su centro; las celdas que alcanzaría se ven seleccionadas.
    var special by remember(selectionKey) { mutableStateOf<Special?>(null) }
    var centre by remember(selectionKey) { mutableStateOf<Coordinate?>(null) }
    fun reach(kind: Special, c: Coordinate) = SpecialShot(kind, c).cells(target.size).filter { target[it].unshot }
    val specialCells = special?.let { kind -> centre?.let { reach(kind, it) } }.orEmpty()
    val selectionSink by rememberUpdatedState(onSelection)
    LaunchedEffect(selection) { selectionSink?.invoke(selection) }
    // Cada efecto recuerda en qué distribución empezó: al girar se corta en lugar de repetirse,
    // porque los tableros de la otra distribución son otros y lo arrancarían de cero.
    var effect by remember { mutableStateOf<EffectRun?>(null) }
    var incomingEffect by remember { mutableStateOf<EffectRun?>(null) }

    LaunchedEffect(reportKey) {
        val report = lastReport ?: return@LaunchedEffect
        delay(RESULT_DELAY_MS)
        feedback.play(report.outcome.event)
        effect = EffectRun(reportKey, currentLandscape)
    }

    LaunchedEffect(incomingKey) {
        val report = incoming ?: return@LaunchedEffect
        delay(RESULT_DELAY_MS)
        feedback.play(report.outcome.event)
        incomingEffect = EffectRun(incomingKey, currentLandscape)
    }

    val header: @Composable (titleLines: Int) -> Unit = { titleLines ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                NameText(
                    title ?: stringResource(Res.string.turn_of, playerName),
                    if (title == null) playerName else opponentName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = titleLines,
                    modifier = Modifier.semantics { heading() },
                )
                NameText(
                    stringResource(Res.string.rival_afloat, opponentName, rivalAfloat),
                    opponentName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                )
            }
            if (secondsLeft != null) TurnClockText(secondsLeft, ownClock)
        }
    }
    val abandon: @Composable () -> Unit = {
        TextButton(onClick = onAbandon, modifier = Modifier.usableInPause()) { Text(stringResource(Res.string.abandon)) }
    }
    val rivalTitle: @Composable (maxLines: Int, onLines: (Int) -> Unit) -> Unit = { maxLines, onLines ->
        NameText(
            stringResource(Res.string.rival_waters, opponentName),
            opponentName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = maxLines,
            onLines = onLines,
        )
    }
    val rivalBoard: @Composable (Modifier) -> Unit = { modifier ->
        BattleBoard(
            target.size,
            cellAt = { position ->
                val c = position.coordinate
                val placement = when {
                    special != null -> if (c in specialCells) Placement.Selected else Placement.Normal
                    c !in selection -> Placement.Normal
                    queued -> Placement.Queued
                    else -> Placement.Selected
                }
                target.cellAt(position, null, placement)
            },
            modifier = modifier,
            onCellClick = { position ->
                val c = position.coordinate
                val kind = special
                if (kind != null) {
                    if (!canFire || reach(kind, c).isEmpty()) return@BattleBoard
                    centre = c
                    feedback.play(FeedbackEvent.Button)
                    return@BattleBoard
                }
                if (!canMark || !target[c].unshot) return@BattleBoard
                selection = toggleMark(selection, c, salvo, cap) ?: return@BattleBoard
                dropped = null
                feedback.play(FeedbackEvent.Button)
            },
            overlay = {
                val shown = effect
                if (shown != null && shown.key == reportKey && shown.landscape == landscape && lastReport != null) {
                    ShotEffects(lastReport, shown.key) { effect = null }
                }
            },
        )
    }
    val ownBoard: @Composable (Modifier) -> Unit = { modifier ->
        BattleBoard(
            own.size,
            cellAt = { own.cellAt(it, ownFleet) },
            modifier = modifier,
            overlay = {
                val shown = incomingEffect
                if (shown != null && shown.key == incomingKey && shown.landscape == landscape && incoming != null) {
                    ShotEffects(incoming, shown.key) { incomingEffect = null }
                }
            },
        )
    }
    val messages: @Composable (Modifier) -> Unit = { modifier ->
        val scroll = rememberScrollState()
        Column(
            modifier.scrollFade(scroll)
                .verticalScroll(scroll)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            if (incoming != null) {
                Text(compactLines(incomingLines(incoming)), style = MaterialTheme.typography.bodyMedium)
            }
            if (notice != null) {
                Text(notice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            dropped?.let { (cells, left) ->
                Text(droppedText(cells, left), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (queued) {
                Text(queuedText(salvo, selection, myShots), style = MaterialTheme.typography.bodyMedium)
            }
            if (lastReport != null) {
                Text(compactLines(reportLines(lastReport)), style = MaterialTheme.typography.bodyMedium)
                if (keepsTurn) {
                    Text(
                        stringResource(Res.string.keep_firing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
    val action: @Composable () -> Unit = {
        when {
            onPass != null -> Button(
                onClick = onPass,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(Res.string.pass_phone)) }
            canFire && special != null -> {
                val kind = special!!
                val at = centre
                val label = when {
                    at == null && kind == Special.SONAR -> stringResource(Res.string.pick_sonar)
                    at == null -> stringResource(Res.string.pick_bomb)
                    kind == Special.SONAR -> stringResource(Res.string.fire_sonar, at.label)
                    else -> stringResource(Res.string.fire_bomb, at.label)
                }
                Button(
                    onClick = {
                        feedback.play(FeedbackEvent.Shot)
                        onSpecial(SpecialShot(kind, at ?: return@Button))
                    },
                    enabled = specialCells.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(label, maxLines = 2) }
            }
            canFire -> {
                val ready = selection.size in 1..shotsAllowed
                val label = when {
                    salvo && selection.isEmpty() -> pluralStringResource(Res.plurals.pick_targets, shotsAllowed, shotsAllowed)
                    salvo -> stringResource(Res.string.fire_salvo, selection.size, shotsAllowed)
                    selection.isEmpty() -> stringResource(Res.string.pick_target)
                    else -> stringResource(Res.string.fire_at, selection.first().label)
                }
                Button(
                    onClick = {
                        feedback.play(FeedbackEvent.Shot)
                        onFire(selection)
                    },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(label, maxLines = 2) }
            }
            status != null -> Text(
                status,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.heightIn(min = 52.dp),
            )
        }
    }

    // El kit: cuántos quedan de cada uno; en el turno propio, tocar uno lo elige o lo suelta.
    val kit: @Composable () -> Unit = {
        if (specials != null && onPass == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Special.entries.forEach { kind ->
                    val left = specials.count { it == kind }
                    FilterChip(
                        selected = special == kind,
                        onClick = {
                            special = if (special == kind) null else kind
                            centre = null
                            feedback.play(FeedbackEvent.Button)
                        },
                        enabled = canFire && left > 0,
                        label = {
                            Text(stringResource(if (kind == Special.SONAR) Res.string.special_sonar else Res.string.special_bomb, left))
                        },
                    )
                }
            }
        }
    }
    val kitAndAction: @Composable () -> Unit = {
        kit()
        action()
    }

    if (landscape) {
        LandscapeBattle(header, abandon, rivalTitle, rivalBoard, ownBoard, messages, kitAndAction)
        return
    }

    Column(
        Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // El botón de sonido va debajo de «Abandonar»: al lado, a 360 dp de ancho, cortaría el título.
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                header(1)
                rivalTitle(1) {}
            }
            Column(horizontalAlignment = Alignment.End) {
                abandon()
                SoundButton()
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // En salvas, el alto que le sobra al tablero cuadrado por encima del ancho pasa a los
            // mensajes (hasta BOTTOM_EXTRA_MAX). Nunca se le quita alto al tablero y depende solo
            // de la pantalla y del modo, así que no cambia de un turno a otro. Con un tiro por
            // turno los mensajes son cortos y la pantalla queda como siempre.
            val spare = maxHeight - BOTTOM_ROW - PORTRAIT_GAP - maxWidth
            val extra = if (salvo) spare.coerceIn(0.dp, BOTTOM_EXTRA_MAX) else 0.dp
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PORTRAIT_GAP)) {
                rivalBoard(Modifier.weight(1f).fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().height(BOTTOM_ROW + extra),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.align(if (extra > 0.dp) Alignment.Bottom else Alignment.Top), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(Res.string.your_fleet), style = MaterialTheme.typography.labelMedium)
                        ownBoard(Modifier.size(136.dp))
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                    ) {
                        messages(Modifier.weight(1f, fill = false))
                        kitAndAction()
                    }
                }
            }
        }
    }
}

/**
 * Un texto que, si no entra en [maxLines], se achica en lugar de cortarse. Ocupa el alto que tendría
 * sin achicarse, así el tablero no cambia de tamaño de un turno a otro. Si no entra ni en el tamaño
 * mínimo (un nombre muy largo), no se achica y termina en puntos suspensivos.
 */
@Composable
internal fun FitText(
    text: String,
    style: TextStyle,
    maxLines: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    onLines: (Int) -> Unit = {},
) {
    var lines by remember { mutableStateOf(1) }
    val fullHeight = rememberTextMeasurer().measure(List(lines) { "A" }.joinToString("\n"), style).size.height
    Text(
        text,
        // En proporción a la letra: con la fuente agrandada, Android 14 agranda más las letras chicas
        // y un interlineado en sp haría más alto el renglón achicado.
        style = style.copy(lineHeight = (style.lineHeight.value / style.fontSize.value).em),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = FitSize(style.fontSize),
        onTextLayout = {
            lines = it.lineCount
            onLines(lines)
        },
        modifier = modifier.heightIn(min = with(LocalDensity.current) { fullHeight.toDp() }),
    )
}

/** El tamaño más grande, desde [full] hasta [MIN_FIT_SP], con el que el texto entra. */
private data class FitSize(val full: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit =
        generateSequence(full) { (it.value - .5f).sp }.takeWhile { it.value >= MIN_FIT_SP }.firstOrNull { size ->
            val layout = performLayout(constraints, text, size)
            !layout.hasVisualOverflow && !layout.isLineEllipsized(layout.lineCount - 1)
        } ?: full
}

/** [this] en el tamaño más chico al que [FitText] lo achica. */
internal fun TextStyle.smallestFit(): TextStyle =
    copy(fontSize = minOf(fontSize.value, MIN_FIT_SP).sp, lineHeight = (lineHeight.value / fontSize.value).em)

private const val MIN_FIT_SP = 11f

/** Segundos que quedan del turno; en los últimos 10, en el color de alerta del tema y en negrita. */
@Composable
private fun TurnClockText(seconds: Int, prominent: Boolean) {
    val urgent = seconds <= URGENT_SECONDS
    val description = stringResource(Res.string.turn_clock_description, seconds)
    Text(
        stringResource(Res.string.turn_clock, seconds),
        style = if (prominent) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleSmall,
        fontWeight = if (urgent) FontWeight.Bold else null,
        color = when {
            urgent -> MaterialTheme.colorScheme.error
            prominent -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = description },
    )
}

private const val URGENT_SECONDS = 10

/** «Marcaste 2 de 3 · se disparan en tu turno», o su equivalente sin salvas. */
@Composable
private fun queuedText(salvo: Boolean, marks: List<Coordinate>, cap: Int): String = when {
    !salvo && marks.isEmpty() -> stringResource(Res.string.queue_pick_one)
    !salvo -> stringResource(Res.string.queue_one, marks.first().label)
    marks.isEmpty() -> pluralStringResource(Res.plurals.queue_pick_many, cap, cap)
    else -> stringResource(Res.string.queue_many, marks.size, cap)
}

/** «Se descartó C7: te quedan 2 tiros». */
@Composable
private fun droppedText(cells: List<Coordinate>, left: Int): String {
    val names = cells.joinToString(", ") { it.label }
    val shots = if (left == 1) stringResource(Res.string.queue_left_one) else stringResource(Res.string.queue_left_many, left)
    return if (cells.size == 1) stringResource(Res.string.queue_dropped_one, names, shots)
    else stringResource(Res.string.queue_dropped_many, names, shots)
}

/** Vertical: la fila de la flota propia, los mensajes y el botón, debajo del tablero rival. */
private val BOTTOM_ROW = 156.dp
/** Lo más que crece esa fila con el alto que el tablero no usa: unas dos líneas de mensajes. */
private val BOTTOM_EXTRA_MAX = 44.dp
private val PORTRAIT_GAP = 4.dp

/** Un efecto en curso: el reporte que muestra y la distribución en la que empezó. */
private data class EffectRun(val key: Int, val landscape: Boolean)

/** Ancho mínimo de la columna con el encabezado, los mensajes y el botón. */
private val SIDE_PANEL_MIN = 200.dp
private val LANDSCAPE_GAP = 12.dp
/** Reserva para el título de cada tablero; la altura real la iguala la columna. */
private val BOARD_TITLE = 24.dp

/**
 * Horizontal: el tablero rival y la flota propia lado a lado, del mismo tamaño (el lado más grande
 * que dejan el alto y el ancho), y a la derecha encabezado, mensajes y botón.
 */
@Composable
private fun LandscapeBattle(
    header: @Composable (Int) -> Unit,
    abandon: @Composable () -> Unit,
    rivalTitle: @Composable (maxLines: Int, onLines: (Int) -> Unit) -> Unit,
    rivalBoard: @Composable (Modifier) -> Unit,
    ownBoard: @Composable (Modifier) -> Unit,
    messages: @Composable (Modifier) -> Unit,
    action: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        val byWidth = (maxWidth - SIDE_PANEL_MIN - LANDSCAPE_GAP * 2) / 2
        val side = minOf(byWidth, maxHeight - BOARD_TITLE).coerceAtLeast(0.dp)
        var titleLines by remember { mutableStateOf(1) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(LANDSCAPE_GAP)) {
            // Los dos títulos tienen el mismo estilo y la misma cantidad de renglones (dos si el del
            // rival no entra en uno): los tableros quedan iguales.
            val boardColumn = Modifier.width(side).fillMaxHeight()
            val titleAndBoard = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
            Column(boardColumn, verticalArrangement = titleAndBoard) {
                rivalTitle(2) { titleLines = it }
                rivalBoard(Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(1f))
            }
            Column(boardColumn, verticalArrangement = titleAndBoard) {
                Text(
                    stringResource(Res.string.your_fleet),
                    style = MaterialTheme.typography.labelLarge,
                    minLines = titleLines,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                ownBoard(Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(1f))
            }
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SoundButton()
                    abandon()
                }
                header(2)
                messages(Modifier.weight(1f).fillMaxWidth())
                action()
            }
        }
    }
}

/**
 * Los resultados de una salva en un solo texto que se ajusta al ancho
 * («E4: ¡hundiste el Destructor! · Impacto: B7 · Agua: A1, H9»). El rótulo nunca queda separado de
 * su primera celda. Si igual no entra, la zona de mensajes se desplaza con un degradado en el borde.
 */
private fun compactLines(lines: List<String>): String =
    lines.joinToString("\u00A0· ") { line ->
        val label = line.indexOf(": ").takeIf { it >= 0 }?.plus(2) ?: return@joinToString line
        line.substring(0, label).replace(' ', '\u00A0') + line.substring(label)
    }

private val SCROLL_FADE = 20.dp

/**
 * Desvanece el borde por el que queda texto fuera de la vista, para que se note que la zona se
 * desplaza. Solo dibuja: no cambia el contenido que lee el lector de pantalla.
 */
private fun Modifier.scrollFade(scroll: ScrollState): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = SCROLL_FADE.toPx().coerceAtMost(size.height / 2)
        if (scroll.canScrollBackward) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstOut,
            )
        }
        if (scroll.canScrollForward) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - fade, endY = size.height),
                topLeft = Offset(0f, size.height - fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstOut,
            )
        }
    }

/**
 * Un efecto por tiro de [report], todos a la vez, cada uno anclado a su celda y con su propio
 * resultado. [onFinished] se llama cuando terminaron todos.
 */
@Composable
private fun BoardOverlayScope.ShotEffects(report: SalvoReport, runKey: Int, onFinished: () -> Unit) {
    val theme = LocalBattleshipTheme.current
    val finish by rememberUpdatedState(onFinished)
    // Cada efecto en curso; el del tiro especial, con la clave null.
    val pending = remember(runKey) {
        mutableSetOf<Coordinate?>().apply {
            report.shots.mapTo(this) { it.target }
            if (report.special != null) add(null)
        }
    }
    report.special?.let { special ->
        key(runKey, special) {
            val kind = if (special.kind == Special.SONAR) SpecialKind.Sonar else SpecialKind.Bomb
            theme.SpecialEffect(kind, Modifier.shotEffectArea(special.centre.position)) {
                pending -= null
                if (pending.isEmpty()) finish()
            }
        }
    }
    report.shots.forEach { shot ->
        key(runKey, shot.target) {
            theme.ShotEffect(shot.result.outcome, Modifier.shotEffectArea(shot.target.position)) {
                pending -= shot.target
                if (pending.isEmpty()) finish()
            }
        }
    }
}

/** Celda todavía sin disparar: agua sin tocar o barrida por el sonar. */
private val CellState.unshot: Boolean get() = this == CellState.Water || this is CellState.Scanned
