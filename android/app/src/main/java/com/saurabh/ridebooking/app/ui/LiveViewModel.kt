package com.saurabh.ridebooking.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.saurabh.ridebooking.app.data.ApiException
import com.saurabh.ridebooking.app.data.LoggedOutException
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.live.LiveEvent
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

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

    /** Changes pushed by the backend, for screens that have them. */
    protected open val liveUpdates: Flow<LiveEvent>? = null

    /** Called for each pushed change, before the screen is refreshed for it. */
    protected open fun onLiveEvent(event: LiveEvent) {}

    private val changes = Channel<Unit>(Channel.CONFLATED)
    private var live = false

    /** Reads the current state from the backend. */
    protected abstract suspend fun load()

    /** Runs for as long as the screen is visible. */
    suspend fun keepFresh() = coroutineScope {
        liveUpdates?.let { launch { follow(it) } }
        while (true) {
            refresh()
            // Live updates make regular checks a safety net only.
            withTimeoutOrNull(if (live) LIVE_REFRESH_INTERVAL else refreshInterval) {
                changes.receive()
            }
        }
    }

    /** Connects again whenever the connection ends. Until then the screen checks by itself. */
    private suspend fun follow(updates: Flow<LiveEvent>) {
        var wait = FIRST_RETRY
        while (true) {
            try {
                updates.collect { event ->
                    live = true
                    wait = FIRST_RETRY
                    onLiveEvent(event)
                    if (event !is LiveEvent.DriverMoved) changes.trySend(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // An older backend has no live updates, so there is no hurry.
                if (e is ApiException && e.status == 404) wait = LAST_RETRY
            } finally {
                live = false
            }
            changes.trySend(Unit)
            delay(wait)
            wait = minOf(wait * 2, LAST_RETRY)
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
                mutableStatus.update { it.copy(busy = false) }
                // A failed action often means that the screen was out of date.
                refresh()
            }
        }
    }

    fun dismissError() = mutableStatus.update { it.copy(actionError = null) }

    private companion object {
        val LIVE_REFRESH_INTERVAL = 30.seconds
        val FIRST_RETRY = 1.seconds
        val LAST_RETRY = 60.seconds
    }
}
