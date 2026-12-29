package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.data.UnreachableException
import com.saurabh.ridebooking.app.data.SessionStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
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
    fun `an expired login is refreshed and the request sent again`() = runBlocking {
        val store = storeWithLogin()
        answer(403)
        answer(200, """{"accessToken":"new","refreshToken":"next"}""")
        answer(200, WALLET)

        assertEquals(5.0, api(store).wallet("a").balance, 0.0)

        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        val refresh = server.takeRequest()
        assertEquals("/auth/refresh", refresh.target)
        assertNull(refresh.headers["Authorization"])
        assertEquals("""{"refreshToken":"first"}""", refresh.body?.utf8())
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
        assertEquals("next", store.session.value.active?.refreshToken)
    }

    @Test
    fun `requests that expire together share one refresh`() = runBlocking {
        val refreshes = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.target == "/auth/refresh" -> {
                    refreshes.incrementAndGet()
                    MockResponse(body = """{"accessToken":"new","refreshToken":"next"}""")
                }
                request.headers["Authorization"] == "Bearer new" -> MockResponse(body = WALLET)
                else -> MockResponse(code = 403)
            }
        }
        val api = api(storeWithLogin())

        List(5) { async(Dispatchers.IO) { api.wallet("a") } }.awaitAll()

        assertEquals(1, refreshes.get())
    }

    @Test
    fun `a login that can't be refreshed has ended`() {
        answer(403)
        answer(401, """{"status":401,"message":"Your login has expired. Log in again."}""")
        val api = api(storeWithLogin())
        assertThrows(LoggedOutException::class.java) { runBlocking { api.wallet("a") } }
    }

    @Test
    fun `a backend in trouble doesn't log anyone out`() {
        answer(403)
        answer(500)
        val api = api(storeWithLogin())
        val error = assertThrows(ApiException::class.java) { runBlocking { api.wallet("a") } }
        assertEquals(500, error.status)
    }

    @Test
    fun `logs out with the refresh token`() = runBlocking {
        answer(204)
        api.logOut("first")
        val request = server.takeRequest()
        assertEquals("/auth/logout", request.target)
        assertEquals("""{"refreshToken":"first"}""", request.body?.utf8())
    }

    @Test
    fun `explains why an admin can't use the app`() {
        answer(200, """{"accessToken":"abc"}""")
        repeat(2) { answer(403, """{"status":403,"message":"You do not have permission to do this"}""") }
        val error = assertThrows(ApiException::class.java) { runBlocking { api.logIn("a", "b") } }
        assertTrue("neither a rider nor a driver" in error.message.orEmpty())
    }

    private fun storeWithLogin() = SessionStore(MemoryStorage()).apply {
        signIn(account("a", token = "old").copy(refreshToken = "first"))
    }

    /** Keeps its tokens in [store], as the app does. */
    private fun api(store: SessionStore) = ApiClient(
        { address },
        { store.session.value.active?.token },
        { store.session.value.active?.refreshToken },
        { email, login ->
            store.updateAccount(email) {
                it.copy(token = login.accessToken, refreshToken = login.refreshToken)
            }
        },
    )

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

    private companion object {
        const val WALLET = """{"balance":5.0}"""
    }
}
