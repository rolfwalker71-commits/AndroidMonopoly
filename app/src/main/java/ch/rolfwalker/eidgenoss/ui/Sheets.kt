package ch.rolfwalker.eidgenoss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.game.SessionRole
import ch.rolfwalker.eidgenoss.model.Board
import ch.rolfwalker.eidgenoss.model.ColorGroup
import ch.rolfwalker.eidgenoss.model.GameAction
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.Space
import ch.rolfwalker.eidgenoss.model.SpaceKind
import ch.rolfwalker.eidgenoss.model.TradeOffer
import ch.rolfwalker.eidgenoss.model.canBuild
import ch.rolfwalker.eidgenoss.model.canMortgage
import ch.rolfwalker.eidgenoss.model.canSell
import ch.rolfwalker.eidgenoss.model.canUnmortgage
import ch.rolfwalker.eidgenoss.model.isTradable
import ch.rolfwalker.eidgenoss.model.ownedBy
import ch.rolfwalker.eidgenoss.model.ownsFullGroup
import ch.rolfwalker.eidgenoss.model.rent
import ch.rolfwalker.eidgenoss.model.validTrade

@Composable
fun SheetHeader(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(80.dp))
        T(title, 17.sp, FontWeight.Bold, align = TextAlign.Center, modifier = Modifier.weight(1f))
        Box(Modifier.width(80.dp), contentAlignment = Alignment.CenterEnd) {
            T(action, 16.sp, FontWeight.SemiBold, Theme.gold, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(8.dp))
        }
    }
}

// MARK: - Verwalten

@Composable
fun ManageContent(game: GameController, pid: Int, onDone: () -> Unit) {
    val s = game.state
    SheetHeader("Verwalten", "Fertig", onDone)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconLabel(Money.s(s.players[pid].cash), Icons.Filled.Payments, 20.sp, FontWeight.ExtraBold, Theme.gold, Modifier.weight(1f))
            if (s.phase == Phase.DEBT) T("Schuld: ${Money.s(s.debtOwed)}", 14.sp, FontWeight.Bold, Theme.negative)
        }
        val owned = s.ownedBy(pid)
        if (owned.isEmpty()) T("Du besitzt noch keine Grundstücke.", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(30.dp))
        for (g in ColorGroup.entries) {
            val ids = g.members.filter { owned.contains(it) }
            if (ids.isNotEmpty()) GroupBlock(game, s, pid, g.color, ids, s.ownsFullGroup(pid, g))
        }
        val others = owned.filter { Board.spaces[it].group == null }
        if (others.isNotEmpty()) GroupBlock(game, s, pid, Color.Gray, others, false)
    }
}

@Composable
private fun GroupBlock(game: GameController, s: GameState, pid: Int, color: Color, ids: List<Int>, complete: Boolean) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).panel(16.dp)) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(color))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            ids.forEachIndexed { i, id ->
                ManageRow(game, s, pid, id, complete)
                if (i < ids.lastIndex) HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            }
        }
    }
}

