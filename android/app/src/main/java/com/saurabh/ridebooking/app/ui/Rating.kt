package com.saurabh.ridebooking.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saurabh.ridebooking.app.R
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.SessionStore

/** Lets someone rate the other person on [ride] once. */
@Composable
fun RatePerson(
    ride: Ride,
    driving: Boolean,
    account: Account,
    busy: Boolean,
    onRate: (Int) -> Unit,
) {
    val name = (if (driving) ride.rider?.user else ride.driver?.user)?.name ?: return
    if (ride.id in account.ratedRideIds) {
        SupportingText("You've rated $name.")
        return
    }
    var stars by rememberSaveable(ride.id) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Text("How was your ride with $name?")
        Row {
            for (star in 1..5) {
                IconButton(
                    onClick = { stars = star },
                    modifier = Modifier.size(52.dp).semantics { selected = star == stars },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_star),
                        contentDescription = if (star == 1) "1 star" else "$star stars",
                        modifier = Modifier.size(36.dp),
                        tint = if (star <= stars) Palette.PlateYellow else MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
        SecondaryButton("Send rating", { onRate(stars) }, enabled = stars > 0 && !busy)
    }
}

/** The backend can't tell which rides were rated, so the app remembers it. */
suspend fun rateRide(
    api: ApiClient,
    store: SessionStore,
    email: String,
    driving: Boolean,
    rideId: Long,
    stars: Int,
) {
    try {
        if (driving) api.rateRider(email, rideId, stars) else api.rateDriver(email, rideId, stars)
    } catch (e: ApiException) {
        // Rated before, perhaps on another phone. Only ended rides can get here,
        // so a conflict has no other cause.
        if (e.status != 409) throw e
    }
    store.updateAccount(email) { it.copy(ratedRideIds = it.ratedRideIds + rideId) }
}
