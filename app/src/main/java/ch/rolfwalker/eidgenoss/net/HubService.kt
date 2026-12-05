package ch.rolfwalker.eidgenoss.net

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Online-Spiel über den GameHub-Server (Repo rolfwalker71-commits/gameserver, docs/PROTOCOL.md).
 * Der Server leitet nur weiter; das Gerät des Gastgebers führt das Spiel (Peer 0), wie bei Nearby.
 * Bricht die Verbindung ab, wird neu verbunden und der Platz mit dem Token wieder eingenommen.
 * Mitspieler heissen hier «p<PeerId>».
 */
class HubService(private val url: String, private val appKey: String) : GameTransport {
    companion object {
        const val GAME = "eidgenoss"
        /** Version der Spielnachrichten; nur gleiche Versionen spielen zusammen. */
        const val GAME_VERSION = "1"
        const val MAX_PEERS = 6
        private const val HUB_PROTOCOL = 1
        private const val HOST = "p0"
        /** Zeichen eines Raum-Codes (ohne 0, O, 1, I). */
        const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val CODE_LENGTH = 6

        private val client by lazy {
            OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).connectTimeout(10, TimeUnit.SECONDS).build()
        }
    }

    var statusText by mutableStateOf("Eröffne einen Raum oder tritt mit einem Code bei.")
    var roomCode by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var isHost by mutableStateOf(false)
        private set
    var joined by mutableStateOf(false)
        private set
    /** Eigene Verbindung weg, es wird neu verbunden. */
    var reconnecting by mutableStateOf(false)
        private set

    private val peers = mutableStateListOf<PeerInfo>()
    private val away = mutableStateListOf<String>()

    var onMessage: ((NetMessage, String) -> Unit)? = null
    var onPlayersChanged: (() -> Unit)? = null
    /** Mitspieler (beim Gastgeber) ist endgültig weg. */
    var onPlayerLeft: ((String) -> Unit)? = null
    /** Dieser Peer braucht den aktuellen Stand (wieder da, oder eigene Verbindung wieder da). */
    var onResync: ((String) -> Unit)? = null
    /** Das Spiel ist für dieses Gerät vorbei (Raum geschlossen, Platz verloren). */
    var onClosed: ((String) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var firstMessage: JsonObject? = null
    private var token: String? = null
    private var retries = 0
    private var disposed = false
    private var lastMeta: Pair<String, String>? = null
    private var locked = false

    private val pinger = object : Runnable {
        override fun run() {
            sendRaw(buildJsonObject { put("t", "ping") })
            main.postDelayed(this, 25_000)
        }
    }

    override val peerList: List<PeerInfo> get() = if (isHost) peers.toList() else emptyList()
    /** Alle sichtbaren Mitspieler (beim Gast: der Gastgeber). */
    val visiblePeers: List<PeerInfo> get() = peers.toList()
    /** Namen der Mitspieler, deren Verbindung gerade unterbrochen ist. */
    val awayNames: List<String> get() = peers.filter { it.key in away }.map { it.name }

    // Raum eröffnen oder beitreten

    fun createRoom(name: String) {
        if (busy || token != null) return
        open(hello("create", name) { put("maxPeers", MAX_PEERS) })
    }

    fun joinRoom(code: String, name: String) {
        if (busy || token != null) return
        val clean = code.trim().uppercase()
        if (clean.length != CODE_LENGTH) {
            statusText = "Der Code hat $CODE_LENGTH Zeichen."
            return
        }
        open(hello("join", name) { put("code", clean) })
    }

    /** Nach dem Spielstart keine neuen Mitspieler mehr zulassen. */
    fun closeRoom() {
        locked = true
        sendMeta()
    }

    /** Stand für die Verwaltung des Servers: «lobby», «playing», «finished». */
    fun publish(status: String, info: String) {
        if (lastMeta == status to info) return
        lastMeta = status to info
        sendMeta()
    }

    private fun hello(type: String, name: String, extra: JsonObjectBuilder.() -> Unit) = buildJsonObject {
        put("t", type)
        put("protocol", HUB_PROTOCOL)
        put("game", GAME)
        put("gameVersion", GAME_VERSION)
        put("name", name.trim().take(20).ifEmpty { "Mitspieler" })
        if (appKey.isNotEmpty()) put("key", appKey)
        extra()
    }

    private fun open(first: JsonObject) {
        disposed = false
        firstMessage = first
        busy = true
        statusText = "Verbinde mit dem Spielserver …"
        connect()
    }

    private fun connect() {
        if (disposed) return
        socket?.cancel()
        val request = try {
            Request.Builder().url(url).build()
        } catch (_: IllegalArgumentException) {
            end("Die Adresse des Spielservers ist ungültig.")
            return
        }
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = onMain(webSocket) {
                val resume = token?.let { t -> buildJsonObject { put("t", "resume"); put("code", roomCode.orEmpty()); put("token", t) } }
                (resume ?: firstMessage)?.let { webSocket.send(it.toString()) }
            }

            override fun onMessage(webSocket: WebSocket, text: String) = onMain(webSocket) {
                val m = runCatching { AppJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return@onMain
                receive(m)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                onMain(webSocket) { lost() }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = onMain(webSocket) { lost() }
        })
    }

    /** Führt [block] auf dem Hauptthread aus, ausser die Verbindung wurde inzwischen ersetzt. */
    private fun onMain(from: WebSocket, block: () -> Unit) {
        main.post { if (!disposed && from === socket) block() }
    }

    private fun lost() {
        socket?.cancel()
        socket = null
        main.removeCallbacks(pinger)
        if (token == null) {
            end("Der Spielserver ist nicht erreichbar. Bitte prüfe deine Internetverbindung.")
            return
        }
        reconnecting = true
        statusText = "Verbindung unterbrochen, verbinde neu …"
        val delay = minOf(1000L shl minOf(retries, 3), 8000L)
        retries++
        main.postDelayed({ if (!disposed && socket == null) connect() }, delay)
    }

    /** Raum ist für uns verloren; der Dienst kann danach neu verwendet werden. */
    private fun end(reason: String) {
        val wasInRoom = token != null
        reset()
        statusText = reason
        if (wasInRoom) onClosed?.invoke(reason)
    }

    private fun reset() {
        main.removeCallbacksAndMessages(null)
        socket?.close(1000, null)
        socket = null
        token = null
        firstMessage = null
        lastMeta = null
        locked = false
        retries = 0
        roomCode = null
        busy = false
        isHost = false
        joined = false
        reconnecting = false
        peers.clear()
        away.clear()
    }

    fun leave() {
        // «leave» gibt den Platz sofort frei; beim Gastgeber wird der Raum geschlossen
        sendRaw(buildJsonObject { put("t", "leave") })
        reset()
        disposed = true
    }

    // Empfangen

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.content.orEmpty()
    private fun JsonObject.int(key: String) = text(key).toIntOrNull()

    private fun receive(m: JsonObject) {
        when (m.text("t")) {
            "created", "joined", "resumed" -> welcome(m)
            "peer" -> peer(m)
            "msg" -> {
                val from = m.int("from") ?: return
                val d = m["d"] ?: return
                val msg = runCatching { AppJson.decodeFromJsonElement(NetMessage.serializer(), d) }.getOrNull() ?: return
                // Mitspieler hören nur auf den Gastgeber
                if (!isHost && from != 0) return
                onMessage?.invoke(msg, "p$from")
            }
            "closed" -> end(
                when (m.text("reason")) {
                    "admin" -> "Das Spiel wurde vom Betreiber des Servers beendet."
                    "idle", "expired" -> "Das Spiel wurde wegen Inaktivität beendet."
                    "kicked" -> "Der Gastgeber hat dich entfernt."
                    "timeout" -> "Du warst zu lange ohne Verbindung."
                    else -> "Der Gastgeber hat das Spiel beendet."
                },
            )
            "error" -> {
                val code = m.text("code")
                // Fehler beim Betreten beenden den Versuch; spätere betreffen das Spiel nicht.
                if (token == null || code == "no-room" || code == "bad-token") {
                    end(
                        if (code == "no-room" && token != null) "Das Spiel gibt es nicht mehr."
                        else m.text("message").ifEmpty { "Fehler des Spielservers." },
                    )
                }
            }
        }
    }

    private fun welcome(m: JsonObject) {
        val resumed = m.text("t") == "resumed"
        val me = m.int("peer") ?: return
        token = m.text("token")
        roomCode = m.text("code")
        isHost = me == 0
        joined = true
        busy = false
        reconnecting = false
        retries = 0
        statusText = if (isHost) "Raum offen. Warte auf Mitspieler …" else "Verbunden."

        val present = (m["peers"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { it.int("id") != null && it.int("id") != me }
            // ein Mitspieler spricht nur mit dem Gastgeber
            .filter { isHost || it.int("id") == 0 }

        val keys = present.map { "p${it.int("id")}" }
        val gone = peers.map { it.key }.filter { it !in keys }
        gone.forEach { removePeer(it) }
        away.clear()
        for (p in present) {
            val key = "p${p.int("id")}"
            addPeer(key, p.text("name"))
            if (p.text("connected") == "false") away.add(key)
        }

        main.removeCallbacks(pinger)
        main.postDelayed(pinger, 25_000)
        sendMeta()
        onPlayersChanged?.invoke()
        if (resumed) {
            keys.filter { it !in away }.forEach { onResync?.invoke(it) }
        }
    }

    private fun peer(m: JsonObject) {
        val id = m.int("peer") ?: return
        val key = "p$id"
        if (!isHost && key != HOST) return
        when (m.text("event")) {
            "join" -> addPeer(key, m.text("name"))
            "away" -> if (key !in away) away.add(key)
            "back" -> {
                away.remove(key)
                addPeer(key, m.text("name"))
                onResync?.invoke(key)
            }
            "left" -> {
                away.remove(key)
                removePeer(key)
            }
        }
        onPlayersChanged?.invoke()
    }

    private fun addPeer(key: String, name: String) {
        if (peers.none { it.key == key }) peers.add(PeerInfo(key, name))
    }

    private fun removePeer(key: String) {
        if (peers.removeAll { it.key == key }) onPlayerLeft?.invoke(key)
    }

    // Senden

    private fun sendRaw(m: JsonElement) {
        if (token != null) socket?.send(m.toString())
    }

    private fun sendMeta() {
        if (!isHost) return
        sendRaw(
            buildJsonObject {
                put("t", "meta")
                put("locked", locked)
                lastMeta?.let { put("status", it.first); put("info", it.second) }
            },
        )
    }

    private fun send(msg: NetMessage, targets: List<String>) {
        val to = targets.mapNotNull { it.removePrefix("p").toIntOrNull() }
        if (to.isEmpty() || reconnecting) return
        val d = AppJson.encodeToJsonElement(NetMessage.serializer(), msg)
        sendRaw(
            buildJsonObject {
                put("t", "send")
                put("to", JsonArray(to.map { JsonPrimitive(it) }))
                put("d", d)
            },
        )
    }

    override fun broadcast(msg: NetMessage) = send(msg, peers.map { it.key })
    override fun sendTo(key: String, msg: NetMessage) = send(msg, listOf(key))
    override fun sendToHost(msg: NetMessage) = send(msg, listOf(HOST))
}
