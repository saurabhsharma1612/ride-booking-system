package com.saurabh.ridebooking.app

import android.app.Application
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.PreferencesStorage
import com.saurabh.ridebooking.app.data.SessionStore
import org.osmdroid.config.Configuration

class App : Application() {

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
        )
    }
}
