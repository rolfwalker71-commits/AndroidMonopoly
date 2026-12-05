package ch.rolfwalker.eidgenoss.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase

@Composable
fun GameScreen(game: GameController, onExit: () -> Unit, notice: String? = null) {
    var spaceSel by rememberSaveable { mutableStateOf<Int?>(null) }
    var manage by rememberSaveable { mutableStateOf<Int?>(null) }
    var trade by rememberSaveable { mutableStateOf<Int?>(null) }
    var help by rememberSaveable { mutableStateOf<Int?>(null) }
    var showLog by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(game) {
        game.start()
        onDispose { }
    }
    LaunchedEffect(showMenu) { game.paused = showMenu }
    BackHandler { showMenu = true }

    val onManage: (Int) -> Unit = { manage = it }
    val onTrade: (Int) -> Unit = { trade = it }
    val onHelp: (Int) -> Unit = { help = it }
    val onSelect: (Int) -> Unit = { spaceSel = it }

    Box(Modifier.fillMaxSize()) {
        TableBackground()
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val W = maxWidth
            val H = maxHeight
            val landscape = W > H * 1.15f
            if (landscape) {
                val wide = W >= 1000.dp
                val side = if (wide) min(max(W * 0.32f, 400.dp), 460.dp) else min(max(W * 0.3f, 310.dp), 420.dp)
                val boardSize = max(200.dp, min(H - 20.dp, W - side - 36.dp))
                Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) { ZoomableBoard(game, boardSize, onSelect) }
                    Column(Modifier.width(side).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TopBar(game, { showMenu = true }, { showLog = true })
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PlayersList(game)
                            if (wide) InfoSidebar(game, onSelect)
                        }
                        ActionPanel(game, onManage, onTrade, onHelp)
                    }
                }
            } else {
                val boardSize = max(200.dp, min(W - 16.dp, H * 0.64f))
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { TopBar(game, { showMenu = true }, { showLog = true }) }
                    ZoomableBoard(game, boardSize, onSelect)
                    if (W >= 700.dp) {
                        Row(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PlayersList(game)
                                InfoSidebar(game, onSelect)
                            }
                            Column(Modifier.widthIn(max = 380.dp).weight(1f, fill = false)) {
                                ActionPanel(game, onManage, onTrade, onHelp)
                            }
                        }
                    } else {
                        PlayersStrip(game)
                        Box(Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp)) { ActionPanel(game, onManage, onTrade, onHelp) }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        val a = game.actor
        val s = game.state
        val needs = a != null && (s.trade?.to == a || s.phase == Phase.AUCTION || s.phase == Phase.BUY_DECISION || s.phase == Phase.DEBT)
        AnimatedVisibility(
            needs && manage == null && trade == null && help == null && game.cardPopup == null,
            enter = fadeIn(), exit = fadeOut(),
        ) {
            if (a != null) DecisionOverlay(game, a, onManage)
        }
        game.cardPopup?.let { CardPopupView(it, game) }
        if (notice != null) {
            Row(
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)
                    .widthIn(max = 520.dp).background(rgb(0.35, 0.22, 0.02), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Spinner()
                T(notice, 13.sp, FontWeight.SemiBold)
            }
        }
        if (s.phase == Phase.GAME_OVER && !game.busy) WinOverlay(game, onExit)
        if (game.connectionLost) {
            Box(Modifier.fillMaxSize()) {
                Dim()
                Column(
                    Modifier.align(Alignment.Center).padding(30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Filled.WifiOff, null, tint = Theme.orange, modifier = Modifier.size(40.dp))
                    T("Verbindung zum Gastgeber verloren", 20.sp, FontWeight.Bold)
                    PrimaryButton(onExit, Modifier.widthIn(max = 260.dp)) { LabelContent("Zum Menü", null, 20.sp) }
                }
            }
        }
    }

    spaceSel?.let { id -> AppSheet({ spaceSel = null }) { SpaceDetailContent(game, id) } }
    manage?.let { pid -> AppSheet({ manage = null }, full = true) { ManageContent(game, pid) { manage = null } } }
    trade?.let { pid -> AppSheet({ trade = null }, full = true) { TradeContent(game, pid) { trade = null } } }
    help?.let { pid -> AppSheet({ help = null }, full = true) { HelpContent(game, pid) { help = null } } }
    if (showLog) AppSheet({ showLog = false }) { LogContent(game) }
    if (showMenu) AppSheet({ showMenu = false }) { PauseContent(game, { showMenu = false }, { showMenu = false; onExit() }) }
}

@Composable
private fun TopBar(game: GameController, onMenu: () -> Unit, onLog: () -> Unit) {
    val s = game.state
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SquareIconButton(Icons.Filled.Menu, "Menü", onMenu)
        Column(Modifier.weight(1f)) {
            T("Eidgenoss", 16.sp, FontWeight.Black)
            T("Zug ${s.turnNumber} · ${s.alive.size} im Spiel", 11.sp, FontWeight.Medium, Color.White.copy(alpha = 0.65f), maxLines = 1)
        }
        if (s.pot > 0) IconLabel(Money.n(s.pot), Icons.Filled.LocalParking, 12.sp, FontWeight.Bold, Theme.gold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Home, null, tint = Color.Green, modifier = Modifier.size(12.dp))
            T("${s.housesLeft}", 12.sp, FontWeight.Bold, Color.White.copy(alpha = 0.85f))
            Icon(Icons.Filled.Apartment, null, tint = Color.Red, modifier = Modifier.size(12.dp))
            T("${s.hotelsLeft}", 12.sp, FontWeight.Bold, Color.White.copy(alpha = 0.85f))
        }
        SquareIconButton(Icons.AutoMirrored.Filled.ListAlt, "Protokoll", onLog)
    }
}
