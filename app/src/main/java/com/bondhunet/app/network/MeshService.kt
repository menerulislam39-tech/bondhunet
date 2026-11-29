package com.bondhunet.app.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bondhunet.app.R
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Local mesh transport. Runs a TCP server on [MeshProtocol.PORT] and keeps
 * client sockets to discovered peers. Frames are length-prefixed JSON.
 *
 * Multi-hop relay: every RELAY frame carries a seenId; already-seen ids are
 * dropped, otherwise the payload is delivered locally AND re-broadcast to
 * all other peers with ttl-1. This is real store-and-forward relay, limited
 * by actual Wi-Fi Direct / hotspot range — never pretend a peer is reachable
 * when it is not: [peers] only contains sockets that are actually open.
 *
 * This service is intentionally simple and honest: if no socket is open,
 * [isConnected] is false and the UI must say so.
 */
class MeshService : Service() {

    interface Listener {
        fun onFrame(fromAddress: String, json: JSONObject)
        fun onPeerConnected(address: String)
        fun onPeerDisconnected(address: String)
    }

    private var serverSocket: ServerSocket? = null
    private var running = false
    private val clients = ConcurrentHashMap<String, Socket>()
    private val seenIds = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>): Boolean {
            return size > 2000
        }
    }
    private val listeners = CopyOnWriteArrayList<Listener>()

    val isConnected: Boolean get() = clients.isNotEmpty()
    val connectedPeers: List<String> get() = clients.keys.toList()

    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)

    override fun onCreate() {
        super.onCreate()
        instance = this
        staticListeners.forEach { listeners.add(it) }
        startForeground(NOTIFICATION_ID, buildNotification())
        startServer()
    }

    override fun onDestroy() {
        running = false
        if (instance === this) instance = null
        try { serverSocket?.close() } catch (_: Exception) {}
        clients.values.forEach { runCatching { it.close() } }
        clients.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "mesh"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.mesh_service_notification_title),
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.mesh_service_notification_title))
            .setContentText(getString(R.string.mesh_service_notification_text))
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
    }

    private fun startServer() {
        running = true
        thread(name = "mesh-server", isDaemon = true) {
            try {
                serverSocket = ServerSocket(MeshProtocol.PORT)
                while (running) {
                    val socket = serverSocket?.accept() ?: break
                    handleSocket(socket)
                }
            } catch (_: Exception) {
                // Server socket closed on destroy — normal.
            }
        }
    }

    /** Connect to a peer's mesh port. Returns true only if the socket opened. */
    fun connectTo(host: String): Boolean {
        return try {
            val socket = Socket()
            socket.connect(InetSocketAddress(host, MeshProtocol.PORT), 5000)
            socket.soTimeout = 0
            handleSocket(socket)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun disconnectFrom(host: String) {
        clients.remove(host)?.let { runCatching { it.close() } }
    }

    private fun handleSocket(socket: Socket) {
        val address = socket.inetAddress?.hostAddress ?: "unknown"
        clients[address] = socket
        listeners.forEach { it.onPeerConnected(address) }
        thread(name = "mesh-reader-$address", isDaemon = true) {
            try {
                val input = DataInputStream(socket.getInputStream())
                while (running && !socket.isClosed) {
                    val len = input.readInt()
                    if (len <= 0 || len > MeshProtocol.MAX_FRAME_BYTES) break
                    val bytes = ByteArray(len)
                    input.readFully(bytes)
                    val json = MeshProtocol.decode(bytes)
                    onFrameReceived(address, json)
                }
            } catch (_: Exception) {
                // Peer went away.
            } finally {
                clients.remove(address)
                runCatching { socket.close() }
                listeners.forEach { it.onPeerDisconnected(address) }
            }
        }
    }

    private fun onFrameReceived(from: String, json: JSONObject) {
        if (json.optString("type") == "RELAY") {
            val seenId = json.optString("seenId")
            val ttl = json.optInt("ttl", 0)
            synchronized(seenIds) {
                if (seenIds.containsKey(seenId)) return
                seenIds[seenId] = System.currentTimeMillis()
            }
            val payload = json.optJSONObject("payload") ?: return
            listeners.forEach { it.onFrame(from, payload) }
            if (ttl > 1) {
                val relay = MeshProtocol.wrapRelay(payload, seenId, ttl - 1)
                broadcastRaw(relay, except = from)
            }
            return
        }
        listeners.forEach { it.onFrame(from, json) }
    }

    /** Send a frame to every connected peer. */
    fun broadcast(payload: JSONObject) {
        broadcastRaw(payload, except = null)
    }

    /** Send to one peer only. Returns false if that peer is not connected. */
    fun sendTo(address: String, payload: JSONObject): Boolean {
        val socket = clients[address] ?: return false
        return writeFrame(socket, payload.toString().toByteArray(Charsets.UTF_8))
    }

    private fun broadcastRaw(payload: JSONObject, except: String?) {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        clients.forEach { (address, socket) ->
            if (address != except) writeFrame(socket, bytes)
        }
    }

    private fun writeFrame(socket: Socket, bytes: ByteArray): Boolean {
        return try {
            synchronized(socket) {
                val out = DataOutputStream(socket.getOutputStream())
                out.writeInt(bytes.size)
                out.write(bytes)
                out.flush()
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val NOTIFICATION_ID = 2001

        /** The running service instance (null when the service is not started). */
        @Volatile
        var instance: MeshService? = null
            private set

        /** Listeners registered before the service starts (e.g. from Application). */
        private val staticListeners = CopyOnWriteArrayList<Listener>()

        fun addStaticListener(l: Listener) {
            staticListeners.add(l)
            instance?.addListener(l)
        }

        fun removeStaticListener(l: Listener) {
            staticListeners.remove(l)
            instance?.removeListener(l)
        }

        /** Broadcast to all connected peers. No-op when the service is not running. */
        fun broadcastStatic(payload: JSONObject) {
            instance?.broadcast(payload)
        }

        fun isConnectedStatic(): Boolean = instance?.isConnected == true

        fun connectedPeersStatic(): List<String> = instance?.connectedPeers ?: emptyList()

        fun connectToPeerStatic(host: String): Boolean =
            instance?.connectTo(host) == true

        fun start(context: Context) {
            val intent = Intent(context, MeshService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MeshService::class.java))
        }
    }
}
