package com.saurabh.ridebooking.app

import android.app.Application
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.PreferencesStorage
import com.saurabh.ridebooking.app.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration

class App : Application() {

    /** For work that goes on when its screen has closed. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var store: SessionStore
        private set

    lateinit var api: ApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        // OpenStreetMap refuses apps that don't say who they are.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = cacheDir.resolve("map")
            osmdroidTileCache = cacheDir.resolve("map/tiles")
        }
        store = SessionStore(PreferencesStorage(this))
        api = ApiClient(
            serverAddress = { store.session.value.serverAddress },
            token = { email -> store.session.value.accounts.find { it.email == email }?.token },
            refreshToken = { email ->
                store.session.value.accounts.find { it.email == email }?.refreshToken
            },
            onRefreshed = { email, login ->
                store.updateAccount(email) {
                    it.copy(token = login.accessToken, refreshToken = login.refreshToken)
                }
            },
        )
    }

    /**
     * Logs out on this phone at once, even if the backend can't be reached to
     * tell it. The login then expires there by itself.
     */
    fun logOut(account: Account) {
        store.signOut(account.email)
        val refreshToken = account.refreshToken ?: return
        background.launch { runCatching { api.logOut(refreshToken) } }
    }
}
