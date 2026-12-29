package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.Session
import com.saurabh.ridebooking.app.data.SessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionStoreTest {

    private val storage = MemoryStorage()
    private val store = SessionStore(storage).apply {
        setServerAddress("http://pc:8080")
        signIn(account("rider"))
        signIn(account("driver"))
    }

    @Test
    fun `two accounts stay logged in, also after a restart`() {
        store.switchTo("rider")
        val restarted = SessionStore(storage).session.value
        assertEquals(listOf("rider", "driver"), restarted.accounts.map { it.email })
        assertEquals("rider", restarted.active?.email)
    }

    @Test
    fun `logging out leaves the other account logged in`() {
        store.signOut("driver")
        assertNull(store.session.value.active)
        assertEquals(listOf("rider"), store.session.value.accounts.map { it.email })
    }

    @Test
    fun `an expired login in the background doesn't close the open account`() {
        store.signOut("rider")
        assertEquals("driver", store.session.value.active?.email)
    }

    @Test
    fun `logging in again keeps the ride being followed`() {
        store.updateAccount("rider") { it.copy(rideRequestId = 5) }
        store.signIn(account("rider", token = "new"))
        assertEquals("new", store.session.value.active?.token)
        assertEquals(5L, store.session.value.active?.rideRequestId)
    }

    @Test
    fun `another server means logging in again`() {
        store.setServerAddress("http://other:8080")
        assertEquals(Session("http://other:8080"), store.session.value)
    }

    @Test
    fun `unreadable saved data starts fresh`() {
        assertEquals(Session(), SessionStore(MemoryStorage("not json")).session.value)
    }
}
