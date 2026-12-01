package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.game.FloatingCash
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.model.Board
import ch.rolfwalker.eidgenoss.model.GameAction
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.PlayAids
import ch.rolfwalker.eidgenoss.model.Player
import ch.rolfwalker.eidgenoss.model.ownedBy
import kotlin.math.abs

@Composable
fun FloatLabel(f: FloatingCash) {
    val anim = remember(f.id) { Animatable(0f) }
    LaunchedEffect(f.id) { anim.animateTo(1f, tween(1400)) }
    T(
        (if (f.amount > 0) "+" else "−") + Money.n(abs(f.amount)), 15.sp, FontWeight.ExtraBold,
        if (f.amount > 0) Theme.positive else Theme.negative,
        Modifier.graphicsLayer { translationY = -34.dp.toPx() * anim.value; alpha = 1 - anim.value },
    )
}

@Composable
fun PropertyPips(state: GameState, owner: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (id in state.ownedBy(owner)) {
            val sp = Board.spaces[id]
            Box(
                Modifier.size(7.dp, 11.dp).alpha(if (state.props[id].mortgaged) 0.3f else 1f)
                    .clip(RoundedCornerShape(1.5.dp)).background(sp.chipColor())
                    .border(0.5.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(1.5.dp)),
            )
        }
    }
}

@Composable
fun PlayerCard(game: GameController, player: Player, compact: Boolean = false) {
    val s = game.state
    val isCurrent = s.current == player.id && s.phase != Phase.GAME_OVER
    val target = if (player.id in game.shownCash.indices) game.shownCash[player.id] else player.cash
    val cash by animateIntAsState(target, tween(300), label = "cash")
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.alpha(if (player.bankrupt) 0.45f else 1f)) {
        Row(
            Modifier.then(if (compact) Modifier.widthIn(min = 168.dp) else Modifier.fillMaxWidth())
                .clip(shape)
                .background(Color.White.copy(alpha = if (isCurrent) 0.17f else 0.07f))
                .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) Theme.gold else Color.White.copy(alpha = 0.12f), shape)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TokenView(player, if (compact) 34.dp else 40.dp, highlighted = isCurrent)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T(player.name, 14.sp, FontWeight.Bold, maxLines = 1, strike = player.bankrupt, modifier = Modifier.widthIn(max = 150.dp))
                    if (player.isAI) Icon(Icons.Filled.Memory, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(11.dp))
                    if (player.inJail) Icon(Icons.Filled.Lock, null, tint = Theme.orange, modifier = Modifier.size(11.dp))
                    if (player.jailCards > 0) IconLabel("${player.jailCards}", Icons.Filled.Key, 10.sp, FontWeight.Bold, Theme.gold)
                }
                T(if (player.bankrupt) "bankrott" else Money.s(cash), 15.sp, FontWeight.ExtraBold, if (player.bankrupt) Color.White.copy(alpha = 0.6f) else Theme.gold)
                if (!compact || !player.bankrupt) Box(Modifier.height(11.dp)) { PropertyPips(s, player.id) }
            }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 2.dp)) {
            for (f in game.floats.filter { it.player == player.id }) key(f.id) { FloatLabel(f) }
        }
    }
}

@Composable
fun PlayersStrip(game: GameController) {
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (p in game.state.players) key(p.id) { PlayerCard(game, p, compact = true) }
    }
    val cur = game.state.current
    LaunchedEffect(cur) {
        val n = game.state.players.size
        if (n > 0 && scroll.maxValue > 0) scroll.animateScrollTo((scroll.maxValue * cur / maxOf(1, n - 1)))
    }
}

@Composable
fun PlayersList(game: GameController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in game.state.players) key(p.id) { PlayerCard(game, p) }
    }
}

@Composable
fun ActionPanel(game: GameController, onManage: (Int) -> Unit, onTrade: (Int) -> Unit, onHelp: (Int) -> Unit) {
    val s = game.state
    Column(
        Modifier.fillMaxWidth().panel().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val a = game.actor
        if (a != null && s.trade == null && (s.phase == Phase.AWAIT_ROLL || s.phase == Phase.TURN_END)) Controls(game, a, s, onManage, onTrade, onHelp)
        else Status(game, s)
    }
}

@Composable
private fun Controls(game: GameController, a: Int, s: GameState, onManage: (Int) -> Unit, onTrade: (Int) -> Unit, onHelp: (Int) -> Unit) {
    val me = s.players[a]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TokenView(me, 26.dp)
        T(if (s.rolledDoubles && s.phase == Phase.AWAIT_ROLL) "${me.name}: Pasch! Nochmals würfeln" else "${me.name}, du bist am Zug", 15.sp, FontWeight.SemiBold)
    }
    if (s.phase == Phase.AWAIT_ROLL && !me.inJail) {
        PlayAids.warning(s, a)?.let { IconLabel(it, Icons.Filled.Warning, 12.sp, FontWeight.SemiBold, Theme.orange, Modifier.fillMaxWidth()) }
    }
    if (s.phase == Phase.AWAIT_ROLL) {
        if (me.inJail) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton({ game.submit(GameAction.PayJailFine, a) }, Modifier.weight(1f), enabled = me.cash >= GameState.JAIL_FINE, compact = true) {
                    LabelContent("Fr. 50 zahlen", Icons.Filled.Payments, 15.sp, FontWeight.SemiBold)
                }
                if (me.jailCards > 0) {
                    GlassButton({ game.submit(GameAction.UseJailCard, a) }, Modifier.weight(1f), compact = true) {
                        LabelContent("Karte", Icons.Filled.Key, 15.sp, FontWeight.SemiBold)
                    }
                }
            }
        }
        PrimaryButton({ game.submit(GameAction.Roll, a) }) { LabelContent(if (me.inJail) "Würfeln (Pasch = frei)" else "Würfeln", Icons.Filled.Casino, 20.sp) }
    } else {
        PrimaryButton({ game.submit(GameAction.EndTurn, a) }) { LabelContent("Zug beenden", Icons.Filled.Check, 20.sp) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassButton({ onManage(a) }, Modifier.weight(1f), compact = true) { LabelContent("Verwalten", Icons.Filled.Home, 15.sp, FontWeight.SemiBold) }
        if (s.alive.size > 1) {
            GlassButton({ onTrade(a) }, Modifier.weight(1f), compact = true) { LabelContent("Handeln", Icons.Filled.SwapHoriz, 15.sp, FontWeight.SemiBold) }
        }
        GlassButton({ onHelp(a) }, compact = true, fill = false) { Icon(Icons.Filled.Lightbulb, "Spielhilfe", tint = Color.White, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun Status(game: GameController, s: GameState) {
    val t = s.trade
    if (t != null && game.isLocalHuman(t.from) && !game.isLocalHuman(t.to)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Spinner()
            T("Warte auf Antwort von ${s.players[t.to].name} …", 15.sp, FontWeight.SemiBold)
        }
        GlassButton({ game.submit(GameAction.RejectTrade, t.from) }, compact = true) { LabelContent("Angebot zurückziehen", null, 15.sp, FontWeight.SemiBold) }
    } else if (s.phase == Phase.GAME_OVER) {
        T("Das Spiel ist zu Ende.", 15.sp, FontWeight.SemiBold)
    } else {
        val who = if (s.phase == Phase.AUCTION) (s.auction?.let { s.players[it.turn] } ?: game.current) else game.current
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TokenView(who, 26.dp)
            T(if (game.busy) "${who.name} …" else "${who.name} ist am Zug", 15.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (who.isAI || !game.isLocalHuman(who.id)) Spinner()
        }
    }
}