@Composable
private fun ManageRow(game: GameController, s: GameState, pid: Int, id: Int, complete: Boolean) {
    val sp = Board.spaces[id]
    val st = s.props[id]
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(sp.name, 14.sp, FontWeight.Bold, maxLines = 2)
            val info = when {
                st.mortgaged -> "Hypothek (Ablösung ${Money.s(sp.unmortgageCost)})"
                st.houses == 5 -> "Hotel · Miete ${Money.s(sp.rents[5])}"
                st.houses > 0 -> "${st.houses} ${if (st.houses == 1) "Haus" else "Häuser"} · Miete ${Money.s(sp.rents[st.houses])}"
                sp.kind == SpaceKind.STREET -> "Miete ${Money.s(if (complete) sp.rents[0] * 2 else sp.rents[0])}"
                else -> "Hypothekarwert ${Money.s(sp.mortgageValue)}"
            }
            T(info, 12.sp, color = if (st.mortgaged) Theme.orange else Color.White.copy(alpha = 0.65f))
        }
        if (sp.kind == SpaceKind.STREET) {
            GlassButton({ game.submit(GameAction.SellBuilding(id), pid) }, enabled = s.canSell(id, pid), compact = true, fill = false) {
                Icon(Icons.Filled.Remove, "Gebäude verkaufen", tint = Color.White, modifier = Modifier.size(18.dp))
            }
            GlassButton({ game.submit(GameAction.Build(id), pid) }, enabled = s.canBuild(id, pid), compact = true, fill = false) {
                Icon(Icons.Filled.Add, "Bauen", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        if (st.mortgaged) {
            GlassButton({ game.submit(GameAction.Unmortgage(id), pid) }, enabled = s.canUnmortgage(id, pid), compact = true, fill = false) { T("Ablösen", 14.sp, FontWeight.SemiBold) }
        } else {
            GlassButton({ game.submit(GameAction.Mortgage(id), pid) }, enabled = s.canMortgage(id, pid), compact = true, fill = false) { T("Hypothek", 14.sp, FontWeight.SemiBold) }
        }
    }
}

// MARK: - Handeln

@Composable
fun TradeContent(game: GameController, pid: Int, onClose: () -> Unit) {
    val s = game.state
    var partner by remember { mutableStateOf<Int?>(null) }
    var giveProps by remember { mutableStateOf(setOf<Int>()) }
    var wantProps by remember { mutableStateOf(setOf<Int>()) }
    var giveCash by remember { mutableIntStateOf(0) }
    var wantCash by remember { mutableIntStateOf(0) }
    val offer = partner?.let { TradeOffer(pid, it, giveCash, giveProps.sorted(), wantCash, wantProps.sorted()) }

    SheetHeader("Handeln", "Abbrechen", onClose)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T("Mit wem möchtest du handeln?", 15.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (p in s.alive.filter { it.id != pid }) {
                val sel = partner == p.id
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.clip(shape).background(Color.White.copy(alpha = if (sel) 0.2f else 0.07f))
                        .border(2.dp, if (sel) Theme.gold else Color.Transparent, shape)
                        .clickable { partner = p.id; wantProps = emptySet(); wantCash = 0 }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TokenView(p, 44.dp, highlighted = sel)
                    T(p.name, 12.sp, FontWeight.SemiBold, maxLines = 1, modifier = Modifier.widthIn(max = 90.dp))
                }
            }
        }
        val pt = partner
        if (pt != null) {
            TradeSection("Du gibst", Theme.negative, game, pid, giveProps, { giveProps = it }, giveCash, { giveCash = it }, s.players[pid].cash)
            TradeSection("Du erhältst von ${s.players[pt].name}", Theme.positive, game, pt, wantProps, { wantProps = it }, wantCash, { wantCash = it }, s.players[pt].cash)
            PrimaryButton({ offer?.let { game.submit(GameAction.ProposeTrade(it), pid); onClose() } }, enabled = offer?.let { s.validTrade(it) } ?: false) {
                LabelContent("Angebot senden", null, 20.sp)
            }
        }
    }
}

