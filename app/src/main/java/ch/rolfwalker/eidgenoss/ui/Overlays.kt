package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.SwapHorizontalCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.game.CardPopup
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.model.AuctionState
import ch.rolfwalker.eidgenoss.model.Board
import ch.rolfwalker.eidgenoss.model.GameAction
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.TradeOffer
import ch.rolfwalker.eidgenoss.model.ownedBy
import ch.rolfwalker.eidgenoss.model.validTrade
import kotlin.math.sin
import kotlin.random.Random

// MARK: - Entscheidungen

@Composable
fun DecisionOverlay(game: GameController, actor: Int, onManage: (Int) -> Unit) {
    val s = game.state
    Box(Modifier.fillMaxSize()) {
        Dim()
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.padding(16.dp).widthIn(max = 400.dp).fillMaxWidth()
                    .shadow(24.dp, shape).clip(shape)
                    .background(rgb(0.06, 0.11, 0.12).copy(alpha = 0.97f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val t = s.trade
                val au = s.auction
                when {
                    t != null && t.to == actor -> IncomingTradeCard(game, t, actor)
                    s.phase == Phase.AUCTION && au != null -> AuctionCard(game, au, actor)
                    s.phase == Phase.BUY_DECISION -> BuyCard(game, actor, onManage)
                    s.phase == Phase.DEBT -> DebtCard(game, actor, onManage)
                }
            }
        }
    }
}

@Composable
private fun BuyCard(game: GameController, actor: Int, onManage: (Int) -> Unit) {
    val s = game.state
    val me = s.players[actor]
    val sp = Board.spaces[me.position]
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.widthIn(max = 320.dp)) {
        T("${me.name}, möchtest du kaufen?", 18.sp, FontWeight.Bold, align = TextAlign.Center)
        DeedView(sp, 260.dp)
        T("Dein Bargeld: ${Money.s(me.cash)}", 14.sp, FontWeight.Medium, Color.White.copy(alpha = 0.8f))
        PrimaryButton({ game.submit(GameAction.Buy, actor) }, enabled = me.cash >= sp.price) { LabelContent("Kaufen für ${Money.s(sp.price)}", null, 20.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton({ game.submit(GameAction.DeclineBuy, actor) }, Modifier.weight(1f), compact = true) {
                LabelContent(if (s.rules.auctions) "Versteigern" else "Verzichten", null, 15.sp, FontWeight.SemiBold)
            }
            if (me.cash < sp.price) {
                GlassButton({ onManage(actor) }, Modifier.weight(1f), compact = true) { LabelContent("Geld beschaffen", null, 15.sp, FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun AuctionCard(game: GameController, auction: AuctionState, actor: Int) {
    val s = game.state
    val me = s.players[actor]
    val sp = Board.spaces[auction.space]
    val bid by animateIntAsState(auction.highBid, tween(300), label = "bid")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 320.dp)) {
        IconLabel("Versteigerung", Icons.Filled.Gavel, 20.sp, FontWeight.ExtraBold, iconColor = Theme.gold)
        DeedView(sp, 230.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T(auction.highBidder?.let { "Höchstgebot: ${s.players[it].name}" } ?: "Noch kein Gebot", 13.sp, FontWeight.Medium, Color.White.copy(alpha = 0.75f))
            T(Money.s(bid), 34.sp, FontWeight.Black, Theme.gold)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TokenView(me, 24.dp)
            T("${me.name}, dein Gebot? (Bargeld ${Money.s(me.cash)})", 13.sp, FontWeight.SemiBold)
        }
        for (row in listOf(listOf(10, 20, 50), listOf(100, 200, 500))) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (inc in row) {
                    val amount = auction.highBid + inc
                    GlassButton({ game.submit(GameAction.Bid(amount), actor) }, Modifier.weight(1f), enabled = amount <= me.cash, compact = true) {
                        LabelContent("+$inc", null, 15.sp, FontWeight.SemiBold)
                    }
                }
            }
        }
        PrimaryButton({ game.submit(GameAction.FoldAuction, actor) }, compact = true, tint = Theme.grayGradient) { LabelContent("Passen", null, 16.sp) }
    }
}

@Composable
private fun DebtCard(game: GameController, actor: Int, onManage: (Int) -> Unit) {
    val s = game.state
    val me = s.players[actor]
    val creditor = s.debtCreditor?.let { s.players[it].name } ?: "die Bank"
    var confirm by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.widthIn(max = 320.dp)) {
        Icon(Icons.Filled.Warning, null, tint = Theme.orange, modifier = Modifier.size(40.dp))
        T("Zahlung fällig", 22.sp, FontWeight.ExtraBold)
        T("${me.name}, du schuldest $creditor", 15.sp, FontWeight.Medium, Color.White.copy(alpha = 0.85f), align = TextAlign.Center)
        T(Money.s(s.debtOwed), 38.sp, FontWeight.Black, Theme.negative)
        T("Dein Bargeld: ${Money.s(me.cash)}", 14.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.85f))
        PrimaryButton({ game.submit(GameAction.SettleDebt, actor) }, enabled = me.cash >= s.debtOwed) { LabelContent("Bezahlen", null, 20.sp) }
        GlassButton({ onManage(actor) }, compact = true) { LabelContent("Hypotheken & Gebäude", Icons.Filled.Home, 15.sp, FontWeight.SemiBold) }
        GlassButton({ confirm = true }, compact = true) { LabelContent("Aufgeben (Bankrott)", null, 15.sp, FontWeight.SemiBold, Theme.negative) }
    }
    if (confirm) ConfirmDialog("Wirklich aufgeben?", "Bankrott erklären", { game.submit(GameAction.DeclareBankruptcy, actor) }, { confirm = false })
}

