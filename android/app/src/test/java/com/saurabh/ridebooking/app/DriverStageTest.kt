package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.RideRequestStatus
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.driver.DriverStage
import com.saurabh.ridebooking.app.driver.driverStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DriverStageTest {

    private val offer = request(RideRequestStatus.ASSIGNED)
    private val ended = ride(1, RideStatus.ENDED)

    @Test
    fun `an active ride comes first`() {
        val ride = ride(2, RideStatus.ONGOING)
        assertEquals(DriverStage.OnRide(ride), driverStage(listOf(ended, ride), listOf(offer), false, 1))
    }

    @Test
    fun `a new offer doesn't wait for the last ride's result to be closed`() {
        assertEquals(DriverStage.Offered(offer), driverStage(listOf(ended), listOf(offer), true, 1))
    }

    @Test
    fun `shows how a followed ride ended`() {
        assertEquals(DriverStage.Finished(ended), driverStage(listOf(ended), emptyList(), true, 1))
    }

    @Test
    fun `says so when the rider cancelled`() {
        val stage = driverStage(listOf(ride(2, RideStatus.CANCELLED)), emptyList(), true, 2)
        assertNotNull((stage as DriverStage.Waiting).notice)
    }

    @Test
    fun `old rides alone don't show anything`() {
        assertEquals(DriverStage.Waiting(false), driverStage(listOf(ended), emptyList(), false, null))
    }
}
