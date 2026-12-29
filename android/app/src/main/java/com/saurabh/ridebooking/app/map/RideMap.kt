package com.saurabh.ridebooking.app.map

import android.content.Context
import android.view.MotionEvent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.saurabh.ridebooking.app.R
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Palette
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.Title
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.util.GeoPoint as MapPoint

private val Bengaluru = GeoPoint(12.9716, 77.5946)

private fun GeoPoint.onMap() = MapPoint(latitude, longitude)

/** Shows the route's ends and the driver. Lets the page scroll instead of moving itself. */
@Composable
fun RideMap(pickup: GeoPoint, drop: GeoPoint, driver: GeoPoint? = null) {
    val context = LocalContext.current
    val map = rememberMap { StillMap(context) }
    val markers = remember(map) {
        RouteMarkers(
            map.addMarker(R.drawable.marker_pickup),
            map.addMarker(R.drawable.marker_drop),
            map.addMarker(R.drawable.marker_driver),
        )
    }

    Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp))) {
        AndroidView(
            factory = { map },
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = "Map with pickup, drop-off" + if (driver != null) " and driver" else ""
            },
            update = {
                markers.pickup.position = pickup.onMap()
                markers.drop.position = drop.onMap()
                markers.driver.setVisible(driver != null)
                driver?.let { point -> markers.driver.position = point.onMap() }
                map.show(listOfNotNull(pickup, drop, driver))
            },
        )
        Credit(Modifier.align(Alignment.BottomEnd))
    }
}

/** A full-screen map with a fixed pin in the middle. The person moves the map under it. */
@Composable
fun MapPicker(title: String, start: GeoPoint?, onPick: (GeoPoint) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val map = rememberMap {
        MapView(context).apply {
            setMultiTouchControls(true)
            controller.setZoom(15.0)
            controller.setCenter((start ?: Bengaluru).onMap())
        }
    }
    Dialog(
        onDismiss,
        DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding(),
        ) {
            Title(title, Modifier.padding(20.dp))
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                AndroidView({ map }, Modifier.fillMaxSize())
                Image(
                    painterResource(R.drawable.marker_pickup),
                    contentDescription = "The chosen place",
                    Modifier.align(Alignment.Center).size(32.dp),
                )
                Credit(Modifier.align(Alignment.BottomEnd))
            }
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Text("Move the map until the ring is on the right place.")
                MainButton("Use this place", {
                    val center = map.mapCenter
                    onPick(GeoPoint(center.latitude, center.longitude))
                })
                SecondaryButton("Back", onDismiss)
            }
        }
    }
}

/** OpenStreetMap's licence requires this on every map. */
@Composable
private fun Credit(modifier: Modifier) = Text(
    "© OpenStreetMap contributors",
    modifier.background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp),
    color = Palette.Ink,
    style = MaterialTheme.typography.labelSmall,
)

private class RouteMarkers(val pickup: Marker, val drop: Marker, val driver: Marker)

private class StillMap(context: Context) : MapView(context) {
    override fun dispatchTouchEvent(event: MotionEvent) = false
}

@Composable
private fun <T : MapView> rememberMap(create: () -> T): T {
    val map = remember {
        create().apply {
            setTileSource(TileSourceFactory.MAPNIK)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        }
    }
    DisposableEffect(map) {
        map.onResume()
        onDispose {
            map.onPause()
            map.onDetach()
        }
    }
    return map
}

private fun MapView.addMarker(@DrawableRes drawable: Int): Marker = Marker(this).also {
    it.icon = ContextCompat.getDrawable(context, drawable)
    it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
    it.setInfoWindow(null)
    overlays.add(it)
}

private fun MapView.show(points: List<GeoPoint>) {
    val box = BoundingBox.fromGeoPoints(points.map { it.onMap() })
    val margin = (40 * resources.displayMetrics.density).toInt()
    val fit = { zoomToBoundingBox(box, false, margin, 16.0, null); invalidate() }
    // The zoom can only be worked out once the map has a size.
    if (width > 0 && height > 0) fit() else addOnFirstLayoutListener { _, _, _, _, _ -> fit() }
}
