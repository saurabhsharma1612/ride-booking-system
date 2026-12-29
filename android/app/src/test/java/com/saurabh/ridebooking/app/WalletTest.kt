package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.ui.serverTime
import com.saurabh.ridebooking.app.wallet.parseTopUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalletTest {

    @Test
    fun `accepts the amounts the backend accepts`() {
        assertEquals(1.0, parseTopUp("1")!!, 0.0)
        assertEquals(250.5, parseTopUp(" 250.50 ")!!, 0.0)
        assertEquals(10_000.0, parseTopUp("10000")!!, 0.0)
    }

    @Test
    fun `rejects other amounts`() {
        listOf("", "0", "0.99", "10000.01", "1.234", "-5", "1e3", "ten").forEach {
            assertNull(it, parseTopUp(it))
        }
    }

    @Test
    fun `shows the backend's times`() {
        assertEquals("28 Dec, 22:05", serverTime("2026-12-28T22:05:09.123456"))
        assertEquals("soon", serverTime("soon"))
    }
}
