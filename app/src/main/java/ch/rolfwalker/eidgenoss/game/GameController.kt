package ch.rolfwalker.eidgenoss.game

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.eidgenoss.audio.SFX
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import ch.rolfwalker.eidgenoss.model.AI
import ch.rolfwalker.eidgenoss.model.Difficulty
import ch.rolfwalker.eidgenoss.model.EventKind
import ch.rolfwalker.eidgenoss.model.GameAction
import ch.rolfwalker.eidgenoss.model.GameEvent
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.Player
import ch.rolfwalker.eidgenoss.model.apply
import ch.rolfwalker.eidgenoss.net.AppJson
import ch.rolfwalker.eidgenoss.net.GameTransport
import ch.rolfwalker.eidgenoss.net.NetMessage
import ch.rolfwalker.eidgenoss.widget.WidgetBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random

enum class SessionRole { LOCAL, HOST, CLIENT }

data class CardPopup(val chance: Boolean, val text: String, val player: Int, val id: String = UUID.randomUUID().toString())

data class FloatingCash(val player: Int, val amount: Int, val id: String = UUID.randomUUID().toString())

@Serializable
data class SavedGame(val state: GameState, val localIDs: List<Int>, val level: Difficulty)

object SaveStore {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "savegame.json")

    fun save(context: Context, g: SavedGame) {
        runCatching {
            val f = file(context)
            val tmp = File(f.parentFile, "savegame.tmp")
            tmp.writeText(AppJson.encodeToString(SavedGame.serializer(), g))
            tmp.renameTo(f)
        }
    }

    fun load(context: Context): SavedGame? = runCatching {
        val g = AppJson.decodeFromString(SavedGame.serializer(), file(context).readText())
        if (g.state.phase == Phase.GAME_OVER) null else g
    }.getOrNull()

    fun clear(context: Context) { file(context).delete() }
}

