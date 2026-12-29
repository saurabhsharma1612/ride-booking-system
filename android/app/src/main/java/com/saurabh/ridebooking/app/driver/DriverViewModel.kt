package com.saurabh.ridebooking.app.driver

import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.ui.LiveViewModel
import com.saurabh.ridebooking.app.ui.rateRide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DriverViewModel(
    email: String,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    private val mutableStage = MutableStateFlow<DriverStage>(DriverStage.Loading)
    val stage: StateFlow<DriverStage> = mutableStage.asStateFlow()

    override val liveUpdates = api.liveUpdates(email, "/driver/updates")

    override suspend fun load() {
        val account = store.session.value.accounts.find { it.email == email } ?: return
        val offers = api.offers(email)
        val rides = api.driverRides(email)
        val online = api.driverProfile(email).available
        show(driverStage(rides, offers, online, account.drivenRideId))
    }

    private fun show(next: DriverStage) {
        when (next) {
            is DriverStage.OnRide -> follow(next.ride.id)
            is DriverStage.Waiting -> follow(null)
            else -> {}
        }
        // The notice came from a ride that is no longer followed. Keep it until
        // it is closed or something else happens.
        val shown = (mutableStage.value as? DriverStage.Waiting)?.notice
        mutableStage.value =
            if (next is DriverStage.Waiting && next.notice == null) next.copy(notice = shown) else next
    }

    private fun follow(rideId: Long?) = store.updateAccount(email) { it.copy(drivenRideId = rideId) }

    fun setOnline(online: Boolean) = act {
        mutableStage.value = DriverStage.Waiting(api.setOnline(email, online).available)
    }

    fun setLocation(location: GeoPoint) = act {
        api.updateDriverLocation(email, location)
        store.updateAccount(email) { it.copy(driverLocation = location) }
    }

    /** The phone moved while its location is shared. */
    suspend fun phoneMoved(location: GeoPoint) {
        try {
            api.updateDriverLocation(email, location)
            store.updateAccount(email) { it.copy(driverLocation = location) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next position follows soon, and refreshing reports lasting trouble.
        }
    }

    fun rate(rideId: Long, stars: Int) =
        act { rateRide(api, store, email, driving = true, rideId, stars) }

    fun accept(requestId: Long) = act { show(DriverStage.OnRide(api.acceptOffer(email, requestId))) }

    fun decline(requestId: Long) = act {
        api.declineOffer(email, requestId)
        mutableStage.value = DriverStage.Waiting(online = true)
    }

    fun start(rideId: Long, otp: String) = act {
        show(DriverStage.OnRide(api.startRide(email, rideId, otp)))
    }

    fun cancel(rideId: Long) = act {
        api.cancelRideAsDriver(email, rideId)
        follow(null)
        mutableStage.value = DriverStage.Waiting(online = true)
    }

    fun end(rideId: Long) = act { show(DriverStage.Finished(api.endRide(email, rideId))) }

    /** Goes back to waiting, once the driver has seen the result of the last ride. */
    fun leaveRide() {
        follow(null)
        mutableStage.value = DriverStage.Waiting(online = true)
    }

    fun dismissNotice() {
        val current = mutableStage.value
        if (current is DriverStage.Waiting) mutableStage.value = current.copy(notice = null)
    }
}
