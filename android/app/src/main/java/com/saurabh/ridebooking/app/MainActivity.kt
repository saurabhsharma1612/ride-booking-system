package com.saurabh.ridebooking.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saurabh.ridebooking.app.auth.AuthScreen
import com.saurabh.ridebooking.app.auth.AuthViewModel
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.driver.BecomeDriverScreen
import com.saurabh.ridebooking.app.driver.BecomeDriverViewModel
import com.saurabh.ridebooking.app.driver.DriverScreen
import com.saurabh.ridebooking.app.driver.DriverStage
import com.saurabh.ridebooking.app.driver.DriverViewModel
import com.saurabh.ridebooking.app.history.HistoryScreen
import com.saurabh.ridebooking.app.history.HistoryViewModel
import com.saurabh.ridebooking.app.rider.RiderScreen
import com.saurabh.ridebooking.app.rider.RiderStage
import com.saurabh.ridebooking.app.rider.RiderViewModel
import com.saurabh.ridebooking.app.ui.AccountBar
import com.saurabh.ridebooking.app.ui.KeepFresh
import com.saurabh.ridebooking.app.ui.RideBookingTheme
import com.saurabh.ridebooking.app.wallet.WalletScreen
import com.saurabh.ridebooking.app.wallet.WalletViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app has one light look, so the system bar icons stay dark.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val app = application as App
        setContent { RideBookingTheme { Root(app) } }
    }
}

@Composable
private fun Root(app: App) {
    val session by app.store.session.collectAsStateWithLifecycle()
    val account = session.active

    if (account == null) {
        AuthScreen(viewModel { AuthViewModel(app.api, app.store) })
        return
    }

    val bar = @Composable { AccountBar(account, session.accounts, app.store, onLogOut = { app.logOut(account) }) }

    // Switching account or side starts on the first tab again.
    key(account.email, account.driving) {
        when {
            !account.driving -> RiderSide(app, account, bar)
            Role.DRIVER in account.roles -> DriverSide(app, account, bar)
            else -> BecomeDriverScreen(
                viewModel(key = "new driver ${account.email}") {
                    BecomeDriverViewModel(account.email, app.api, app.store)
                },
                topBar = bar,
            )
        }
    }
}

@Composable
private fun RiderSide(app: App, account: Account, topBar: @Composable () -> Unit) {
    val ride = viewModel(key = "rider ${account.email}") {
        RiderViewModel(account.email, app.api, app.store)
    }
    // Here and not in the screen, so that a ride is followed on every tab.
    KeepFresh(ride)
    val stage by ride.stage.collectAsStateWithLifecycle()

    Tabs(app, account, topBar, attention = stage is RiderStage.OnRide) { bottomBar ->
        RiderScreen(ride, account, topBar, bottomBar)
    }
}

@Composable
private fun DriverSide(app: App, account: Account, topBar: @Composable () -> Unit) {
    val drive = viewModel(key = "driver ${account.email}") {
        DriverViewModel(account.email, app.api, app.store)
    }
    KeepFresh(drive)
    val stage by drive.stage.collectAsStateWithLifecycle()

    val attention = stage is DriverStage.Offered || stage is DriverStage.OnRide
    Tabs(app, account, topBar, attention) { bottomBar ->
        DriverScreen(drive, account, topBar, bottomBar)
    }
}

private enum class Tab(val label: String, @DrawableRes val icon: Int) {
    RIDE("Ride", R.drawable.ic_ride),
    HISTORY("History", R.drawable.ic_history),
    WALLET("Wallet", R.drawable.ic_wallet),
}

/** [attention] marks the first tab when something there is waiting for the person. */
@Composable
private fun Tabs(
    app: App,
    account: Account,
    topBar: @Composable () -> Unit,
    attention: Boolean,
    rideTab: @Composable (bottomBar: @Composable () -> Unit) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(Tab.RIDE) }
    BackHandler(enabled = open != Tab.RIDE) { open = Tab.RIDE }

    val bottomBar = @Composable {
        NavigationBar {
            Tab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = open == tab,
                    onClick = { open = tab },
                    icon = {
                        BadgedBox({ if (tab == Tab.RIDE && attention && open != tab) Badge() }) {
                            Icon(painterResource(tab.icon), contentDescription = null)
                        }
                    },
                    label = { Text(tab.label) },
                )
            }
        }
    }

    when (open) {
        Tab.RIDE -> rideTab(bottomBar)
        Tab.HISTORY -> HistoryScreen(
            viewModel(key = "history ${account.driving} ${account.email}") {
                HistoryViewModel(account.email, account.driving, app.api, app.store)
            },
            account,
            topBar,
            bottomBar,
        )
        Tab.WALLET -> WalletScreen(
            viewModel(key = "wallet ${account.email}") {
                WalletViewModel(account.email, app.api, app.store)
            },
            topBar,
            bottomBar,
        )
    }
}
