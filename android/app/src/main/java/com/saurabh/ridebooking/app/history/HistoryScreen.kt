package com.saurabh.ridebooking.app.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.Ride
import com.saurabh.ridebooking.app.data.RideStatus
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.places.placeName
import com.saurabh.ridebooking.app.ui.KeepFresh
import com.saurabh.ridebooking.app.ui.LiveViewModel
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.RatePerson
import com.saurabh.ridebooking.app.ui.SupportingText
import com.saurabh.ridebooking.app.ui.Title
import com.saurabh.ridebooking.app.ui.rateRide
import com.saurabh.ridebooking.app.ui.rupees
import com.saurabh.ridebooking.app.ui.serverTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.seconds

class HistoryViewModel(
    email: String,
    private val driving: Boolean,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    private val mutableRides = MutableStateFlow<List<Ride>?>(null)

    /** Null until they have been read. */
    val rides: StateFlow<List<Ride>?> = mutableRides.asStateFlow()

    override val refreshInterval = 15.seconds

    override suspend fun load() {
        mutableRides.value = if (driving) api.driverRides(email) else api.riderRides(email)
    }

    fun rate(rideId: Long, stars: Int) = act { rateRide(api, store, email, driving, rideId, stars) }
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    account: Account,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val rides by viewModel.rides.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    KeepFresh(viewModel)

    Scaffold(topBar = topBar, bottomBar = bottomBar) { insets ->
        LazyColumn(
            Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Title("Your rides") }
            (status.actionError ?: status.refreshError)?.let { item { Notice(it, isError = true) } }

            val list = rides
            if (list == null) {
                if (status.refreshError == null) item { CircularProgressIndicator() }
            } else if (list.isEmpty()) {
                item { Text("Rides show up here once a driver has accepted them.") }
            } else {
                items(list, key = { it.id }) { ride ->
                    RideRow(ride, account, status.busy) { viewModel.rate(ride.id, it) }
                }
            }
        }
    }
}

@Composable
private fun RideRow(ride: Ride, account: Account, busy: Boolean, onRate: (Int) -> Unit) {
    var rating by rememberSaveable(ride.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(
                "${ride.pickupLocation.placeName()} to ${ride.dropLocation.placeName()}",
                Modifier.weight(1f).padding(end = 12.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(rupees(ride.fare), style = MaterialTheme.typography.titleMedium)
        }
        val other = if (account.driving) ride.rider?.user?.name else ride.driver?.user?.name
        SupportingText(
            listOfNotNull(
                statusText(ride.rideStatus),
                ride.createdTime?.let(::serverTime),
                other?.let { "with $it" },
            ).joinToString(", ")
        )
        if (ride.rideStatus == RideStatus.ENDED) {
            if (rating || ride.id in account.ratedRideIds) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                RatePerson(ride, account.driving, account, busy, onRate)
            } else {
                TextButton(onClick = { rating = true }) { Text("Rate this ride") }
            }
        }
    }
}

private fun statusText(status: RideStatus) = when (status) {
    RideStatus.CANCELLED -> "Cancelled"
    RideStatus.CONFIRMED -> "Waiting to start"
    RideStatus.ONGOING -> "In progress"
    RideStatus.ENDED -> "Finished"
}
