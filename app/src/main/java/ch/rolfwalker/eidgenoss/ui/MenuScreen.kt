package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import ch.rolfwalker.eidgenoss.model.Phase
import androidx.activity.compose.BackHandler
import ch.rolfwalker.eidgenoss.update.Updater
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.material.icons.filled.SystemUpdate

@Composable
fun RootView(app: AppModel) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedContent(
            targetState = app.screen,
            transitionSpec = {
                val slide = targetState !is Screen.Menu && targetState !is Screen.Game
                if (slide) (slideInHorizontally { it } + fadeIn()) togetherWith fadeOut(tween(200))
                else fadeIn(tween(300)) togetherWith fadeOut(tween(300))
            },
            contentKey = { it::class },
            label = "screen",
        ) { screen ->
            when (screen) {
                Screen.Menu -> MenuScreen(app)
                is Screen.Setup -> SetupScreen(app, screen.mode)
                Screen.HostLobby -> HostLobbyScreen(app)
                Screen.JoinLobby -> JoinLobbyScreen(app)
                Screen.Online -> OnlineScreen(app)
                Screen.Game -> app.game?.let { g ->
                    val hub = app.online
                    val notice = when {
                        hub == null || g.state.phase == Phase.GAME_OVER || g.connectionLost -> null
                        hub.reconnecting -> "Verbindung unterbrochen, verbinde neu …"
                        hub.awayNames.isNotEmpty() -> "Verbindung zu ${hub.awayNames.joinToString()} unterbrochen …"
                        else -> null
                    }
                    GameScreen(g, onExit = { app.goMenu() }, notice = notice)
                }
            }
        }
    }
}

@Composable
fun MenuScreen(app: AppModel) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    var permissionFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    val appear = remember { Animatable(0f) }
    val ctx = LocalContext.current
    // Beim Öffnen des Menüs (auch nach der Rückkehr in die App) nach einer neuen Version suchen
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { Updater.check(ctx) } }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)) }

    Box(Modifier.fillMaxSize()) {
        MenuBackground()
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            CenteredScroll(maxWidth = 640.dp, padding = 24.dp) {
                Spacer(Modifier.height(10.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.graphicsLayer { translationY = (1 - appear.value) * 20 * density; alpha = appear.value },
                ) {
                    Box(Modifier.scale(0.6f + 0.4f * appear.value)) { SwissEmblem(96.dp) }
                    T(
                        "EIDGENOSS", 46.sp, FontWeight.Black, Color.White, letterSpacing = 3.sp, maxLines = 1,
                        modifier = Modifier.shadow(0.dp),
                    )
                    T("Das Handelsspiel der Schweiz", 16.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.7f))
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.widthInMax(430.dp).fillMaxWidth()
                        .graphicsLayer { translationY = (1 - appear.value) * 30 * density; alpha = appear.value },
                ) {
                    val update = (Updater.state as? Updater.State.Available)?.release
                    if (update != null) {
                        GlassButton({ showSettings = true }) {
                            LabelContent("Update ${update.tag.removePrefix("v")} verfügbar", Icons.Filled.SystemUpdate, 16.sp, FontWeight.Bold, Theme.gold)
                        }
                    }
                    app.saved?.let { g ->
                        PrimaryButton({ app.resume() }, tint = Theme.goldGradient) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LabelContent("Spiel fortsetzen", Icons.Filled.PlayArrow, 20.sp)
                                }
                                T("${g.state.alive.size} Spieler · Zug ${g.state.turnNumber}", 12.sp, FontWeight.Medium, Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }
                    PrimaryButton({ app.screen = Screen.Setup(SetupMode.SOLO) }) { LabelContent("Gegen Computer", Icons.Filled.Memory, 20.sp) }
                    GlassButton({ app.screen = Screen.Setup(SetupMode.HOTSEAT) }) { LabelContent("Mehrspieler an einem Gerät", Icons.Filled.People, 18.sp, FontWeight.SemiBold) }
                    GlassButton({ app.openOnline() }) { LabelContent("Online mit Familie und Freunden", Icons.Filled.Public, 18.sp, FontWeight.SemiBold) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassButton({ permissionFor = { app.openHostLobby() } }, Modifier.weight(1f)) {
                            LabelContent("Erstellen", Icons.Filled.WifiTethering, 18.sp, FontWeight.SemiBold)
                        }
                        GlassButton({ permissionFor = { app.openJoinLobby() } }, Modifier.weight(1f)) {
                            LabelContent("Beitreten", Icons.Filled.PersonAdd, 18.sp, FontWeight.SemiBold)
                        }
                    }
                    T("Erstellen/Beitreten: Nearby über WLAN oder Bluetooth", 12.sp, color = Color.White.copy(alpha = 0.5f), align = TextAlign.Center)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.alpha(appear.value)) {
                    Row(Modifier.clickable { showRules = true }.padding(6.dp)) {
                        IconLabel("Spielregeln", Icons.AutoMirrored.Filled.MenuBook, 15.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.8f))
                    }
                    Row(Modifier.clickable { showSettings = true }.padding(6.dp)) {
                        IconLabel("Einstellungen", Icons.Filled.Settings, 15.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.8f))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
    if (showSettings) AppSheet(onDismiss = { showSettings = false }) { SettingsContent(app) { showSettings = false } }
    if (showRules) AppSheet(onDismiss = { showRules = false }, full = true) { RulesContent { showRules = false } }
    permissionFor?.let { action ->
        NearbyPermissionGate(onGranted = { permissionFor = null; action() }, onDenied = { permissionFor = null })
    }
}

@Composable
fun SettingsContent(app: AppModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf(app.playerName) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp).imePadding(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        T("Einstellungen", 26.sp, FontWeight.Black)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T("Dein Name", 13.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.7f))
            AppTextField(name, { name = it; app.playerName = it }, "Name", Modifier.fillMaxWidth().panel(12.dp).padding(12.dp))
        }
        SettingsToggles()
        UpdateSection()
        PrimaryButton(onDone) { LabelContent("Fertig", null, 20.sp) }
    }
}

