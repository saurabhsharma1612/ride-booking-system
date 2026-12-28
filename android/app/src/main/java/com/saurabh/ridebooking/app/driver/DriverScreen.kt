package com.saurabh.ridebooking.app.driver

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.PaymentMethod
import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideRequest
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.data.RiderProfile
import com.saurabh.ridebooking.app.map.RideMap
import com.saurabh.ridebooking.app.places.LOCATION_REFUSED
import com.saurabh.ridebooking.app.places.PlacePicker
import com.saurabh.ridebooking.app.places.WatchPhoneLocation
import com.saurabh.ridebooking.app.places.placeName
import com.saurabh.ridebooking.app.places.rememberLocationPermission
import com.saurabh.ridebooking.app.ui.AppScreen
import com.saurabh.ridebooking.app.ui.Fare
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.RatePerson
import com.saurabh.ridebooking.app.ui.RouteLine
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.SupportingText
import com.saurabh.ridebooking.app.ui.Title
import com.saurabh.ridebooking.app.ui.ratingText

private const val OTP_LENGTH = 6

@Composable
fun DriverScreen(
    viewModel: DriverViewModel,
    account: Account,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()

    AppScreen(topBar, bottomBar) {
        status.refreshError?.let { Notice(it, isError = true) }
        status.actionError?.let { Notice(it, isError = true, onDismiss = viewModel::dismissError) }

        when (val current = stage) {
            DriverStage.Loading -> if (status.refreshError == null) CircularProgressIndicator()
            is DriverStage.Waiting -> Waiting(current, account, status.busy, viewModel)
            is DriverStage.Offered -> Offered(current.request, account, status.busy, viewModel)
            is DriverStage.OnRide -> OnRide(current.ride, account, status.busy, viewModel)
            is DriverStage.Finished -> Finished(current.ride, account, status.busy, viewModel)
        }
    }
}

@Composable
private fun Waiting(
    stage: DriverStage.Waiting,
    account: Account,
    busy: Boolean,
    viewModel: DriverViewModel,
) {
    stage.notice?.let { Notice(it, onDismiss = viewModel::dismissNotice) }
    if (stage.online) {
        Title("You're online")
        Text("Ride requests within 10 km of you show up here. Keep this screen open.")
    } else {
        Title("You're offline")
        Text("Go online to get ride requests.")
    }
    LocationRow(account, busy, viewModel)
    if (stage.online) {
        SecondaryButton("Go offline", { viewModel.setOnline(false) }, enabled = !busy)
    } else {
        MainButton("Go online", { viewModel.setOnline(true) }, busy = busy)
    }
}

@Composable
private fun LocationRow(account: Account, busy: Boolean, viewModel: DriverViewModel) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    val startSharing = rememberLocationPermission { granted ->
        sharing = granted
        problem = if (granted) null else LOCATION_REFUSED
    }
    if (sharing) {
        WatchPhoneLocation(
            onMove = viewModel::phoneMoved,
            onProblem = { sharing = false; problem = it },
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SupportingText("Your location")
                Text(
                    account.driverLocation?.placeName() ?: "Not set from this phone",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            TextButton(onClick = { picking = true }, enabled = !busy && !sharing) { Text("Update") }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(sharing, role = Role.Switch) { on ->
                    if (on) startSharing() else sharing = false
                }
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Follow this phone's location", Modifier.weight(1f))
            Switch(sharing, onCheckedChange = null)
        }
        problem?.let { Notice(it, isError = true) }
    }
    if (picking) {
        PlacePicker(
            title = "Where are you?",
            current = account.driverLocation,
            onPick = { picking = false; viewModel.setLocation(it) },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun Offered(request: RideRequest, account: Account, busy: Boolean, viewModel: DriverViewModel) {
    Title("New ride request")
    Person(request.rider)
    Fare(request.fare, "Rider pays by ${request.paymentMethod.label.lowercase()}")
    RouteLine(request.pickupLocation.placeName(), request.dropLocation.placeName())
    MainButton("Accept", { viewModel.accept(request.id) }, busy = busy)
    SecondaryButton("Decline", { viewModel.decline(request.id) }, enabled = !busy)
    SupportingText("If you don't answer in time, the request goes to another driver.")
    RideMap(request.pickupLocation, request.dropLocation, account.driverLocation)
}

@Composable
private fun OnRide(ride: Ride, account: Account, busy: Boolean, viewModel: DriverViewModel) {
    val waiting = ride.rideStatus == RideStatus.CONFIRMED

    Title(if (waiting) "Pick up your rider" else "Ride in progress")
    Person(ride.rider)
    if (waiting) StartRide(ride.id, busy, viewModel)
    Fare(ride.fare, "Rider pays by ${ride.paymentMethod.label.lowercase()}")
    RouteLine(ride.pickupLocation.placeName(), ride.dropLocation.placeName())
    // Away from where "Start ride" was, so that a second tap there can't end it.
    if (!waiting) MainButton("End ride", { viewModel.end(ride.id) }, busy = busy)
    RideMap(ride.pickupLocation, ride.dropLocation, account.driverLocation)
    LocationRow(account, busy, viewModel)
    if (waiting) {
        SecondaryButton("Cancel ride", { viewModel.cancel(ride.id) }, enabled = !busy)
    }
}

@Composable
private fun StartRide(rideId: Long, busy: Boolean, viewModel: DriverViewModel) {
    var otp by rememberSaveable(rideId) { mutableStateOf("") }
    val complete = otp.length == OTP_LENGTH
    val start = { if (complete && !busy) viewModel.start(rideId, otp) }

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = otp,
            onValueChange = { typed -> otp = typed.filter { it in '0'..'9' }.take(OTP_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Rider's 6-digit code") },
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 0.2.em,
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { start() }),
        )
        MainButton("Start ride", { start() }, enabled = complete, busy = busy)
    }
}

@Composable
private fun Finished(ride: Ride, account: Account, busy: Boolean, viewModel: DriverViewModel) {
    Title("Ride finished")
    Fare(
        ride.fare,
        if (ride.paymentMethod == PaymentMethod.CASH) "Collect this in cash"
        else "By wallet, less the app's share",
    )
    RouteLine(ride.pickupLocation.placeName(), ride.dropLocation.placeName())
    RatePerson(ride, driving = true, account, busy) { viewModel.rate(ride.id, it) }
    MainButton("Done", viewModel::leaveRide)
}

@Composable
private fun Person(rider: RiderProfile?) {
    if (rider == null) return
    Column {
        Text(rider.user.name, style = MaterialTheme.typography.titleMedium)
        SupportingText(ratingText(rider.rating))
    }
}
