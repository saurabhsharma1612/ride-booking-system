package com.saurabh.ridebooking.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Uses the real screens against a running backend with the dev profile. Skipped
 * unless RIDE_BACKEND names its address, for example 127.0.0.1:8080. Pictures of
 * the screens go to app/build/screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class EndToEndTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun connect() {
        val backend = System.getenv("RIDE_BACKEND")
        assumeTrue("RIDE_BACKEND is not set", backend != null)
        picture("connect")
        compose.onNode(hasSetTextAction()).performTextInput(backend!!)
        tap("Connect")
        waitFor("Test accounts")
    }

    @Test
    fun `rider requests a ride and cancels it`() {
        picture("login")
        tap("Test rider")
        chooseRoute()
        picture("request")
        tap("Request ride")
        waitFor("Finding you a driver")
        picture("searching")
        tap("Cancel request")
        waitFor("Where to?")
    }

    private fun chooseRoute() {
        waitFor("Where to?")
        compose.onNodeWithContentDescription("Change Pickup").performClick()
        tap("MG Road")
        compose.onNodeWithContentDescription("Change Drop-off").performClick()
        tap("Koramangala")
    }

    private fun waitFor(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onAllNodesWithText(text).onLast()
        val _ = runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        val image = compose.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
