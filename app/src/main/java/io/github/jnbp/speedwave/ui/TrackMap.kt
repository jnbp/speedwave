package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jnbp.speedwave.R
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val TRACK = "track"
private const val HERE = "here"
private const val SHARE = "share"

/**
 * The way on a quiet map. [trail]: lat and lon in turn. [shares]: per point how fast it was, 0 to
 * 1 of the maximum; the line is the darker the faster.
 */
@Composable
fun TrackMap(trail: DoubleArray, shares: FloatArray?, modifier: Modifier, follow: Boolean = false) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = LocalSpeedColors.current
    val fast = colors.accent.toArgb()
    val slow = colors.mark.toArgb()
    val view = remember {
        MapLibre.getInstance(context)
        // A texture moves with the page when it fades and scrolls.
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var fitted by remember { mutableStateOf(false) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    val offline = remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(view) {
        view.addOnDidFailLoadingMapListener {
            // Once: the plain style itself needs nothing.
            val plain = offline.value
            offline.value = null
            if (style == null) plain?.invoke()
        }
    }
    LaunchedEffect(dark) {
        style = null
        view.getMapAsync { ready ->
            map = ready
            ready.uiSettings.apply {
                isLogoEnabled = false
                isAttributionEnabled = false
                isCompassEnabled = false
                isTiltGesturesEnabled = false
            }
            fun use(builder: Style.Builder) = ready.setStyle(builder) { loaded ->
                loaded.addSource(GeoJsonSource(TRACK))
                loaded.addSource(GeoJsonSource(HERE))
                loaded.addLayer(
                    LineLayer("track-line", TRACK).withProperties(
                        PropertyFactory.lineWidth(6f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineColor(
                            Expression.interpolate(
                                Expression.linear(), Expression.get(SHARE),
                                Expression.stop(0.25f, Expression.color(slow)),
                                Expression.stop(0.9f, Expression.color(fast)),
                            ),
                        ),
                    ),
                )
                loaded.addLayer(
                    CircleLayer("here-dot", HERE).withProperties(
                        PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(fast),
                        PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
                    ),
                )
                style = loaded
            }
            // Without a net and nothing kept from before: at least the way itself, on plain ground.
            offline.value = {
                val ground = if (dark) "#111111" else "#F2F2F0"
                use(Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[{"id":"ground","type":"background","paint":{"background-color":"$ground"}}]}"""))
            }
            use(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/" + if (dark) "dark" else "positron"))
        }
    }
    LaunchedEffect(style, trail, shares) {
        val shown = style ?: return@LaunchedEffect
        val points = List(trail.size / 2) { Point.fromLngLat(trail[2 * it + 1], trail[2 * it]) }
        if (points.isEmpty()) return@LaunchedEffect
        shown.getSourceAs<GeoJsonSource>(TRACK)?.setGeoJson(FeatureCollection.fromFeatures(lines(points, shares)))
        if (follow) shown.getSourceAs<GeoJsonSource>(HERE)?.setGeoJson(points.last())
        val target = map ?: return@LaunchedEffect
        if (follow) {
            val here = LatLng(points.last().latitude(), points.last().longitude())
            if (fitted) target.easeCamera(CameraUpdateFactory.newLatLng(here), 900) else target.moveCamera(CameraUpdateFactory.newLatLngZoom(here, 15.5))
            fitted = true
        } else if (!fitted && points.size > 1) {
            val bounds = LatLngBounds.Builder().includes(points.map { LatLng(it.latitude(), it.longitude()) }).build()
            view.post { runCatching { target.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 90)) } }
            fitted = true
        }
    }
    Box(modifier) {
        AndroidView({ view }, Modifier.matchParentSize())
        Text(
            // As the map's licenses ask for: every name with its link.
            buildAnnotatedString {
                withLink(LinkAnnotation.Url("https://openfreemap.org")) { append("OpenFreeMap") }
                append(" ")
                withLink(LinkAnnotation.Url("https://www.openmaptiles.org")) { append("© OpenMapTiles") }
                append(" ")
                withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) { append(stringResource(R.string.map_credit)) }
            },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** One line per stretch of about the same speed, so a long day stays a small source. */
private fun lines(points: List<Point>, shares: FloatArray?): List<Feature> {
    if (points.size < 2) return emptyList()
    fun feature(from: Int, to: Int, share: Float) =
        Feature.fromGeometry(LineString.fromLngLats(points.subList(from, to + 1))).apply { addNumberProperty(SHARE, share) }
    if (shares == null) return listOf(feature(0, points.lastIndex, 1f))
    val features = ArrayList<Feature>()
    var from = 0
    fun step(i: Int) = (shares[i] * 8).toInt()
    for (i in 1..points.lastIndex) {
        if (i == points.lastIndex || step(i) != step(from)) {
            features += feature(from, i, step(from) / 8f)
            from = i
        }
    }
    return features
}
