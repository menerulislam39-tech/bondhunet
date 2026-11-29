package com.bondhunet.app

import android.app.Application
import com.bondhunet.app.data.AppDatabase
import com.bondhunet.app.data.AppPreferences
import com.bondhunet.app.data.BondhuRepository
import com.bondhunet.app.data.CryptoManager
import com.bondhunet.app.data.MapPackManager
import com.bondhunet.app.data.MessagePayloads
import com.bondhunet.app.data.MessageStatus
import com.bondhunet.app.data.MessageType
import com.bondhunet.app.location.LocationTracker
import com.bondhunet.app.network.BleDiscovery
import com.bondhunet.app.network.FileTransferService
import com.bondhunet.app.network.MapPackSync
import com.bondhunet.app.network.MeshProtocol
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.network.PttVoice
import com.bondhunet.app.network.VideoCall
import com.bondhunet.app.network.WifiDirectManager
import com.bondhunet.app.security.PinLockManager
import com.bondhunet.app.sos.SosManager
import com.bondhunet.app.voice.VoiceAnnouncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/**
 * Single place that owns all long-lived objects. Screens receive this
 * through MainActivity; nothing here touches the network or the UI thread
 * in a blocking way.
 */
class BondhuNetApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var prefs: AppPreferences
        private set
    lateinit var crypto: CryptoManager
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var repository: BondhuRepository
        private set
    lateinit var wifiDirect: WifiDirectManager
        private set
    lateinit var ble: BleDiscovery
        private set
    lateinit var ptt: PttVoice
        private set
    lateinit var videoCall: VideoCall
        private set
    lateinit var locationTracker: LocationTracker
        private set
    lateinit var sosManager: SosManager
        private set
    lateinit var announcer: VoiceAnnouncer
        private set
    lateinit var pinLock: PinLockManager
        private set
    lateinit var mapPackManager: MapPackManager
        private set
    lateinit var mapPackSync: MapPackSync
        private set
    lateinit var fileTransferService: FileTransferService
        private set

    /** Stable id for this device (used as senderId in mesh frames). */
    val deviceId: String by lazy {
        val sp = getSharedPreferences("bondhunet_identity", MODE_PRIVATE)
        sp.getString("device_id", null)
            ?: UUID.randomUUID().toString().also { id ->
                sp.edit().putString("device_id", id).apply()
            }
    }

    val displayName: String
        get() = prefs.displayName.ifBlank { "Bondhu" }

    override fun onCreate() {
        super.onCreate()
        prefs = AppPreferences(this)
        crypto = CryptoManager(this)
        db = AppDatabase.get(this)
        repository = BondhuRepository(db, crypto)
        wifiDirect = WifiDirectManager(this)
        ble = BleDiscovery(this)
        ptt = PttVoice()
        videoCall = VideoCall(this)
        locationTracker = LocationTracker(this)
        sosManager = SosManager(this, prefs, repository, appScope)
        announcer = VoiceAnnouncer(this, prefs)
        pinLock = PinLockManager(this)
        announcer.init()
        fileTransferService = FileTransferService()
        // Map packs respect the user's mesh-sharing toggle; a chat photo
        // or file the user chose to send is always served.
        fileTransferService.serveGate = { manifest ->
            if (manifest.kind == FileTransferService.KIND_MAP_PACK) {
                prefs.meshMapSharingEnabled
            } else {
                true
            }
        }
        MeshService.addStaticListener(fileTransferService)
        mapPackManager = MapPackManager(this)
        mapPackSync = MapPackSync(mapPackManager, prefs, fileTransferService)
        fileTransferService.addListener(mapPackSync)
        fileTransferService.addListener(object : FileTransferService.Listener {
            override fun onFileReceived(
                manifest: com.bondhunet.app.network.FileManifest,
                file: java.io.File
            ) {
                // A downloaded chat photo/video/file: point the message at
                // its local copy. The message id is encoded in the file
                // name ("<msgId>_<fileName>").
                if (manifest.kind != FileTransferService.KIND_MEDIA) return
                val msgId = FileTransferService.msgIdFromMediaFile(file) ?: return
                appScope.launch { repository.setMessageAttachment(msgId, file.absolutePath) }
            }
        })
        // Keep the current map pack served, and re-serve local media
        // after every state change (download done, pack deleted, ...).
        appScope.launch {
            mapPackManager.downloadState.collect { mapPackSync.refreshServing() }
        }
        reServeLocalMedia()

        // Route incoming mesh frames into the repository + voice alerts.
        MeshService.addStaticListener(object : MeshService.Listener {
            override fun onFrame(fromAddress: String, json: JSONObject) {
                handleMeshFrame(fromAddress, json)
            }

            override fun onPeerConnected(address: String) {
                appScope.launch {
                    repository.logAlert("RECONNECT", memberName = address)
                }
                announcer.announceFriendReconnected()
                ptt.isPeerConnected = true
                videoCall.setPeerConnected(true)
                // Re-serve local media first, so queued media flushed
                // below is actually fetchable by the peer.
                reServeLocalMedia()
                // Automatic sync: flush messages queued while offline.
                flushQueuedMessages()
            }

            override fun onPeerDisconnected(address: String) {
                appScope.launch {
                    repository.logAlert("OFFLINE", memberName = address)
                }
                announcer.announceWifiDisconnected()
                ptt.isPeerConnected = false
                videoCall.setPeerConnected(false)
            }
        })

        sosManager.onBroadcastSos = { frame ->
            MeshService.broadcastStatic(frame)
        }
    }

    /**
     * Re-register every locally-owned media file with the transfer
     * service, so a photo sent earlier stays fetchable after an app
     * restart (the service's registry is in-memory only). Called on
     * app start and on every peer connect. The manifest is rebuilt from
     * the message body, which carries it (see MessagePayloads).
     */
    fun reServeLocalMedia() {
        appScope.launch {
            for (msg in repository.outgoingMediaMessages()) {
                val path = msg.attachmentPath ?: continue
                val file = java.io.File(path)
                if (!file.exists()) continue
                val info = MessagePayloads.parseMediaBody(repository.decrypt(msg)) ?: continue
                val manifest = com.bondhunet.app.network.FileManifest(
                    fileId = info.fileId,
                    name = info.fileName,
                    sizeBytes = info.fileSize,
                    sha256 = info.sha256,
                    chunkCount = info.chunkCount,
                    kind = FileTransferService.KIND_MEDIA,
                    extra = JSONObject().apply {
                        put("chatId", msg.chatId)
                        put("msgType", msg.type)
                    }
                )
                fileTransferService.serveFile(manifest, file)
            }
        }
    }

    /**
     * Offline-queue flush: messages created while no peer was connected are
     * stored QUEUED in Room; when a peer connects they are broadcast
     * (mesh-relayed) and marked SENT. This is the automatic sync.
     */
    private fun flushQueuedMessages() {
        appScope.launch {
            val queued = repository.queuedMessages()
            for (msg in queued) {
                val payload = JSONObject().apply {
                    put("type", "TEXT")
                    put("msgId", msg.id)
                    put("chatId", msg.chatId)
                    put("senderId", msg.senderId)
                    put("senderName", msg.senderName)
                    put("body", repository.decrypt(msg))
                    put("msgType", msg.type)
                }
                MeshService.broadcastStatic(
                    MeshProtocol.wrapRelay(payload, MeshProtocol.newSeenId())
                )
                repository.markMessageStatus(msg.id, MessageStatus.SENT)
            }
        }
    }

    private fun handleMeshFrame(from: String, json: JSONObject) {
        appScope.launch {
            when (json.optString("type")) {
                "TEXT" -> {
                    val chatId = json.optString("chatId")
                    val senderId = json.optString("senderId")
                    val senderName = json.optString("senderName", from)
                    val body = json.optString("body")
                    val msgType = MessageType.fromName(json.optString("msgType", "TEXT"))
                    if (chatId.isNotEmpty() && body.isNotEmpty()) {
                        // The chat-list preview must never show the raw
                        // JSON body of a media/location message.
                        val preview = when (msgType) {
                            MessageType.IMAGE, MessageType.VIDEO, MessageType.FILE ->
                                MessagePayloads.parseMediaBody(body)?.fileName
                                    ?: body.take(80)
                            MessageType.LOCATION ->
                                getString(R.string.chat_location_shared)
                            else -> body.take(80)
                        }
                        val media = if (msgType == MessageType.IMAGE ||
                            msgType == MessageType.VIDEO || msgType == MessageType.FILE
                        ) {
                            MessagePayloads.parseMediaBody(body)
                        } else {
                            null
                        }
                        repository.receiveMessage(
                            chatId, senderName, senderId, senderName, body,
                            type = msgType,
                            previewText = preview,
                            attachmentName = media?.fileName,
                            attachmentSize = media?.fileSize ?: 0L
                        )
                    }
                }
                "LOCATION" -> {
                    val memberId = json.optString("memberId")
                    val lat = json.optDouble("lat", Double.NaN)
                    val lon = json.optDouble("lon", Double.NaN)
                    if (memberId.isNotEmpty() && !lat.isNaN() && !lon.isNaN()) {
                        repository.saveLocation(
                            memberId, lat, lon,
                            json.optDouble("accuracy", 0.0).toFloat(),
                            json.optDouble("bearing", 0.0).toFloat(),
                            0f
                        )
                        repository.upsertMember(
                            com.bondhunet.app.data.Member(
                                id = memberId,
                                groupId = "",
                                displayName = json.optString("name", memberId),
                                deviceAddress = from,
                                isOnline = true,
                                batteryLevel = json.optInt("battery", -1),
                                lastSeenAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                "SOS" -> {
                    val senderId = json.optString("senderId")
                    val senderName = json.optString("senderName", from)
                    if (json.optBoolean("cancelled", false)) {
                        repository.logAlert("SOS_CANCEL", senderId, senderName)
                    } else {
                        repository.recordSos(
                            senderId, senderName,
                            json.optDouble("lat", Double.NaN).takeIf { !it.isNaN() },
                            json.optDouble("lon", Double.NaN).takeIf { !it.isNaN() },
                            json.optString("message")
                        )
                        repository.logAlert("SOS", senderId, senderName)
                        announcer.announceSosSent()
                    }
                }
                "HELLO" -> {
                    val peerId = json.optString("deviceId", from)
                    repository.upsertMember(
                        com.bondhunet.app.data.Member(
                            id = peerId,
                            groupId = "",
                            displayName = json.optString("displayName", peerId),
                            deviceAddress = from,
                            isOnline = true,
                            batteryLevel = json.optInt("battery", -1),
                            lastSeenAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    override fun onTerminate() {
        announcer.shutdown()
        super.onTerminate()
    }
}
