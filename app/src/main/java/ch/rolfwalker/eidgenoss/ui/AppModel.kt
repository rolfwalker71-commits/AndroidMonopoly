package ch.rolfwalker.eidgenoss.ui

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import ch.rolfwalker.eidgenoss.BuildConfig
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.game.SaveStore
import ch.rolfwalker.eidgenoss.game.SavedGame
import ch.rolfwalker.eidgenoss.game.SessionRole
import ch.rolfwalker.eidgenoss.model.Difficulty
import ch.rolfwalker.eidgenoss.model.GameState
import ch.rolfwalker.eidgenoss.model.HouseRules
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.Player
import ch.rolfwalker.eidgenoss.model.Tokens
import ch.rolfwalker.eidgenoss.net.AppJson
import ch.rolfwalker.eidgenoss.net.GameTransport
import ch.rolfwalker.eidgenoss.net.LobbySeat
import ch.rolfwalker.eidgenoss.net.NearbyService
import ch.rolfwalker.eidgenoss.net.NetMessage
import ch.rolfwalker.eidgenoss.net.HubService
import ch.rolfwalker.eidgenoss.widget.WidgetBridge

enum class SetupMode { SOLO, HOTSEAT }

data class SeatSetup(val id: Int, val name: String, val token: Int, val isAI: Boolean)

sealed interface Screen {
    data object Menu : Screen
    data class Setup(val mode: SetupMode) : Screen
    data object HostLobby : Screen
    data object JoinLobby : Screen
    data object Online : Screen
    data object Game : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val prefs = SoundEngine.prefs(app)

    var screen by mutableStateOf<Screen>(Screen.Menu)
    var game by mutableStateOf<GameController?>(null)
        private set
    var net by mutableStateOf<NearbyService?>(null)
        private set
    var online by mutableStateOf<HubService?>(null)
        private set
    var transport: GameTransport? = null
    var remoteLobby by mutableStateOf<List<LobbySeat>>(emptyList())
    val isOnline: Boolean get() = online != null
    var saved by mutableStateOf(SaveStore.load(app))
    var houseRules by mutableStateOf(
        prefs.getString("houseRules", null)?.let { runCatching { AppJson.decodeFromString(HouseRules.serializer(), it) }.getOrNull() }
            ?: HouseRules(),
    )
        private set
    var hostLevel by mutableStateOf(Difficulty.NORMAL)
    var hostAICount by mutableIntStateOf(0)
    var hostToken by mutableIntStateOf(0)
    /** Zähler, damit die Lobby-Ansicht bei Netzwerkänderungen neu zeichnet. */
    var lobbyVersion by mutableIntStateOf(0)

    var playerName: String
        get() = prefs.getString("playerName", "") ?: ""
        set(v) { prefs.edit().putString("playerName", v).apply() }

    fun updateHouseRules(r: HouseRules) {
        houseRules = r
        prefs.edit().putString("houseRules", AppJson.encodeToString(HouseRules.serializer(), r)).apply()
    }

    val gameRunning: Boolean get() = game != null && screen == Screen.Game

    fun goMenu() {
        game?.stop()
        net?.disconnect()
        net = null
        online?.leave()
        online = null
        transport = null
        remoteLobby = emptyList()
        game = null
        saved = SaveStore.load(ctx)
        if (saved == null) WidgetBridge.clear(ctx)
        screen = Screen.Menu
    }

    override fun onCleared() {
        game?.stop()
        net?.disconnect()
        online?.leave()
    }

    // MARK: Lokale Spiele

    fun startLocal(seats: List<SeatSetup>, level: Difficulty) {
        val players = seats.mapIndexed { i, s ->
            Player(i, s.name.ifEmpty { "Spieler ${i + 1}" }, s.token, s.isAI)
        }
        val state = GameState.create(players, houseRules)
        val humans = players.filter { !it.isAI }.map { it.id }.toSet()
        begin(GameController(ctx, state, SessionRole.LOCAL, humans, level))
    }

    fun resume() {
        val s: SavedGame = saved ?: return
        begin(GameController(ctx, s.state, SessionRole.LOCAL, s.localIDs.toSet(), s.level))
    }

    private fun begin(g: GameController) {
        game = g
        screen = Screen.Game
    }

    // MARK: Netzwerk – Gastgeber

    private val deviceName: String get() = Build.MODEL ?: "Android"

    private val myName: String get() = playerName.ifBlank { net?.myName ?: deviceName }

    fun openHostLobby() {
        val n = NearbyService(ctx, playerName.ifBlank { deviceName })
        net = n
        transport = n
        n.onPeerState = { peer, connected ->
            val g = game
            if (g != null && g.role == SessionRole.HOST && !connected) g.peerDisconnected(peer)
            broadcastLobby()
        }
        n.onMessage = { msg, peer ->
            if (msg is NetMessage.Action) game?.handleRemote(msg.action, peer)
        }
        n.startHosting()
        hostAICount = 0
        screen = Screen.HostLobby
    }

