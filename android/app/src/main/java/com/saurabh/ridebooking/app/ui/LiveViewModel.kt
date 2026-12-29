package com.saurabh.ridebooking.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Refreshes while the screen is visible, and stops when the app is in the background. */
@Composable
fun KeepFresh(viewModel: LiveViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepFresh() }
    }
}

data class Status(
    /** An action the person started is running. */
    val busy: Boolean = false,
    /** Why the last action failed. */
    val actionError: String? = null,
    /** Why the screen may be out of date. */
    val refreshError: String? = null,
)

/** Keeps a screen up to date with the backend and runs the person's actions. */
abstract class LiveViewModel(
    protected val email: String,
    protected val store: SessionStore,
) : ViewModel() {

    // A refresh that started before an action must not overwrite its result.
    private val turn = Mutex()

    private val mutableStatus = MutableStateFlow(Status())
    val status: StateFlow<Status> = mutableStatus.asStateFlow()

    protected open val refreshInterval: Duration = 3.seconds

    /** Reads the current state from the backend. */
    protected abstract suspend fun load()

    /** Runs for as long as the screen is visible. */
    suspend fun keepFresh() {
        while (true) {
            refresh()
            delay(refreshInterval)
        }
    }

    protected suspend fun refresh() {
        try {
            turn.withLock { load() }
            mutableStatus.update { it.copy(refreshError = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LoggedOutException) {
            store.signOut(email)
        } catch (e: Exception) {
            mutableStatus.update { it.copy(refreshError = errorText(e)) }
        }
    }

    protected fun act(work: suspend () -> Unit) {
        if (status.value.busy) return
        mutableStatus.update { it.copy(busy = true, actionError = null) }
        viewModelScope.launch {
            try {
                turn.withLock { work() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LoggedOutException) {
                store.signOut(email)
            } catch (e: Exception) {
                mutableStatus.update { it.copy(actionError = errorText(e)) }
            } finally {
                // A failed action often means that the screen was out of date.
                refresh()
                mutableStatus.update { it.copy(busy = false) }
            }
        }
    }

    fun dismissError() = mutableStatus.update { it.copy(actionError = null) }
}
