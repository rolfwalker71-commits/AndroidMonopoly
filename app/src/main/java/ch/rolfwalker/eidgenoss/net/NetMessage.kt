package ch.rolfwalker.eidgenoss.net

import ch.rolfwalker.eidgenoss.model.Difficulty
import ch.rolfwalker.eidgenoss.model.GameAction
import ch.rolfwalker.eidgenoss.model.GameState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@Serializable
data class LobbySeat(
    val id: Int,
    val name: String,
    val token: Int,
    val kind: String,          // "host", "remote", "ai"
)

@Serializable
sealed interface NetMessage {
    @Serializable @SerialName("hello") data class Hello(val name: String) : NetMessage
    @Serializable @SerialName("lobby") data class Lobby(val seats: List<LobbySeat>) : NetMessage
    @Serializable @SerialName("start") data class Start(val you: Int, val state: GameState, val level: Difficulty) : NetMessage
    @Serializable @SerialName("state") data class State(val state: GameState) : NetMessage
    @Serializable @SerialName("action") data class Action(val action: GameAction) : NetMessage
    @Serializable @SerialName("rejected") data class Rejected(val reason: String) : NetMessage
}

data class PeerInfo(val key: String, val name: String)

/** Gemeinsame Schnittstelle für Nearby (Nearby Connections) und Online (Firebase). */
interface GameTransport {
    val peerList: List<PeerInfo>
    fun broadcast(msg: NetMessage)
    fun sendTo(key: String, msg: NetMessage)
    fun sendToHost(msg: NetMessage)
}

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

/** JSON + GZIP, damit auch grosse Spielstände unter der 32-KB-Grenze von Nearby bleiben. */
object NetCodec {
    fun encode(msg: NetMessage): ByteArray {
        val json = AppJson.encodeToString(NetMessage.serializer(), msg).toByteArray(Charsets.UTF_8)
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(json) }
        return bos.toByteArray()
    }

    fun decode(bytes: ByteArray): NetMessage? = try {
        val json = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        AppJson.decodeFromString(NetMessage.serializer(), json.toString(Charsets.UTF_8))
    } catch (_: Exception) {
        null
    }
}
