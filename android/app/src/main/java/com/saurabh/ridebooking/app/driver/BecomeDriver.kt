package com.saurabh.ridebooking.app.driver

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.places.PlacePicker
import com.saurabh.ridebooking.app.ui.AppScreen
import com.saurabh.ridebooking.app.ui.LiveViewModel
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.Title

class BecomeDriverViewModel(
    email: String,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    /** Nothing here comes from the backend. */
    override suspend fun load() {}

    fun becomeDriver(location: GeoPoint) = act {
        val driver = api.becomeDriver(email, location)
        store.updateAccount(email) {
            it.copy(roles = driver.user.roles, driverLocation = location)
        }
    }

    fun goBack() = store.updateAccount(email) { it.copy(driving = false) }
}

@Composable
fun BecomeDriverScreen(viewModel: BecomeDriverViewModel, topBar: @Composable () -> Unit) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }

    AppScreen(topBar) {
        Title("Become a driver")
        Text("Tell us where you are, and you can take ride requests nearby. You can still book rides with this account.")
        status.actionError?.let { Notice(it, isError = true) }
        MainButton("Choose your location", { picking = true }, busy = status.busy)
        SecondaryButton("Not now", viewModel::goBack, enabled = !status.busy)
    }
    if (picking) {
        PlacePicker(
            title = "Where are you?",
            current = null,
            onPick = { picking = false; viewModel.becomeDriver(it) },
            onDismiss = { picking = false },
        )
    }
}
