package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.parseServerAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAddressTest {

    @Test
    fun `adds the scheme and the backend's port`() {
        assertEquals("http://192.168.1.5:8080", parseServerAddress(" 192.168.1.5 "))
    }

    @Test
    fun `keeps a port that was typed, even the default one`() {
        assertEquals("http://192.168.1.5:9090", parseServerAddress("192.168.1.5:9090"))
        assertEquals("http://192.168.1.5", parseServerAddress("192.168.1.5:80"))
    }

    @Test
    fun `leaves a full address alone`() {
        assertEquals("https://rides.example.com", parseServerAddress("https://rides.example.com/"))
    }

    @Test
    fun `rejects what can't be an address`() {
        assertNull(parseServerAddress(""))
        assertNull(parseServerAddress("my pc"))
    }
}
