package com.saurabh.ridebooking.app.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.saurabh.ridebooking.app.data.GeoPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

private val Permissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

sealed interface LocationResult {
    data class Found(val point: GeoPoint) : LocationResult
    data class Failed(val reason: String) : LocationResult
}

/** Returns a function that asks for permission if needed and finds the phone. */
@Composable
fun rememberPhoneLocation(onResult: (LocationResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val find: () -> Unit = { scope.launch { onResult(findPhone(context)) } }

    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            find()
        } else {
            onResult(LocationResult.Failed("Location is off for this app. Allow it in the phone's settings, or choose a place instead."))
        }
    }

    return {
        if (hasPermission(context)) find() else ask.launch(Permissions)
    }
}

private fun hasPermission(context: Context) = Permissions.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private suspend fun findPhone(context: Context): LocationResult {
    val manager = context.getSystemService(LocationManager::class.java)
    if (!LocationManagerCompat.isLocationEnabled(manager)) {
        return LocationResult.Failed("Turn on location on this phone, or choose a place instead.")
    }
    // Wi-Fi and mobile positioning is quicker than GPS and works indoors.
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { it in manager.allProviders && manager.isProviderEnabled(it) }

    for (provider in providers) {
        val location = withTimeoutOrNull(10.seconds) { current(context, manager, provider) }
        if (location != null) {
            return LocationResult.Found(GeoPoint(location.latitude, location.longitude))
        }
    }
    return LocationResult.Failed("Couldn't find this phone's location. Choose a place instead.")
}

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
