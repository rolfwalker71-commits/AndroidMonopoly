package ch.rolfwalker.eidgenoss.net

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy

data class FoundHost(val id: String, val name: String)

/** Nearby-Mehrspieler über Google Nearby Connections (WLAN/Bluetooth, ohne Server). */
class NearbyService(context: Context, displayName: String) : GameTransport {
    companion object {
        const val SERVICE_ID = "ch.rolfwalker.eidgenoss.game"
        private val STRATEGY = Strategy.P2P_STAR
    }

    private val client = Nearby.getConnectionsClient(context.applicationContext)
    val myName: String = displayName.take(30).ifBlank { android.os.Build.MODEL }

    val connected = mutableStateListOf<String>()
    val foundHosts = mutableStateListOf<FoundHost>()
    var joining by mutableStateOf(false)
    var statusText by mutableStateOf("")
    private val names = mutableMapOf<String, String>()
    private var isHost = false

    var onMessage: ((NetMessage, String) -> Unit)? = null
    /** endpointId, verbunden? */
    var onPeerState: ((String, Boolean) -> Unit)? = null

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val msg = NetCodec.decode(bytes) ?: return
            onMessage?.invoke(msg, endpointId)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Maximal 6 Spieler inkl. Gastgeber
            if (isHost && connected.size >= 5) {
                client.rejectConnection(endpointId)
                return
            }
            names[endpointId] = info.endpointName
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            joining = false
            if (resolution.status.isSuccess) {
                if (!connected.contains(endpointId)) connected.add(endpointId)
                onPeerState?.invoke(endpointId, true)
            } else {
                statusText = "Verbindung fehlgeschlagen. Bitte erneut versuchen."
                onPeerState?.invoke(endpointId, false)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connected.remove(endpointId)
            joining = false
            onPeerState?.invoke(endpointId, false)
        }
    }

    // Gastgeber

    fun startHosting() {
        stop()
        isHost = true
        client.startAdvertising(myName, SERVICE_ID, lifecycle, AdvertisingOptions.Builder().setStrategy(STRATEGY).build())
            .addOnFailureListener { statusText = "Fehler: ${it.localizedMessage}" }
        statusText = "Warte auf Mitspieler …"
    }

    fun stopAdvertising() {
        client.stopAdvertising()
    }

    // Mitspieler

    fun startBrowsing() {
        stop()
        isHost = false
        client.startDiscovery(SERVICE_ID, object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
                if (foundHosts.none { it.id == endpointId }) foundHosts.add(FoundHost(endpointId, info.endpointName))
            }

            override fun onEndpointLost(endpointId: String) {
                foundHosts.removeAll { it.id == endpointId }
            }
        }, DiscoveryOptions.Builder().setStrategy(STRATEGY).build())
            .addOnFailureListener { statusText = "Fehler: ${it.localizedMessage}" }
        statusText = "Suche Spiele in der Nähe …"
    }

    fun join(host: FoundHost) {
        joining = true
        statusText = "Verbinde mit ${host.name} …"
        names[host.id] = host.name
        client.requestConnection(myName, host.id, lifecycle)
            .addOnFailureListener {
                joining = false
                statusText = "Verbindung fehlgeschlagen: ${it.localizedMessage}"
            }
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
    }

    fun disconnect() {
        stop()
        client.stopAllEndpoints()
        connected.clear()
        foundHosts.clear()
        joining = false
    }

    // Senden

    private fun send(msg: NetMessage, targets: List<String>) {
        if (targets.isEmpty()) return
        client.sendPayload(targets, Payload.fromBytes(NetCodec.encode(msg)))
    }

    override val peerList: List<PeerInfo> get() = connected.map { PeerInfo(it, names[it] ?: "Mitspieler") }
    override fun broadcast(msg: NetMessage) = send(msg, connected.toList())
    override fun sendTo(key: String, msg: NetMessage) { if (connected.contains(key)) send(msg, listOf(key)) }
    override fun sendToHost(msg: NetMessage) = send(msg, connected.toList())
}
