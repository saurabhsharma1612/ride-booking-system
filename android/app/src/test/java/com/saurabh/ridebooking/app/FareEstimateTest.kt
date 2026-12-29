package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.Route
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.rider.FareEstimate
import com.saurabh.ridebooking.app.rider.RiderViewModel
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FareEstimateTest {

    private val route = Route(GeoPoint(12.5, 77.5), GeoPoint(12.25, 77.25))
    private val otherRoute = Route(route.dropLocation, route.pickupLocation)

    private val server = MockWebServer()
    private val store = SessionStore(MemoryStorage())
    private lateinit var viewModel: RiderViewModel

    @Before
    fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.start()
        store.signIn(account("a"))
        val address = server.url("/").toString().trimEnd('/')
        viewModel = RiderViewModel("a", ApiClient({ address }, { "token-of-$it" }), store)
    }

    @After
    fun stop() {
        server.close()
        Dispatchers.resetMain()
    }

    private fun waitForEstimate() = runBlocking {
        withTimeout(10_000) { viewModel.estimate.first { it != null && (it.fare != null || it.failed) } }
    }

    @Test
    fun `asks the backend for the fare of a route`() {
        server.enqueue(MockResponse(body = """{"fare":141.39}"""))

        viewModel.estimateFare(route)

        assertEquals(FareEstimate(route), viewModel.estimate.value)
        assertEquals(FareEstimate(route, fare = 141.39), waitForEstimate())
        val request = server.takeRequest()
        assertEquals("POST /rider/ride/estimate", "${request.method} ${request.target}")
        assertEquals(
            """{"pickupLocation":{"latitude":12.5,"longitude":77.5},"dropLocation":{"latitude":12.25,"longitude":77.25}}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `a slow answer for an earlier route doesn't replace the current one`() {
        server.enqueue(MockResponse.Builder().body("""{"fare":1.0}""").headersDelay(500, TimeUnit.MILLISECONDS).build())
        server.enqueue(MockResponse(body = """{"fare":2.0}"""))

        viewModel.estimateFare(route)
        server.takeRequest()
        viewModel.estimateFare(otherRoute)

        assertEquals(FareEstimate(otherRoute, fare = 2.0), waitForEstimate())
        Thread.sleep(800)
        assertEquals(FareEstimate(otherRoute, fare = 2.0), viewModel.estimate.value)
    }

    @Test
    fun `a backend without estimates doesn't log the rider out`() {
        server.enqueue(MockResponse(code = 403))

        viewModel.estimateFare(route)

        assertEquals(FareEstimate(route, failed = true), waitForEstimate())
        assertEquals(listOf("a"), store.session.value.accounts.map { it.email })
    }
}
