package com.bondhunet.app.ui.map

import com.bondhunet.app.data.LocationPoint
import com.bondhunet.app.data.Member
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Dark offline style for the local MBTiles pack (v1.2).
 *
 * The basemap layers match the OpenMapTiles schema used by OpenFreeMap
 * planet tiles (water, waterway, landcover, landuse, park, transportation,
 * building, boundary). There are deliberately NO text/symbol layers:
 * MapLibre needs downloadable glyphs for map text, and glyphs are not
 * available offline — the member list below the map carries the names
 * instead. Member markers are plain circles (green = online, red =
 * offline) so they need no glyphs either.
 */
const val MINIMAL_STYLE_JSON =
    "{\"version\":8,\"name\":\"BondhuNet Offline\",\"sources\":{},\"layers\":[]}"

fun buildMapStyle(style: Style, mbtilesPath: String) {
    style.addSource(VectorSource("bd", "mbtiles://$mbtilesPath"))
    style.addLayer(BackgroundLayer("background").withProperties(backgroundColor("#0B0F14")))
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
    style.addLayer(
        LineLayer("roads-major", "bd").withSourceLayer("transportation")
            .withFilter(Expression.`in`(Expression.get("class"), Expression.literal(arrayOf("motorway", "trunk", "primary"))))
            .withProperties(lineColor("#5A6B80"), lineWidth(2.5f))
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
