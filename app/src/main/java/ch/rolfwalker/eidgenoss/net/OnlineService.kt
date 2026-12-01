package ch.rolfwalker.eidgenoss.net

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlin.random.Random

/**
 * Online-Spiel über Firebase (Ersatz für Game Center): Der Gastgeber eröffnet einen Raum mit
 * sechsstelligem Code, Mitspieler treten mit dem Code bei. Nachrichten laufen über Postfächer
 * in der Realtime Database. Der Gastgeber ist autoritativ wie bei Nearby.
 *
 * Datenmodell: rooms/{code} = { host, hostName, open, created, peers/{uid}: name, inbox/{uid}/{push}: daten }
 */
class OnlineService(private val context: Context) : GameTransport {
    companion object {
        const val MAX_REMOTE = 5

        fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()
    }

    var isAuthenticated by mutableStateOf(false)
    var statusText by mutableStateOf("Melde an …")
    var roomCode by mutableStateOf<String?>(null)
    var isHost by mutableStateOf(false)
    var joined by mutableStateOf(false)
    var busy by mutableStateOf(false)
    private val peers = mutableStateListOf<PeerInfo>()

    var onMessage: ((NetMessage, String) -> Unit)? = null
    var onPlayerLeft: ((String) -> Unit)? = null
    var onPlayersChanged: (() -> Unit)? = null
    var onHostLost: (() -> Unit)? = null

    private var uid: String? = null
    private var hostUid: String? = null
    private var room: DatabaseReference? = null
    private var inboxListener: ChildEventListener? = null
    private var peersListener: ChildEventListener? = null
    private var hostListener: ValueEventListener? = null

    private val db: FirebaseDatabase? get() = if (isConfigured(context)) FirebaseDatabase.getInstance() else null

    // Anmeldung

    fun authenticate() {
        if (!isConfigured(context)) {
            statusText = "Online ist noch nicht eingerichtet (Firebase-Konfiguration fehlt in dieser Version)."
            return
        }
        statusText = "Melde an …"
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { signedIn(it.uid); return }
        auth.signInAnonymously()
            .addOnSuccessListener { r -> r.user?.let { signedIn(it.uid) } }
            .addOnFailureListener {
                isAuthenticated = false
                statusText = "Anmeldung fehlgeschlagen: ${it.localizedMessage ?: "keine Verbindung"}"
            }
    }

    private fun signedIn(id: String) {
        uid = id
        isAuthenticated = true
        statusText = "Verbunden. Eröffne einen Raum oder tritt mit einem Code bei."
    }

    // Raum eröffnen

    fun createRoom(name: String, onReady: () -> Unit) {
        val me = uid ?: return
        val database = db ?: return
        busy = true
        fun attempt(tries: Int) {
            val code = Random.nextInt(100000, 1000000).toString()
            val ref = database.getReference("rooms").child(code)
            ref.get().addOnSuccessListener { snap ->
                if (snap.exists() && tries < 5) { attempt(tries + 1); return@addOnSuccessListener }
                val data = mapOf("host" to me, "hostName" to name, "open" to true, "created" to ServerValue.TIMESTAMP)
                ref.setValue(data).addOnSuccessListener {
                    ref.onDisconnect().removeValue()
                    room = ref
                    roomCode = code
                    hostUid = me
                    isHost = true
                    joined = true
                    busy = false
                    statusText = "Raum $code ist offen."
                    listenInbox(me)
                    listenPeers()
                    onReady()
                }.addOnFailureListener { fail(it) }
            }.addOnFailureListener { fail(it) }
        }
        attempt(0)
    }

    /** Nach dem Spielstart keine neuen Mitspieler mehr zulassen. */
    fun closeRoom() {
        room?.child("open")?.setValue(false)
    }

    private fun listenPeers() {
        val ref = room?.child("peers") ?: return
        val l = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val key = snapshot.key ?: return
                if (peers.none { it.key == key }) peers.add(PeerInfo(key, snapshot.getValue(String::class.java) ?: "Mitspieler"))
                onPlayersChanged?.invoke()
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val key = snapshot.key ?: return
                peers.removeAll { it.key == key }
                onPlayerLeft?.invoke(key)
                onPlayersChanged?.invoke()
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addChildEventListener(l)
        peersListener = l
    }

