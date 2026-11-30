package com.bondhunet.app.ui.map

import android.util.Log
import com.bondhunet.app.data.LocationPoint
import com.bondhunet.app.data.Member
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolPlacement
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Dark offline style for the local MBTiles pack (v1.2 map, v1.3a labels).
 *
 * The basemap layers match the OpenMapTiles schema used by OpenFreeMap
 * planet tiles (water, waterway, landcover, landuse, park, transportation,
 * transportation_name, place, poi, building, boundary). Street and place
 * names come from the downloaded glyphs (see [downloadMapStyleAssets]) — if the
 * glyphs are missing the label layers simply draw nothing and the map
 * still works. Member markers are plain circles (green = online, red =
 * offline) so they need no glyphs either.
 */

/**
 * The empty base style, with the local glyphs + sprite wired in when the
 * bundled assets are ready. Without them the JSON is identical to the
 * old glyph-less style, so the map still loads.
 *
 * v1.3b: the JSON itself carries the dark background layer, so the map
 * is never blank cream even if the tile source below fails to load —
 * before, an aborted style left ZERO layers and a blank beige screen.
 */
fun minimalStyleJson(paths: MapStyleAssetPaths?): String {
    return buildString {
        append("{\"version\":8,\"name\":\"BondhuNet Offline\",\"sources\":{},")
        append("\"layers\":[{\"id\":\"background\",\"type\":\"background\",\"paint\":{\"background-color\":\"#0B0F14\"}}]")
        if (paths != null) {
            append(",\"glyphs\":\"${paths.glyphsUrl}\"")
            append(",\"sprite\":\"${paths.spriteUrl}\"")
        }
        append("}")
    }
}