@Composable
private fun TradeSection(
    title: String, color: Color, game: GameController, owner: Int, selection: Set<Int>, onSelection: (Set<Int>) -> Unit,
    cash: Int, onCash: (Int) -> Unit, maxCash: Int,
) {
    val s = game.state
    val tradable = s.ownedBy(owner).filter { s.isTradable(it, owner) }
    Column(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(title, 15.sp, FontWeight.ExtraBold, color)
        if (tradable.isEmpty()) T("Keine handelbaren Grundstücke (Gebäude müssen zuerst verkauft werden).", 12.sp, color = Color.White.copy(alpha = 0.6f))
        for (id in tradable) {
            val sp = Board.spaces[id]
            val on = selection.contains(id)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onSelection(if (on) selection - id else selection + id) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, tint = if (on) Theme.gold else Color.White.copy(alpha = 0.5f))
                Box(Modifier.size(10.dp, 18.dp).clip(RoundedCornerShape(2.dp)).background(sp.chipColor()))
                T(sp.name, 14.sp, FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                if (s.props[id].mortgaged) T("Hyp.", 11.sp, color = Theme.orange)
                T(Money.s(sp.price), 12.sp, color = Color.White.copy(alpha = 0.6f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Payments, null, tint = Theme.gold)
            T(Money.s(cash), 16.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassButton({ onCash(maxOf(0, cash - 50)) }, compact = true, fill = false) { T("−50", 14.sp, FontWeight.SemiBold) }
            GlassButton({ onCash(minOf(maxCash, cash + 50)) }, compact = true, fill = false) { T("+50", 14.sp, FontWeight.SemiBold) }
            GlassButton({ onCash(minOf(maxCash, cash + 200)) }, compact = true, fill = false) { T("+200", 14.sp, FontWeight.SemiBold) }
        }
    }
}

// MARK: - Details und Protokoll

@Composable
fun SpaceDetailContent(game: GameController, id: Int) {
    val s = game.state
    val sp = Board.spaces[id]
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (sp.isOwnable) {
            DeedView(sp, 280.dp)
            val st = s.props[id]
            val o = st.owner
            if (o != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TokenView(s.players[o], 30.dp)
                    T("Besitzer: ${s.players[o].name}", 15.sp, FontWeight.SemiBold)
                    if (st.mortgaged) T("· verpfändet", 15.sp, FontWeight.SemiBold, Theme.orange)
                }
                if (sp.kind == SpaceKind.STREET) T("Aktuelle Miete: ${Money.s(s.rent(id))}", 14.sp, color = Color.White.copy(alpha = 0.8f))
            } else {
                T("Noch zu haben", 15.sp, FontWeight.SemiBold, Theme.positive)
            }
        } else {
            Column(Modifier.padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T(sp.city, 26.sp, FontWeight.Black, align = TextAlign.Center)
                T(info(sp), 15.sp, color = Color.White.copy(alpha = 0.8f), align = TextAlign.Center)
            }
        }
        val here = s.players.filter { !it.bankrupt && it.position == id }
        if (here.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (p in here) TokenView(p, 32.dp) }
    }
}

private fun info(sp: Space): String = when (sp.kind) {
    SpaceKind.GO -> "Wer über Los zieht oder darauf landet, erhält Fr. 200."
    SpaceKind.JAIL -> "Nur zu Besuch – oder du sitzt hier fest. Raus kommst du mit einem Pasch, Fr. 50 oder einer Befreiungskarte."
    SpaceKind.PARKING -> "Hier passiert nichts. Verschnaufe in Ruhe."
    SpaceKind.GO_TO_JAIL -> "Gehe direkt ins Gefängnis, ohne über Los zu ziehen."
    SpaceKind.CHANCE -> "Ziehe eine Chance-Karte."
    SpaceKind.CHANCERY -> "Ziehe eine Kanzlei-Karte."
    SpaceKind.TAX -> "Zahle ${Money.s(sp.tax)} an die Bank."
    else -> ""
}

@Composable
fun LogContent(game: GameController) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in game.state.log.asReversed()) {
            T(line, 14.sp, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.fillMaxWidth())
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }
    }
}

@Composable
fun PauseContent(game: GameController, onResume: () -> Unit, onExit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val local = game.role == SessionRole.LOCAL
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T("Pause", 28.sp, FontWeight.Black)
        SettingsToggles()
        PrimaryButton(onResume) { LabelContent("Weiterspielen", null, 20.sp) }
        GlassButton({ confirm = true }) { LabelContent(if (local) "Speichern & zum Menü" else "Spiel verlassen", null, 18.sp, FontWeight.SemiBold, Theme.negative) }
    }
    if (confirm) {
        ConfirmDialog(
            if (local) "Zum Menü zurückkehren?" else "Spiel wirklich verlassen?",
            if (local) "Zum Menü (Spiel bleibt gespeichert)" else "Verlassen",
            onExit, { confirm = false },
        )
    }
}

@Suppress("unused") private fun ColumnScope.unused() = Unit
