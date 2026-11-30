package com.bondhunet.app.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/**
 * Offline map packs for BondhuNet (v1.2).
 *
 * HONEST SOURCE NOTE — there is NO public pre-built Bangladesh .pmtiles
 * file anywhere. Protomaps publishes only daily *planet* builds
 * (~120-140 GB) at https://build.protomaps.com/<YYYYMMDD>.pmtiles, and a
 * country extract has to be cut out of one with the `pmtiles` CLI. So this
 * app does NOT download a single pack file: it builds the pack on the
 * phone, tile by tile, from OpenFreeMap's public vector-tile endpoint
 * (free, no key, OpenStreetMap data) and stores the tiles in a local
 * MBTiles archive (SQLite) that MapLibre renders natively via
 * `mbtiles://`. One phone downloads it once (online); other phones get
 * the finished file over the mesh (see [com.bondhunet.app.network.MapPackSync]).
 * The APK stays small because no map data is bundled in it.
 *
 * Tile source: OpenFreeMap planet tiles (OpenMapTiles schema, MVT).
 * The TileJSON at [TILE_JSON_URL] gives the current versioned tile URL
 * template — the unversioned /planet/{z}/{x}/{y}.pbf path returns EMPTY
 * tiles, so the versioned template must be used. Attribution is shown
 * under the map: © OpenStreetMap contributors · OpenFreeMap.
 */
object MapPack {

    /** TileJSON endpoint — read first to learn the current tile URL template. */
    const val TILE_JSON_URL = "https://tiles.openfreemap.org/planet"

    /** Last-known-good tile template (used only if the TileJSON fetch fails). */
    const val FALLBACK_TILE_TEMPLATE =
        "https://tiles.openfreemap.org/planet/20261122_124456_pt/{z}/{x}/{y}.pbf"

    const val ATTRIBUTION = "© OpenStreetMap contributors · OpenFreeMap"

    /** Rough average vector-tile size, used ONLY for download-size estimates. */
    const val AVG_TILE_BYTES = 12_000L

    const val PACK_DIR_NAME = "maps"
    const val PACK_EXTENSION = ".mbtiles"

    data class MapArea(
        val id: String,
        val nameEn: String,
        val nameBn: String,
        val minLon: Double,
        val minLat: Double,
        val maxLon: Double,
        val maxLat: Double,
        val maxZoom: Int
    )

    /**
     * Area packs. RAJSHAHI DISTRICT is FIRST and is the default pack: the
     * user asked for the Rajshahi district map only ("রাজশাহী জেলা মেপ
     * খালি দেও"). Its bbox is verified: Banglapedia puts the district at
     * 24°07′–24°43′ N, 88°17′–88°58′ E; the bbox below is those bounds
     * plus ~0.05° margin (also covers the 24.07–24.72 / 88.28–88.93
     * range). At maxZoom 14 the district pack is ~1,900 tiles, ~23 MB —
     * small enough to share over the mesh in ~350 chunks. The other
     * divisions follow; whole-Bangladesh is LAST as the secondary,
     * big-file option. Bounding boxes are approximate (with a small
     * margin) — a pack slightly larger than the area is fine.
     */
    val AREAS = listOf(
        MapArea("rajshahi-district", "Rajshahi district", "রাজশাহী জেলা", 88.23, 24.05, 89.02, 24.77, 14),
        MapArea("dhaka-city", "Dhaka city", "ঢাকা শহর", 90.30, 23.65, 90.55, 23.95, 14),
        MapArea("dhaka", "Dhaka division", "ঢাকা বিভাগ", 89.86, 23.32, 91.14, 24.92, 12),
        MapArea("chattogram", "Chattogram division", "চট্টগ্রাম বিভাগ", 90.85, 20.74, 92.68, 24.05, 12),
        MapArea("khulna", "Khulna division", "খুলনা বিভাগ", 88.90, 21.40, 90.10, 23.60, 12),
        MapArea("rajshahi", "Rajshahi division", "রাজশাহী বিভাগ", 88.03, 23.75, 89.85, 25.25, 12),
        MapArea("barishal", "Barishal division", "বরিশাল বিভাগ", 89.75, 21.65, 91.05, 23.05, 12),
        MapArea("sylhet", "Sylhet division", "সিলেট বিভাগ", 90.95, 24.05, 92.35, 25.25, 12),
        MapArea("rangpur", "Rangpur division", "রংপুর বিভাগ", 88.45, 25.05, 89.85, 26.63, 12),
        MapArea("mymensingh", "Mymensingh division", "ময়মনসিংহ বিভাগ", 89.85, 24.15, 91.25, 25.35, 12),
        MapArea("bd", "Whole Bangladesh", "পুরো বাংলাদেশ", 88.01, 20.74, 92.68, 26.63, 12)
    )

