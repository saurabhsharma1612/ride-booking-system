package com.saurabh.ridebooking.app.data

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class SignupBody(val name: String, val email: String, val password: String)

@Serializable
data class LoginBody(val email: String, val password: String)

@Serializable
data class LoginResult(
    val accessToken: String,
    /** Exchanged for a new login when the access token expires. Null from an older backend. */
    val refreshToken: String? = null,
)

@Serializable
data class RefreshBody(val refreshToken: String)

@Serializable
enum class Role { USER, ADMIN, DRIVER }

@Serializable
data class User(val name: String, val email: String, val roles: Set<Role> = emptySet())

@Serializable
data class RiderProfile(val user: User, val rating: Double? = null)

@Serializable
data class DriverProfile(
    val user: User,
    val rating: Double? = null,
    val available: Boolean = false,
)

@Serializable
data class GeoPoint(val latitude: Double, val longitude: Double) {
    fun asText(): String = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
}

@Serializable
data class OnboardBody(val currentLocation: GeoPoint)

@Serializable
data class StartRideBody(val otp: String)

@Serializable
enum class PaymentMethod(val label: String) { CASH("Cash"), WALLET("Wallet") }

@Serializable
enum class RideRequestStatus { PENDING, ASSIGNED, CANCELLED, CONFIRMED, EXPIRED }

@Serializable
enum class RideStatus { CANCELLED, CONFIRMED, ONGOING, ENDED }

/** Where a ride would go, sent to ask what it would cost. */
@Serializable
data class Route(val pickupLocation: GeoPoint, val dropLocation: GeoPoint)

@Serializable
data class FareQuote(val fare: Double)

@Serializable
data class NewRideRequest(
    val pickupLocation: GeoPoint,
    val dropLocation: GeoPoint,
    val paymentMethod: PaymentMethod,
)

@Serializable
data class RideRequest(
    val id: Long,
    val pickupLocation: GeoPoint,
    val dropLocation: GeoPoint,
    val rider: RiderProfile? = null,
    val paymentMethod: PaymentMethod,
    val rideRequestStatus: RideRequestStatus,
    val fare: Double,
)

@Serializable
data class Ride(
    val id: Long,
    val pickupLocation: GeoPoint,
    val dropLocation: GeoPoint,
    val rider: RiderProfile? = null,
    val driver: DriverProfile? = null,
    val paymentMethod: PaymentMethod,
    val rideStatus: RideStatus,
    val fare: Double,
    val createdTime: String? = null,
    /** Only sent to the rider, and only until the ride starts. */
    val otp: String? = null,
) {
    val isActive: Boolean
        get() = rideStatus == RideStatus.CONFIRMED || rideStatus == RideStatus.ONGOING
}

@Serializable
data class Wallet(val balance: Double, val outstandingAmount: Double = 0.0)

@Serializable
data class TopUpBody(val amount: Double)

@Serializable
enum class TransactionType { CREDIT, DEBIT }

@Serializable
enum class TransactionMethod { BANKING, RIDE }

@Serializable
data class WalletTransaction(
    val id: Long,
    val amount: Double,
    val transactionType: TransactionType,
    val transactionMethod: TransactionMethod,
    val rideId: Long? = null,
    val timeStamp: String? = null,
)

@Serializable
data class Page<T>(val content: List<T>, val page: Int, val totalPages: Int)

@Serializable
data class ErrorBody(val message: String? = null)
