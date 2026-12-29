package com.saurabh.ridebooking.app.rider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.NewRideRequest
import com.saurabh.ridebooking.app.data.PaymentMethod
import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.data.Route
import com.saurabh.ridebooking.app.map.RideMap
import com.saurabh.ridebooking.app.places.PlacePicker
import com.saurabh.ridebooking.app.places.parseCoordinates
import com.saurabh.ridebooking.app.places.placeName
import com.saurabh.ridebooking.app.ui.AppScreen
import com.saurabh.ridebooking.app.ui.Fare
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.Plate
import com.saurabh.ridebooking.app.ui.RatePerson
import com.saurabh.ridebooking.app.ui.RouteLine
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.SupportingText
import com.saurabh.ridebooking.app.ui.Title
import com.saurabh.ridebooking.app.ui.ratingText

@Composable
fun RiderScreen(
    viewModel: RiderViewModel,
    account: Account,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val driverLocations by viewModel.driverLocations.collectAsStateWithLifecycle()

    AppScreen(topBar, bottomBar) {
        status.refreshError?.let { Notice(it, isError = true) }
        status.actionError?.let { Notice(it, isError = true, onDismiss = viewModel::dismissError) }

        when (val current = stage) {
            RiderStage.Loading -> if (status.refreshError == null) CircularProgressIndicator()
            is RiderStage.Choosing -> ChooseRide(current, status.busy, viewModel)
            is RiderStage.Searching -> Searching(current, status.busy, viewModel)
            is RiderStage.OnRide -> OnRide(current.ride, driverLocations[current.ride.id], status.busy, viewModel)
            is RiderStage.Finished -> Finished(current.ride, account, status.busy, viewModel)
        }
    }
}

private enum class Stop(val title: String) { PICKUP("Choose a pickup"), DROP("Choose a drop-off") }

@Composable
private fun ChooseRide(stage: RiderStage.Choosing, busy: Boolean, viewModel: RiderViewModel) {
    // Kept as text so that they survive the screen being rotated.
    var pickupText by rememberSaveable { mutableStateOf<String?>(null) }
    var dropText by rememberSaveable { mutableStateOf<String?>(null) }
    var payment by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }
    var picking by rememberSaveable { mutableStateOf<Stop?>(null) }

    val pickup: GeoPoint? = pickupText?.let(::parseCoordinates)
    val drop: GeoPoint? = dropText?.let(::parseCoordinates)
    val route = if (pickup != null && drop != null && pickup != drop) Route(pickup, drop) else null

    LaunchedEffect(route) { route?.let(viewModel::estimateFare) }
    val latestEstimate by viewModel.estimate.collectAsStateWithLifecycle()
    // Never shows the price of the route that was chosen before.
    val estimate = route?.let { latestEstimate?.takeIf { it.route == route } ?: FareEstimate(route) }

    stage.notice?.let { Notice(it, onDismiss = viewModel::dismissNotice) }
    Title("Where to?")
    RouteLine(
        pickup = pickup?.placeName() ?: "Not chosen yet",
        drop = drop?.placeName() ?: "Not chosen yet",
        onPickup = { picking = Stop.PICKUP },
        onDrop = { picking = Stop.DROP },
    )

    Text("Pay with")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        PaymentMethod.entries.forEachIndexed { index, method ->
            SegmentedButton(
                selected = payment == method,
                onClick = { payment = method },
                shape = SegmentedButtonDefaults.itemShape(index, PaymentMethod.entries.size),
            ) { Text(method.label) }
        }
    }

    estimate?.let { EstimatedFare(it) { viewModel.estimateFare(it.route) } }
    MainButton(
        "Request ride",
        { route?.let { viewModel.requestRide(NewRideRequest(it.pickupLocation, it.dropLocation, payment)) } },
        // Waits for the price, but a price that can't be had doesn't stop the ride.
        enabled = estimate != null && (estimate.fare != null || estimate.failed),
        busy = busy,
    )
    SupportingText(
        when {
            pickup != null && pickup == drop -> "Pickup and drop-off are the same place."
            route == null -> "Choose a pickup and a drop-off to see the fare."
            else -> "Cancelling is free until the ride starts."
        }
    )
    // Below the button, which has to stay in view on a small phone.
    if (pickup != null && drop != null) RideMap(pickup, drop)

    picking?.let { stop ->
        PlacePicker(
            title = stop.title,
            current = if (stop == Stop.PICKUP) pickup else drop ?: pickup,
            onPick = {
                if (stop == Stop.PICKUP) pickupText = it.asText() else dropText = it.asText()
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun EstimatedFare(estimate: FareEstimate, onRetry: () -> Unit) = Row(
    // As tall as the fare, so that the button doesn't move when it arrives.
    Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    when {
        estimate.fare != null -> Fare(estimate.fare, "Estimated fare")
        estimate.failed -> {
            SupportingText(
                "Couldn't get the fare. You can still request, and you'll see it then.",
                Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text("Try again") }
        }
        else -> SupportingText("Getting the fare…")
    }
}

@Composable
private fun Searching(stage: RiderStage.Searching, busy: Boolean, viewModel: RiderViewModel) {
    val request = stage.request
    if (stage.driverCancelled) Notice("Your driver cancelled. The fare stays the same.")
    Title(if (stage.driverCancelled) "Finding another driver" else "Finding you a driver")
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Fare(request.fare, "To pay by ${request.paymentMethod.label.lowercase()}")
    RouteLine(request.pickupLocation.placeName(), request.dropLocation.placeName())
    SecondaryButton("Cancel request", { viewModel.cancelRequest(request.id) }, enabled = !busy)
}

@Composable
private fun OnRide(ride: Ride, driverLocation: GeoPoint?, busy: Boolean, viewModel: RiderViewModel) {
    val driver = ride.driver
    val waiting = ride.rideStatus == RideStatus.CONFIRMED

    Title(if (waiting) "Your driver is coming" else "You're on your way")
    if (driver != null) {
        Column {
            Text(driver.user.name, style = MaterialTheme.typography.titleMedium)
            SupportingText(ratingText(driver.rating))
        }
    }
    ride.otp?.let { otp ->
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterHorizontally,
        ) {
            Plate(otp, "Ride code ${otp.toList().joinToString(" ")}")
            Text("Tell your driver this code to start the ride")
        }
    }
    RideMap(ride.pickupLocation, ride.dropLocation, driverLocation)
    Fare(ride.fare, "To pay by ${ride.paymentMethod.label.lowercase()}")
    RouteLine(ride.pickupLocation.placeName(), ride.dropLocation.placeName())
    if (waiting) {
        SecondaryButton("Cancel ride", { viewModel.cancelRide(ride.id) }, enabled = !busy)
    }
}

@Composable
private fun Finished(ride: Ride, account: Account, busy: Boolean, viewModel: RiderViewModel) {
    Title("You've arrived")
    Fare(
        ride.fare,
        if (ride.paymentMethod == PaymentMethod.CASH) "Pay your driver in cash"
        else "Charged to your wallet",
    )
    RouteLine(ride.pickupLocation.placeName(), ride.dropLocation.placeName())
    RatePerson(ride, driving = false, account, busy) { viewModel.rate(ride.id, it) }
    MainButton("Done", viewModel::leaveRide)
}
