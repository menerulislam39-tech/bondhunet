package com.bondhunet.app.ui.map

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Offline map text + icons (v1.3a).
 *
 * MapLibre Native has no local-font fallback: without glyph PBFs the map
 * cannot draw ANY text, which is why v1.2 showed no street or place names.
 * The glyphs (Noto Sans Regular/Bold — Latin + Bengali ranges, ~440 KB)
 * and the Protomaps light sprite (~50 KB) are downloaded once from the
 * same public hosts as the map tiles, and stored under files/mapstyle/.
 * They are NOT bundled in the APK: binary assets cannot go through the
 * snapshot push, and they would bloat every install. The map works
 * without them — the label layers simply draw nothing until the first
 * online moment downloads them (map-pack download, or opening the map
 * while online).
 */
data class MapStyleAssetPaths(
    /** Glyphs URL template, e.g. file:///.../glyphs/{fontstack}/{range}.pbf */
    val glyphsUrl: String,
    /** Sprite base URL, e.g. file:///.../sprite (MapLibre adds .json/.png) */
    val spriteUrl: String
)

private const val ASSET_VERSION = 1
private const val GLYPH_BASE = "https://tiles.openfreemap.org/fonts/"
private const val SPRITE_BASE =
    "https://raw.githubusercontent.com/protomaps/basemaps-assets/main/sprites/v4/"

/** Paths to the downloaded glyphs/sprite, or null when not downloaded yet. */
fun mapStyleAssetPaths(context: Context): MapStyleAssetPaths? {
    val dir = File(context.filesDir, "mapstyle")
    val marker = File(dir, "version.txt")
    if (marker.readTextOrNull() != ASSET_VERSION.toString()) return null
    val glyphsDir = File(dir, "glyphs")
    if (!File(glyphsDir, "NotoSans/0-255.pbf").exists()) return null
    return MapStyleAssetPaths(
        glyphsUrl = "file://${glyphsDir.absolutePath}/{fontstack}/{range}.pbf",
        spriteUrl = "file://${dir.absolutePath}/sprite"
    )
}

/**
 * Downloads the glyphs + sprite once (best-effort, ~500 KB). Returns true
 * when everything is on disk afterwards. Safe to call from any thread.
 */
fun downloadMapStyleAssets(context: Context): Boolean {
    if (mapStyleAssetPaths(context) != null) return true
    return try {
        val dir = File(context.filesDir, "mapstyle")
        val glyphsDir = File(dir, "glyphs")
        downloadFile(
            GLYPH_BASE + "Noto%20Sans%20Regular/0-255.pbf",
            File(glyphsDir, "NotoSans/0-255.pbf")
        )
        downloadFile(
            GLYPH_BASE + "Noto%20Sans%20Regular/2304-2559.pbf",
            File(glyphsDir, "NotoSans/2304-2559.pbf")
        )
        downloadFile(
            GLYPH_BASE + "Noto%20Sans%20Regular/2560-2815.pbf",
            File(glyphsDir, "NotoSans/2560-2815.pbf")
        )
        downloadFile(
            GLYPH_BASE + "Noto%20Sans%20Bold/0-255.pbf",
            File(glyphsDir, "NotoSansBold/0-255.pbf")
        )
        downloadFile(
            GLYPH_BASE + "Noto%20Sans%20Bold/2304-2559.pbf",
            File(glyphsDir, "NotoSansBold/2304-2559.pbf")
        )
        downloadFile(SPRITE_BASE + "light.json", File(dir, "sprite.json"))
        downloadFile(SPRITE_BASE + "light.png", File(dir, "sprite.png"))
        downloadFile(SPRITE_BASE + "light@2x.json", File(dir, "sprite@2x.json"))
        downloadFile(SPRITE_BASE + "light@2x.png", File(dir, "sprite@2x.png"))
        // Marker last: an interrupted download leaves no marker, so the
        // next attempt re-downloads instead of trusting partial files.
        File(dir, "version.txt").writeText(ASSET_VERSION.toString())
        true
    } catch (_: Exception) {
        false
    }
}

private fun downloadFile(url: String, dest: File) {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "BondhuNet/1.3 (Android)")
        instanceFollowRedirects = true
    }
    try {
        if (conn.responseCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException("HTTP ${conn.responseCode} for $url")
        }
        dest.parentFile?.mkdirs()
        conn.inputStream.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        if (dest.length() == 0L) throw IllegalStateException("empty file for $url")
    } finally {
        conn.disconnect()
    }
}

private fun File.readTextOrNull(): String? = try {
    readText()
} catch (_: Exception) {
    null
}
