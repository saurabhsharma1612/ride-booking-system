package com.saurabh.ridebooking.app.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.data.SignupBody
import com.saurabh.ridebooking.app.data.parseServerAddress
import com.saurabh.ridebooking.app.ui.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthState(
    val serverAddress: String,
    val editingServer: Boolean,
    val accounts: List<Account>,
    val busy: Boolean = false,
    val error: String? = null,
)

class AuthViewModel(private val api: ApiClient, private val store: SessionStore) : ViewModel() {

    private val mutableState = store.session.value.let {
        MutableStateFlow(AuthState(it.serverAddress, it.serverAddress.isEmpty(), it.accounts))
    }
    val state: StateFlow<AuthState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            store.session.collect { session ->
                mutableState.update {
                    it.copy(serverAddress = session.serverAddress, accounts = session.accounts)
                }
            }
        }
    }

    fun editServer() = mutableState.update { it.copy(editingServer = true, error = null) }

    fun cancelEditServer() = mutableState.update { it.copy(editingServer = false, error = null) }

    fun clearError() = mutableState.update { it.copy(error = null) }

    fun saveServer(input: String) {
        val address = parseServerAddress(input)
        if (address == null) {
            mutableState.update {
                it.copy(error = "Enter your PC's address, for example 192.168.1.5")
            }
            return
        }
        run {
            api.checkServer(address)
            store.setServerAddress(address)
            mutableState.update { it.copy(editingServer = false) }
        }
    }

    fun logIn(email: String, password: String) = run {
        store.signIn(api.logIn(email.trim(), password))
    }

    fun signUp(name: String, email: String, password: String) = run {
        api.signUp(SignupBody(name.trim(), email.trim(), password))
        store.signIn(api.logIn(email.trim(), password))
    }

    fun switchTo(account: Account) = store.switchTo(account.email)

    private fun run(work: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(error = errorText(e)) }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
