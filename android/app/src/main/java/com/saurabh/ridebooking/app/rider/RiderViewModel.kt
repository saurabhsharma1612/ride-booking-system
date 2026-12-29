package com.saurabh.ridebooking.app.rider

import androidx.lifecycle.viewModelScope
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.NewRideRequest
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.Route
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.live.LiveEvent
import com.saurabh.ridebooking.app.ui.LiveViewModel
import com.saurabh.ridebooking.app.ui.rateRide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RiderViewModel(
    email: String,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    private val mutableStage = MutableStateFlow<RiderStage>(RiderStage.Loading)
    val stage: StateFlow<RiderStage> = mutableStage.asStateFlow()

    private val mutableDriverLocations = MutableStateFlow<Map<Long, GeoPoint>>(emptyMap())

    /** Where the driver of each ride is. Only live updates tell. */
    val driverLocations: StateFlow<Map<Long, GeoPoint>> = mutableDriverLocations.asStateFlow()

    private val mutableEstimate = MutableStateFlow<FareEstimate?>(null)
    val estimate: StateFlow<FareEstimate?> = mutableEstimate.asStateFlow()
    private var estimating: Job? = null

    override val liveUpdates = api.liveUpdates(email, "/rider/updates")

    override fun onLiveEvent(event: LiveEvent) {
        when (event) {
            is LiveEvent.Connected ->
                mutableDriverLocations.value = event.driverLocations.associate { it.rideId to it.location }
            is LiveEvent.DriverMoved ->
                mutableDriverLocations.update { it + (event.moved.rideId to event.moved.location) }
            LiveEvent.Changed -> {}
        }
    }

    private val account: Account?
        get() = store.session.value.accounts.find { it.email == email }

    override suspend fun load() {
        val account = account ?: return
        val request = account.rideRequestId?.let { readRequest(it) }
        val rides = api.riderRides(email)

        val next = riderStage(rides, request, account.rideId)
            ?: riderStage(rides, readRequest(request!!.id), account.rideId)
            // Still confirmed, so the rider cancelled it, perhaps on another phone.
            ?: RiderStage.Choosing()

        show(next)
    }

    /** Null if the backend no longer has the request, as after a database reset. */
    private suspend fun readRequest(id: Long): RideRequest? = try {
        api.rideRequest(email, id)
    } catch (e: ApiException) {
        if (e is LoggedOutException || e.status !in setOf(403, 404)) throw e
        null
    }

    private fun show(next: RiderStage) {
        when (next) {
            is RiderStage.OnRide -> store.updateAccount(email) { it.copy(rideId = next.ride.id) }
            is RiderStage.Choosing -> forgetRide()
            else -> {}
        }
        // The notice came with a request that has now been forgotten, so the
        // next refresh would otherwise remove it before it is read.
        val current = mutableStage.value
        if (next == RiderStage.Choosing() && current is RiderStage.Choosing) return
        mutableStage.value = next
    }

    private fun forgetRide() =
        store.updateAccount(email) { it.copy(rideRequestId = null, rideId = null) }

    /**
     * Asks what [route] would cost. A failure is never more than a missing price,
     * because the ride can still be requested. An older backend, which has no
     * estimates, may even answer as if the login had expired.
     */
    fun estimateFare(route: Route) {
        estimating?.cancel()
        mutableEstimate.value = FareEstimate(route)
        estimating = viewModelScope.launch {
            mutableEstimate.value = try {
                FareEstimate(route, fare = api.estimateFare(email, route).fare)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                FareEstimate(route, failed = true)
            }
        }
    }

    fun requestRide(body: NewRideRequest) = act {
        val request = api.requestRide(email, body)
        store.updateAccount(email) { it.copy(rideRequestId = request.id, rideId = null) }
        mutableStage.value = RiderStage.Searching(request)
    }

    fun cancelRequest(id: Long) = act {
        api.cancelRideRequest(email, id)
        leaveRide()
    }

    fun cancelRide(id: Long) = act {
        api.cancelRideAsRider(email, id)
        leaveRide()
    }

    fun rate(rideId: Long, stars: Int) =
        act { rateRide(api, store, email, driving = false, rideId, stars) }

    /** Goes back to choosing a ride, once the rider has seen how the last one ended. */
    fun leaveRide() {
        forgetRide()
        mutableStage.value = RiderStage.Choosing()
    }

    fun dismissNotice() {
        mutableStage.value = RiderStage.Choosing()
    }
}
