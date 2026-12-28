package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.live.DriverLocation
import com.saurabh.ridebooking.app.live.LiveEvent
import com.saurabh.ridebooking.app.live.parseLiveEvent
import com.saurabh.ridebooking.app.ui.LiveViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveUpdatesTest {

    private val moved = LiveEvent.DriverMoved(DriverLocation(4, GeoPoint(1.5, 2.5)))

    private class Screen(override val liveUpdates: Flow<LiveEvent>?) :
        LiveViewModel("a", SessionStore(MemoryStorage())) {
        var loads = 0
        override suspend fun load() {
            loads++
        }
    }

    private fun TestScope.show(updates: Flow<LiveEvent>?) =
        Screen(updates).also { backgroundScope.launch { it.keepFresh() } }

    @Test
    fun `reads the driver's location, also from the first event`() {
        val location = """{"rideId":4,"location":{"latitude":1.5,"longitude":2.5}}"""
        assertEquals(moved, parseLiveEvent("driver-location", location))
        assertEquals(
            LiveEvent.Connected(listOf(moved.moved)),
            parseLiveEvent("current-state", """{"rideRequests":[],"rides":[],"driverLocations":[$location]}"""),
        )
    }

    @Test
    fun `treats every other event as a change, also ones it doesn't know`() {
        assertEquals(LiveEvent.Changed, parseLiveEvent("offer-withdrawn", """{"rideRequestId":1}"""))
        assertEquals(LiveEvent.Changed, parseLiveEvent("something-new", ""))
    }

    @Test
    fun `checks every 3 seconds without live updates`() = runTest {
        val screen = show(null)
        advanceTimeBy(9_500)
        assertEquals(4, screen.loads)
    }

    @Test
    fun `refreshes at once for a change, and rarely in between`() = runTest {
        val screen = show(flow {
            emit(LiveEvent.Connected(emptyList()))
            delay(10_000)
            emit(LiveEvent.Changed)
            awaitCancellation()
        })
        advanceTimeBy(9_000)
        val before = screen.loads
        advanceTimeBy(1_500)
        assertEquals(before + 1, screen.loads)
        advanceTimeBy(20_000)
        assertEquals(before + 1, screen.loads)
    }

    @Test
    fun `a moving driver doesn't reload the screen`() = runTest {
        val screen = show(flow {
            emit(LiveEvent.Connected(emptyList()))
            delay(5_000)
            repeat(5) { emit(moved) }
            awaitCancellation()
        })
        advanceTimeBy(4_000)
        val before = screen.loads
        advanceTimeBy(10_000)
        assertEquals(before, screen.loads)
    }

    @Test
    fun `keeps checking when the backend has no live updates, and rarely tries them again`() = runTest {
        var tries = 0
        val screen = show(flow {
            tries++
            throw ApiException(404, "")
        })
        advanceTimeBy(59_000)
        assertEquals(1, tries)
        assertEquals(true, screen.loads >= 19)
        advanceTimeBy(5_000)
        assertEquals(2, tries)
    }

    @Test
    fun `connects again after the connection ends`() = runTest {
        var connections = 0
        show(flow {
            connections++
            emit(LiveEvent.Connected(emptyList()))
            delay(10_000)
        })
        advanceTimeBy(21_500)
        assertEquals(2, connections)
    }

    @Test
    fun `follows the backend's event stream`(): Unit = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "text/event-stream")
                    .body(
                        "event:current-state\ndata:{\"driverLocations\":[]}\n\n" +
                            ":keep-alive\n\n" +
                            "event:ride\ndata:{\"id\":4}\n\n"
                    )
                    .build()
            )
            server.enqueue(MockResponse(code = 404))
            val address = server.url("/").toString().trimEnd('/')
            val api = ApiClient({ address }, { "token-of-$it" })

            assertEquals(
                listOf(LiveEvent.Connected(emptyList()), LiveEvent.Changed),
                api.liveUpdates("a", "/rider/updates").toList(),
            )
            assertEquals("Bearer token-of-a", server.takeRequest().headers["Authorization"])

            val error = assertThrows(ApiException::class.java) {
                runBlocking { api.liveUpdates("a", "/rider/updates").toList() }
            }
            assertEquals(404, error.status)
        }
    }
}
