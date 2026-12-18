package com.battleship.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.battleship.LocalFeedback
import com.battleship.noBackGesture
import com.battleship.res.*
import com.battleship.engine.Coordinate
import com.battleship.game.PlacementDraft
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.Orientation
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement
import com.battleship.ui.BattleBoard
import com.battleship.ui.BoardGrid
import com.battleship.ui.NameText
import com.battleship.ui.SoundButton
import com.battleship.ui.isLandscape
import com.battleship.ui.usableInPause
import kotlin.math.roundToInt

private val DOCK_SEGMENT = 26.dp

/** Barco que se está arrastrando: [grab] es el segmento que quedó bajo el dedo. */
private data class Drag(
    val type: ShipType,
    val orientation: Orientation,
    val grab: Int,
    val pointer: Offset,
    /** Distribución en la que empezó: [pointer] está en coordenadas de esa distribución. */
    val landscape: Boolean,
)

/** Referencias de layout que se leen en los gestos; no son estado de Compose para no recomponer. */
private class Geometry {
    var container: LayoutCoordinates? = null
    var board: LayoutCoordinates? = null
    var grid: BoardGrid? = null
}

/**
 * Colocación de la flota de un jugador. No sabe nada del otro jugador ni del modo de juego: lo
 * reutiliza la partida en dos dispositivos.
 */
