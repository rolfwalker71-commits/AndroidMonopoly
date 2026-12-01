package ch.rolfwalker.eidgenoss.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as FixedColor
import ch.rolfwalker.eidgenoss.MainActivity
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.Tokens
import ch.rolfwalker.eidgenoss.model.netWorth
import ch.rolfwalker.eidgenoss.model.ownedBy
import ch.rolfwalker.eidgenoss.net.AppJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Spielstand für das Widget (wird von der App geschrieben). */
@Serializable
data class GameSnapshot(
    val updated: Long,
    val turn: Int,
    val currentID: Int,
    val lastLog: String,
    val finished: Boolean,
    val winnerName: String?,
    val entries: List<Entry>,
) {
    @Serializable
    data class Entry(
        val id: Int, val name: String, val emoji: String, val cash: Int, val worth: Int,
        val properties: Int, val bankrupt: Boolean, val isMe: Boolean,
    )

    val current: Entry? get() = entries.firstOrNull { it.id == currentID }
    val me: Entry? get() = entries.firstOrNull { it.isMe } ?: entries.firstOrNull()
    val ranking: List<Entry> get() = entries.sortedByDescending { it.worth }
}

object WidgetBridge {
    private const val PREFS = "widget"
    private const val KEY = "gameSnapshot"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending: Job? = null

    fun load(context: Context): GameSnapshot? = runCatching {
        val s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        AppJson.decodeFromString(GameSnapshot.serializer(), s)
    }.getOrNull()

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        refresh(context, immediate = true)
    }

    fun update(context: Context, state: GameState, localIDs: Set<Int>) {
        val me = meID(state, localIDs)
        val entries = state.players.map { p ->
            GameSnapshot.Entry(
                id = p.id, name = if (p.id == me) "Du" else p.name,
                emoji = Tokens.emoji[p.token % Tokens.emoji.size], cash = p.cash,
                worth = if (p.bankrupt) 0 else state.netWorth(p.id), properties = state.ownedBy(p.id).size,
                bankrupt = p.bankrupt, isMe = p.id == me,
            )
        }
        val snap = GameSnapshot(
            updated = System.currentTimeMillis(), turn = state.turnNumber, currentID = state.current,
            lastLog = state.log.lastOrNull() ?: "", finished = state.phase == Phase.GAME_OVER,
            winnerName = state.winner?.let { state.players[it].name }, entries = entries,
        )
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, AppJson.encodeToString(GameSnapshot.serializer(), snap)).apply()
        refresh(context, immediate = snap.finished)
    }

    /** Aktualisierungen drosseln: höchstens alle zwei Sekunden neu zeichnen. */
    private fun refresh(context: Context, immediate: Boolean) {
        val app = context.applicationContext
        if (!immediate && pending?.isActive == true) return
        pending?.cancel()
        pending = scope.launch {
            if (!immediate) delay(2000)
            runCatching { SpielstandWidget().updateAll(app) }
        }
    }

    private fun meID(s: GameState, localIDs: Set<Int>): Int {
        val humans = localIDs.filter { it in s.players.indices && !s.players[it].isAI }.sorted()
        if (humans.contains(s.current)) return s.current
        return humans.firstOrNull() ?: 0
    }
}

private val Gold = Color(0xFFE3BA54)
private val Felt = Color(0xFF0A2B29)
private val Red = Color(0xFFD62B1F)
private val TokenColors = listOf(
    Color(0xFFED4038), Color(0xFF3885F5), Color(0xFF33C26B), Color(0xFFFABD26), Color(0xFFA859E6), Color(0xFF1AC7CC),
)

private fun fixed(c: Color) = FixedColor(c)

class SpielstandWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(120.dp, 120.dp), DpSize(250.dp, 120.dp), DpSize(250.dp, 250.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetBridge.load(context)
        provideContent { Content(snap) }
    }

    @Composable
    private fun Content(snap: GameSnapshot?) {
        val size = LocalSize.current
        val context = androidx.glance.LocalContext.current
        val white = fixed(Color.White)
        val dim = fixed(Color.White.copy(alpha = 0.65f))
        Column(
            modifier = GlanceModifier.fillMaxSize().background(Felt).cornerRadius(18.dp).padding(12.dp)
                .clickable(actionStartActivity(Intent(context, MainActivity::class.java).setData(Uri.parse("eidgenoss://resume")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(22.dp).background(Red).cornerRadius(5.dp), contentAlignment = Alignment.Center) {
                    Text("✚", style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.width(6.dp))
                Text("EIDGENOSS", style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                if (snap != null && size.width >= 200.dp) {
                    Spacer(GlanceModifier.defaultWeight())
                    Text("Zug ${snap.turn}", style = TextStyle(color = dim, fontSize = 12.sp))
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            if (snap == null) {
                Text("Kein laufendes Spiel", style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                Text("Tippe, um eine Partie zu starten.", style = TextStyle(color = dim, fontSize = 12.sp))
                return@Column
            }
            if (snap.finished) {
                Text("🏆 ${snap.winnerName ?: ""} gewinnt!", style = TextStyle(color = fixed(Gold), fontSize = 15.sp, fontWeight = FontWeight.Bold))
            } else {
                val cur = snap.current
                Text(
                    if (cur?.isMe == true) "Du bist am Zug" else "${cur?.emoji ?: "🎲"} ${cur?.name ?: ""} ist am Zug",
                    style = TextStyle(color = if (cur?.isMe == true) fixed(Gold) else white, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            val me = snap.me
            if (size.width < 200.dp) {
                if (me != null) {
                    Spacer(GlanceModifier.height(6.dp))
                    Text(Money.s(me.cash), style = TextStyle(color = fixed(Gold), fontSize = 20.sp, fontWeight = FontWeight.Bold))
                    val rank = snap.ranking.indexOfFirst { it.id == me.id } + 1
                    Text("Rang $rank von ${snap.entries.count { !it.bankrupt }}", style = TextStyle(color = dim, fontSize = 12.sp))
                }
                return@Column
            }
            Spacer(GlanceModifier.height(6.dp))
            val rows = if (size.height >= 240.dp) snap.ranking else snap.ranking.take(3)
            rows.forEachIndexed { i, e ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", style = TextStyle(color = dim, fontSize = 12.sp))
                    Spacer(GlanceModifier.width(4.dp))
                    Box(
                        GlanceModifier.size(20.dp).background(TokenColors[e.id % TokenColors.size]).cornerRadius(10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(e.emoji, style = TextStyle(fontSize = 11.sp)) }
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        e.name, maxLines = 1,
                        style = TextStyle(color = if (e.isMe) fixed(Gold) else white, fontSize = 13.sp, fontWeight = if (e.isMe) FontWeight.Bold else FontWeight.Normal),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(
                        if (e.bankrupt) "bankrott" else Money.s(e.worth),
                        style = TextStyle(color = if (e.bankrupt) dim else white, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
            if (size.height >= 240.dp && snap.lastLog.isNotEmpty()) {
                Spacer(GlanceModifier.height(6.dp))
                Text(snap.lastLog, maxLines = 2, style = TextStyle(color = dim, fontSize = 12.sp))
            }
        }
    }
}

class SpielstandWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpielstandWidget()
}
