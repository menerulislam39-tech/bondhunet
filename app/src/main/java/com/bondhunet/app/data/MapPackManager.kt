package com.bondhunet.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.bondhunet.app.network.FileManifest
import com.bondhunet.app.ui.map.downloadMapStyleAssets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Builds and owns the offline map pack (v1.2).
 *
 * The pack is a local MBTiles archive (SQLite) at files/maps/<area>.mbtiles,
 * built tile-by-tile from OpenFreeMap's public vector tiles. It is NEVER
 * bundled in the APK. Download is user-initiated (a button, with the
 * estimated size shown first) and resumable: tiles already present in the
 * temporary database are skipped on the next run, so a cancelled or failed
 * download picks up where it stopped instead of starting over.
 *
 * Mesh sharing is done by the generic [com.bondhunet.app.network.FileTransferService]
 * (chunking, retry, SHA-256 verification); this class only installs a
 * verified received file as the pack ([installPackFile]) and tracks the
 * quiet "a nearby phone has a map" notice.
 */
class MapPackManager(private val context: Context) {

    enum class Source { ONLINE, MESH }

    sealed interface DownloadState {
        data object Idle : DownloadState
        data class Downloading(
            val areaId: String,
            val tilesDone: Int,
            val tilesTotal: Int,
            val bytesDone: Long,
            val source: Source
        ) : DownloadState

        data class Ready(val info: PackInfo) : DownloadState
        data class Failed(val areaId: String, val message: String) : DownloadState
    }

    data class PackInfo(
        val areaId: String,
        val version: String,
        val sizeBytes: Long,
        val sha256: String
    )

    /** A pack a nearby phone announced — shown as ONE quiet card in Settings. */
    data class AvailablePack(
        val areaId: String,
        val version: String,
        val sizeBytes: Long,
        val fromAddress: String,
        val manifest: FileManifest
    )

    /** Live mesh-transfer progress (chunks), shown only in the Settings map section. */
    data class MeshProgress(
        val areaId: String,
        val version: String,
        val chunksReceived: Int,
        val chunkCount: Int,
        val fromAddress: String
    )

    private val prefs = context.getSharedPreferences("bondhunet_mappack", Context.MODE_PRIVATE)

    private val _downloadState = MutableStateFlow<DownloadState>(loadSavedState())
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private val _meshProgress = MutableStateFlow<MeshProgress?>(null)
    val meshProgress: StateFlow<MeshProgress?> = _meshProgress.asStateFlow()

    private val _availableFromPeer = MutableStateFlow<AvailablePack?>(null)
    val availableFromPeer: StateFlow<AvailablePack?> = _availableFromPeer.asStateFlow()

    @Volatile
    private var downloadCancelled = false

    @Volatile
    private var downloadRunning = false

    private fun loadSavedState(): DownloadState {
        val info = currentPack()
        return if (info != null) DownloadState.Ready(info) else DownloadState.Idle
    }

    fun mapsDir(): File = File(context.filesDir, MapPack.PACK_DIR_NAME).apply { mkdirs() }

    fun packFile(areaId: String): File =
        File(mapsDir(), "$areaId${MapPack.PACK_EXTENSION}")

    private fun tempFile(areaId: String): File =
        File(mapsDir(), "$areaId.tmp${MapPack.PACK_EXTENSION}")

    fun currentPack(): PackInfo? {
        val areaId = prefs.getString(KEY_AREA_ID, null) ?: return null
        val version = prefs.getString(KEY_VERSION, null) ?: return null
        val file = packFile(areaId)
        if (!file.exists()) return null
        return PackInfo(
            areaId = areaId,
            version = version,
            sizeBytes = prefs.getLong(KEY_SIZE, file.length()),
            sha256 = prefs.getString(KEY_SHA256, "") ?: ""
        )
    }

    fun hasPack(): Boolean = currentPack() != null

    /** MapLibre URL for the finished pack, or null when there is no pack. */
    fun mbtilesUrl(): String? =
        currentPack()?.let { "mbtiles://${packFile(it.areaId).absolutePath}" }