class GameController(
    private val context: Context,
    initial: GameState,
    val role: SessionRole,
    var localIDs: Set<Int>,
    val level: Difficulty,
) {
    var state by mutableStateOf(initial)
        private set
    var transport: GameTransport? = null
    /** Wird nach jeder Änderung aufgerufen (Gastgeber online: Stand für die Serververwaltung). */
    var onChanged: ((GameState) -> Unit)? = null
    var peerSeats: MutableMap<String, Int> = mutableMapOf()

    // Darstellung
    val shownPos = mutableStateListOf<Int>().apply { addAll(initial.players.map { it.position }) }
    val shownCash = mutableStateListOf<Int>().apply { addAll(initial.players.map { it.cash }) }
    var diceFace by mutableStateOf(initial.dice)
    var rolling by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var cardPopup by mutableStateOf<CardPopup?>(null)
    val floats = mutableStateListOf<FloatingCash>()
    var connectionLost by mutableStateOf(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playedID = initial.events.lastOrNull()?.id ?: 0
    private var playing = false
    private var aiJob: Job? = null
    private var tradedTurn = -1
    private var started = false

    // MARK: Steuerung

    fun start() {
        if (started) return
        started = true
        SoundEngine.start(context)
        WidgetBridge.update(context, state, localIDs)
        if (role != SessionRole.CLIENT) startAI()
        if (role == SessionRole.HOST) transport?.broadcast(NetMessage.State(state))
    }

    fun stop() {
        aiJob?.cancel()
        aiJob = null
        scope.cancel()
    }

    /** Wer muss gerade handeln und wird von diesem Gerät aus gesteuert? */
    val actor: Int?
        get() {
            val s = state
            if (busy || s.phase == Phase.GAME_OVER) return null
            s.trade?.let { return if (isLocalHuman(it.to)) it.to else null }
            val au = s.auction
            if (s.phase == Phase.AUCTION && au != null) return if (isLocalHuman(au.turn)) au.turn else null
            return if (isLocalHuman(s.current)) s.current else null
        }

    fun isLocalHuman(p: Int): Boolean = p in state.players.indices && localIDs.contains(p) && !state.players[p].isAI

    val current: Player get() = state.players[state.current]

    fun submit(action: GameAction, pid: Int): Boolean {
        return when (role) {
            SessionRole.CLIENT -> {
                transport?.sendToHost(NetMessage.Action(action))
                true
            }
            SessionRole.LOCAL, SessionRole.HOST -> {
                val s = state.copy()
                if (!s.apply(action, pid)) return false
                state = s
                afterChange()
                true
            }
        }
    }

    private fun afterChange() {
        if (role == SessionRole.HOST) transport?.broadcast(NetMessage.State(state))
        if (role != SessionRole.CLIENT) {
            if (state.phase == Phase.GAME_OVER) SaveStore.clear(context)
            else if (role == SessionRole.LOCAL) {
                val snap = SavedGame(state, localIDs.toList(), level)
                scope.launch(Dispatchers.IO) { SaveStore.save(context, snap) }
            }
        }
        WidgetBridge.update(context, state, localIDs)
        onChanged?.invoke(state)
        playEvents()
    }

    fun receive(new: GameState) {
        // Spielerliste kann sich ändern (z. B. KI übernimmt) – Darstellung anpassen
        while (shownPos.size < new.players.size) { shownPos.add(0); shownCash.add(0) }
        state = new
        WidgetBridge.update(context, state, localIDs)
        playEvents()
    }

    fun handleRemote(action: GameAction, peer: String) {
        if (role != SessionRole.HOST) return
        val seat = peerSeats[peer] ?: return
        submit(action, seat)
    }

    fun peerDisconnected(peer: String) {
        if (role != SessionRole.HOST) return
        val seat = peerSeats.remove(peer) ?: return
        val s = state.copy()
        s.players[seat].isAI = true
        s.players[seat].name += " (KI)"
        state = s
        afterChange()
    }

    // MARK: Computerspieler

    private fun startAI() {
        aiJob?.cancel()
        aiJob = scope.launch {
            while (isActive) {
                delay(650)
                aiTick()
            }
        }
    }

    private fun aiTick() {
        if (busy || paused) return
        val canTrade = tradedTurn != state.turnNumber
        val d = AI.nextDecision(state, level, canTrade) ?: return
        if (d.action is GameAction.ProposeTrade) tradedTurn = state.turnNumber
        if (!submit(d.action, d.player)) {
            // Sicherheitsnetz: nie in einer Endlosschleife hängen bleiben
            if (state.phase == Phase.TURN_END) submit(GameAction.EndTurn, d.player)
            else if (state.phase == Phase.AWAIT_ROLL) submit(GameAction.Roll, d.player)
        }
    }

    // MARK: Ereignisse abspielen

    private fun playEvents() {
        if (playing) return
        playing = true
        busy = true
        scope.launch {
            while (true) {
                val pending = state.events.filter { it.id > playedID }
                if (pending.isEmpty()) break
                for (ev in pending) {
                    playedID = ev.id
                    play(ev)
                }
            }
            state.players.forEachIndexed { i, p ->
                if (i < shownPos.size) { shownPos[i] = p.position; shownCash[i] = p.cash }
            }
            diceFace = state.dice
            playing = false
            busy = false
        }
    }

    private suspend fun play(ev: GameEvent) {
        val sound = SoundEngine
        val p = ev.player
        if (p !in state.players.indices || p !in shownPos.indices) return
        when (ev.kind) {
            EventKind.ROLL -> {
                rolling = true
                sound.play(SFX.DICE_ROLL)
                repeat(9) {
                    diceFace = listOf(Random.nextInt(1, 7), Random.nextInt(1, 7))
                    sound.tapHaptic()
                    delay(80)
                }
                diceFace = listOf(ev.a, ev.b)
                rolling = false
                sound.play(SFX.DICE_LAND)
                sound.heavyHaptic()
                delay(350)
            }
            EventKind.MOVE -> {
                if (ev.b <= 0) return
                for (i in 1..ev.b) {
                    shownPos[p] = (ev.a + i) % 40
                    sound.play(SFX.STEP, 0.7f)
                    delay(165)
                }
                delay(150)
            }
            EventKind.TELEPORT -> {
                shownPos[p] = ev.a
                sound.play(SFX.CARD)
                delay(550)
            }
            EventKind.CASH -> {
                shownCash[p] += ev.a
                if (ev.a == 0) return
                val f = FloatingCash(p, ev.a)
                floats.add(f)
                scope.launch {
                    delay(1600)
                    floats.removeAll { it.id == f.id }
                }
                if (abs(ev.a) >= 15) sound.play(if (ev.a > 0) SFX.COIN else SFX.PAY, 0.8f)
                delay(260)
            }
            EventKind.BUY -> {
                sound.play(SFX.BUY)
                sound.successHaptic()
                delay(500)
            }
            EventKind.BUILD -> {
                sound.play(SFX.BUILD)
                delay(450)
            }
            EventKind.MORTGAGE -> {
                sound.play(SFX.GAVEL)
                delay(300)
            }
            EventKind.JAIL -> {
                shownPos[p] = 10
                sound.play(SFX.JAIL)
                sound.warningHaptic()
                delay(900)
            }
            EventKind.FREE -> {
                sound.play(SFX.BELL)
                delay(350)
            }
            EventKind.CARD -> {
                sound.play(SFX.CARD)
                val popup = CardPopup(ev.a == 1, ev.text, p)
                cardPopup = popup
                val limit = if (isLocalHuman(p)) 90 else 60
                var waited = 0
                while (cardPopup?.id == popup.id && waited < limit) {
                    delay(50)
                    waited += 1
                }
                if (cardPopup?.id == popup.id) cardPopup = null
                delay(200)
            }
            EventKind.BANKRUPT -> {
                sound.play(SFX.SAD)
                sound.warningHaptic()
                delay(1100)
            }
            EventKind.WIN -> {
                sound.play(SFX.FANFARE)
                sound.successHaptic()
                delay(500)
            }
            EventKind.TURN -> {
                if ((isLocalHuman(p) && role != SessionRole.CLIENT) || (role == SessionRole.CLIENT && localIDs.contains(p))) {
                    sound.play(SFX.TURN, 0.8f)
                }
                delay(200)
            }
            EventKind.TRADE -> {
                sound.play(SFX.COIN, 0.6f)
                delay(250)
            }
            EventKind.INFO -> Unit
        }
    }

    fun dismissCard() {
        cardPopup = null
    }
}
