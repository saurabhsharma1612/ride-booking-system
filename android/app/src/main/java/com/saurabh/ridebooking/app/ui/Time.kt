package com.saurabh.ridebooking.app.ui

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val format = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)

/**
 * The backend sends its own local time without saying which time zone that is,
 * so this is the time on the backend's clock.
 */
fun serverTime(text: String): String = try {
    LocalDateTime.parse(text).format(format)
} catch (_: DateTimeParseException) {
    text
}
