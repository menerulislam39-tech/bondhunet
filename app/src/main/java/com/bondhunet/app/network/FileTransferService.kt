package com.bondhunet.app.network

import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Reusable chunked file transfer over the mesh (v1.2).
 *
 * ONE mechanism serves both uses:
 * - Chat media (kind MEDIA): a photo, video or generic file attached to a
 *   chat message. The manifest travels inside the chat message body, so no
 *   separate announce is needed for the first send.
 * - Offline map packs (kind MAP_PACK): announced on peer connect and
 *   periodically, with version metadata in `extra`.
 *
 * DESIGN (deliberately simple, works at any hop distance):
 * - A file is split into 64 KB chunks. A manifest describes it: file id,
 *   display name, size, SHA-256, chunk count, kind, and kind metadata.
 * - FILE_REQUEST and FILE_CHUNK are ALWAYS sent as RELAY broadcasts (TTL 4),
 *   never direct. A relayed request reaches the holder at any hop distance
 *   and the relayed chunk reaches the requester the same way — so transfer
 *   works in group chats across multiple hops, not just between direct
 *   neighbours. The requester filters chunks by fileId + chunkIndex and
 *   ignores duplicates (several holders may answer the same request).
 * - The fetcher asks for chunks SEQUENTIALLY, one at a time, with a
 *   ~120 ms gap: slow, low-priority background traffic that never hogs
 *   the mesh. Each chunk has a 10 s timeout and 3 retries.
 * - Chunks are written to a temp file (pre-sized); on the last chunk the
 *   whole file's SHA-256 is verified, and ONLY on a match is the temp
 *   file renamed to its final name. A failed hash is discarded, never
 *   installed. No file is ever installed unverified.
 * - A single fetch runs at a time per device (one file after another);
 *   serving chunks is stateless, so any number of peers can fetch from
 *   this phone at once.
 * - The 25 MB frame cap is respected: a chunk frame is ~87 KB (64 KB of
 *   bytes as Base64) — far below the cap, however large the file is.
 */
data class FileManifest(
    val fileId: String,
    val name: String,
    val sizeBytes: Long,
    val sha256: String,
    val chunkCount: Int,
    val kind: String,
    val extra: JSONObject? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", MeshProtocol.TYPE_FILE_ANNOUNCE)
        put("fileId", fileId)
        put("name", name)
        put("sizeBytes", sizeBytes)
        put("sha256", sha256)
        put("chunkCount", chunkCount)
        put("kind", kind)
        if (extra != null) put("extra", extra)
    }

    companion object {
        fun fromJson(json: JSONObject): FileManifest? {
            val fileId = json.optString("fileId")
            val name = json.optString("name")
            val sizeBytes = json.optLong("sizeBytes", -1)
            val sha256 = json.optString("sha256")
            val chunkCount = json.optInt("chunkCount", -1)
            val kind = json.optString("kind")
            if (fileId.isEmpty() || name.isEmpty() || sizeBytes < 0 ||
                sha256.isEmpty() || chunkCount < 0 || kind.isEmpty()
            ) return null
            return FileManifest(
                fileId, name, sizeBytes, sha256, chunkCount, kind,
                json.optJSONObject("extra")
            )
        }
    }
}

class FileTransferService : MeshService.Listener {

    interface Listener {
        fun onFileAnnounced(manifest: FileManifest, fromAddress: String) {}
        fun onFileProgress(fileId: String, received: Int, total: Int) {}
        fun onFileReceived(manifest: FileManifest, file: File) {}
        fun onFileFailed(fileId: String, reason: String) {}
        fun onPeerConnected(address: String) {}
    }

    data class Progress(val fileId: String, val received: Int, val total: Int)

    private val listeners = CopyOnWriteArrayList<Listener>()

    /** Files this phone serves: fileId -> local file (must exist). */
    private val served = ConcurrentHashMap<String, ServedFile>()

    private data class ServedFile(val manifest: FileManifest, val file: File)

    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val progress: StateFlow<Map<String, Progress>> = _progress.asStateFlow()

    /** Failed fetches: fileId -> reason. Cleared when a fetch (re)starts. */
    private val _failed = MutableStateFlow<Map<String, String>>(emptyMap())
    val failed: StateFlow<Map<String, String>> = _failed.asStateFlow()

    private data class FetchSession(
        val manifest: FileManifest,
        val destFile: File,
        val received: BooleanArray,
        var nextIndex: Int = 0,
        var retries: Int = 0
    )

    private val fetchLock = Object()

    @Volatile
    private var fetch: FetchSession? = null

