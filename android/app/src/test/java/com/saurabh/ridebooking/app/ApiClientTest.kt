package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.data.UnreachableException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiClientTest {

    private val server = MockWebServer()
    private lateinit var address: String
    private lateinit var api: ApiClient

    @Before
    fun start() {
        server.start()
        address = server.url("/").toString().trimEnd('/')
        api = ApiClient({ address }, { "token-of-$it" })
    }

    @After
    fun stop() = server.close()

    private fun answer(code: Int, body: String = "") =
        server.enqueue(MockResponse(code = code, body = body))

    @Test
    fun `logs in a rider`() = runBlocking {
        answer(200, """{"accessToken":"abc"}""")
        answer(200, """{"user":{"name":"Asha","email":"a@b.c","roles":["USER"]},"rating":0.0}""")

        val account = api.logIn("a@b.c", "secret")

        assertEquals("abc", account.token)
        assertEquals(setOf(Role.USER), account.roles)
        assertNull(server.takeRequest().headers["Authorization"])
        assertEquals("Bearer abc", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `logs in an account that only drives`() = runBlocking {
        answer(200, """{"accessToken":"abc"}""")
        answer(403, """{"status":403,"message":"You do not have permission to do this"}""")
        answer(200, """{"user":{"name":"Ravi","email":"r@b.c","roles":["DRIVER"]},"rating":4.8,"available":true}""")

        assertEquals(setOf(Role.DRIVER), api.logIn("r@b.c", "secret").roles)
    }

    @Test
    fun `shows the backend's own message`() {
        answer(401, """{"status":401,"message":"Invalid email or password"}""")
        val error = assertThrows(ApiException::class.java) { runBlocking { api.logIn("a", "b") } }
        assertEquals("Invalid email or password", error.message)
    }

    @Test
    fun `an empty 403 means that the login expired`() {
        answer(403)
        assertThrows(LoggedOutException::class.java) { runBlocking { api.riderRides("a") } }
    }

    @Test
    fun `reads every page of rides and sorts them`() = runBlocking {
        fun page(number: Int, id: Int) = """{"content":[{"id":$id,
            "pickupLocation":{"latitude":1.0,"longitude":2.0},"dropLocation":{"latitude":3.0,"longitude":4.0},
            "createdTime":"2026-01-01T10:00:00","rider":null,"driver":null,"paymentMethod":"CASH",
            "rideStatus":"ENDED","fare":50.0,"startedAt":null,"endedAt":null,"otp":null}],
            "page":$number,"size":100,"totalElements":2,"totalPages":2}"""
        answer(200, page(0, 3))
        answer(200, page(1, 9))

        assertEquals(listOf(9L, 3L), api.riderRides("a").map { it.id })
        assertEquals("/rider/rides?page=0&size=100", server.takeRequest().target)
        assertEquals("/rider/rides?page=1&size=100", server.takeRequest().target)
    }

    @Test
    fun `accepts a backend that refuses a visitor without a login`() = runBlocking {
        answer(403)
        api.checkServer(address)
    }

    @Test
    fun `notices another program on that address`() {
        answer(200, "<html>")
        assertThrows(ApiException::class.java) { runBlocking { api.checkServer(address) } }
    }

    @Test
    fun `says which address can't be reached`() {
        server.close()
        val error = assertThrows(UnreachableException::class.java) {
            runBlocking { api.checkServer(address) }
        }
        assertTrue(address in error.message.orEmpty())
    }
}
