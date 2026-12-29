package com.saurabh.ridebooking.app.rider

import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.RideRequestStatus
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.data.Route

/** The price of [route] before it is requested. Without a [fare] it is still being worked out, or it [failed]. */
data class FareEstimate(val route: Route, val fare: Double? = null, val failed: Boolean = false)

/** What a rider is doing right now, which decides what the screen shows. */
sealed interface RiderStage {
    data object Loading : RiderStage
    data class Choosing(val notice: String? = null) : RiderStage
    data class Searching(val request: RideRequest, val driverCancelled: Boolean = false) : RiderStage
    data class OnRide(val ride: Ride) : RiderStage
    data class Finished(val ride: Ride) : RiderStage
}

/**
 * Works out the stage from what the backend knows.
 *
 * [request] must have been read before [rides]. A request that was already
 * confirmed then always has its ride in the list.
 *
 * Returns null when a confirmed request's ride was cancelled. If the driver did
 * it, the request goes back to searching, so it has to be read again to tell.
 */
fun riderStage(rides: List<Ride>, request: RideRequest?, followedRideId: Long?): RiderStage? {
    rides.filter { it.isActive }.maxByOrNull { it.id }?.let { return RiderStage.OnRide(it) }

    val followed = rides.find { it.id == followedRideId }

    return when (request?.rideRequestStatus) {
        RideRequestStatus.PENDING, RideRequestStatus.ASSIGNED ->
            RiderStage.Searching(request, driverCancelled = followed?.rideStatus == RideStatus.CANCELLED)

        RideRequestStatus.EXPIRED ->
            RiderStage.Choosing("No driver accepted your request in time. You can request again.")

        RideRequestStatus.CANCELLED -> RiderStage.Choosing()

        RideRequestStatus.CONFIRMED -> {
            // The app may have been closed for the whole ride.
            val ride = followed?.takeIf { it.rideStatus == RideStatus.ENDED } ?: rides.maxByOrNull { it.id }
            when (ride?.rideStatus) {
                RideStatus.ENDED -> RiderStage.Finished(ride)
                RideStatus.CANCELLED -> null
                else -> RiderStage.Choosing()
            }
        }

        null ->
            if (followed?.rideStatus == RideStatus.ENDED) RiderStage.Finished(followed)
            else RiderStage.Choosing()
    }
}
