package com.saurabh.ridebooking.app.places

import com.saurabh.ridebooking.app.data.GeoPoint
import kotlin.math.abs

data class Place(val name: String, val point: GeoPoint)

/** Quick choices in Bengaluru, where the backend's test driver is. */
val KnownPlaces = listOf(
    Place("Cubbon Park", GeoPoint(12.9763, 77.5929)),
    Place("MG Road", GeoPoint(12.9756, 77.6066)),
    Place("Indiranagar", GeoPoint(12.9719, 77.6412)),
    Place("Koramangala", GeoPoint(12.9352, 77.6245)),
    Place("Jayanagar", GeoPoint(12.9250, 77.5938)),
    Place("Majestic bus station", GeoPoint(12.9767, 77.5713)),
    Place("Whitefield", GeoPoint(12.9698, 77.7500)),
    Place("Kempegowda Airport", GeoPoint(13.1986, 77.7066)),
)

private const val SAME_PLACE_DEGREES = 0.0005 // about 50 metres

/** The name of a known place at this point, or else its coordinates. */
fun GeoPoint.placeName(): String = KnownPlaces.find {
    abs(it.point.latitude - latitude) < SAME_PLACE_DEGREES &&
        abs(it.point.longitude - longitude) < SAME_PLACE_DEGREES
}?.name ?: asText()

/** Reads "12.9716, 77.5946", the form that map apps copy. */
fun parseCoordinates(input: String): GeoPoint? {
    val numbers = input.split(',').map { it.trim().toDoubleOrNull() ?: return null }
    if (numbers.size != 2) return null
    val (latitude, longitude) = numbers
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return GeoPoint(latitude, longitude)
}