@Composable
fun PlacementScreen(
    playerName: String,
    layout: FleetLayout,
    onLayoutChange: (FleetLayout) -> Unit,
    onReady: (Fleet) -> Unit,
    onAbandon: () -> Unit,
) {
    val feedback = LocalFeedback.current
    val theme = LocalBattleshipTheme.current
    val density = LocalDensity.current
    val landscape = isLandscape()
    val currentLandscape by rememberUpdatedState(landscape)
    var draft by remember { mutableStateOf(PlacementDraft(layout)) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    var armed by remember { mutableStateOf<ShipType?>(null) }
    val geometry = remember { Geometry() }
    val currentDraft by rememberUpdatedState(draft)
    val notify by rememberUpdatedState(onLayoutChange)

    fun commit(next: PlacementDraft) {
        val changed = next.layout != draft.layout
        draft = next
        if (changed) notify(next.layout)
    }

    fun candidate(d: Drag): ShipPlacement? {
        val grid = geometry.grid ?: return null
        val container = geometry.container ?: return null
        val cell = grid.cellAt(container, d.pointer) ?: return null
        val origin = if (d.orientation == Orientation.HORIZONTAL) Coordinate(cell.row, cell.column - d.grab)
        else Coordinate(cell.row - d.grab, cell.column)
        return ShipPlacement(d.type, origin, d.orientation)
    }

    fun endDrag() {
        val d = drag ?: return
        drag = null
        // Si se giró en medio del arrastre, el puntero ya no corresponde al tablero: no se suelta.
        if (d.landscape != currentLandscape) return
        val target = candidate(d)
        commit(if (target != null) currentDraft.drop(target) else currentDraft.dock(d.type))
        feedback.play(FeedbackEvent.Button)
    }

    /** El barco vuelve a donde estaba antes de arrastrarlo (el borrador no cambió durante el arrastre). */
    fun cancelDrag() {
        drag = null
    }

    fun toContainer(source: LayoutCoordinates?, position: Offset): Offset? {
        val container = geometry.container ?: return null
        if (source == null || !source.isAttached || !container.isAttached) return null
        return container.localPositionOf(source, position)
    }

    /**
     * El puntero es la posición del dedo en cada evento, no una suma de desplazamientos: sumar
     * `amount` deja afuera el recorrido del touch slop y el último tramo hasta que se levanta el dedo.
     */
    fun follow(source: LayoutCoordinates?, at: Offset) {
        val d = drag ?: return
        toContainer(source, at)?.let { drag = d.copy(pointer = it) }
    }

    // Girar desarma el gesto en curso (los tableros y el muelle de la otra distribución son otros).
    LaunchedEffect(landscape) { cancelDrag() }

    val dragged = drag?.takeIf { it.landscape == landscape }?.let(::candidate)
    val boardCells = remember(draft, drag, dragged) { placementCells(draft, drag?.type, dragged) }
    val pending = draft.pending

    Box(Modifier.fillMaxSize().onGloballyPositioned { geometry.container = it }, contentAlignment = Alignment.TopCenter) {
        val header: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NameText(
                    stringResource(Res.string.place_title, playerName),
                    playerName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onAbandon, modifier = Modifier.usableInPause()) { Text(stringResource(Res.string.abandon)) }
            }
            val hint = when {
                pending != null -> stringResource(Res.string.place_invalid, stringResource(pending.type.label))
                armed != null -> stringResource(Res.string.place_hint_armed, stringResource(armed!!.label))
                else -> stringResource(Res.string.place_hint)
            }
            // El botón va con la ayuda y no con el título, que a 360 dp de ancho se cortaría.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pending != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                SoundButton()
            }
        }
        val board: @Composable (Modifier) -> Unit = { modifier ->
            BattleBoard(
                draft.layout.config.boardSize,
                cellAt = { boardCells[it.coordinate] ?: BoardCell() },
                modifier = modifier
                    .onGloballyPositioned { geometry.board = it }
                    .pointerInput(Unit) {
                        // Arrastrar un barco ya colocado (o pendiente) para moverlo.
                        detectDragGestures(
                            orientationLock = null,
                            onDragStart = { down, slopTrigger, _ ->
                                // El segmento agarrado es el que estaba bajo el dedo al apoyarlo, no donde
                                // terminó el touch slop.
                                val grid = geometry.grid
                                val board = geometry.board
                                val cell = if (grid != null && board != null) grid.cellAt(board, down.position) else null
                                val ship = cell?.let { currentDraft.shipAt(it.coordinate) }
                                val pointer = toContainer(board, slopTrigger.position)
                                if (ship != null && pointer != null) {
                                    armed = null
                                    drag = Drag(
                                        ship.type, ship.orientation, ship.cells.indexOf(cell.coordinate), pointer,
                                        currentLandscape,
                                    )
                                }
                            },
                            onDrag = { change, _ ->
                                if (drag != null) {
                                    change.consume()
                                    follow(geometry.board, change.position)
                                }
                            },
                            onDragEnd = { up ->
                                follow(geometry.board, up.position)
                                endDrag()
                            },
                            onDragCancel = { cancelDrag() },
                        )
                    },
                onCellClick = { position ->
                    val cell = position.coordinate
                    val toPlace = armed
                    when {
                        toPlace != null -> {
                            armed = null
                            commit(draft.drop(ShipPlacement(toPlace, cell, Orientation.HORIZONTAL)))
                        }
                        draft.shipAt(cell) != null -> commit(draft.rotate(draft.shipAt(cell)!!.type))
                        else -> draft = draft.copy(selected = null)
                    }
                    feedback.play(FeedbackEvent.Button)
                },
                onGrid = { geometry.grid = it },
            )
        }
        val dock: @Composable () -> Unit = {
            Dock(
                ships = draft.docked,
                armed = armed,
                dragging = drag?.type,
                onArm = { type ->
                    armed = if (armed == type) null else type
                    feedback.play(FeedbackEvent.Button)
                },
                onDragStart = { type, grab, source, at ->
                    toContainer(source, at)?.let { pointer ->
                        armed = null
                        drag = Drag(type, Orientation.HORIZONTAL, grab, pointer, currentLandscape)
                    }
                },
                onDrag = ::follow,
                onDragEnd = { source, at ->
                    follow(source, at)
                    endDrag()
                },
                onDragCancel = { cancelDrag() },
            )
        }
        val actions: @Composable () -> Unit = {
            // Margen chico: con 640 dp de ancho, el de siempre corta los textos.
            val padding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        armed = null
                        commit(draft.random())
                        feedback.play(FeedbackEvent.Button)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = padding,
                ) { FitText(stringResource(Res.string.place_random), LocalTextStyle.current, maxLines = 1) }
                TextButton(
                    onClick = {
                        armed = null
                        commit(draft.reset())
                        feedback.play(FeedbackEvent.Button)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = padding,
                ) { FitText(stringResource(Res.string.place_reset), LocalTextStyle.current, maxLines = 1) }
                Button(
                    onClick = {
                        draft.layout.toFleet().getOrNull()?.let {
                            feedback.play(FeedbackEvent.Button)
                            onReady(it)
                        }
                    },
                    enabled = draft.canConfirm,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = padding,
                ) { FitText(stringResource(Res.string.place_ready), LocalTextStyle.current, maxLines = 1) }
            }
        }

        if (landscape) {
            // Horizontal: el tablero tan alto como la pantalla y, al lado, la flota por colocar con sus acciones.
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                board(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
                SidePanel(
                    header, dock, actions,
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                )
            }
        } else {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                header()
                board(Modifier.weight(1f).fillMaxWidth())
                dock()
                actions()
            }
        }

        // El barco sigue al dedo mientras está fuera del tablero; sobre el tablero se ve la vista previa en las celdas.
        val floating = drag
        val grid = geometry.grid
        if (floating != null && dragged == null && grid != null) {
            val cell = grid.cellPx
            val length = floating.type.length
            val horizontal = floating.orientation == Orientation.HORIZONTAL
            val grabOffset = (floating.grab + .5f) * cell
            val topLeft = floating.pointer - if (horizontal) Offset(grabOffset, cell / 2) else Offset(cell / 2, grabOffset)
            with(density) {
                val width = if (horizontal) cell * length else cell
                val height = if (horizontal) cell else cell * length
                Canvas(
                    Modifier.offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
                        .size(width.toDp(), height.toDp())
                        .align(Alignment.TopStart)
                        .alpha(.85f)
                ) {
                    with(theme) { drawShip(floating.type.theme, floating.orientation.theme) }
                }
            }
        }
    }
}

