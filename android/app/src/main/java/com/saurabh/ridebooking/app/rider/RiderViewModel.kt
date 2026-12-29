package com.saurabh.ridebooking.app.rider

import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.NewRideRequest
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.ui.LiveViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RiderViewModel(
    email: String,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    private val mutableStage = MutableStateFlow<RiderStage>(RiderStage.Loading)
    val stage: StateFlow<RiderStage> = mutableStage.asStateFlow()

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

    /** Goes back to choosing a ride, once the rider has seen how the last one ended. */
    fun leaveRide() {
        forgetRide()
        mutableStage.value = RiderStage.Choosing()
    }

    fun dismissNotice() {
        mutableStage.value = RiderStage.Choosing()
    }
}
