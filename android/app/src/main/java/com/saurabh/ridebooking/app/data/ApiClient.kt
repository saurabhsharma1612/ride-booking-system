package com.saurabh.ridebooking.app.data

import com.saurabh.ridebooking.app.live.LiveEvent
import com.saurabh.ridebooking.app.live.parseLiveEvent
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

/** A request the backend refused, with a message fit to show. */
open class ApiException(val status: Int, message: String) : Exception(message)

/** The login has expired or is no longer known to the backend. */
class LoggedOutException : ApiException(403, "Your login has expired. Log in again.")

/** The backend could not be reached at all. */
class UnreachableException(address: String, cause: Throwable) : Exception(
    "Can't reach $address. Check that the backend is running and that this phone is on the same Wi-Fi.",
    cause,
)

/** The backend's REST API, as described in the repository's README. */
class ApiClient(
    private val serverAddress: () -> String,
    private val token: (email: String) -> String?,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(5))
        // Working out a fare waits for the routing server first.
        .readTimeout(Duration.ofSeconds(15))
        .build()

    // The backend sends a sign of life every 15 seconds, so a longer silence
    // means that the connection is gone.
    private val streaming = http.newBuilder().readTimeout(Duration.ofSeconds(40)).build()

    /** Succeeds if a ride booking backend answers at [address]. */
    suspend fun checkServer(address: String) {
        val request = Request.Builder().url("$address/rider/profile").build()
        execute(request, address) { response ->
            // Without a login this page is refused, which proves it is there.
            if (response.code != 401 && response.code != 403) {
                throw ApiException(
                    response.code,
                    "Something answered at $address, but it isn't the ride booking backend.",
                )
            }
        }
    }

    suspend fun signUp(body: SignupBody): User = call("POST", "/auth/signup", null, body)

    /** Logs in and finds out who the account belongs to. */
    suspend fun logIn(email: String, password: String): Account {
        val accessToken = call<LoginBody, LoginResult>(
            "POST", "/auth/login", null, LoginBody(email, password),
        ).accessToken
        val user = findUser(accessToken)
        return Account(user.name, user.email, user.roles, accessToken)
    }

    /** An account may have only one of the two profiles. */
    private suspend fun findUser(accessToken: String): User = try {
        send<RiderProfile>("GET", "/rider/profile", accessToken, null).user
    } catch (e: ApiException) {
        if (e is LoggedOutException || e.status != 403) throw e
        send<DriverProfile>("GET", "/driver/profile", accessToken, null).user
    }

    suspend fun estimateFare(email: String, route: Route): FareQuote =
        call("POST", "/rider/ride/estimate", email, route)

    suspend fun requestRide(email: String, body: NewRideRequest): RideRequest =
        call("POST", "/rider/ride/request", email, body)

    suspend fun rideRequest(email: String, id: Long): RideRequest =
        get("/rider/ride/request/$id", email)

    suspend fun cancelRideRequest(email: String, id: Long): RideRequest =
        put("/rider/ride/request/$id/cancel", email)

    suspend fun riderRides(email: String): List<Ride> = allRides("/rider/rides", email)

    suspend fun cancelRideAsRider(email: String, id: Long): Ride =
        put("/rider/rides/$id/cancel", email)

    suspend fun becomeDriver(email: String, location: GeoPoint): DriverProfile =
        call("POST", "/auth/driver/onboard", email, OnboardBody(location))

    suspend fun driverProfile(email: String): DriverProfile = get("/driver/profile", email)

    suspend fun setOnline(email: String, online: Boolean): DriverProfile =
        put(if (online) "/driver/online" else "/driver/offline", email)

    suspend fun updateDriverLocation(email: String, location: GeoPoint): Unit =
        call("PUT", "/driver/location", email, location)

    suspend fun offers(email: String): List<RideRequest> = get("/driver/ride-requests", email)

    suspend fun acceptOffer(email: String, id: Long): Ride =
        put("/driver/ride-requests/$id/accept", email)

    suspend fun declineOffer(email: String, id: Long): Unit =
        put("/driver/ride-requests/$id/decline", email)

    suspend fun driverRides(email: String): List<Ride> = allRides("/driver/rides", email)

    suspend fun startRide(email: String, id: Long, otp: String): Ride =
        call("PUT", "/driver/rides/$id/start", email, StartRideBody(otp))

    suspend fun cancelRideAsDriver(email: String, id: Long): Ride =
        put("/driver/rides/$id/cancel", email)

    suspend fun endRide(email: String, id: Long): Ride = put("/driver/rides/$id/end", email)

    suspend fun rateDriver(email: String, rideId: Long, stars: Int): DriverProfile =
        put("/rider/rides/$rideId/rate-driver?rating=$stars", email)

    suspend fun rateRider(email: String, rideId: Long, stars: Int): RiderProfile =
        put("/driver/rides/$rideId/rate-rider?rating=$stars", email)

    suspend fun wallet(email: String): Wallet = get("/wallet", email)

    /** Newest first. */
    suspend fun transactions(email: String, page: Int, size: Int): Page<WalletTransaction> =
        get("/wallet/transactions?page=$page&size=$size", email)

    suspend fun topUp(email: String, amount: Double): Wallet =
        call("POST", "/wallet/top-up", email, TopUpBody(amount))

    /**
     * Follows [path] until the connection ends, which the backend does every 30
     * minutes. Throws if it could not be opened or was lost.
     */
    fun liveUpdates(email: String, path: String): Flow<LiveEvent> = callbackFlow {
        val request = Request.Builder()
            .url(serverAddress() + path)
            .header("Authorization", "Bearer ${tokenOf(email)}")
            .build()

        val source = EventSources.createFactory(streaming).newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String,
                ) {
                    try {
                        trySendBlocking(parseLiveEvent(type, data))
                    } catch (e: SerializationException) {
                        close(e)
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(
                    eventSource: EventSource,
                    t: Throwable?,
                    response: Response?,
                ) {
                    val status = response?.code ?: 0
                    close(ApiException(status, t?.message ?: "Live updates answered with $status."))
                }
            },
        )
        awaitClose { source.cancel() }
    }

    /** Newest first. The backend returns rides in no fixed order, so all are needed. */
    private suspend fun allRides(path: String, email: String): List<Ride> {
        val rides = mutableListOf<Ride>()
        var number = 0
        do {
            val page = get<Page<Ride>>("$path?page=$number&size=100", email)
            rides += page.content
            number++
        } while (number < page.totalPages)
        return rides.distinctBy { it.id }.sortedByDescending { it.id }
    }

    private suspend inline fun <reified T> get(path: String, email: String): T =
        send("GET", path, tokenOf(email), null)

    private suspend inline fun <reified T> put(path: String, email: String): T =
        send("PUT", path, tokenOf(email), ByteArray(0).toRequestBody())

    private suspend inline fun <reified B, reified T> call(
        method: String,
        path: String,
        email: String?,
        body: B,
    ): T = send(
        method,
        path,
        email?.let(::tokenOf),
        json.encodeToString(serializer<B>(), body).toRequestBody(JSON),
    )

    private fun tokenOf(email: String): String = token(email) ?: throw LoggedOutException()

    private suspend inline fun <reified T> send(
        method: String,
        path: String,
        accessToken: String?,
        body: RequestBody?,
    ): T {
        val address = serverAddress()
        val request = Request.Builder()
            .url(address + path)
            .method(method, body)
            .apply { accessToken?.let { header("Authorization", "Bearer $it") } }
            .build()

        return execute(request, address) { response ->
            val text = response.body.string()
            if (!response.isSuccessful) throw errorFrom(response.code, text, accessToken != null)
            if (T::class == Unit::class) Unit as T else json.decodeFromString<T>(text)
        }
    }

    private suspend fun <T> execute(
        request: Request,
        address: String,
        read: (Response) -> T,
    ): T = withContext(Dispatchers.IO) {
        try {
            http.newCall(request).await().use(read)
        } catch (e: IOException) {
            throw UnreachableException(address, e)
        }
    }

    private fun errorFrom(status: Int, text: String, hasToken: Boolean): ApiException {
        // The backend sends no body when it doesn't accept the token itself.
        if (hasToken && (status == 401 || (status == 403 && text.isBlank()))) {
            return LoggedOutException()
        }
        val message = runCatching { json.decodeFromString<ErrorBody>(text).message }.getOrNull()
        return ApiException(status, message ?: "The backend answered with error $status.")
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) continuation.resume(response) else response.close()
        }
    })
}
