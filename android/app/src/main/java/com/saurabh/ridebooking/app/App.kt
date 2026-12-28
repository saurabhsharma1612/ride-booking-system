package com.saurabh.ridebooking.app

import android.app.Application
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.PreferencesStorage
import com.saurabh.ridebooking.app.data.SessionStore

class App : Application() {

    lateinit var store: SessionStore
        private set

    lateinit var api: ApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        store = SessionStore(PreferencesStorage(this))
        api = ApiClient(
            serverAddress = { store.session.value.serverAddress },
            token = { email -> store.session.value.accounts.find { it.email == email }?.token },
        )
    }
}