    @Volatile
    private var fetchAborted = false

    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)

    /**
     * Gate for serving chunks. Map packs respect the user's mesh-sharing
     * toggle (set by the Application); chat media a user chose to send is
     * always served. Default: serve everything.
     */
    var serveGate: (FileManifest) -> Boolean = { true }

    // ------------------------------------------------------------------
    // Serving.
    // ------------------------------------------------------------------

    fun serveFile(manifest: FileManifest, file: File) {
        served[manifest.fileId] = ServedFile(manifest, file)
    }

    fun stopServing(fileId: String) {
        served.remove(fileId)
    }

    fun isServing(fileId: String): Boolean = served.containsKey(fileId)

    // ------------------------------------------------------------------
    // Announce (relayed broadcast — reaches direct + multi-hop peers).
    // ------------------------------------------------------------------

    fun announce(manifest: FileManifest) {
        MeshService.broadcastStatic(
            MeshProtocol.wrapRelay(manifest.toJson(), MeshProtocol.newSeenId())
        )
    }

    fun announceTo(manifest: FileManifest, address: String) {
        MeshService.instance?.sendTo(address, manifest.toJson())
    }

    // ------------------------------------------------------------------
    // Fetch (one active fetch at a time; sequential chunks, retry, verify).
    // ------------------------------------------------------------------

    fun isFetching(fileId: String): Boolean = fetch?.manifest?.fileId == fileId

    fun startFetch(manifest: FileManifest, destFile: File) {
        if (manifest.sha256.isEmpty()) {
            fail(manifest.fileId, "no hash")
            return
        }
        if (fetch != null) return
        _failed.value = _failed.value - manifest.fileId
        if (destFile.exists() && destFile.length() == manifest.sizeBytes) {
            // Already have a file of the right size — trust it only if
            // the hash matches; otherwise delete it and fetch for real.
            if (sha256(destFile).equals(manifest.sha256, ignoreCase = true)) {
                listeners.forEach { it.onFileReceived(manifest, destFile) }
                return
            }
            destFile.delete()
        }
        val session = FetchSession(
            manifest = manifest,
            destFile = destFile,
            received = BooleanArray(manifest.chunkCount)
        )
        fetch = session
        fetchAborted = false
        setProgress(manifest.fileId, 0, manifest.chunkCount)
        thread(name = "file-fetch", isDaemon = true) {
            fetchLoop(session)
        }
    }

    fun cancelFetch(fileId: String) {
        val session = fetch
        if (session?.manifest?.fileId == fileId) {
            abortFetch()
        }
    }

    private fun fetchLoop(session: FetchSession) {
        val manifest = session.manifest
        val tmp = File(session.destFile.absolutePath + ".tmp")
        try {
            RandomAccessFile(tmp, "rw").use { it.setLength(manifest.sizeBytes) }
            while (session.nextIndex < session.manifest.chunkCount) {
                if (fetchAborted || fetch !== session) return
                requestChunk(session, session.nextIndex)
                // Wait for the chunk, polling so a notify missed in the
                // tiny check-then-wait window only costs 500 ms, not 10 s.
                val deadline = System.currentTimeMillis() + CHUNK_TIMEOUT_MS
                var got = session.received[session.nextIndex]
                while (!got && System.currentTimeMillis() < deadline &&
                    !fetchAborted && fetch === session
                ) {
                    synchronized(fetchLock) {
                        try {
                            fetchLock.wait(500)
                        } catch (_: InterruptedException) {
                        }
                    }
                    got = session.received[session.nextIndex]
                }
                if (fetchAborted || fetch !== session) return
                if (got) {
                    session.nextIndex++
                    session.retries = 0
                    setProgress(
                        manifest.fileId,
                        session.received.count { it }, session.manifest.chunkCount
                    )
                    listeners.forEach {
                        it.onFileProgress(
                            manifest.fileId,
                            session.received.count { it }, session.manifest.chunkCount
                        )
                    }
                    // Throttle: small gap between chunks, low priority.
                    Thread.sleep(CHUNK_GAP_MS)
                } else {
                    session.retries++
                    if (session.retries > MAX_CHUNK_RETRIES) {
                        abortFetch()
                        fail(manifest.fileId, "chunk timeout")
                        return
                    }
                    Thread.sleep(500)
                }
            }
            // All chunks received — verify SHA-256, then install.
            val actual = sha256(tmp)
            if (!actual.equals(manifest.sha256, ignoreCase = true)) {
                tmp.delete()
                clearProgress(manifest.fileId)
                fail(manifest.fileId, "hash mismatch")
                return
            }
            if (session.destFile.exists()) session.destFile.delete()
            if (!tmp.renameTo(session.destFile)) {
                tmp.delete()
                clearProgress(manifest.fileId)
                fail(manifest.fileId, "install failed")
                return
            }
            clearProgress(manifest.fileId)
            listeners.forEach { it.onFileReceived(manifest, session.destFile) }
        } catch (_: Exception) {
            tmp.delete()
            clearProgress(manifest.fileId)
            fail(manifest.fileId, "io error")
        } finally {
            if (fetch === session) fetch = null
        }
    }

    private fun requestChunk(session: FetchSession, chunkIndex: Int) {
        val payload = JSONObject().apply {
            put("type", MeshProtocol.TYPE_FILE_REQUEST)
            put("fileId", session.manifest.fileId)
            put("chunkIndex", chunkIndex)
        }
        // Always a relay broadcast: reaches the holder at any hop distance.
        MeshService.broadcastStatic(
            MeshProtocol.wrapRelay(payload, MeshProtocol.newSeenId())
        )
    }

    private fun abortFetch() {
        fetchAborted = true
        val session = fetch
        fetch = null
        if (session != null) {
            File(session.destFile.absolutePath + ".tmp").delete()
            clearProgress(session.manifest.fileId)
        }
        synchronized(fetchLock) { fetchLock.notifyAll() }
    }

    private fun fail(fileId: String, reason: String) {
        _failed.value = _failed.value + (fileId to reason)
        listeners.forEach { it.onFileFailed(fileId, reason) }
    }

    private fun setProgress(fileId: String, received: Int, total: Int) {
        _progress.value = _progress.value + (fileId to Progress(fileId, received, total))
    }

    private fun clearProgress(fileId: String) {
        _progress.value = _progress.value - fileId
    }

    // ------------------------------------------------------------------
    // Incoming frames.
    // ------------------------------------------------------------------

    override fun onFrame(fromAddress: String, json: JSONObject) {
        when (json.optString("type")) {
            MeshProtocol.TYPE_FILE_ANNOUNCE -> {
                val manifest = FileManifest.fromJson(json) ?: return
                listeners.forEach { it.onFileAnnounced(manifest, fromAddress) }
            }
            MeshProtocol.TYPE_FILE_REQUEST -> handleChunkRequest(json)
            MeshProtocol.TYPE_FILE_CHUNK -> handleChunk(json)
        }
    }

    override fun onPeerConnected(address: String) {
        listeners.forEach { it.onPeerConnected(address) }
    }

    override fun onPeerDisconnected(address: String) {
        // Fetches are relay broadcasts, not tied to one peer — a
        // disconnect does not abort them; the next chunk still arrives
        // via any other route, or the chunk times out and retries.
    }

    private fun handleChunkRequest(json: JSONObject) {
        val fileId = json.optString("fileId")
        val chunkIndex = json.optInt("chunkIndex", -1)
        if (fileId.isEmpty() || chunkIndex < 0) return
        val servedFile = served[fileId] ?: return
        if (!serveGate(servedFile.manifest)) return
        val bytes = readChunk(servedFile.file, chunkIndex) ?: return
        val payload = JSONObject().apply {
            put("type", MeshProtocol.TYPE_FILE_CHUNK)
            put("fileId", fileId)
            put("chunkIndex", chunkIndex)
            put("dataBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        // Always a relay broadcast: reaches the requester at any hop.
        MeshService.broadcastStatic(
            MeshProtocol.wrapRelay(payload, MeshProtocol.newSeenId())
        )
    }

    private fun handleChunk(json: JSONObject) {
        val session = fetch ?: return
        val fileId = json.optString("fileId")
        val chunkIndex = json.optInt("chunkIndex", -1)
        if (fileId != session.manifest.fileId) return
        if (chunkIndex < 0 || chunkIndex >= session.manifest.chunkCount) return
        if (session.received[chunkIndex]) return // duplicate (several holders answered)
        val bytes = try {
            Base64.decode(json.optString("dataBase64"), Base64.DEFAULT)
        } catch (_: Exception) {
            return
        }
        val tmp = File(session.destFile.absolutePath + ".tmp")
        try {
            RandomAccessFile(tmp, "rw").use { raf ->
                raf.seek(chunkIndex.toLong() * CHUNK_SIZE)
                raf.write(bytes)
            }
        } catch (_: Exception) {
            return
        }
        session.received[chunkIndex] = true
        synchronized(fetchLock) { fetchLock.notifyAll() }
    }

    private fun readChunk(file: File, chunkIndex: Int): ByteArray? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val offset = chunkIndex.toLong() * CHUNK_SIZE
                if (offset >= raf.length()) return null
                val size = minOf(CHUNK_SIZE.toLong(), raf.length() - offset).toInt()
                val bytes = ByteArray(size)
                raf.seek(offset)
                raf.readFully(bytes)
                bytes
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val KIND_MEDIA = "MEDIA"
        const val KIND_MAP_PACK = "MAP_PACK"

        /** One chunk of file data. A chunk frame is ~87 KB (Base64) — far below the 25 MB frame cap. */
        const val CHUNK_SIZE = 64 * 1024

        /** Largest single file the mesh will transfer (photos/videos/files). */
        const val MAX_FILE_BYTES = 50L * 1024 * 1024

        const val CHUNK_TIMEOUT_MS = 10_000L
        const val MAX_CHUNK_RETRIES = 3
        const val CHUNK_GAP_MS = 120L

        fun chunkCountFor(sizeBytes: Long): Int =
            ((sizeBytes + CHUNK_SIZE - 1) / CHUNK_SIZE).toInt()

        /**
         * Destination file for a downloaded chat media file. The name
         * encodes the local message id ("<msgId>_<fileName>") so the
         * completion handler can point the message at its file without
         * any extra registry.
         */
        fun mediaDestFile(dir: File, msgId: String, fileName: String): File {
            val safe = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .takeLast(80).ifEmpty { "file" }
            return File(dir, "${msgId}_$safe")
        }

        /** The message id encoded in a [mediaDestFile] name, or null. */
        fun msgIdFromMediaFile(file: File): String? {
            val id = file.name.substringBefore("_", "")
            return id.ifEmpty { null }
        }

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
