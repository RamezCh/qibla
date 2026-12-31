package app.qibla.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.Gravity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.qibla.core.Geo
import app.qibla.core.LatLon
import app.qibla.core.MapLine
import app.qibla.core.Zone
import app.qibla.location.Place
import app.qibla.location.PlaceKind
import app.qibla.map.MapAreas
import app.qibla.R
import app.qibla.core.DEG
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionBase
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionHeight
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionOpacity
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** The way the phone points. [trusted] is false while the compass can't be relied on. */
data class Facing(val heading: Double, val trusted: Boolean)

/**
 * The map with you, the line to the qibla and the way you face. In 3D it is tilted and turns with you, but only while
 * the heading can be trusted.
 */
@Composable
fun QiblaMap(
    place: Place, areas: MapAreas, facing: Facing?, threeD: Boolean, modifier: Modifier,
    line: MapLine? = null, zone: Boolean = false, topInset: Dp = 0.dp, onMap: (MapLibreMap) -> Unit = {}, onTap: ((MapLibreMap, LatLng) -> Unit)? = null,
) = key(rememberAnchor(place)) { MapHere(place, areas, facing, threeD, modifier, line, zone, topInset, onMap, onTap) }

/** Changes only when you are somewhere else, so the map and anything picked on it never belong to the previous place. */
@Composable
fun rememberAnchor(place: Place): Place {
    val last = remember { arrayOf(place) }
    val a = last[0]
    if ((a.kind == PlaceKind.CITY) != (place.kind == PlaceKind.CITY) || Geo.inverse(a.at, place.at).distance > 1000) last[0] = place
    return last[0]
}