    fun dismissAvailable() {
        _availableFromPeer.value = null
    }

    fun noteAvailableFromPeer(available: AvailablePack) {
        // Only one quiet notice, and never while we already have that pack.
        val current = currentPack()
        if (current != null && current.areaId == available.areaId &&
            current.version >= available.version
        ) return
        _availableFromPeer.value = available
    }

    fun setMeshProgress(progress: MeshProgress?) {
        _meshProgress.value = progress
    }

    // ------------------------------------------------------------------
    // Online download: build the MBTiles pack tile by tile.
    // ------------------------------------------------------------------

    fun startDownload(areaId: String) {
        val area = MapPack.areaById(areaId) ?: return
        startDownloadArea(area)
    }

    /**
     * v1.3b: download a pack built from a [MapPack.MapArea] directly —
     * used for the "20 km around me" pack, which is not in
     * [MapPack.AREAS]. Shares the exact same download path as
     * [startDownload].
     */
    fun startDownloadArea(area: MapPack.MapArea) {
        if (downloadRunning) return
        downloadCancelled = false
        downloadRunning = true
        _downloadState.value = DownloadState.Downloading(area.id, 0, MapPack.tileCount(area), 0, Source.ONLINE)
        thread(name = "mappack-download", isDaemon = true) {
            try {
                downloadPack(area)
                // v1.3a: the pack is useless without labels — fetch the
                // label fonts + icons now that we are online anyway.
                // Best-effort: a failure here leaves the map working,
                // just without street names until the next online moment.
                downloadMapStyleAssets(context)
            } catch (e: Exception) {
                if (!downloadCancelled) {
                    _downloadState.value =
                        DownloadState.Failed(area.id, e.message ?: "download failed")
                }
            } finally {
                downloadRunning = false
            }
        }
    }

    fun cancelDownload() {
        downloadCancelled = true
    }

