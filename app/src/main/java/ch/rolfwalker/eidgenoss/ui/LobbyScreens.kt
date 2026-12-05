package ch.rolfwalker.eidgenoss.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.model.Difficulty
import ch.rolfwalker.eidgenoss.model.Tokens
import ch.rolfwalker.eidgenoss.net.HubService
import ch.rolfwalker.eidgenoss.net.LobbySeat

@Composable
fun Spinner() = CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))

@Composable
fun SeatRow(seat: LobbySeat) {
    Row(Modifier.fillMaxWidth().panel(14.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Tokens.emoji[seat.token % Tokens.emoji.size], fontSize = 28.sp)
        Column(Modifier.weight(1f)) {
            T(seat.name, 17.sp, FontWeight.Bold, maxLines = 1)
            T(when (seat.kind) { "host" -> "Gastgeber"; "ai" -> "Computer"; else -> "Mitspieler" }, 12.sp, color = Color.White.copy(alpha = 0.6f))
        }
        Icon(if (seat.kind == "ai") Icons.Filled.Memory else Icons.Filled.Person, null, tint = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
private fun StatusPanel(text: String, spinning: Boolean, icon: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().panel(14.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (spinning) Spinner() else icon?.invoke()
        T(text, 14.sp, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun ScreenFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        TableBackground()
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content() }
    }
}

@Composable
fun HostLobbyScreen(app: AppModel) {
    BackToMenu(app)
    @Suppress("UNUSED_VARIABLE") val v = app.lobbyVersion
    val seats = app.lobbySeats()
    val online = app.online
    LaunchedEffect(app.transport?.peerList?.size) { app.broadcastLobby() }
    ScreenFrame {
        CenteredScroll {
            HeaderBar("Spiel erstellen") { app.goMenu() }
            if (online != null) {
                Column(Modifier.fillMaxWidth().panel(14.dp).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("Raum-Code", 13.sp, FontWeight.Bold, Theme.gold)
                    T(online.roomCode?.chunked(3)?.joinToString(" ") ?: "…", 40.sp, FontWeight.Black, letterSpacing = 4.sp, family = FontFamily.Monospace)
                    T("Gib diesen Code an Familie und Freunde weiter. Du bist Gastgeber und startest das Spiel.", 13.sp, color = Color.White.copy(alpha = 0.75f), align = TextAlign.Center)
                }
            } else {
                StatusPanel("Andere Geräte in der Nähe können jetzt „Beitreten“ wählen.", spinning = true)
            }
            SetupCard("Deine Figur") { TokenPicker(app.hostToken, { app.hostToken = it; app.broadcastLobby() }) }
            for (s in seats) SeatRow(s)
            Column(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Computergegner", 15.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    T("${seats.count { it.kind == "ai" }}", 20.sp, FontWeight.Black, Theme.gold, Modifier.padding(end = 10.dp))
                    Stepper(app.hostAICount, 0..5) { app.hostAICount = it.coerceIn(0, 5); app.broadcastLobby() }
                }
                Segmented(Difficulty.entries, app.hostLevel, { app.hostLevel = it }) { T(it.label, 13.sp, FontWeight.SemiBold) }
            }
            HouseRulesCard(app.houseRules) { app.updateHouseRules(it) }
            PrimaryButton({ app.startHosted() }, enabled = seats.size >= 2) {
                LabelContent(if (seats.size < 2) "Mindestens 2 Spieler nötig" else "Spiel starten", Icons.Filled.PlayArrow, 20.sp)
            }
        }
    }
}

@Composable
fun JoinLobbyScreen(app: AppModel) {
    BackToMenu(app)
    val net = app.net
    ScreenFrame {
        CenteredScroll {
            HeaderBar("Spiel beitreten") { app.goMenu() }
            if (net != null && net.connected.isEmpty()) {
                StatusPanel(if (net.joining) net.statusText else "Suche Spiele in der Nähe …", spinning = true)
                for (h in net.foundHosts) {
                    PrimaryButton({ net.join(h) }, enabled = !net.joining, compact = true) {
                        Icon(Icons.Filled.WifiTethering, null, tint = Color.White)
                        T(h.name, 18.sp, FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                        T("Beitreten", 14.sp, FontWeight.SemiBold)
                    }
                }
                if (net.foundHosts.isEmpty()) {
                    T(
                        "Noch kein Spiel gefunden. Der Gastgeber muss „Spiel erstellen“ gewählt haben; beide Geräte brauchen WLAN oder Bluetooth.",
                        13.sp, color = Color.White.copy(alpha = 0.6f), align = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
                    )
                } else if (!net.joining && net.statusText.startsWith("Verbindung")) {
                    T(net.statusText, 13.sp, color = Theme.negative, align = TextAlign.Center)
                }
            } else if (net != null) {
                StatusPanel("Verbunden – warte auf den Start durch den Gastgeber …", spinning = false) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Theme.positive)
                }
                for (s in app.remoteLobby) SeatRow(s)
            }
        }
    }
}

@Composable
fun OnlineScreen(app: AppModel) {
    BackToMenu(app)
    val svc = app.online
    var code by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(app.playerName) }
    ScreenFrame {
        CenteredScroll {
            HeaderBar("Online spielen") { app.goMenu() }
            if (svc == null) return@CenteredScroll
            if (svc.joined && !svc.isHost) {
                StatusPanel(
                    if (svc.reconnecting) svc.statusText else "Verbunden mit Raum ${svc.roomCode} – warte auf den Start durch den Gastgeber …",
                    spinning = svc.reconnecting,
                ) { Icon(Icons.Filled.CheckCircle, null, tint = Theme.positive) }
                if (app.remoteLobby.isNotEmpty()) for (s in app.remoteLobby) SeatRow(s)
                else for (p in svc.visiblePeers) SeatRow(LobbySeat(0, p.name, 0, "host"))
            } else {
                StatusPanel(svc.statusText, spinning = svc.busy) {
                    Icon(Icons.Filled.SportsEsports, null, tint = Theme.gold)
                }
                SetupCard("Dein Name") {
                    AppTextField(name, { name = it.take(20); app.playerName = name }, "Name", Modifier.fillMaxWidth().panel(12.dp).padding(12.dp))
                }
                PrimaryButton({ app.createOnlineRoom() }, enabled = !svc.busy) {
                    LabelContent("Raum eröffnen", Icons.Filled.GroupAdd, 20.sp)
                }
                Column(Modifier.fillMaxWidth().panel(16.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Mit Code beitreten")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppTextField(
                            code,
                            { code = it.uppercase().filter { c -> c in HubService.CODE_ALPHABET }.take(HubService.CODE_LENGTH) },
                            "Code", Modifier.weight(1f).panel(12.dp).padding(12.dp), 22, keyboardCode = true,
                        )
                        GlassButton({ app.joinOnlineRoom(code) }, enabled = code.length == HubService.CODE_LENGTH && !svc.busy, compact = true, fill = false) {
                            LabelContent("Beitreten", Icons.Filled.Login, 15.sp, FontWeight.SemiBold)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().panel(14.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("So funktioniert es", 13.sp, FontWeight.Bold, Theme.gold)
                    T(
                        "Eröffne einen Raum und gib den sechsstelligen Code an Familie oder Freunde weiter, oder tritt mit einem Code bei. " +
                            "Bis zu 6 Spieler machen mit, Computerspieler füllen auf. Alle brauchen Eidgenoss und müssen während der Partie online sein.",
                        13.sp, color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
            Spacer(Modifier.size(1.dp))
        }
    }
}
