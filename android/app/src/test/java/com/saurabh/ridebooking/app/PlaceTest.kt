package com.saurabh.ridebooking.app

import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.places.KnownPlaces
import com.saurabh.ridebooking.app.places.parseCoordinates
import com.saurabh.ridebooking.app.places.placeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceTest {

    @Test
    fun `reads coordinates copied from a map`() {
        assertEquals(GeoPoint(12.9716, 77.5946), parseCoordinates("12.9716, 77.5946"))
        assertEquals(GeoPoint(-33.8, 151.2), parseCoordinates("-33.8,151.2"))
    }

    @Test
    fun `rejects coordinates that are incomplete or off the map`() {
        assertNull(parseCoordinates("12.9716"))
        assertNull(parseCoordinates("12.9716, east"))
        assertNull(parseCoordinates("91, 77"))
        assertNull(parseCoordinates("12, 181"))
    }

    @Test
    fun `known places keep their name after being saved as text`() {
        KnownPlaces.forEach {
            assertEquals(it.name, parseCoordinates(it.point.asText())?.placeName())
        }
    }

    @Test
    fun `other points show their coordinates`() {
        assertEquals("12.00000, 77.00000", GeoPoint(12.0, 77.0).placeName())
    }
}