    fun lobbySeats(): List<LobbySeat> {
        val t = transport ?: return emptyList()
        val seats = mutableListOf<LobbySeat>()
        val used = mutableSetOf(hostToken)
        fun nextToken(): Int {
            val tok = Tokens.emoji.indices.firstOrNull { !used.contains(it) } ?: 0
            used.add(tok)
            return tok
        }
        seats.add(LobbySeat(0, myName, hostToken, "host"))
        for (peer in t.peerList) seats.add(LobbySeat(seats.size, peer.name, nextToken(), "remote"))
        val maxAI = maxOf(0, 6 - seats.size)
        val ai = minOf(hostAICount, maxAI)
        for (i in 0 until ai) seats.add(LobbySeat(seats.size, Tokens.aiNames[i % Tokens.aiNames.size], nextToken(), "ai"))
        return seats
    }

    fun broadcastLobby() {
        lobbyVersion++
        val t = transport ?: return
        if (screen != Screen.HostLobby) return
        t.broadcast(NetMessage.Lobby(lobbySeats()))
    }

    fun startHosted() {
        val t = transport ?: return
        val seats = lobbySeats()
        if (seats.size < 2) return
        net?.stopAdvertising()
        online?.closeRoom()
        val players = seats.map { Player(it.id, it.name, it.token, it.kind == "ai") }
        val state = GameState.create(players, houseRules)
        val g = GameController(ctx, state, SessionRole.HOST, setOf(0), hostLevel)
        g.transport = t
        online?.let { hub -> g.onChanged = { s -> publishOnline(hub, s) }; publishOnline(hub, state) }
        val map = mutableMapOf<String, Int>()
        t.peerList.forEachIndexed { i, peer -> map[peer.key] = i + 1 }
        g.peerSeats = map
        for ((key, seat) in map) t.sendTo(key, NetMessage.Start(seat, state, hostLevel))
        begin(g)
    }

    // MARK: Netzwerk – Mitspieler (Nearby)

    fun openJoinLobby() {
        val n = NearbyService(ctx, playerName.ifBlank { deviceName })
        net = n
        transport = n
        n.onMessage = { msg, _ -> clientReceive(msg) }
        n.onPeerState = { _, connected ->
            if (!connected) {
                val g = game
                if (g != null) g.connectionLost = true
                else if (net?.connected?.isEmpty() == true) remoteLobby = emptyList()
            }
        }
        n.startBrowsing()
        screen = Screen.JoinLobby
    }

    private fun clientReceive(msg: NetMessage) {
        when (msg) {
            is NetMessage.Lobby -> remoteLobby = msg.seats
            is NetMessage.Start -> {
                val running = game
                if (running != null) {
                    // erneut zugestellt, nachdem die Verbindung weg war
                    running.receive(msg.state)
                } else {
                    net?.stop()
                    val g = GameController(ctx, msg.state, SessionRole.CLIENT, setOf(msg.you), msg.level)
                    g.transport = transport
                    begin(g)
                }
            }
            is NetMessage.State -> game?.receive(msg.state)
            else -> Unit
        }
    }

    // MARK: Online (GameHub)

    fun openOnline() {
        val service = HubService(BuildConfig.HUB_URL, BuildConfig.HUB_KEY)
        online = service
        transport = service
        service.onMessage = { msg, key ->
            if (service.isHost) {
                if (msg is NetMessage.Action) game?.handleRemote(msg.action, key)
            } else {
                clientReceive(msg)
            }
        }
        service.onPlayersChanged = {
            if (service.isHost) {
                if (screen == Screen.Online && game == null) screen = Screen.HostLobby
                broadcastLobby()
            }
        }
        service.onPlayerLeft = { key -> game?.let { if (it.role == SessionRole.HOST) it.peerDisconnected(key) } }
        service.onResync = { key -> resync(key) }
        service.onClosed = {
            val g = game
            if (g != null) {
                if (g.state.phase != Phase.GAME_OVER) g.connectionLost = true
            } else {
                remoteLobby = emptyList()
                if (screen == Screen.HostLobby) screen = Screen.Online
            }
        }
        hostAICount = 0
        screen = Screen.Online
    }

    /** Nach einem Verbindungsabbruch bekommt der Mitspieler den aktuellen Stand nochmals. */
    private fun resync(key: String) {
        val hub = online ?: return
        if (!hub.isHost) return
        val g = game
        if (g == null) {
            broadcastLobby()
        } else {
            val seat = g.peerSeats[key] ?: return
            hub.sendTo(key, NetMessage.Start(seat, g.state, g.level))
        }
    }

    private fun publishOnline(hub: HubService, s: GameState) {
        val status = if (s.phase == Phase.GAME_OVER) "finished" else "playing"
        val info = s.winner?.let { "Sieger: ${s.players[it].name}" } ?: "Zug ${s.turnNumber} · ${s.alive.size} Spieler"
        hub.publish(status, info)
    }

    fun createOnlineRoom() {
        online?.createRoom(myName)
    }

    fun joinOnlineRoom(code: String) {
        remoteLobby = emptyList()
        online?.joinRoom(code, myName)
    }
}