    private fun downloadPack(area: MapPack.MapArea) {
        // Learn the current tile URL template (versioned). Fall back to the
        // last-known-good template when the TileJSON fetch fails.
        val fetched = MapPack.fetchTileTemplate()
        val template = fetched?.first ?: MapPack.FALLBACK_TILE_TEMPLATE
        val version = fetched?.second
            ?: MapPack.versionFromTemplate(template)
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val tmp = tempFile(area.id)
        val db = openOrRecreate(tmp)
        try {
            createTablesIfNeeded(db)
            val existing = existingTiles(db)
            val tiles = MapPack.allTiles(area)
            // v1.3a: fetch 8 tiles at once instead of one-by-one. A 1,889-tile
            // pack took many minutes sequentially (one HTTP round-trip per
            // tile); in parallel it is several times faster. Fetchers only
            // download (a fresh connection per tile is thread-safe); this
            // thread alone writes to SQLite, draining a queue in batches.
            // Tiles already present are skipped, so a cancelled or failed
            // download still resumes where it stopped.
            val missing = tiles.filter { tile ->
                !existing.contains("${tile.z}/${tile.x}/${tile.y}")
            }
            val fetchedQueue = ConcurrentLinkedQueue<Pair<MapPack.Tile, ByteArray>>()
            val tilesDone = AtomicInteger(existing.size)
            val bytesDone = AtomicLong(0L)
            val pool = Executors.newFixedThreadPool(8)
            try {
                val futures = missing.map { tile ->
                    pool.submit {
                        if (downloadCancelled) return@submit
                        val bytes = downloadTileWithRetry(template, tile) ?: return@submit
                        fetchedQueue.add(tile to bytes)
                        val done = tilesDone.incrementAndGet()
                        val totalBytes = bytesDone.addAndGet(bytes.size.toLong())
                        if (done % 25 == 0) {
                            _downloadState.value = DownloadState.Downloading(
                                area.id, done, tiles.size, totalBytes, Source.ONLINE
                            )
                        }
                    }
                }
                var inserted = 0
                var sinceFlush = 0
                db.beginTransaction()
                try {
                    while (inserted < missing.size) {
                        if (downloadCancelled) {
                            db.endTransaction()
                            _downloadState.value = DownloadState.Idle
                            return
                        }
                        val item = fetchedQueue.poll()
                        if (item == null) {
                            // Nothing fetched yet — stop only when every
                            // fetcher is done (failed tiles are skipped,
                            // exactly like the old sequential loop).
                            if (futures.all { it.isDone }) break
                            Thread.sleep(25)
                            continue
                        }
                        insertTile(db, item.first, item.second)
                        inserted++
                        if (++sinceFlush >= 50) {
                            db.setTransactionSuccessful()
                            db.endTransaction()
                            db.beginTransaction()
                            sinceFlush = 0
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    try {
                        db.endTransaction()
                    } catch (_: Exception) {
                    }
                }
            } finally {
                pool.shutdownNow()
            }
            writeMetadata(db, area, version)
            db.close()
            val sha = sha256(tmp)
            val finalFile = packFile(area.id)
            if (finalFile.exists()) finalFile.delete()
            if (!tmp.renameTo(finalFile)) throw IllegalStateException("could not install pack")
            savePackInfo(area.id, version, finalFile.length(), sha)
            _downloadState.value = DownloadState.Ready(
                PackInfo(area.id, version, finalFile.length(), sha)
            )
        } finally {
            try {
                if (db.isOpen) db.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun openOrRecreate(file: File): SQLiteDatabase {
        return try {
            SQLiteDatabase.openOrCreateDatabase(file, null)
        } catch (_: Exception) {
            // A crashed build can leave a corrupt temp file — start fresh.
            file.delete()
            SQLiteDatabase.openOrCreateDatabase(file, null)
        }
    }

    private fun createTablesIfNeeded(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata (name TEXT, value TEXT)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS tiles (" +
                "zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, " +
                "tile_data BLOB)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS tiles_idx ON tiles " +
                "(zoom_level, tile_column, tile_row)"
        )
    }

    private fun existingTiles(db: SQLiteDatabase): HashSet<String> {
        val out = HashSet<String>()
        val cursor = db.rawQuery(
            "SELECT zoom_level, tile_column, tile_row FROM tiles", null
        )
        cursor.use {
            while (it.moveToNext()) {
                val z = it.getInt(0)
                val x = it.getInt(1)
                // MBTiles stores TMS rows (flipped y); convert back to XYZ.
                val tmsY = it.getInt(2)
                val y = (1 shl z) - 1 - tmsY
                out.add("$z/$x/$y")
            }
        }
        return out
    }

    private fun insertTile(db: SQLiteDatabase, tile: MapPack.Tile, bytes: ByteArray) {
        // MBTiles uses the TMS scheme: tile_row is the Y flipped from XYZ.
        val tmsY = (1 shl tile.z) - 1 - tile.y
        val stmt = db.compileStatement(
            "INSERT OR REPLACE INTO tiles " +
                "(zoom_level, tile_column, tile_row, tile_data) VALUES (?,?,?,?)"
        )
        stmt.use {
            it.bindLong(1, tile.z.toLong())
            it.bindLong(2, tile.x.toLong())
            it.bindLong(3, tmsY.toLong())
            it.bindBlob(4, bytes)
            it.executeInsert()
        }
    }

    private fun downloadTileWithRetry(template: String, tile: MapPack.Tile): ByteArray? {
        repeat(3) { attempt ->
            try {
                val conn = (URL(MapPack.tileUrl(template, tile)).openConnection()
                    as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "BondhuNet/1.2 (Android)")
                    instanceFollowRedirects = true
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_OK) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    conn.disconnect()
                    if (bytes.isNotEmpty()) return bytes
                    // Empty tile (open water / no features): store nothing,
                    // but count it as done so we never re-request it.
                    return ByteArray(0)
                }
                if (code == HttpURLConnection.HTTP_NOT_FOUND) return ByteArray(0)
                conn.disconnect()
            } catch (_: Exception) {
                // Retry below.
            }
            if (attempt < 2) Thread.sleep(500)
        }
        return null
    }

    private fun writeMetadata(db: SQLiteDatabase, area: MapPack.MapArea, version: String) {
        val bounds = "${area.minLon},${area.minLat},${area.maxLon},${area.maxLat}"
        val centerLon = (area.minLon + area.maxLon) / 2.0
        val centerLat = (area.minLat + area.maxLat) / 2.0
        val tileJson = JSONObject().apply {
            put("tilejson", "3.0.0")
            put("name", "BondhuNet ${area.nameEn}")
            put("attribution", MapPack.ATTRIBUTION)
            put("scheme", "xyz")
            put("minzoom", 0)
            put("maxzoom", area.maxZoom)
            put("bounds", JSONArray().apply {
                put(area.minLon); put(area.minLat); put(area.maxLon); put(area.maxLat)
            })
            put("vector_layers", JSONArray().apply {
                // OpenMapTiles schema layers (OpenFreeMap planet tiles).
                val layers = listOf(
                    "aerodrome_label" to "String", "aeroway" to "String",
                    "boundary" to "Number", "building" to "String",
                    "housenumber" to "String", "landcover" to "String",
                    "landuse" to "String", "mountain_peak" to "String",
                    "park" to "String", "place" to "String",
                    "poi" to "String", "transportation" to "String",
                    "transportation_name" to "String", "water" to "String",
                    "water_name" to "String", "waterway" to "String"
                )
                for ((id, _) in layers) {
                    put(JSONObject().apply {
                        put("id", id)
                        put("fields", JSONObject())
                        put("minzoom", 0)
                        put("maxzoom", 14)
                    })
                }
            })
        }
        val meta = mapOf(
            "name" to "BondhuNet ${area.nameEn}",
            "format" to "pbf",
            "bounds" to bounds,
            "center" to "$centerLon,$centerLat,7",
            "minzoom" to "0",
            "maxzoom" to area.maxZoom.toString(),
            "attribution" to MapPack.ATTRIBUTION,
            "version" to version,
            "json" to tileJson.toString()
        )
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                "INSERT OR REPLACE INTO metadata (name, value) VALUES (?,?)"
            )
            stmt.use {
                for ((k, v) in meta) {
                    it.bindString(1, k)
                    it.bindString(2, v)
                    it.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ------------------------------------------------------------------
    // Pack management.
    // ------------------------------------------------------------------

    fun deletePack() {
        val info = currentPack()
        if (info != null) {
            packFile(info.areaId).delete()
            tempFile(info.areaId).delete()
        }
        prefs.edit().remove(KEY_AREA_ID).remove(KEY_VERSION)
            .remove(KEY_SIZE).remove(KEY_SHA256).apply()
        _downloadState.value = DownloadState.Idle
    }

    private fun savePackInfo(areaId: String, version: String, sizeBytes: Long, sha256: String) {
        prefs.edit()
            .putString(KEY_AREA_ID, areaId)
            .putString(KEY_VERSION, version)
            .putLong(KEY_SIZE, sizeBytes)
            .putString(KEY_SHA256, sha256)
            .apply()
    }

    // ------------------------------------------------------------------
    // Mesh install: the transfer service already verified the file's
    // SHA-256 — installing here only records it as the current pack.
    // ------------------------------------------------------------------

    /**
     * Install a verified received pack file as the current pack. The file
     * must already be at its final location (the transfer service renamed
     * its temp file there after a successful hash check). Returns false
     * if the file is missing.
     */
    fun installPackFile(areaId: String, version: String, file: File, sha256: String): Boolean {
        if (!file.exists()) return false
        savePackInfo(areaId, version, file.length(), sha256)
        _downloadState.value = DownloadState.Ready(
            PackInfo(areaId, version, file.length(), sha256)
        )
        return true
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

    companion object {
        private const val KEY_AREA_ID = "pack_area_id"
        private const val KEY_VERSION = "pack_version"
        private const val KEY_SIZE = "pack_size"
        private const val KEY_SHA256 = "pack_sha256"
    }
}