fun buildMapStyle(style: Style, mbtilesPath: String) {
    // v1.3b: one bad source must not kill the whole style — if the pack
    // file is missing/empty/corrupt, keep the dark JSON background and
    // log the failure instead of aborting with zero layers.
    try {
        style.addSource(VectorSource("bd", "mbtiles://$mbtilesPath"))
    } catch (e: Exception) {
        Log.e("BondhuNetMapStyle", "Failed to add mbtiles source: $mbtilesPath", e)
        return
    }
    // The JSON base style already has a "background" layer (v1.3b) —
    // adding it again would throw, so only add it when it is missing.
    if (style.getLayer("background") == null) {
        style.addLayer(BackgroundLayer("background").withProperties(backgroundColor("#0B0F14")))
    }
    style.addLayer(
        FillLayer("water", "bd").withSourceLayer("water")
            .withProperties(fillColor("#12283D"))
    )
    style.addLayer(
        LineLayer("waterway", "bd").withSourceLayer("waterway")
            .withProperties(lineColor("#1B4A6B"), lineWidth(1f))
    )
    style.addLayer(
        FillLayer("landcover", "bd").withSourceLayer("landcover")
            .withProperties(fillColor("#12291C"))
    )
    style.addLayer(
        FillLayer("park", "bd").withSourceLayer("park")
            .withProperties(fillColor("#12291C"))
    )
    style.addLayer(
        FillLayer("landuse-park", "bd").withSourceLayer("landuse")
            .withFilter(Expression.eq(Expression.get("class"), "park"))
            .withProperties(fillColor("#12291C"))
    )
    // Road casing (v1.3a): a darker, wider line under each road fill makes
    // roads read as ribbons, like Google Maps — casing is drawn first so
    // the coloured fill sits on top of it.
    style.addLayer(
        LineLayer("roads-major-casing", "bd").withSourceLayer("transportation")
            .withFilter(Expression.`in`(Expression.get("class"), Expression.literal(arrayOf("motorway", "trunk", "primary"))))
            .withProperties(lineColor("#1F2A38"), lineWidth(4f))
    )
    style.addLayer(
        LineLayer("roads-major", "bd").withSourceLayer("transportation")
            .withFilter(Expression.`in`(Expression.get("class"), Expression.literal(arrayOf("motorway", "trunk", "primary"))))
            .withProperties(lineColor("#5A6B80"), lineWidth(2.5f))
    )
    style.addLayer(
        LineLayer("roads-minor-casing", "bd").withSourceLayer("transportation")
            .withFilter(
                Expression.`in`(
                    Expression.get("class"),
                    Expression.literal(
                        arrayOf(
                            "secondary", "tertiary", "minor", "service",
                            "track", "path", "residential", "unclassified",
                            "living_street", "pedestrian"
                        )
                    )
                )
            )
            .withProperties(lineColor("#1F2A38"), lineWidth(2f))
    )
    style.addLayer(
        LineLayer("roads-minor", "bd").withSourceLayer("transportation")
            .withFilter(
                Expression.`in`(
                    Expression.get("class"),
                    Expression.literal(
                        arrayOf(
                            "secondary", "tertiary", "minor", "service",
                            "track", "path", "residential", "unclassified",
                            "living_street", "pedestrian"
                        )
                    )
                )
            )
            .withProperties(lineColor("#33404F"), lineWidth(1.2f))
    )
    style.addLayer(
        FillLayer("building", "bd").withSourceLayer("building")
            .withProperties(fillColor("#232E3D"))
    )
    style.addLayer(
        LineLayer("boundary", "bd").withSourceLayer("boundary")
            .withProperties(lineColor("#2A3646"), lineWidth(0.8f))
    )
    // Street + place names (v1.3a). The text comes from the bundled Noto
    // Sans glyphs (Latin + Bengali); the fontstack names match the asset
    // folders, so no download is needed. A layer whose source-layer is
    // absent from the tiles simply draws nothing.
    style.addLayer(
        SymbolLayer("roads-label", "bd").withSourceLayer("transportation_name")
            .withFilter(Expression.has("name"))
            .withProperties(
                textField(Expression.get("name")),
                textFont(arrayOf("NotoSans")),
                textSize(12f),
                textColor("#C7D2DE"),
                textHaloColor("#0B0F14"),
                textHaloWidth(1.5f),
                symbolPlacement(Property.SYMBOL_PLACEMENT_LINE)
            )
    )
    style.addLayer(
        SymbolLayer("place-label", "bd").withSourceLayer("place")
            .withFilter(Expression.has("name"))
            .withProperties(
                textField(Expression.get("name")),
                textFont(arrayOf("NotoSansBold")),
                textSize(14f),
                textColor("#E8EEF4"),
                textHaloColor("#0B0F14"),
                textHaloWidth(1.5f)
            )
    )
    style.addLayer(
        SymbolLayer("water-label", "bd").withSourceLayer("waterway")
            .withFilter(Expression.has("name"))
            .withProperties(
                textField(Expression.get("name")),
                textFont(arrayOf("NotoSans")),
                textSize(11f),
                textColor("#7FB3D5"),
                textHaloColor("#0B0F14"),
                textHaloWidth(1.5f),
                symbolPlacement(Property.SYMBOL_PLACEMENT_LINE)
            )
    )
    style.addLayer(
        SymbolLayer("poi-label", "bd").withSourceLayer("poi")
            .withFilter(Expression.has("name"))
            .withProperties(
                textField(Expression.get("name")),
                textFont(arrayOf("NotoSans")),
                textSize(11f),
                textColor("#B9C6D3"),
                textHaloColor("#0B0F14"),
                textHaloWidth(1.5f)
            )
    )
    style.addSource(GeoJsonSource("members", FeatureCollection.fromFeatures(emptyList())))
    style.addLayer(
        CircleLayer("members-online", "members")
            .withFilter(Expression.eq(Expression.get("online"), true))
            .withProperties(
                circleColor("#00C853"), circleRadius(8f),
                circleStrokeColor("#FFFFFF"), circleStrokeWidth(1.5f)
            )
    )
    style.addLayer(
        CircleLayer("members-offline", "members")
            .withFilter(Expression.eq(Expression.get("online"), false))
            .withProperties(
                circleColor("#E53935"), circleRadius(8f),
                circleStrokeColor("#FFFFFF"), circleStrokeWidth(1.5f)
            )
    )
    style.addSource(GeoJsonSource("me", FeatureCollection.fromFeatures(emptyList())))
    style.addLayer(
        CircleLayer("me", "me").withProperties(
            circleColor("#2196F3"), circleRadius(9f),
            circleStrokeColor("#FFFFFF"), circleStrokeWidth(2f)
        )
    )
}

/** Refresh the green/red member dots from the latest known positions. */
fun updateMemberMarkers(
    style: Style,
    members: List<Member>,
    lastPoints: Map<String, LocationPoint>
) {
    val features = ArrayList<Feature>()
    for ((memberId, point) in lastPoints) {
        val member = members.firstOrNull { it.id == memberId } ?: continue
        val feature = Feature.fromGeometry(
            Point.fromLngLat(point.longitude, point.latitude)
        )
        feature.addBooleanProperty("online", member.isOnline)
        feature.addStringProperty("name", member.displayName)
        features.add(feature)
    }
    style.getSourceAs<GeoJsonSource>("members")
        ?.setGeoJson(FeatureCollection.fromFeatures(features))
}

/** Refresh the blue "me" dot from the current GPS fix, or clear it. */
fun updateOwnPosition(style: Style, fix: com.bondhunet.app.location.GpsFix?) {
    val source = style.getSourceAs<GeoJsonSource>("me") ?: return
    if (fix == null) {
        source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        return
    }
    val feature = Feature.fromGeometry(
        Point.fromLngLat(fix.longitude, fix.latitude)
    )
    source.setGeoJson(FeatureCollection.fromFeatures(listOf(feature)))
}
