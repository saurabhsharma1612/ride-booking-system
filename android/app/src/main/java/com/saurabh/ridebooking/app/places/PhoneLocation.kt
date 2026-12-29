package com.saurabh.ridebooking.app.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.saurabh.ridebooking.app.data.GeoPoint
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private val Permissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

const val LOCATION_REFUSED =
    "Location is off for this app. Allow it in the phone's settings, or choose a place instead."

private const val LOCATION_OFF = "Turn on location on this phone, or choose a place instead."

sealed interface LocationResult {
    data class Found(val point: GeoPoint) : LocationResult
    data class Failed(val reason: String) : LocationResult
}

/** Returns a function that asks for permission if needed and finds the phone. */
@Composable
fun rememberPhoneLocation(onResult: (LocationResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return rememberLocationPermission { granted ->
        if (granted) scope.launch { onResult(findPhone(context)) }
        else onResult(LocationResult.Failed(LOCATION_REFUSED))
    }
}

/** Returns a function that asks for the location permission, unless it was given before. */
@Composable
fun rememberLocationPermission(onAnswer: (granted: Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { granted ->
        onAnswer(granted.values.any { it })
    }
    return { if (hasPermission(context)) onAnswer(true) else ask.launch(Permissions) }
}

/** Reports where the phone is every few seconds while the screen is visible. */
@Composable
fun WatchPhoneLocation(onMove: suspend (GeoPoint) -> Unit, onProblem: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnProblem by rememberUpdatedState(onProblem)

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val manager = context.getSystemService(LocationManager::class.java)
            when {
                !hasPermission(context) -> currentOnProblem(LOCATION_REFUSED)
                !LocationManagerCompat.isLocationEnabled(manager) -> currentOnProblem(LOCATION_OFF)
                else -> positions(manager).conflate().collect { currentOnMove(it) }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun positions(manager: LocationManager): Flow<GeoPoint> = callbackFlow {
    // Without this, older Androids crash when a provider is switched on or off.
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            trySend(GeoPoint(location.latitude, location.longitude))
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Still called before Android 10")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    for (provider in usableProviders(manager)) {
        try {
            manager.requestLocationUpdates(provider, 5_000L, 5f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            // GPS needs the precise location, which the person may have refused.
        }
    }
    awaitClose { manager.removeUpdates(listener) }
}

private fun hasPermission(context: Context) = Permissions.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private suspend fun findPhone(context: Context): LocationResult {
    val manager = context.getSystemService(LocationManager::class.java)
    if (!LocationManagerCompat.isLocationEnabled(manager)) {
        return LocationResult.Failed(LOCATION_OFF)
    }
    for (provider in usableProviders(manager)) {
        val location = withTimeoutOrNull(10.seconds) { current(context, manager, provider) }
        if (location != null) {
            return LocationResult.Found(GeoPoint(location.latitude, location.longitude))
        }
    }
    return LocationResult.Failed("Couldn't find this phone's location. Choose a place instead.")
}

/** Wi-Fi and mobile positioning comes first. It is quicker than GPS and works indoors. */
private fun usableProviders(manager: LocationManager) =
    listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { it in manager.allProviders && manager.isProviderEnabled(it) }

/** Null if this provider needs a permission the person did not give. */
@SuppressLint("MissingPermission")
private suspend fun current(
    context: Context,
    manager: LocationManager,
    provider: String,
): Location? = suspendCancellableCoroutine { continuation ->
    val signal = CancellationSignal()
    continuation.invokeOnCancellation { signal.cancel() }
    try {
        LocationManagerCompat.getCurrentLocation(
            manager, provider, signal, ContextCompat.getMainExecutor(context),
        ) { if (continuation.isActive) continuation.resume(it) }
    } catch (_: SecurityException) {
        continuation.resume(null)
    }
}
