package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.RideRequestStatus
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.rider.RiderStage
import com.saurabh.ridebooking.app.rider.riderStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiderStageTest {

    private val old = ride(1, RideStatus.ENDED)

    @Test
    fun `an active ride comes before anything else`() {
        val ride = ride(2, RideStatus.CONFIRMED)
        assertEquals(
            RiderStage.OnRide(ride),
            riderStage(listOf(old, ride), request(RideRequestStatus.CONFIRMED), null),
        )
    }

    @Test
    fun `waits while no driver has accepted`() {
        val stage = riderStage(listOf(old), request(RideRequestStatus.PENDING), null)
        assertEquals(RiderStage.Searching(request(RideRequestStatus.PENDING)), stage)
    }

    @Test
    fun `says so when the driver cancelled and another is being found`() {
        val stage = riderStage(
            listOf(ride(2, RideStatus.CANCELLED), old), request(RideRequestStatus.ASSIGNED), 2,
        )
        assertTrue((stage as RiderStage.Searching).driverCancelled)
    }

    @Test
    fun `can't tell who cancelled from a confirmed request alone`() {
        assertNull(
            riderStage(
                listOf(ride(2, RideStatus.CANCELLED), old), request(RideRequestStatus.CONFIRMED), 2,
            )
        )
    }

    @Test
    fun `shows how a followed ride ended`() {
        val ended = ride(2, RideStatus.ENDED)
        assertEquals(
            RiderStage.Finished(ended),
            riderStage(listOf(ended, old), request(RideRequestStatus.CONFIRMED), 2),
        )
    }

    @Test
    fun `finds the ride if the app was closed until it ended`() {
        val ended = ride(2, RideStatus.ENDED)
        assertEquals(
            RiderStage.Finished(ended),
            riderStage(listOf(old, ended), request(RideRequestStatus.CONFIRMED), null),
        )
    }

    @Test
    fun `explains an expired request`() {
        val stage = riderStage(listOf(old), request(RideRequestStatus.EXPIRED), null)
        assertNotNull((stage as RiderStage.Choosing).notice)
    }

    @Test
    fun `old rides alone don't show anything`() {
        assertEquals(RiderStage.Choosing(), riderStage(listOf(old), null, null))
    }
}
