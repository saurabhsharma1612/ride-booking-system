package com.saurabh.ridebooking.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saurabh.ridebooking.app.auth.AuthScreen
import com.saurabh.ridebooking.app.auth.AuthViewModel
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.driver.BecomeDriverScreen
import com.saurabh.ridebooking.app.driver.BecomeDriverViewModel
import com.saurabh.ridebooking.app.driver.DriverScreen
import com.saurabh.ridebooking.app.driver.DriverViewModel
import com.saurabh.ridebooking.app.rider.RiderScreen
import com.saurabh.ridebooking.app.rider.RiderViewModel
import com.saurabh.ridebooking.app.ui.AccountBar
import com.saurabh.ridebooking.app.ui.RideBookingTheme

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

    val bar = @Composable { AccountBar(account, session.accounts, app.store) }

    key(account.email) {
        when {
            !account.driving -> RiderScreen(
                viewModel(key = "rider ${account.email}") {
                    RiderViewModel(account.email, app.api, app.store)
                },
                topBar = bar,
            )

            Role.DRIVER in account.roles -> DriverScreen(
                viewModel(key = "driver ${account.email}") {
                    DriverViewModel(account.email, app.api, app.store)
                },
                account = account,
                topBar = bar,
            )

            else -> BecomeDriverScreen(
                viewModel(key = "new driver ${account.email}") {
                    BecomeDriverViewModel(account.email, app.api, app.store)
                },
                topBar = bar,
            )
        }
    }
}
