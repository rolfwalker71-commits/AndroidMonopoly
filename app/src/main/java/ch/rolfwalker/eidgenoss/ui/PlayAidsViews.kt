package ch.rolfwalker.eidgenoss.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.model.Board
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.PlayAids
import ch.rolfwalker.eidgenoss.model.netWorth
import ch.rolfwalker.eidgenoss.model.ownedBy
import kotlin.math.roundToInt

@Composable
fun DangerList(state: GameState, pid: Int) {
    val list = PlayAids.dangers(state, pid)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) {
            IconLabel("Keine fremden Grundstücke in Wurfweite.", Icons.Filled.VerifiedUser, 14.sp, FontWeight.Medium, Theme.positive)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Erwartete Miete im nächsten Zug", 13.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                T(Money.s(PlayAids.expectedRent(state, pid)), 15.sp, FontWeight.ExtraBold, Theme.negative)
            }
            for (d in list) {
                val sp = Board.spaces[d.id]
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp, 22.dp).clip(RoundedCornerShape(2.dp)).background(sp.chipColor()))
                    Column(Modifier.weight(1f)) {
                        T(sp.name, 13.sp, FontWeight.SemiBold, maxLines = 1)
                        T("in ${d.steps} Feldern · ${(d.chance * 100).roundToInt()} % · ${state.players[d.owner].name}", 11.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                    }
                    T(Money.s(d.rent), 14.sp, FontWeight.ExtraBold, if (d.rent > state.players[pid].cash * 0.5) Theme.negative else Color.White)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupOverview(state: GameState) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (gs in PlayAids.groups(state)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(34.dp, 8.dp).clip(CircleShape).background(gs.group.color))
                    val m = gs.monopoly
                    val n = gs.nearMonopoly
                    if (m != null) IconLabel("Monopol: ${state.players[m].name}", Icons.Filled.EmojiEvents, 12.sp, FontWeight.Bold, Theme.gold)
                    else if (n != null) IconLabel("${state.players[n].name} fehlt noch eines", Icons.Filled.Error, 12.sp, FontWeight.SemiBold, Theme.orange)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    gs.group.members.forEachIndexed { i, id ->
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            val o = gs.owners[i]
                            if (o != null) TokenView(state.players[o], 20.dp)
                            else Canvas(Modifier.size(20.dp)) {
                                drawCircle(Color.White.copy(alpha = 0.3f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                            }
                            T(Board.spaces[id].city, 11.sp, FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WealthChart(state: GameState) {
    val top = maxOf(1, state.alive.maxOfOrNull { state.netWorth(it.id) } ?: 1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (p in state.players.sortedByDescending { state.netWorth(it.id) }) {
            val worth = if (p.bankrupt) 0 else state.netWorth(p.id)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TokenView(p, 26.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row {
                        T(p.name, 13.sp, FontWeight.Bold, strike = p.bankrupt, modifier = Modifier.weight(1f), maxLines = 1)
                        T(Money.s(worth), 13.sp, FontWeight.ExtraBold, Theme.gold)
                    }
                    val color = Theme.playerColor(p.id)
                    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                        val r = CornerRadius(size.height / 2)
                        drawRoundRect(Color.White.copy(alpha = 0.1f), cornerRadius = r)
                        val total = size.width * worth / top
                        val cashPart = if (worth > 0) total * maxOf(0, p.cash) / worth else 0f
                        drawRoundRect(color, size = Size(total, size.height), cornerRadius = r)
                        drawRoundRect(Theme.gold, size = Size(minOf(cashPart, total), size.height), cornerRadius = r)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(Theme.gold, "Bargeld")
            Legend(Color.White.copy(alpha = 0.7f), "Grundstücke und Gebäude")
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        T(text, 11.sp, color = color)
    }
}

private val helpHints = listOf(
    "Wahrscheinlichkeiten gelten für den nächsten Wurf mit zwei Würfeln.",
    "Wer ein Monopol hat, darf bauen. Fehlt jemandem nur noch ein Grundstück, lohnt sich ein Tausch.",
    "Gold zeigt das Bargeld, die Spielerfarbe den Wert der Grundstücke und Gebäude.",
)

@Composable
fun HelpContent(game: GameController, pid: Int, onDone: () -> Unit) {
    val s = game.state
    var tab by rememberSaveable { mutableIntStateOf(0) }
    SheetHeader("Spielhilfe", "Fertig", onDone)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextSegmented(listOf("Gefahr", "Farben", "Vermögen"), tab, { tab = it })
        Column(Modifier.fillMaxWidth().panel(18.dp).padding(16.dp)) {
            when (tab) {
                0 -> DangerList(s, pid)
                1 -> GroupOverview(s)
                else -> WealthChart(s)
            }
        }
        T(helpHints[tab], 12.sp, color = Color.White.copy(alpha = 0.55f))
    }
}

/** Seitenleiste für grosse Bildschirme (Tablet). */
@Composable
fun InfoSidebar(game: GameController, onSelect: (Int) -> Unit) {
    val s = game.state
    val me = game.actor ?: (game.localIDs.sorted().firstOrNull { it in s.players.indices && !s.players[it].isAI } ?: 0)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SideCard("Gefahr in Wurfweite", Icons.Filled.Warning) { DangerList(s, me) }
        SideCard("Mein Besitz", Icons.Filled.Apartment) {
            val owned = s.ownedBy(me)
            if (owned.isEmpty()) T("Noch keine Grundstücke.", 13.sp, color = Color.White.copy(alpha = 0.6f))
            else FlowChips(owned, s, onSelect)
        }
        SideCard("Protokoll", Icons.AutoMirrored.Filled.ListAlt) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (line in s.log.takeLast(7).asReversed()) T(line, 12.sp, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SideCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IconLabel(title, icon, 13.sp, FontWeight.Bold, Theme.gold)
        content()
    }
}

@Composable
fun FlowChips(ids: List<Int>, state: GameState, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = maxOf(1, (maxWidth / 126.dp).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in ids.chunked(cols)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in row) {
                        val sp = Board.spaces[id]
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f))
                                .clickable { onSelect(id) }.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(6.dp, 18.dp).clip(RoundedCornerShape(2.dp)).background(sp.chipColor()))
                            T(sp.city, 11.sp, FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                            val st = state.props[id]
                            if (st.mortgaged) T("Hyp", 9.sp, color = Theme.orange)
                            else if (st.houses > 0) T(if (st.houses == 5) "🏨" else "🏠${st.houses}", 10.sp)
                        }
                    }
                    repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Suppress("unused") private val unusedW = Modifier.width(0.dp).widthIn(0.dp).border(0.dp, Color.Transparent).padding(0.dp)
@Suppress("unused") private val unusedOff = Offset.Zero
