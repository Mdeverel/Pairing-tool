package id.pairing.nearby

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy

/**
 * FOUND     : ditemukan di dekat
 * REQUESTED : saya menekan Lanjutkan, menunggu jabat tangan
 * CONFIRM   : kode verifikasi tampil di kedua layar, menunggu saya mengonfirmasi
 * WAITING   : saya sudah menyetujui, menunggu perangkat lain
 * CONNECTED : terhubung
 */
enum class PeerState { FOUND, REQUESTED, CONFIRM, WAITING, CONNECTED }
data class Peer(val id: String, val name: String, val state: PeerState, val digits: String = "")
data class ChatMsg(val mine: Boolean, val from: String, val text: String)

class NearbyManager(context: Context) {
    companion object {
        const val SERVICE_ID = "id.pairing.nearby"
        const val MAX = 5 // perangkat lain; total 6 bersama diri sendiri
    }

    private val appCtx = context.applicationContext
    private val client = Nearby.getConnectionsClient(appCtx)
    private val strategy = Strategy.P2P_CLUSTER
    private val ignored = mutableSetOf<String>()

    val myName = "·" + (1..3).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
    val peers = mutableStateMapOf<String, Peer>()
    val messages = mutableStateListOf<ChatMsg>()
    var running by mutableStateOf(false); private set
    var error by mutableStateOf("")

    val connectedCount get() = peers.values.count { it.state == PeerState.CONNECTED }

    private val payloadCb = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, p: Payload) {
            val b = p.asBytes() ?: return
            val peer = peers[id] ?: return
            if (peer.state != PeerState.CONNECTED) return
            messages.add(ChatMsg(false, peer.name, String(b, Charsets.UTF_8).take(500)))
        }
        override fun onPayloadTransferUpdate(id: String, u: PayloadTransferUpdate) {}
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (connectedCount >= MAX || id in ignored) {
                client.rejectConnection(id); peers.remove(id); return
            }
            // Kedua perangkat menampilkan kode yang sama; pengguna membandingkan lalu menyetujui.
            peers[id] = Peer(id, info.endpointName, PeerState.CONFIRM, info.authenticationDigits)
        }
        override fun onConnectionResult(id: String, r: ConnectionResolution) {
            val cur = peers[id]
            if (r.status.statusCode == ConnectionsStatusCodes.STATUS_OK && cur != null) {
                peers[id] = cur.copy(state = PeerState.CONNECTED, digits = "")
            } else peers.remove(id)
        }
        override fun onDisconnected(id: String) { peers.remove(id) }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (id in ignored || peers.containsKey(id)) return
            peers[id] = Peer(id, info.endpointName, PeerState.FOUND)
        }
        override fun onEndpointLost(id: String) {
            if (peers[id]?.state == PeerState.FOUND) peers.remove(id)
        }
    }

    fun start() {
        error = ""
        running = true
        ContextCompat.startForegroundService(appCtx, Intent(appCtx, NearbyService::class.java))
        client.startAdvertising(
            myName, SERVICE_ID, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build()
        ).addOnFailureListener { error = "Gagal mengiklankan: ${it.message}" }
        client.startDiscovery(
            SERVICE_ID, discovery,
            DiscoveryOptions.Builder().setStrategy(strategy).build()
        ).addOnFailureListener { error = "Gagal mencari: ${it.message}" }
    }

    fun accept(id: String) {
        val p = peers[id] ?: return
        when (p.state) {
            PeerState.FOUND -> {
                peers[id] = p.copy(state = PeerState.REQUESTED)
                client.requestConnection(myName, id, lifecycle)
                    .addOnFailureListener { peers.remove(id) }
            }
            PeerState.CONFIRM -> {
                peers[id] = p.copy(state = PeerState.WAITING)
                client.acceptConnection(id, payloadCb)
            }
            else -> {}
        }
    }

    fun decline(id: String) {
        if (peers[id]?.state == PeerState.CONFIRM) client.rejectConnection(id)
        ignored.add(id)
        peers.remove(id)
    }

    fun send(text: String) {
        val t = text.trim().take(500)
        val ids = peers.values.filter { it.state == PeerState.CONNECTED }.map { it.id }
        if (t.isEmpty() || ids.isEmpty()) return
        client.sendPayload(ids, Payload.fromBytes(t.toByteArray(Charsets.UTF_8)))
        messages.add(ChatMsg(true, myName, t))
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        peers.clear(); messages.clear(); ignored.clear()
        running = false
        appCtx.stopService(Intent(appCtx, NearbyService::class.java))
    }
}
