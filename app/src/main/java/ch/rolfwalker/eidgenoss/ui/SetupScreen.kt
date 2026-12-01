package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.model.Difficulty
import ch.rolfwalker.eidgenoss.model.HouseRules
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Tokens

@Composable
fun TokenPicker(selection: Int, onSelect: (Int) -> Unit, taken: Set<Int> = emptySet(), size: Dp = 46.dp) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp, horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in Tokens.emoji.indices) {
            val isTaken = taken.contains(i) && i != selection
            val sel = selection == i
            Box(
                Modifier.size(size).alpha(if (isTaken) 0.25f else 1f).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (sel) 0.25f else 0.08f))
                    .border(if (sel) 2.5.dp else 1.dp, if (sel) Theme.gold else Color.White.copy(alpha = 0.15f), CircleShape)
                    .clickable(enabled = !isTaken) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) { Text(Tokens.emoji[i], fontSize = (size * 0.5f).fs()) }
        }
    }
}

/** Segment-Auswahl im iOS-Stil. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.1f)).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (o in options) {
            val sel = o == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                    .background(if (sel) Color.White.copy(alpha = 0.28f) else Color.Transparent)
                    .clickable { onSelect(o) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { label(o) }
        }
    }
}

@Composable
fun TextSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Segmented(options.indices.toList(), selected, onSelect, modifier) { T(options[it], 13.sp, FontWeight.SemiBold, maxLines = 1) }
}

@Composable
fun SetupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().panel(18.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionTitle(title)
        content()
    }
}

@Composable
fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.1f)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clickable(enabled = value > range.first) { onChange(value - 1) }.padding(horizontal = 18.dp, vertical = 6.dp)) {
            T("−", 20.sp, FontWeight.Bold, Color.White.copy(alpha = if (value > range.first) 1f else 0.3f))
        }
        Box(Modifier.width(1.dp).size(1.dp, 20.dp).background(Color.White.copy(alpha = 0.2f)))
        Box(Modifier.clickable(enabled = value < range.last) { onChange(value + 1) }.padding(horizontal = 18.dp, vertical = 6.dp)) {
            T("+", 20.sp, FontWeight.Bold, Color.White.copy(alpha = if (value < range.last) 1f else 0.3f))
        }
    }
}

private class SeatState(id: Int, name: String, token: Int, isAI: Boolean) {
    val id = id
    var name by mutableStateOf(name)
    var token by mutableIntStateOf(token)
    var isAI by mutableStateOf(isAI)
    fun toSetup() = SeatSetup(id, name, token, isAI)
}

private val difficultyHints = listOf(
    "Kauft vorsichtig, baut selten und handelt nicht.",
    "Solide Gegner mit gelegentlichem Tauschhandel.",
    "Aggressiv: baut früh, bietet hoch und jagt Monopole.",
)

@Composable
fun SetupScreen(app: AppModel, mode: SetupMode) {
    BackToMenu(app)
    val seats = remember {
        mutableStateListOf<SeatState>().apply {
            if (mode == SetupMode.SOLO) add(SeatState(0, app.playerName, 0, false))
            else { add(SeatState(0, app.playerName, 0, false)); add(SeatState(1, "", 1, false)) }
        }
    }
    var opponents by rememberSaveable { mutableIntStateOf(2) }
    var level by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }

    fun start() {
        val final = seats.map { it.toSetup() }.toMutableList()
        if (mode == SetupMode.SOLO) {
            val used = mutableSetOf(final[0].token)
            val names = Tokens.aiNames.shuffled().toMutableList()
            for (i in 0 until opponents) {
                val tok = Tokens.emoji.indices.shuffled().firstOrNull { !used.contains(it) } ?: 0
                used.add(tok)
                final.add(SeatSetup(i + 1, names.removeAt(0), tok, true))
            }
        } else {
            val names = Tokens.aiNames.shuffled().toMutableList()
            for (i in final.indices) if (final[i].isAI && final[i].name.isEmpty()) final[i] = final[i].copy(name = names.removeAt(0))
            if (final.all { it.isAI }) final[0] = final[0].copy(isAI = false)
        }
        if (mode == SetupMode.SOLO && final[0].name.isEmpty()) final[0] = final[0].copy(name = "Du")
        app.startLocal(final, level)
    }

    Box(Modifier.fillMaxSize()) {
        TableBackground()
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            CenteredScroll {
                HeaderBar(if (mode == SetupMode.SOLO) "Gegen Computer" else "Am selben Gerät") { app.screen = Screen.Menu }
                if (mode == SetupMode.SOLO) {
                    val me = seats[0]
                    SetupCard("Dein Name") {
                        AppTextField(me.name, { me.name = it; app.playerName = it }, "Name",
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).padding(12.dp), 18)
                    }
                    SetupCard("Deine Figur") { TokenPicker(me.token, { me.token = it }) }
                    SetupCard("Computergegner") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("$opponents", 28.sp, FontWeight.Black, Theme.gold, Modifier.width(40.dp))
                            Spacer(Modifier.weight(1f))
                            Stepper(opponents, 1..5) { opponents = it }
                        }
                    }
                    SetupCard("Schwierigkeit") {
                        Segmented(Difficulty.entries, level, { level = it }) { T(it.label, 13.sp, FontWeight.SemiBold) }
                        T(difficultyHints[level.ordinal], 12.sp, color = Color.White.copy(alpha = 0.6f))
                    }
                } else {
                    seats.forEachIndexed { idx, seat ->
                        Column(Modifier.fillMaxWidth().panel(16.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(Tokens.emoji[seat.token], fontSize = 28.sp)
                                AppTextField(seat.name, { seat.name = it }, if (seat.isAI) "Computer" else "Spieler ${idx + 1}", Modifier.weight(1f))
                                Segmented(listOf(false, true), seat.isAI, { seat.isAI = it }, Modifier.width(100.dp)) {
                                    Icon(if (it) Icons.Filled.Memory else Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                if (seats.size > 2) {
                                    Icon(
                                        Icons.Filled.RemoveCircle, "Entfernen", tint = Color.White.copy(alpha = 0.5f),
                                        modifier = Modifier.clip(CircleShape).clickable { seats.remove(seat) },
                                    )
                                }
                            }
                            TokenPicker(seat.token, { seat.token = it }, seats.map { it.token }.toSet(), 38.dp)
                        }
                    }
                    if (seats.size < 6) {
                        GlassButton({
                            val used = seats.map { it.token }.toSet()
                            val tok = Tokens.emoji.indices.firstOrNull { !used.contains(it) } ?: 0
                            seats.add(SeatState((seats.maxOfOrNull { it.id } ?: 0) + 1, "", tok, false))
                        }, compact = true) { LabelContent("Spieler hinzufügen", Icons.Filled.Add, 15.sp, FontWeight.SemiBold) }
                    }
                    SetupCard("Schwierigkeit der Computergegner") {
                        Segmented(Difficulty.entries, level, { level = it }) { T(it.label, 13.sp, FontWeight.SemiBold) }
                    }
                }
                HouseRulesCard(app.houseRules) { app.updateHouseRules(it) }
                PrimaryButton(::start, Modifier.padding(top = 6.dp)) { LabelContent("Spiel starten", Icons.Filled.PlayArrow, 20.sp) }
            }
        }
    }
}

/** Hausregeln-Karte für Setup und Lobby. */
@Composable
fun HouseRulesCard(rules: HouseRules, onChange: (HouseRules) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Column(Modifier.fillMaxWidth().panel(18.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            IconLabel("Hausregeln", Icons.Filled.Tune, 16.sp, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            T(if (rules.isDefault) "Klassisch" else "${rules.summary.size} angepasst", 13.sp, FontWeight.SemiBold, Theme.gold)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.rotate(rot))
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RulePicker("Startkapital", listOf(1000, 1500, 2000, 3000), rules.startCash, { Money.n(it) }) { onChange(rules.copy(startCash = it)) }
                RulePicker("Bonus bei Los", listOf(200, 300, 400), rules.goBonus, { Money.n(it) }) { onChange(rules.copy(goBonus = it)) }
                RulePicker("Rundenlimit", listOf(0, 30, 60, 100), rules.roundLimit, { if (it == 0) "Aus" else "$it" }) { onChange(rules.copy(roundLimit = it)) }
                if (rules.roundLimit > 0) {
                    T("Nach ${rules.roundLimit} Runden gewinnt, wer das grösste Vermögen hat.", 12.sp, color = Color.White.copy(alpha = 0.6f))
                }
                Box(Modifier.padding(horizontal = (-16).dp.coerceAtLeast(0.dp))) {
                    Column {
                        RuleToggle("Parkplatz-Jackpot", "Steuern und Bussen sammeln sich auf «Freier Parkplatz».", rules.jackpot) { onChange(rules.copy(jackpot = it)) }
                        RuleToggle("Versteigerungen", "Nicht gekaufte Grundstücke werden versteigert.", rules.auctions) { onChange(rules.copy(auctions = it)) }
                    }
                }
                if (!rules.isDefault) {
                    T("Auf klassisch zurücksetzen", 13.sp, FontWeight.SemiBold, Theme.gold, Modifier.clickable { onChange(HouseRules()) }.padding(vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun RulePicker(title: String, values: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T(title, 13.sp, FontWeight.Bold, Color.White.copy(alpha = 0.65f))
        Segmented(values, selected, onSelect) { T(label(it), 13.sp, FontWeight.SemiBold, maxLines = 1, align = TextAlign.Center) }
    }
}

@Composable
private fun RuleToggle(title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 15.sp, FontWeight.SemiBold)
            T(detail, 12.sp, color = Color.White.copy(alpha = 0.6f))
        }
        androidx.compose.material3.Switch(
            checked = value, onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Theme.red, checkedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.15f)),
        )
    }
}

@Suppress("unused") private val unusedIcon: ImageVector? = null
