package com.saurabh.ridebooking.app.live

import com.saurabh.ridebooking.app.data.GeoPoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Something the backend pushed to the app. */
sealed interface LiveEvent {
    /** Sent once on connecting. */
    data class Connected(val driverLocations: List<DriverLocation>) : LiveEvent
    data class DriverMoved(val moved: DriverLocation) : LiveEvent

    /** A request or ride changed. The app then reads the details as usual. */
    data object Changed : LiveEvent
}

@Serializable
data class DriverLocation(val rideId: Long, val location: GeoPoint)

@Serializable
private data class CurrentState(val driverLocations: List<DriverLocation> = emptyList())

private val json = Json { ignoreUnknownKeys = true }

fun parseLiveEvent(name: String?, data: String): LiveEvent = when (name) {
    "current-state" ->
        LiveEvent.Connected(json.decodeFromString<CurrentState>(data).driverLocations)
    "driver-location" -> LiveEvent.DriverMoved(json.decodeFromString(data))
    else -> LiveEvent.Changed
}
