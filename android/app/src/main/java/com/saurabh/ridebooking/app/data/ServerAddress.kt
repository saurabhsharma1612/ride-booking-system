package com.saurabh.ridebooking.app.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Turns what someone types, such as "192.168.1.5", into a full address. Adds
 * http:// and the backend's port when they are left out. Returns null if it
 * can't be an address.
 */
fun parseServerAddress(input: String): String? {
    val text = input.trim().trimEnd('/')
    if (text.isEmpty()) return null

    val hasScheme = "://" in text
    val url = (if (hasScheme) text else "http://$text").toHttpUrlOrNull() ?: return null
    val hasPort = Regex(":\\d+$").containsMatchIn(text)

    val address = if (hasScheme || hasPort) url else url.newBuilder().port(8080).build()
    return address.toString().trimEnd('/')
}