    // Raum beitreten

    fun joinRoom(code: String, name: String) {
        val me = uid ?: return
        val database = db ?: return
        val clean = code.filter { it.isDigit() }
        if (clean.length != 6) { statusText = "Der Code hat sechs Ziffern."; return }
        busy = true
        statusText = "Suche Raum $clean …"
        val ref = database.getReference("rooms").child(clean)
        ref.get().addOnSuccessListener { snap ->
            val host = snap.child("host").getValue(String::class.java)
            val open = snap.child("open").getValue(Boolean::class.java) ?: false
            val count = snap.child("peers").childrenCount
            when {
                host == null -> { busy = false; statusText = "Kein Raum mit dem Code $clean gefunden." }
                !open -> { busy = false; statusText = "Das Spiel in diesem Raum läuft bereits." }
                count >= MAX_REMOTE -> { busy = false; statusText = "Der Raum ist voll." }
                else -> {
                    val mine = ref.child("peers").child(me)
                    mine.setValue(name).addOnSuccessListener {
                        mine.onDisconnect().removeValue()
                        ref.child("inbox").child(me).onDisconnect().removeValue()
                        room = ref
                        roomCode = clean
                        hostUid = host
                        isHost = false
                        joined = true
                        busy = false
                        peers.clear()
                        peers.add(PeerInfo(host, snap.child("hostName").getValue(String::class.java) ?: "Gastgeber"))
                        statusText = "Verbunden – warte auf den Start durch den Gastgeber …"
                        listenInbox(me)
                        watchHost()
                    }.addOnFailureListener { fail(it) }
                }
            }
        }.addOnFailureListener { fail(it) }
    }

    private fun watchHost() {
        val ref = room?.child("host") ?: return
        val l = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) onHostLost?.invoke()
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(l)
        hostListener = l
    }

    private fun listenInbox(me: String) {
        val ref = room?.child("inbox")?.child(me) ?: return
        val l = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val data = snapshot.child("d").getValue(String::class.java)
                val from = snapshot.child("f").getValue(String::class.java) ?: ""
                snapshot.ref.removeValue()
                val bytes = data?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() } ?: return
                val msg = NetCodec.decode(bytes) ?: return
                onMessage?.invoke(msg, from)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                statusText = "Verbindung unterbrochen: ${error.message}"
            }
        }
        ref.addChildEventListener(l)
        inboxListener = l
    }

    private fun fail(e: Exception) {
        busy = false
        statusText = "Fehler: ${e.localizedMessage ?: "unbekannt"}"
    }

    fun leave() {
        val r = room
        val me = uid
        if (r != null && me != null) {
            inboxListener?.let { r.child("inbox").child(me).removeEventListener(it) }
            peersListener?.let { r.child("peers").removeEventListener(it) }
            hostListener?.let { r.child("host").removeEventListener(it) }
            if (isHost) {
                r.onDisconnect().cancel()
                r.removeValue()
            } else {
                r.child("peers").child(me).onDisconnect().cancel()
                r.child("peers").child(me).removeValue()
                r.child("inbox").child(me).removeValue()
            }
        }
        room = null
        roomCode = null
        joined = false
        isHost = false
        peers.clear()
    }

    // Senden

    private fun send(msg: NetMessage, targets: List<String>) {
        val r = room ?: return
        val me = uid ?: return
        if (targets.isEmpty()) return
        val data = Base64.encodeToString(NetCodec.encode(msg), Base64.NO_WRAP)
        for (t in targets) r.child("inbox").child(t).push().setValue(mapOf("f" to me, "d" to data))
    }

    override val peerList: List<PeerInfo> get() = if (isHost) peers.toList() else emptyList()
    val visiblePeers: List<PeerInfo> get() = peers.toList()
    override fun broadcast(msg: NetMessage) = send(msg, peers.map { it.key })
    override fun sendTo(key: String, msg: NetMessage) = send(msg, listOf(key))
    override fun sendToHost(msg: NetMessage) { hostUid?.let { send(msg, listOf(it)) } }
}
