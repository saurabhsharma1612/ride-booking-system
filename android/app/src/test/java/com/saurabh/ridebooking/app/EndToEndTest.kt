package com.saurabh.ridebooking.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        waitFor("Estimated fare")
        val estimate = readFare()
        picture("request")
        tap("Request ride")
        waitFor("Finding you a driver")
        assertEquals(estimate, readFare())
        picture("searching")
        tap("Cancel request")
        waitFor("Where to?")
    }

    @Test
    fun `rider and driver finish a ride on one phone`() {
        tap("Test driver")
        waitFor("You're online")
        picture("driver-waiting")
        tap("Account")
        tap("Add another account")
        tap("Test rider")
        chooseRoute()
        tap("Request ride")
        waitFor("Finding you a driver")

        switchTo("Test Driver")
        waitFor("New ride request")
        picture("driver-offer")
        tap("Accept")
        waitFor("Pick up your rider")

        switchTo("Test Rider")
        waitFor("Your driver is coming")
        picture("rider-otp")
        val otp = readOtp()

        switchTo("Test Driver")
        waitFor("Pick up your rider")
        enterOtp(if (otp == "111111") "222222" else "111111")
        waitFor("Incorrect OTP. Attempts left: 4")
        picture("driver-wrong-otp")
        enterOtp(otp)
        waitFor("Ride in progress")
        picture("driver-riding")
        tap("End ride")
        waitFor("Ride finished")
        picture("driver-finished")
        tap("Done")
        waitFor("You're online")

        switchTo("Test Rider")
        waitFor("You've arrived")
        compose.onNodeWithContentDescription("4 stars").performScrollTo().performClick()
        picture("rider-finished")
        tap("Send rating")
        waitFor("You've rated Test Driver.")
        tap("Done")
        waitFor("Where to?")
        tap("History")
        waitFor("You've rated Test Driver.")
        picture("history")
    }

    @Test
    fun `a new rider becomes a driver`() {
        tap("Create an account")
        type("Name", "Asha Rao")
        type("Email", "asha.${System.nanoTime()}@example.com")
        type("Password", "a-long-password")
        tap("Create account")
        waitFor("Where to?")
        tap("Account")
        tap("Become a driver")
        picture("become-driver")
        tap("Choose your location")
        tap("Whitefield")
        waitFor("You're online")
        tap("Go offline")
        waitFor("You're offline")
        picture("driver-offline")
        tap("Account")
        tap("Switch to riding")
        waitFor("Where to?")
    }

    @Test
    fun `a wallet ride is paid from money that was added`() {
        startRide(payBy = "Wallet")
        tap("End ride")
        waitFor("Ride finished")
        switchTo("Test Rider")
        waitFor("Charged to your wallet")

        compose.onNode(hasText("Wallet") and hasClickAction()).performClick()
        waitFor("Activity")
        type("Amount to add", "250.50")
        tap("Add money")
        waitFor("+₹250.50")
        assertTrue(compose.onAllNodesWithText("Paid for ride", substring = true).fetchSemanticsNodes().isNotEmpty())
        picture("wallet")
    }

    /** Needs a backend with live updates. */
    @Test
    fun `the rider sees where the driver is`() {
        startRide(payBy = "Cash")
        tap("Update")
        tap("Indiranagar")
        waitFor("Indiranagar")
        switchTo("Test Rider")
        waitFor("You're on your way")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Map with pickup, drop-off and driver"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        picture("rider-map")
        switchTo("Test Driver")
        tap("End ride")
        waitFor("Ride finished")
    }

    @Test
    fun `logging out shows the login screen again`() {
        tap("Test rider")
        waitFor("Where to?")
        tap("Account")
        tap("Log out")
        waitFor("Test accounts")
        assertTrue(compose.onAllNodesWithText("Continue as Test Rider").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `a pickup can be chosen on the map`() {
        tap("Test rider")
        waitFor("Where to?")
        compose.onNodeWithContentDescription("Change Pickup").performClick()
        tap("Choose on the map")
        waitFor("Use this place")
        picture("map-picker", isRoot() and hasAnyDescendant(hasText("Use this place")))
        tap("Use this place")
        // The middle of the map, to the nearest pixel
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(Regex("12\\.97\\d+, 77\\.59\\d+"))).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Leaves the driver's side open with the ride started. */
    private fun startRide(payBy: String) {
        tap("Test driver")
        waitFor("You're online")
        tap("Account")
        tap("Add another account")
        tap("Test rider")
        chooseRoute()
        compose.onAllNodesWithText(payBy).onFirst().performScrollTo().performClick()
        tap("Request ride")
        waitFor("Finding you a driver")
        switchTo("Test Driver")
        tap("Accept")
        waitFor("Pick up your rider")
        switchTo("Test Rider")
        waitFor("Your driver is coming")
        val otp = readOtp()
        switchTo("Test Driver")
        waitFor("Pick up your rider")
        enterOtp(otp)
        waitFor("Ride in progress")
    }

    private fun readOtp() = compose.onNode(hasText(Regex("[0-9]{6}"))).fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text

    private fun readFare() = compose.onNode(hasText(Regex("₹[0-9.,]+"))).fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text

    private fun switchTo(name: String) {
        tap("Account")
        tap("Switch to $name")
    }

    private fun enterOtp(otp: String) {
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(otp)
        tap("Start ride")
    }

    private fun type(label: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performTextInput(text)

    private fun hasText(pattern: Regex) = SemanticsMatcher("has text like $pattern") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { pattern.matches(it.text) }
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
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        val node = compose.onAllNodesWithText(text).onLast()
        val _ = runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun picture(name: String, root: SemanticsMatcher = isRoot()) {
        compose.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        val image = compose.onAllNodes(root).onLast().captureToImage().asAndroidBitmap()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