/**
 * Cabecera, muelle y botones, uno debajo del otro. Si no entran en el alto de la pantalla, el muelle
 * ocupa parte del margen derecho: con 640 dp de ancho eso le ahorra una fila y los botones quedan enteros.
 */
@Composable
private fun SidePanel(
    header: @Composable () -> Unit,
    dock: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier,
) {
    val gap = 6.dp
    Layout(
        contents = listOf({ Column(verticalArrangement = Arrangement.spacedBy(gap)) { header() } }, dock, actions),
        modifier = modifier,
    ) { (headers, docks, buttons), constraints ->
        // Con `verticalScroll` el alto máximo es infinito; el mínimo es el de la pantalla.
        val screen = constraints.minHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val top = headers.single().measure(loose)
        val bottom = buttons.single().measure(loose)
        val room = screen - top.height - bottom.height - gap.roundToPx() * 2
        val width = constraints.maxWidth
        val tight = docks.single().maxIntrinsicHeight(width) > room
        val middle = docks.single().measure(loose.copy(maxWidth = if (tight) width + 8.dp.roundToPx() else width))
        val all = listOf(top, middle, bottom)
        layout(width, maxOf(screen, all.sumOf { it.height } + gap.roundToPx() * 2)) {
            var y = 0
            all.forEach {
                it.place(0, y)
                y += it.height + gap.roundToPx()
            }
        }
    }
}

@Composable
private fun Dock(
    ships: List<ShipType>,
    armed: ShipType?,
    dragging: ShipType?,
    onArm: (ShipType) -> Unit,
    onDragStart: (ShipType, Int, LayoutCoordinates?, Offset) -> Unit,
    onDrag: (LayoutCoordinates?, Offset) -> Unit,
    onDragEnd: (LayoutCoordinates?, Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    val segmentPx = with(LocalDensity.current) { DOCK_SEGMENT.toPx() }
    Box(Modifier.fillMaxWidth().heightIn(min = DOCK_SEGMENT * 2 + 24.dp), contentAlignment = Alignment.CenterStart) {
        if (ships.isEmpty()) {
            Text(stringResource(Res.string.place_dock_empty), style = MaterialTheme.typography.bodyMedium)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ships.forEach { type ->
                key(type) {
                    DockShip(
                        type = type,
                        armed = type == armed,
                        dragging = type == dragging,
                        segmentPx = segmentPx,
                        onArm = { onArm(type) },
                        onDragStart = { grab, source, at -> onDragStart(type, grab, source, at) },
                        onDrag = onDrag,
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragCancel,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockShip(
    type: ShipType,
    armed: Boolean,
    dragging: Boolean,
    segmentPx: Float,
    onArm: () -> Unit,
    onDragStart: (Int, LayoutCoordinates?, Offset) -> Unit,
    onDrag: (LayoutCoordinates?, Offset) -> Unit,
    onDragEnd: (LayoutCoordinates?, Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    val theme = LocalBattleshipTheme.current
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val cancel by rememberUpdatedState(onDragCancel)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val name = stringResource(type.label)
    val description = if (armed) stringResource(Res.string.dock_ship_armed, name)
    else stringResource(Res.string.dock_ship, name, type.length)
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .border(2.dp, if (armed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = .35f), shape)
            .onGloballyPositioned { coordinates[0] = it }
            .noBackGesture()
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onArm)
            .pointerInput(Unit) {
                detectDragGestures(
                    orientationLock = null,
                    onDragStart = { down, slopTrigger, _ ->
                        // El segmento agarrado sale de donde se apoyó el dedo; el puntero, de donde está ahora.
                        val grab = ((down.position.x - 6.dp.toPx()) / segmentPx).toInt().coerceIn(0, type.length - 1)
                        start(grab, coordinates[0], slopTrigger.position)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        move(coordinates[0], change.position)
                    },
                    onDragEnd = { up -> end(coordinates[0], up.position) },
                    onDragCancel = { cancel() },
                )
            }
            .padding(6.dp)
            .alpha(if (dragging) .35f else 1f),
    ) {
        with(LocalDensity.current) {
            Canvas(Modifier.size((segmentPx * type.length).toDp(), segmentPx.toDp())) {
                with(theme) { drawShip(type.theme, Orientation.HORIZONTAL.theme) }
            }
        }
    }
}