@Composable
fun OfferLine(ids: List<Int>, cash: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (cash > 0) IconLabel(Money.s(cash), Icons.Filled.Payments, 14.sp, FontWeight.Bold, Theme.gold)
        for (id in ids) {
            val sp = Board.spaces[id]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp, 16.dp).clip(RoundedCornerShape(2.dp)).background(sp.chipColor()))
                T(sp.name, 13.sp, FontWeight.Medium, maxLines = 1)
            }
        }
        if (ids.isEmpty() && cash == 0) T("nichts", 13.sp, color = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
private fun IncomingTradeCard(game: GameController, offer: TradeOffer, actor: Int) {
    val s = game.state
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.widthIn(max = 360.dp)) {
        Icon(Icons.Filled.SwapHorizontalCircle, null, tint = Theme.gold, modifier = Modifier.size(40.dp))
        T("Tauschangebot", 22.sp, FontWeight.ExtraBold)
        T("${s.players[offer.from].name} bietet ${s.players[actor].name} einen Tausch an", 14.sp, color = Color.White.copy(alpha = 0.85f), align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).panel(14.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("Du erhältst", 12.sp, FontWeight.Bold, Theme.positive)
                OfferLine(offer.giveProps, offer.giveCash)
            }
            Column(Modifier.weight(1f).panel(14.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("Du gibst", 12.sp, FontWeight.Bold, Theme.negative)
                OfferLine(offer.wantProps, offer.wantCash)
            }
        }
        PrimaryButton({ game.submit(GameAction.AcceptTrade, actor) }, enabled = s.validTrade(offer)) { LabelContent("Annehmen", null, 20.sp) }
        GlassButton({ game.submit(GameAction.RejectTrade, actor) }, compact = true) { LabelContent("Ablehnen", null, 15.sp, FontWeight.SemiBold) }
    }
}

// MARK: - Karte

@Composable
fun CardPopupView(popup: CardPopup, game: GameController) {
    val color = if (popup.chance) Theme.orange else Theme.blue
    val flip = remember(popup.id) { Animatable(90f) }
    LaunchedEffect(popup.id) { flip.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)) }
    Box(Modifier.fillMaxSize()) {
        Dim { game.dismissCard() }
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 320.dp)
                .graphicsLayer { rotationY = flip.value; cameraDistance = 12 * density }
                .shadow(20.dp, shape).clip(shape).background(Theme.paper).border(2.dp, Theme.ink, shape)
                .clickable(remember { MutableInteractionSource() }, null) { game.dismissCard() },
        ) {
            Row(
                Modifier.fillMaxWidth().background(color).padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (popup.chance) Icons.Filled.QuestionMark else Icons.Filled.AccountBalance, null, tint = Color.White, modifier = Modifier.size(28.dp))
                T(if (popup.chance) "CHANCE" else "KANZLEI", 24.sp, FontWeight.Black, letterSpacing = 2.sp)
            }
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                T(popup.text, 18.sp, FontWeight.SemiBold, Theme.ink, align = TextAlign.Center, family = FontFamily.Serif)
                T("Tippen zum Fortfahren", 11.sp, FontWeight.Medium, Theme.ink.copy(alpha = 0.45f))
            }
        }
    }
}

// MARK: - Sieg

private class Piece(val x: Float, val speed: Float, val size: Float, val hue: Float, val spin: Float, val phase: Float)

@Composable
fun ConfettiView() {
    val pieces = remember {
        List(70) {
            Piece(Random.nextFloat(), 0.12f + Random.nextFloat() * 0.18f, 6f + Random.nextFloat() * 6f, Random.nextFloat() * 360f, -4f + Random.nextFloat() * 8f, Random.nextFloat())
        }
    }
    var t by remember { mutableStateOf(0.0) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9 }
    }
    Canvas(Modifier.fillMaxSize()) {
        val d = density
        for (p in pieces) {
            val progress = ((t * p.speed + p.phase) % 1.0).toFloat()
            val x = p.x * size.width + sin(t * 2 + p.phase * 10).toFloat() * 18 * d
            val y = progress * (size.height + 40 * d) - 20 * d
            rotate((t * p.spin * 57.3).toFloat(), Offset(x, y)) {
                drawRect(Color.hsv(p.hue, 0.8f, 1f), Offset(x - p.size * d / 2, y - p.size * d / 4), Size(p.size * d, p.size * d / 2))
            }
        }
    }
}

@Composable
fun WinOverlay(game: GameController, onExit: () -> Unit) {
    val s = game.state
    val w = s.winner ?: return
    Box(Modifier.fillMaxSize()) {
        Dim()
        ConfettiView()
        Column(
            Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("🏆", fontSize = 64.sp)
            TokenView(s.players[w], 90.dp)
            T("${s.players[w].name} gewinnt!", 30.sp, FontWeight.Black, align = TextAlign.Center)
            T("Vermögen: ${Money.s(s.players[w].cash)} und ${s.ownedBy(w).size} Grundstücke", 15.sp, FontWeight.Medium, Color.White.copy(alpha = 0.8f), align = TextAlign.Center)
            PrimaryButton(onExit, Modifier.widthIn(max = 300.dp).padding(top = 10.dp)) { LabelContent("Zurück zum Menü", null, 20.sp) }
        }
    }
}
