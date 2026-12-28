package com.saurabh.ridebooking.app.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.ScrollingColumn
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.SupportingText
import com.saurabh.ridebooking.app.ui.Title

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold { insets ->
        ScrollingColumn(insets) {
            if (state.editingServer) ServerForm(state, viewModel) else LoginForm(state, viewModel)
        }
    }
}

@Composable
private fun ServerForm(state: AuthState, viewModel: AuthViewModel) {
    var address by rememberSaveable { mutableStateOf(state.serverAddress) }
    val canGoBack = state.serverAddress.isNotEmpty()
    BackHandler(enabled = canGoBack) { viewModel.cancelEditServer() }

    Title("Connect to your backend")
    Text("Enter the address of the PC running the ride booking backend. This phone has to be on the same Wi-Fi.")
    Field("Server address", address, { address = it }, KeyboardType.Uri, onDone = {
        viewModel.saveServer(address)
    })
    SupportingText("For example 192.168.1.5. On Windows, run ipconfig and look for IPv4 Address. The app uses port 8080 unless you add another, such as 192.168.1.5:9090.")
    if (canGoBack && state.accounts.isNotEmpty()) {
        SupportingText("Changing the address logs out every account.")
    }
    state.error?.let { Notice(it, isError = true) }
    MainButton("Connect", { viewModel.saveServer(address) }, busy = state.busy)
    if (canGoBack) SecondaryButton("Keep ${state.serverAddress}", viewModel::cancelEditServer)
}

@Composable
private fun LoginForm(state: AuthState, viewModel: AuthViewModel) {
    var signingUp by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Not saved with the rest, so that the password is never written to disk.
    val password = remember { TextFieldState() }
    val submit = {
        val typed = password.text.toString()
        if (signingUp) viewModel.signUp(name, email, typed) else viewModel.logIn(email, typed)
    }

    Title(if (signingUp) "Create an account" else "Log in")

    if (signingUp) {
        Field("Name", name, { name = it }, capitalization = KeyboardCapitalization.Words)
    }
    Field("Email", email, { email = it }, KeyboardType.Email)
    OutlinedSecureTextField(
        password,
        Modifier.fillMaxWidth(),
        label = { Text("Password") },
        supportingText = if (signingUp) ({ Text("8 to 72 characters") }) else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        onKeyboardAction = { submit() },
    )
    state.error?.let { Notice(it, isError = true) }
    MainButton(
        if (signingUp) "Create account" else "Log in",
        { submit() },
        enabled = email.isNotBlank() && password.text.isNotEmpty() && (!signingUp || name.isNotBlank()),
        busy = state.busy,
    )
    TextButton(onClick = { signingUp = !signingUp; viewModel.clearError() }) {
        Text(if (signingUp) "Log in instead" else "Create an account")
    }

    if (!signingUp) {
        HorizontalDivider()
        if (state.accounts.isNotEmpty()) {
            Text("Already logged in on this phone")
            state.accounts.forEach { account ->
                SecondaryButton("Continue as ${account.name}", { viewModel.switchTo(account) })
            }
        }
        Column {
            Text("Test accounts")
            SupportingText("They exist when the backend runs with its dev profile.")
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            TestAccounts.forEach { (label, testEmail, testPassword) ->
                SecondaryButton(
                    label,
                    { viewModel.logIn(testEmail, testPassword) },
                    Modifier.weight(1f),
                    enabled = !state.busy,
                )
            }
        }
    }

    HorizontalDivider()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SupportingText("Server: ${state.serverAddress}", Modifier.weight(1f))
        TextButton(onClick = viewModel::editServer) { Text("Change") }
    }
}

/** From the backend's data-dev.sql, which only the dev profile loads. */
private val TestAccounts = listOf(
    Triple("Test rider", "rider.test@example.com", "Rider@123"),
    Triple("Test driver", "driver.test@example.com", "Driver@123"),
)

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    type: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    onDone: (() -> Unit)? = null,
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(
        capitalization = capitalization,
        autoCorrectEnabled = type == KeyboardType.Text,
        keyboardType = type,
        imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done,
    ),
    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
)
