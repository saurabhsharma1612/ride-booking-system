package com.saurabh.ridebooking.app.ui

import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.UnreachableException

/** Text for the person, for anything a call to the backend can throw. */
fun errorText(error: Throwable): String = when (error) {
    is ApiException, is UnreachableException -> error.message.orEmpty()
    else -> "The app couldn't read the backend's answer. They may be different versions."
}
