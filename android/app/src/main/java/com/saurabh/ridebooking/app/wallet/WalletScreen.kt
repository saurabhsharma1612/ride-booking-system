package com.saurabh.ridebooking.app.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.data.ApiClient
import com.saurabh.ridebooking.app.data.SessionStore
import com.saurabh.ridebooking.app.data.TransactionMethod
import com.saurabh.ridebooking.app.data.TransactionType
import com.saurabh.ridebooking.app.data.Wallet
import com.saurabh.ridebooking.app.data.WalletTransaction
import com.saurabh.ridebooking.app.ui.AppScreen
import com.saurabh.ridebooking.app.ui.KeepFresh
import com.saurabh.ridebooking.app.ui.LiveViewModel
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.Palette
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.SupportingText
import com.saurabh.ridebooking.app.ui.Title
import com.saurabh.ridebooking.app.ui.rupees
import com.saurabh.ridebooking.app.ui.serverTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.seconds

private const val PAGE_SIZE = 20

data class WalletState(
    val wallet: Wallet,
    val transactions: List<WalletTransaction>,
    val hasMore: Boolean,
)

class WalletViewModel(
    email: String,
    private val api: ApiClient,
    store: SessionStore,
) : LiveViewModel(email, store) {

    private val mutableState = MutableStateFlow<WalletState?>(null)
    val state: StateFlow<WalletState?> = mutableState.asStateFlow()

    private var pages = 1

    override val refreshInterval = 15.seconds

    override suspend fun load() {
        val wallet = api.wallet(email)
        val read = (0 until pages).map { api.transactions(email, it, PAGE_SIZE) }
        mutableState.value = WalletState(
            wallet,
            read.flatMap { it.content }.distinctBy { it.id },
            hasMore = pages < read.last().totalPages,
        )
    }

    /** Reading the list again afterwards brings in the extra page. */
    fun showMore() = act { pages++ }

    fun topUp(amount: Double) = act { api.topUp(email, amount) }
}

/** The backend takes 1 to 10000, with at most two decimals. */
fun parseTopUp(text: String): Double? {
    if (!Regex("[0-9]{1,5}(\\.[0-9]{1,2})?").matches(text.trim())) return null
    return text.trim().toDouble().takeIf { it in 1.0..10_000.0 }
}

@Composable
fun WalletScreen(
    viewModel: WalletViewModel,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    KeepFresh(viewModel)

    AppScreen(topBar, bottomBar) {
        Title("Wallet")
        (status.actionError ?: status.refreshError)?.let { Notice(it, isError = true) }

        val current = state
        if (current == null) {
            if (status.refreshError == null) CircularProgressIndicator()
            return@AppScreen
        }

        Text(rupees(current.wallet.balance), style = MaterialTheme.typography.displaySmall)
        if (current.wallet.outstandingAmount > 0) {
            Notice("You owe ${rupees(current.wallet.outstandingAmount)} for a finished ride. It's paid when you add enough money.")
        }
        TopUp(status.busy, viewModel::topUp)

        Text("Activity", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (current.transactions.isEmpty()) {
            Text("Money you add, and wallet rides, show up here.")
        }
        Column {
            current.transactions.forEach { TransactionRow(it) }
        }
        if (current.hasMore) {
            SecondaryButton("Show more", viewModel::showMore, enabled = !status.busy)
        }
    }
}

@Composable
private fun TopUp(busy: Boolean, onTopUp: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseTopUp(text)
    val submit = {
        if (amount != null && !busy) {
            onTopUp(amount)
            text = ""
        }
    }
    OutlinedTextField(
        text,
        { text = it },
        Modifier.fillMaxWidth(),
        label = { Text("Amount to add") },
        prefix = { Text("₹") },
        supportingText = { Text("1 to 10,000. This is test money, so nothing is charged.") },
        isError = text.isNotEmpty() && amount == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
    )
    MainButton("Add money", { submit() }, enabled = amount != null, busy = busy)
}

@Composable
private fun TransactionRow(transaction: WalletTransaction) {
    val incoming = transaction.transactionType == TransactionType.CREDIT
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    transaction.transactionMethod == TransactionMethod.BANKING -> "Money added"
                    incoming -> "Earned on ride ${transaction.rideId}"
                    else -> "Paid for ride ${transaction.rideId}"
                }
            )
            transaction.timeStamp?.let { SupportingText(serverTime(it)) }
        }
        Text(
            (if (incoming) "+" else "−") + rupees(transaction.amount),
            color = if (incoming) Palette.AutoGreen else Palette.Ink,
            style = MaterialTheme.typography.titleMedium,
        )
    }
    HorizontalDivider()
}
