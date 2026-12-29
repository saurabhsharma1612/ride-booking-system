package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.PaymentMethod
import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.RideRequestStatus
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.data.SessionStorage

private val here = GeoPoint(12.9716, 77.5946)
private val there = GeoPoint(12.9352, 77.6245)

fun ride(id: Long, status: RideStatus) =
    Ride(id, here, there, paymentMethod = PaymentMethod.CASH, rideStatus = status, fare = 100.0)

fun request(status: RideRequestStatus) =
    RideRequest(7, here, there, paymentMethod = PaymentMethod.CASH, rideRequestStatus = status, fare = 100.0)

fun account(email: String, token: String = "token of $email") =
    Account("Name of $email", email, setOf(Role.USER), token)

class MemoryStorage(private var text: String? = null) : SessionStorage {
    override fun load() = text
    override fun save(text: String) {
        this.text = text
    }
}