@Composable
private fun MapHere(
    place: Place, areas: MapAreas, facing: Facing?, threeD: Boolean, modifier: Modifier,
    line: MapLine?, zone: Boolean, topInset: Dp, onMap: (MapLibreMap) -> Unit, onTap: ((MapLibreMap, LatLng) -> Unit)?,
) {
    val back = stringResource(R.string.map_recentre)
    val density = LocalDensity.current.density
    areas.start()
    val view = rememberMapView()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var follows by remember { mutableStateOf(true) }
    val here by rememberUpdatedState(place)
    val tap by rememberUpdatedState(onTap)

    LaunchedEffect(view) {
        view.getMapAsync { m ->
            m.cameraPosition = CameraPosition.Builder().target(LatLng(here.at.lat, here.at.lon)).zoom(if (here.kind == PlaceKind.CITY) 13.0 else 17.0).build()
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.uiSettings.isCompassEnabled = false
            if (topInset > 0.dp) { // the map credit must stay visible, so it moves out from under the legend
                val top = (topInset.value * density).toInt(); val side = (12 * density).toInt()
                m.uiSettings.logoGravity = Gravity.TOP or Gravity.START; m.uiSettings.setLogoMargins(side, top, 0, 0)
                m.uiSettings.attributionGravity = Gravity.TOP or Gravity.START; m.uiSettings.setAttributionMargins(side + (92 * density).toInt(), top, 0, 0)
            }
            m.addOnMapClickListener { p -> tap?.invoke(m, p); tap != null }
            m.addOnCameraMoveStartedListener { why -> if (why == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) follows = false }
            m.setStyle(areas.style(here.at)) { s -> addLayers(s, density); style = s }
            map = m
            onMap(m)
        }
    }
    LaunchedEffect(style, place.at, place.errorMetres) {
        val s = style ?: return@LaunchedEffect
        s.getSourceAs<GeoJsonSource>(YOU)?.setGeoJson(feature(place.at))
        s.getSourceAs<GeoJsonSource>(AREA)?.setGeoJson(circle(place.at, if (place.kind == PlaceKind.CITY) 0.0 else place.errorMetres.coerceAtMost(50_000.0)))
        s.getSourceAs<GeoJsonSource>(QIBLA)?.setGeoJson(LineString.fromLngLats(Geo.path(place.at, Geo.KAABA, 100).map(::pt)))
    }
    LaunchedEffect(style, place.at, zone) {
        val q = Geo.inverse(place.at, Geo.KAABA)
        style?.getLayerAs<SymbolLayer>(ZONE)?.setProperties(
            visibility(if (zone && Zone.hanafiApplies(q.distance)) Property.VISIBLE else Property.NONE), iconRotate(q.azimuth.toFloat()),
        )
    }
    // A better fix moves the map too, unless someone is looking around on it.
    var centre by remember { mutableStateOf(place.at) }
    // Going back from a spot set by hand to the phone's location brings the map along.
    LaunchedEffect(place.kind == PlaceKind.PINNED) { if (place.kind != PlaceKind.PINNED) follows = true }
    LaunchedEffect(map, place.at, follows) {
        val m = map ?: return@LaunchedEffect
        if (!follows || Geo.inverse(centre, place.at).distance < 30) return@LaunchedEffect
        centre = place.at
        m.moveCamera(CameraUpdateFactory.newLatLng(LatLng(place.at.lat, place.at.lon)))
    }
    LaunchedEffect(style, line) {
        val s = style ?: return@LaunchedEffect
        val none = FeatureCollection.fromFeatures(emptyList())
        val wall = line?.wall ?: line?.let { it.from to it.to }
        s.getSourceAs<GeoJsonSource>(PICK)?.let { if (wall == null) it.setGeoJson(none) else it.setGeoJson(LineString.fromLngLats(listOf(pt(wall.first), pt(wall.second)))) }
        s.getSourceAs<GeoJsonSource>(AIM)?.let { if (line?.target != true) it.setGeoJson(none) else it.setGeoJson(feature(line.to)) }
        s.getSourceAs<GeoJsonSource>(ARROWS)?.setGeoJson(FeatureCollection.fromFeatures(line?.arrows().orEmpty().map { p -> feature(p).apply { addNumberProperty("b", line!!.bearing) } }))
    }
    val degrees = facing?.heading?.roundToInt()
    LaunchedEffect(style, degrees, facing?.trusted) {
        val l = style?.getLayerAs<SymbolLayer>(FACING) ?: return@LaunchedEffect
        if (degrees == null) l.setProperties(visibility(Property.NONE))
        else l.setProperties(visibility(Property.VISIBLE), iconImage(if (facing.trusted) BEAM else BEAM_GREY), iconRotate(degrees.toFloat()))
    }
    LaunchedEffect(map, style, threeD) {
        style?.getLayerAs<FillExtrusionLayer>(BUILDINGS)?.setProperties(visibility(if (threeD) Property.VISIBLE else Property.NONE))
        val m = map ?: return@LaunchedEffect
        val c = CameraPosition.Builder(m.cameraPosition).tilt(if (threeD) 55.0 else 0.0)
        m.moveCamera(CameraUpdateFactory.newCameraPosition(if (threeD) c.build() else c.bearing(0.0).build()))
    }
    val follow = degrees.takeIf { threeD && facing?.trusted == true }
    LaunchedEffect(map, follow) {
        if (follow != null) map?.let { it.moveCamera(CameraUpdateFactory.bearingTo(follow.toDouble())) }
    }
    Box(modifier) {
        AndroidView({ view }, Modifier.fillMaxSize())
        if (!follows) SmallFloatingActionButton(
            { follows = true; centre = place.at; map?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(place.at.lat, place.at.lon))) },
            Modifier.align(Alignment.CenterEnd).padding(12.dp).semantics { contentDescription = back },
            containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary,
        ) { Text("◎", fontSize = 28.sp) }
    }
}