@Composable
fun AppTextField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, size: Int = 17, keyboardCode: Boolean = false) {
    Box(modifier) {
        if (value.isEmpty()) T(placeholder, size.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.35f))
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = size.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(Theme.gold),
            keyboardOptions = if (keyboardCode) {
                KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii)
            } else {
                KeyboardOptions.Default
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun SettingsToggles() {
    val ctx = LocalContext.current
    val prefs = remember { SoundEngine.prefs(ctx) }
    var sfx by remember { mutableStateOf(prefs.getBoolean("sfx", true)) }
    var music by remember { mutableStateOf(prefs.getBoolean("music", true)) }
    var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    Column(Modifier.fillMaxWidth().panel(16.dp)) {
        ToggleRow("Soundeffekte", Icons.AutoMirrored.Filled.VolumeUp, sfx) { sfx = it; prefs.edit().putBoolean("sfx", it).apply() }
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        ToggleRow("Musik", Icons.Filled.MusicNote, music) {
            music = it; prefs.edit().putBoolean("music", it).commit(); SoundEngine.refreshMusic()
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        ToggleRow("Haptik", Icons.Filled.Vibration, haptics) { haptics = it; prefs.edit().putBoolean("haptics", it).apply() }
    }
}

@Composable
fun ToggleRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, value: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.padding(end = 12.dp))
        }
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, FontWeight.Medium)
            if (detail != null) T(detail, 12.sp, color = Color.White.copy(alpha = 0.6f))
        }
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Theme.red, checkedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.15f)),
        )
    }
}

private val rulesText = listOf(
    "Ziel" to "Werde das reichste Mitglied der Eidgenossenschaft. Wer als Letzter nicht bankrott ist, gewinnt.",
    "Spielzug" to "Würfle und ziehe deine Figur. Bei einem Pasch würfelst du nochmals – dreimal hintereinander führt ins Gefängnis.",
    "Grundstücke" to "Landest du auf einem freien Grundstück, kannst du es kaufen. Verzichtest du, wird es versteigert. Auf fremden Grundstücken zahlst du Miete.",
    "Farbgruppen" to "Besitzt du alle Grundstücke einer Farbe, verdoppelt sich die Grundmiete und du darfst Häuser bauen – gleichmässig verteilt. Vier Häuser und ein weiteres Haus ergeben ein Hotel.",
    "Bahnen und Werke" to "Je mehr Bahnen du besitzt, desto höher die Miete. Bei Werken zählt die Augenzahl: das 4-Fache, mit beiden Werken das 10-Fache.",
    "Chance und Kanzlei" to "Ziehe eine Karte und befolge sie. Eine Befreiungskarte darfst du behalten.",
    "Gefängnis" to "Du kommst frei mit einem Pasch (drei Versuche), mit Fr. 50 oder mit einer Befreiungskarte. Mieten kassierst du auch im Gefängnis.",
    "Hypotheken" to "Gebäude kannst du zur Hälfte des Preises zurückverkaufen, Grundstücke für den halben Kaufpreis verpfänden. Die Ablösung kostet 10 % mehr.",
    "Handeln" to "Mit anderen Spielern kannst du Grundstücke und Geld tauschen – Gebäude müssen vorher verkauft werden.",
    "Bankrott" to "Kannst du eine Schuld nicht begleichen, bist du ausgeschieden. Dein Besitz geht an den Gläubiger oder zurück an die Bank.",
)

@Composable
fun RulesContent(onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        T("Spielregeln", 26.sp, FontWeight.Black)
        for ((title, body) in rulesText) {
            Column(Modifier.fillMaxWidth().panel(14.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T(title, 15.sp, FontWeight.ExtraBold, Theme.gold)
                T(body, 14.sp, color = Color.White.copy(alpha = 0.9f))
            }
        }
        PrimaryButton(onClose, Modifier.padding(top = 8.dp)) { LabelContent("Schliessen", null, 20.sp) }
    }
}

/** Zurück-Taste im Menü-Stapel: Unterseiten führen zurück ins Menü. */
@Composable
fun BackToMenu(app: AppModel) {
    BackHandler { app.goMenu() }
}

@Composable
fun HeaderBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SquareIconButton(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "Zurück", onBack)
        T(title, 22.sp, FontWeight.Black, align = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
        Spacer(Modifier.padding(21.dp))
    }
}

@Suppress("unused")
private val unusedShape = RoundedCornerShape(0.dp)
