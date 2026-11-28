package com.battleship.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.battleship.LocalFeedback
import com.battleship.R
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

private enum class DemoEffect(@get:StringRes val label: Int, val event: FeedbackEvent) {
    Miss(R.string.miss, FeedbackEvent.Miss),
    Hit(R.string.hit, FeedbackEvent.Hit),
    Sunk(R.string.sunk, FeedbackEvent.Sunk),
    Victory(R.string.victory, FeedbackEvent.Victory),
    Defeat(R.string.defeat, FeedbackEvent.Defeat),
}

private val fleet = listOf(5, 4, 3, 3, 2)

private val sampleCells = buildMap {
    ShipPart.entries.forEachIndexed { index, part ->
        put(BoardPosition(1, index + 1), BoardCell(CellContent.Ship(ShipOrientation.Horizontal, part)))
        put(BoardPosition(index + 2, 7), BoardCell(CellContent.Ship(ShipOrientation.Vertical, part)))
    }
    put(BoardPosition(4, 2), BoardCell(CellContent.Hit))
    put(BoardPosition(5, 4), BoardCell(CellContent.Miss))
    put(BoardPosition(6, 7), BoardCell(CellContent.Sunk))
    put(BoardPosition(7, 3), BoardCell(placement = Placement.Selected))
    put(BoardPosition(7, 5), BoardCell(placement = Placement.Invalid))
}

@Composable
fun Gallery(onBack: () -> Unit) {
    val theme = LocalBattleshipTheme.current
    val feedback = LocalFeedback.current
    var selected by remember { mutableStateOf(BoardPosition(7, 3)) }
    var effect by remember { mutableStateOf<DemoEffect?>(null) }
    var effectRun by remember { mutableIntStateOf(0) }

    Screen(R.string.gallery, onBack) {
        Text(stringResource(theme.name), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(theme.description))
        BattleBoard(
            cellAt = { position ->
                val cell = sampleCells[position] ?: BoardCell()
                if (position == selected && cell.placement != Placement.Invalid) {
                    cell.copy(placement = Placement.Selected)
                } else if (cell.placement == Placement.Selected) {
                    cell.copy(placement = Placement.Normal)
                } else cell
            },
            modifier = Modifier.fillMaxWidth(),
            onCellClick = {
                selected = it
                feedback.play(FeedbackEvent.Button)
            },
            overlay = {
                key(effectRun) {
                    val finish = { effect = null }
                    val size = Modifier.fillMaxSize()
                    when (effect) {
                        DemoEffect.Miss -> theme.ShotEffect(ShotOutcome.Miss, size, finish)
                        DemoEffect.Hit -> theme.ShotEffect(ShotOutcome.Hit, size, finish)
                        DemoEffect.Sunk -> theme.ShotEffect(ShotOutcome.Sunk, size, finish)
                        DemoEffect.Victory -> theme.BattleEffect(BattleOutcome.Victory, size, finish)
                        DemoEffect.Defeat -> theme.BattleEffect(BattleOutcome.Defeat, size, finish)
                        null -> Unit
                    }
                }
            },
        )
        Text(stringResource(R.string.effects), style = MaterialTheme.typography.titleLarge)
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
        Text(stringResource(R.string.fleet), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.horizontal), style = MaterialTheme.typography.labelLarge)
        fleet.forEach { length ->
            ShipPreview(length, ShipOrientation.Horizontal, Modifier.size((length * 22).dp, 22.dp))
        }
        Text(stringResource(R.string.vertical), style = MaterialTheme.typography.labelLarge)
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
    val label = stringResource(R.string.ship_length, length)
    Canvas(modifier.semantics { contentDescription = label }) {
        with(theme) { drawShip(length, orientation) }
    }
}