    /** The default / first pack: Rajshahi district. */
    const val DEFAULT_AREA_ID = "rajshahi-district"

    /**
     * v1.3b: a pack for 20 km around the user's own position. The bbox is
     * the fix ± 20 km (1° latitude ≈ 111.32 km; longitude degrees shrink
     * with cos(latitude)). Not in [AREAS] — it is built on demand from a
     * live fix, so its bounds are never fixed. At maxZoom 15 it is
     * ~1,700 tiles, ~20 MB.
     */
    fun aroundMeArea(lat: Double, lon: Double): MapArea {
        val dLat = 20.0 / 111.32
        val dLon = 20.0 / (111.32 * cos(Math.toRadians(lat)))
        return MapArea(
            id = "around-me",
            nameEn = "20 km around me",
            nameBn = "আমার আশেপাশে ২০ কিমি",
            minLon = (lon - dLon).coerceIn(-180.0, 180.0),
            minLat = (lat - dLat).coerceIn(-85.0, 85.0),
            maxLon = (lon + dLon).coerceIn(-180.0, 180.0),
            maxLat = (lat + dLat).coerceIn(-85.0, 85.0),
            maxZoom = 15
        )
    }

    val WHOLE_BANGLADESH_ID = "bd"

    fun areaById(id: String): MapArea? = AREAS.firstOrNull { it.id == id }

    data class Tile(val z: Int, val x: Int, val y: Int)

    fun lonToTileX(lon: Double, z: Int): Int {
        val n = 1 shl z
        return ((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    }

    fun latToTileY(lat: Double, z: Int): Int {
        val n = 1 shl z
        val s = sin(Math.toRadians(lat))
        val y = (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * n
        return y.toInt().coerceIn(0, n - 1)
    }

    /** Exact tile count for an area (zoom 0..maxZoom). */
    fun tileCount(area: MapArea): Int {
        var total = 0
        for (z in 0..area.maxZoom) {
            val x0 = lonToTileX(area.minLon, z)
            val x1 = lonToTileX(area.maxLon, z)
            val y0 = latToTileY(area.maxLat, z)
            val y1 = latToTileY(area.minLat, z)
            total += (x1 - x0 + 1) * (y1 - y0 + 1)
        }
        return total
    }

    /** Rough download size, labelled "approximate" in the UI. */
    fun estimatedBytes(area: MapArea): Long = tileCount(area).toLong() * AVG_TILE_BYTES

    /** All (z, x, y) tiles for an area, in deterministic order. */
    fun allTiles(area: MapArea): List<Tile> {
        val out = ArrayList<Tile>(tileCount(area))
        for (z in 0..area.maxZoom) {
            val x0 = lonToTileX(area.minLon, z)
            val x1 = lonToTileX(area.maxLon, z)
            val y0 = latToTileY(area.maxLat, z)
            val y1 = latToTileY(area.minLat, z)
            for (x in x0..x1) {
                for (y in y0..y1) out.add(Tile(z, x, y))
            }
        }
        return out
    }

    /** Fill a {z}/{x}/{y} template with a tile coordinate. */
    fun tileUrl(template: String, tile: Tile): String =
        template.replace("{z}", tile.z.toString())
            .replace("{x}", tile.x.toString())
            .replace("{y}", tile.y.toString())

    /**
     * Fetch the live TileJSON and return (tile URL template, build date
     * as yyyy-MM-dd). Returns null on any failure — the caller then uses
     * [FALLBACK_TILE_TEMPLATE] and its date.
     */
    fun fetchTileTemplate(): Pair<String, String>? {
        return try {
            val conn = (URL(TILE_JSON_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "BondhuNet/1.2 (Android)")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val template = json.optJSONArray("tiles")?.optString(0) ?: return null
            val version = versionFromTemplate(template) ?: return null
            template to version
        } catch (_: Exception) {
            null
        }
    }

    /** "https://.../planet/20261122_124456_pt/{z}..." -> "2026-11-22". */
    fun versionFromTemplate(template: String): String? {
        return try {
            val segment = template.substringAfter("/planet/").substringBefore("/{z}")
            if (segment.length < 8 || !segment.take(8).all { it.isDigit() }) return null
            "${segment.substring(0, 4)}-${segment.substring(4, 6)}-${segment.substring(6, 8)}"
        } catch (_: Exception) {
            null
        }
    }
}
