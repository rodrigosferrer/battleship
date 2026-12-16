package com.battleship.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.battleship.LocalFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.BoardSize
import com.battleship.theme.BattleOutcome
import com.battleship.theme.BoardCell
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import com.battleship.theme.ShotOutcome
import kotlinx.coroutines.launch

private enum class DemoEffect(val label: StringResource, val event: FeedbackEvent) {
    Miss(Res.string.miss, FeedbackEvent.Miss),
    Hit(Res.string.hit, FeedbackEvent.Hit),
    Sunk(Res.string.sunk, FeedbackEvent.Sunk),
    Victory(Res.string.victory, FeedbackEvent.Victory),
    Defeat(Res.string.defeat, FeedbackEvent.Defeat),
    Salvo(Res.string.salvo_demo, FeedbackEvent.Hit),
}

/** Salva de demostración: agua en una esquina, impacto en el centro y agua en la otra esquina. */
private val salvoDemo = listOf(
    BoardPosition(0, 0) to ShotOutcome.Miss,
    BoardPosition(4, 4) to ShotOutcome.Hit,
    BoardPosition(9, 9) to ShotOutcome.Miss,
)

private val fleet = listOf(5, 4, 3, 3, 2)

private val sampleCells = buildMap {
    ShipPart.entries.forEachIndexed { index, part ->
        put(BoardPosition(1, index + 1), BoardCell(CellContent.Ship(ShipOrientation.Horizontal, part)))
        put(BoardPosition(index + 2, 7), BoardCell(CellContent.Ship(ShipOrientation.Vertical, part)))
    }
    // Impacto sobre un barco propio (el medio de cada barco) y, aparte, un impacto suelto como en el tablero rival.
    put(BoardPosition(1, 2), BoardCell(CellContent.Hit(CellContent.Ship(ShipOrientation.Horizontal, ShipPart.Middle))))
    put(BoardPosition(3, 7), BoardCell(CellContent.Hit(CellContent.Ship(ShipOrientation.Vertical, ShipPart.Middle))))
    put(BoardPosition(4, 2), BoardCell(CellContent.Hit()))
    put(BoardPosition(5, 4), BoardCell(CellContent.Miss))
    put(BoardPosition(6, 7), BoardCell(CellContent.Sunk))
    put(BoardPosition(7, 3), BoardCell(placement = Placement.Selected))
    put(BoardPosition(7, 5), BoardCell(placement = Placement.Invalid))
    // Marcas «en espera» (turno del rival en la partida remota), junto a la selección de 7,3.
    put(BoardPosition(8, 3), BoardCell(placement = Placement.Queued))
    put(BoardPosition(8, 4), BoardCell(placement = Placement.Queued))
    // Zona prohibida alrededor del barco horizontal de la fila 2 (B2–D2).
    for (row in 0..2) for (column in 0..4) {
        if (row == 1 && column in 1..3) continue
        put(BoardPosition(row, column), BoardCell(placement = Placement.Forbidden))
    }
}

@Composable
fun Gallery(onBack: () -> Unit) {
    val theme = LocalBattleshipTheme.current
    val feedback = LocalFeedback.current
    var selected by remember { mutableStateOf(BoardPosition(7, 3)) }
    var effect by remember { mutableStateOf<DemoEffect?>(null) }
    var effectRun by remember { mutableIntStateOf(0) }

    Screen(Res.string.gallery, onBack) {
        Text(stringResource(theme.name), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(theme.description))
        BattleBoard(
            BoardSize.CLASSIC,
            cellAt = { position ->
                val cell = sampleCells[position] ?: BoardCell()
                if (position == selected && cell.placement != Placement.Invalid) {
                    cell.copy(placement = Placement.Selected)
                } else if (cell.placement == Placement.Selected) {
                    cell.copy(placement = Placement.Normal)
                } else cell
            },
            // En horizontal, el tablero no pasa del alto de la pantalla: entra entero con sus efectos.
            modifier = Modifier.fillMaxWidth()
                .then(if (isLandscape()) Modifier.heightIn(max = LocalWindowInfo.current.containerDpSize.height * .8f) else Modifier),
            onCellClick = {
                selected = it
                feedback.play(FeedbackEvent.Button)
            },
            overlay = {
                key(effectRun) {
                    val finish = { effect = null }
                    val area = Modifier.shotEffectArea(selected)
                    when (effect) {
                        DemoEffect.Miss -> theme.ShotEffect(ShotOutcome.Miss, area, finish)
                        DemoEffect.Hit -> theme.ShotEffect(ShotOutcome.Hit, area, finish)
                        DemoEffect.Sunk -> theme.ShotEffect(ShotOutcome.Sunk, area, finish)
                        DemoEffect.Victory -> theme.BattleEffect(BattleOutcome.Victory, Modifier.wholeBoard(), finish)
                        DemoEffect.Defeat -> theme.BattleEffect(BattleOutcome.Defeat, Modifier.wholeBoard(), finish)
                        DemoEffect.Salvo -> {
                            val pending = remember { salvoDemo.map { it.first }.toMutableSet() }
                            salvoDemo.forEach { (position, outcome) ->
                                key(position) {
                                    theme.ShotEffect(outcome, Modifier.shotEffectArea(position)) {
                                        pending -= position
                                        if (pending.isEmpty()) finish()
                                    }
                                }
                            }
                        }
                        null -> Unit
                    }
                }
            },
        )
        Text(stringResource(Res.string.effects), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.effects_hint), style = MaterialTheme.typography.bodyMedium)
        // Keep the board and controls close together. Bring the board back into view on playback.
        val boardScroll = LocalScreenScroll.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        DemoEffect.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { option ->
                    OutlinedButton(
                        onClick = {
                            effectRun++
                            effect = option
                            feedback.play(option.event)
                            scope.launch { boardScroll.scrollTo(0) }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(option.label))
                    }
                }
            }
        }
        Text(stringResource(Res.string.fleet), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.horizontal), style = MaterialTheme.typography.labelLarge)
        fleet.forEach { length ->
            ShipPreview(length, ShipOrientation.Horizontal, Modifier.size((length * 22).dp, 22.dp))
        }
        Text(stringResource(Res.string.vertical), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            fleet.forEach { length ->
                ShipPreview(length, ShipOrientation.Vertical, Modifier.size(22.dp, (length * 22).dp))
            }
        }
    }
}

@Composable
private fun ShipPreview(length: Int, orientation: ShipOrientation, modifier: Modifier) {
    val theme = LocalBattleshipTheme.current
    val label = stringResource(Res.string.ship_length, length)
    Canvas(modifier.semantics { contentDescription = label }) {
        with(theme) { drawShip(length, orientation) }
    }
}
