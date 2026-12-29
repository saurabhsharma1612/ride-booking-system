package com.saurabh.ridebooking.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An account that is logged in on this phone. */
@Serializable
data class Account(
    val name: String,
    val email: String,
    val roles: Set<Role>,
    val token: String,
    /** Null if the account logged in to a backend that has no refresh tokens. */
    val refreshToken: String? = null,
    /**
     * The request the rider is waiting on. The backend can't list a rider's
     * requests, so the app has to remember it.
     */
    val rideRequestId: Long? = null,
    /** The ride being followed, kept until its ending has been shown. */
    val rideId: Long? = null,
    /** Shows the driver's side of the app instead of the rider's. */
    val driving: Boolean = Role.USER !in roles,
    /** The same as [rideId], for a ride this account drives. */
    val drivenRideId: Long? = null,
    /** Where this phone last told the backend the driver is. It can't be read back. */
    val driverLocation: GeoPoint? = null,
    /** Rides this account has rated. The backend doesn't say, so the app remembers. */
    val ratedRideIds: Set<Long> = emptySet(),
)

@Serializable
data class Session(
    val serverAddress: String = "",
    /** Several accounts can stay logged in, to be rider and driver on one phone. */
    val accounts: List<Account> = emptyList(),
    val activeEmail: String? = null,
) {
    val active: Account? get() = accounts.find { it.email == activeEmail }
}

interface SessionStorage {
    fun load(): String?
    fun save(text: String)
}

class PreferencesStorage(context: Context) : SessionStorage {
    private val preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    override fun load(): String? = preferences.getString("session", null)
    override fun save(text: String) = preferences.edit { putString("session", text) }
}

class SessionStore(private val storage: SessionStorage) {

    private val json = Json { ignoreUnknownKeys = true }

    private val state = MutableStateFlow(
        storage.load()
            ?.let { runCatching { json.decodeFromString<Session>(it) }.getOrNull() }
            ?: Session()
    )
    val session: StateFlow<Session> = state.asStateFlow()

    /** Logins belong to one server, so changing it logs everyone out. */
    fun setServerAddress(address: String) = update {
        if (it.serverAddress == address) it else Session(serverAddress = address)
    }

    fun signIn(account: Account) = update { session ->
        val known = session.accounts.find { it.email == account.email }
        val merged = known?.copy(
            name = account.name,
            roles = account.roles,
            token = account.token,
            refreshToken = account.refreshToken,
        ) ?: account
        session.copy(
            accounts = session.accounts.filter { it.email != account.email } + merged,
            activeEmail = account.email,
        )
    }

    fun switchTo(email: String) = update { it.copy(activeEmail = email) }

    /** Shows the login screen and keeps every account logged in. */
    fun addAnother() = update { it.copy(activeEmail = null) }

    fun signOut(email: String) = update { session ->
        session.copy(
            accounts = session.accounts.filter { it.email != email },
            activeEmail = session.activeEmail.takeIf { it != email },
        )
    }

    fun updateAccount(email: String, change: (Account) -> Account) = update { session ->
        session.copy(accounts = session.accounts.map { if (it.email == email) change(it) else it })
    }

    @Synchronized
    private fun update(change: (Session) -> Session) {
        val changed = change(state.value)
        if (changed != state.value) {
            storage.save(json.encodeToString(changed))
            state.value = changed
        }
    }
}
