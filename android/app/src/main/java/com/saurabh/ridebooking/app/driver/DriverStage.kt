package com.saurabh.ridebooking.app.driver

import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.RideStatus

/** What a driver is doing right now, which decides what the screen shows. */
sealed interface DriverStage {
    data object Loading : DriverStage
    data class Waiting(val online: Boolean, val notice: String? = null) : DriverStage
    data class Offered(val request: RideRequest) : DriverStage
    data class OnRide(val ride: Ride) : DriverStage
    data class Finished(val ride: Ride) : DriverStage
}

fun driverStage(
    rides: List<Ride>,
    offers: List<RideRequest>,
    online: Boolean,
    followedRideId: Long?,
): DriverStage {
    rides.filter { it.isActive }.maxByOrNull { it.id }?.let { return DriverStage.OnRide(it) }

    // An offer runs out, so it can't wait until the last ride's result is closed.
    offers.minByOrNull { it.id }?.let { return DriverStage.Offered(it) }

    val followed = rides.find { it.id == followedRideId }
    return when (followed?.rideStatus) {
        RideStatus.ENDED -> DriverStage.Finished(followed)
        RideStatus.CANCELLED -> DriverStage.Waiting(online, "The rider cancelled the ride.")
        else -> DriverStage.Waiting(online)
    }
}