private fun addLayers(s: Style, density: Float) {
    // The light style draws buildings very faintly, but people have to find and tap their own.
    s.layers.filterIsInstance<FillLayer>().filter { it.sourceLayer == "building" }.forEach { it.setProperties(fillColor("#D3D1C8"), fillOutlineColor("#8E8C82"), fillOpacity(1f)) }
    listOf(AREA, QIBLA, PICK, ARROWS, YOU, AIM).forEach { s.addSource(GeoJsonSource(it)) }
    if (s.getSource(TILES) != null) s.addLayer(
        FillExtrusionLayer(BUILDINGS, TILES).withSourceLayer("building").withProperties(
            fillExtrusionColor("#DAD9D2"), fillExtrusionHeight(get("render_height")), fillExtrusionBase(get("render_min_height")),
            fillExtrusionOpacity(0.75f), visibility(Property.NONE),
        ),
    )
    s.addLayer(FillLayer(AREA, AREA).withProperties(fillColor("#1D6FD1"), fillOpacity(0.10f), fillOutlineColor("#1D6FD1")))
    s.addImage(BEAM, beam(density, 0xFF1D6FD1.toInt()))
    s.addImage(BEAM_GREY, beam(density, 0xFF8A8F8C.toInt()))
    s.addImage(ZONE, zoneImage(density))
    s.addLayer(SymbolLayer(ZONE, YOU).withProperties(
        iconImage(ZONE), iconAllowOverlap(true), iconIgnorePlacement(true), visibility(Property.NONE),
        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
    ))
    s.addLayer(LineLayer(QIBLA, QIBLA).withProperties(lineColor("#0B6B50"), lineWidth(4f)))
    s.addLayer(LineLayer(PICK, PICK).withProperties(lineColor("#E07B00"), lineWidth(6f)))
    s.addImage(ARROW, arrowImage(density))
    s.addLayer(SymbolLayer(ARROWS, ARROWS).withProperties(
        iconImage(ARROW), iconAllowOverlap(true), iconIgnorePlacement(true), iconRotate(get("b")),
        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
    ))
    s.addLayer(SymbolLayer(FACING, YOU).withProperties(
        iconImage(BEAM), iconAllowOverlap(true), iconIgnorePlacement(true), visibility(Property.NONE),
        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
    ))
    s.addLayer(CircleLayer(YOU, YOU).withProperties(circleColor("#1D6FD1"), circleRadius(7f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
    s.addLayer(CircleLayer(AIM, AIM).withProperties(circleColor("#E07B00"), circleRadius(8f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2f)))
}

private fun arrowImage(density: Float): Bitmap {
    val n = (26 * density).toInt(); val u = n / 26f
    val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); b.density = (density * 160).toInt()
    val path = android.graphics.Path().apply { moveTo(13 * u, 2 * u); lineTo(23 * u, 23 * u); lineTo(13 * u, 18 * u); lineTo(3 * u, 23 * u); close() }
    val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFE07B00.toInt(); c.drawPath(path, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2 * u; p.strokeJoin = Paint.Join.ROUND; p.color = -1; c.drawPath(path, p)
    return b
}

/** The directions the Hanafi school accepts, around straight up: stronger up to the cautious limit, faint up to the outer one. */
private fun zoneImage(density: Float): Bitmap {
    val n = (240 * density).toInt(); val z = Zone.HANAFI.toFloat(); val edge = 2 * density
    val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); b.density = (density * 160).toInt()
    val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val near = Zone.HANAFI_CAUTIOUS.toFloat()
    p.color = 0x248250C4; c.drawArc(edge, edge, n - edge, n - edge, -90f - z, 2 * z, true, p)
    p.color = 0x508250C4; c.drawArc(edge, edge, n - edge, n - edge, -90f - near, 2 * near, true, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = edge; p.color = 0xFF8250C4.toInt(); c.drawArc(edge, edge, n - edge, n - edge, -90f - z, 2 * z, true, p)
    return b
}

/** A beam pointing up from the middle, like a torch. */
private fun beam(density: Float, color: Int): Bitmap {
    val n = (150 * density).toInt(); val c = n / 2f
    val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    b.density = (density * 160).toInt()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = RadialGradient(c, c, c, intArrayOf(color and 0xFFFFFF or (0xB0 shl 24), color and 0xFFFFFF or (0x18 shl 24)), null, Shader.TileMode.CLAMP)
    Canvas(b).drawArc(0f, 0f, n.toFloat(), n.toFloat(), -90f - 25, 50f, true, p)
    return b
}

@Composable
private fun rememberMapView(): MapView {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { MapView(context).apply { onCreate(null) } }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose {
            owner.lifecycle.removeObserver(o)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    return view
}

private const val TILES = "openmaptiles"
private const val QIBLA = "app-qibla"
private const val ARROWS = "app-arrows"
private const val ARROW = "app-arrow"
private const val AREA = "app-area"
private const val PICK = "app-pick"
private const val YOU = "app-you"
private const val AIM = "app-aim"
private const val ZONE = "app-zone"
private const val FACING = "app-facing"
private const val BUILDINGS = "app-buildings"
private const val BEAM = "app-beam"
private const val BEAM_GREY = "app-beam-grey"

/** The area you are probably in. */
private fun circle(c: LatLon, metres: Double): Polygon {
    val dLat = metres / 111_320; val dLon = dLat / cos(c.lat.coerceIn(-85.0, 85.0) * DEG)
    return Polygon.fromLngLats(listOf((0..48).map { val a = it * 7.5 * DEG; Point.fromLngLat(c.lon + dLon * sin(a), c.lat + dLat * cos(a)) }))
}

private fun pt(p: LatLon): Point = Point.fromLngLat(p.lon, p.lat)
private fun feature(p: LatLon): Feature = Feature.fromGeometry(pt(p))
