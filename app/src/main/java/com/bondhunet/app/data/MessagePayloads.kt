package com.bondhunet.app.data

import org.json.JSONObject

/**
 * Structured bodies for non-text chat messages (v1.2).
 *
 * The message body is stored encrypted in Room, and the mesh TEXT frame
 * carries it as-is — so the file manifest and the location both travel
 * inside the body itself. That keeps everything self-contained: a
 * receiver that gets the message also gets everything it needs to fetch
 * the file or to open the map, with no extra frame and no database
 * migration. The chat-list preview never shows this JSON: senders pass a
 * separate display text, receivers compute the preview from the type.
 *
 * Media body: {"t":"Photo","f":"<fileId>","n":"<fileName>",
 *   "s":<sizeBytes>,"h":"<sha256 hex>","c":<chunkCount>}
 * Location body: {"lat":24.3745,"lon":88.6042,"name":"Menarul",
 *   "ts":1796000000000}
 */
object MessagePayloads {

    data class MediaInfo(
        val displayText: String,
        val fileId: String,
        val fileName: String,
        val fileSize: Long,
        val sha256: String,
        val chunkCount: Int
    )

    data class LocationInfo(
        val latitude: Double,
        val longitude: Double,
        val name: String,
        val timestamp: Long
    )

    fun mediaBody(
        displayText: String,
        fileId: String,
        fileName: String,
        fileSize: Long,
        sha256: String,
        chunkCount: Int
    ): String = JSONObject().apply {
        put("t", displayText)
        put("f", fileId)
        put("n", fileName)
        put("s", fileSize)
        put("h", sha256)
        put("c", chunkCount)
    }.toString()

    fun parseMediaBody(body: String): MediaInfo? {
        return try {
            val json = JSONObject(body)
            val fileId = json.optString("f")
            val fileName = json.optString("n")
            val sha256 = json.optString("h")
            val chunkCount = json.optInt("c", -1)
            if (fileId.isEmpty() || fileName.isEmpty() || sha256.isEmpty() ||
                chunkCount < 0
            ) return null
            MediaInfo(
                displayText = json.optString("t", fileName),
                fileId = fileId,
                fileName = fileName,
                fileSize = json.optLong("s", 0),
                sha256 = sha256,
                chunkCount = chunkCount
            )
        } catch (_: Exception) {
            null
        }
    }

    fun locationBody(
        latitude: Double,
        longitude: Double,
        name: String,
        timestamp: Long = System.currentTimeMillis()
    ): String =
        JSONObject().apply {
            put("lat", latitude)
            put("lon", longitude)
            put("name", name)
            put("ts", timestamp)
        }.toString()

    fun parseLocationBody(body: String): LocationInfo? {
        return try {
            val json = JSONObject(body)
            val lat = json.optDouble("lat", Double.NaN)
            val lon = json.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return null
            LocationInfo(
                latitude = lat,
                longitude = lon,
                name = json.optString("name", ""),
                timestamp = json.optLong("ts", 0)
            )
        } catch (_: Exception) {
            null
        }
    }
}
