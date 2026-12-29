package com.saurabh.ridebooking.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.saurabh.ridebooking.app.data.Account
import com.saurabh.ridebooking.app.data.Role
import com.saurabh.ridebooking.app.data.SessionStore
import java.util.Locale

fun rupees(amount: Double): String = String.format(Locale.US, "₹%,.2f", amount)

/** Ratings start at 0, which means nobody has rated this person yet. */
fun ratingText(rating: Double?): String =
    if (rating == null || rating == 0.0) "Not rated yet"
    else String.format(Locale.US, "Rated %.1f", rating)

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.semantics { heading() },
    style = MaterialTheme.typography.headlineSmall,
)

@Composable
fun SupportingText(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) = Button(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
    enabled = enabled && !busy,
    shape = RoundedCornerShape(10.dp),
) {
    if (busy) {
        CircularProgressIndicator(
            Modifier.size(20.dp).semantics { contentDescription = "Working" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            strokeWidth = 2.dp,
        )
    } else {
        Text(text)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = OutlinedButton(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
    enabled = enabled,
    shape = RoundedCornerShape(10.dp),
) { Text(text) }

/** Something the person should know. Errors stay until the next try. */
@Composable
fun Notice(text: String, isError: Boolean = false, onDismiss: (() -> Unit)? = null) {
    val color = if (isError) Palette.Alarm else Palette.Ink
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.08f))
            .height(IntrinsicSize.Min)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(4.dp).fillMaxHeight().background(color))
        Text(
            text,
            Modifier.weight(1f).padding(12.dp),
            color = color,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (onDismiss != null) TextButton(onClick = onDismiss) { Text("Dismiss") }
    }
}

/** The taxi number plate. Holds the one thing on screen that has to be read aloud. */
@Composable
fun Plate(text: String, description: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier
        .clip(RoundedCornerShape(10.dp))
        .background(Palette.PlateYellow)
        .padding(5.dp)
        .border(2.5.dp, Palette.Ink, RoundedCornerShape(6.dp))
        .padding(horizontal = 22.dp, vertical = 8.dp)
        .semantics { contentDescription = description },
    color = Palette.Ink,
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Black,
    fontSize = 44.sp,
    letterSpacing = 0.08.em,
    maxLines = 1,
)

/** Pickup and drop-off, joined by a line as on a route map. */
@Composable
fun RouteLine(
    pickup: String,
    drop: String,
    onPickup: (() -> Unit)? = null,
    onDrop: (() -> Unit)? = null,
) = Row(
    Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(start = 16.dp)
        .height(IntrinsicSize.Min),
) {
    Column(
        Modifier.fillMaxHeight().padding(vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.size(12.dp).border(3.dp, Palette.AutoGreen, CircleShape))
        Spacer(Modifier.width(2.dp).weight(1f).background(Palette.Ink))
        Spacer(Modifier.size(12.dp).background(Palette.Ink))
    }
    Column(Modifier.weight(1f).padding(start = 4.dp)) {
        RouteStop("Pickup", pickup, onPickup)
        HorizontalDivider(Modifier.padding(start = 12.dp), color = Palette.Line)
        RouteStop("Drop-off", drop, onDrop)
    }
}

@Composable
private fun RouteStop(label: String, place: String, onChange: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 12.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        SupportingText(label)
        Text(
            place,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
    }
    if (onChange != null) {
        TextButton(
            onClick = onChange,
            modifier = Modifier.semantics { contentDescription = "Change $label" },
        ) { Text("Change") }
    }
}

@Composable
fun Fare(amount: Double, caption: String) = Row(
    Modifier.fillMaxWidth(),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Text(rupees(amount), style = MaterialTheme.typography.displaySmall)
    SupportingText(caption)
}

/** A screen with the account bar on top and scrolling content. */
@Composable
fun AppScreen(
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Scaffold(topBar = topBar, bottomBar = bottomBar) { insets ->
    ScrollingColumn(insets, content)
}

@Composable
fun ScrollingColumn(insets: PaddingValues, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxSize()
        .padding(insets)
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    content = content,
)

/** Shows who is logged in, and switches between accounts. */
@Composable
fun AccountBar(
    account: Account,
    accounts: List<Account>,
    store: SessionStore,
    onLogOut: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(
                account.name,
                Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            ModeTag(account.driving)
        }
        TextButton(onClick = { open = true }) { Text("Account") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            accounts.filter { it.email != account.email }.forEach { other ->
                DropdownMenuItem(
                    text = { Text("Switch to ${other.name}") },
                    onClick = { open = false; store.switchTo(other.email) },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        when {
                            account.driving -> "Switch to riding"
                            Role.DRIVER in account.roles -> "Switch to driving"
                            else -> "Become a driver"
                        }
                    )
                },
                enabled = Role.USER in account.roles,
                onClick = {
                    open = false
                    store.updateAccount(account.email) { it.copy(driving = !it.driving) }
                },
            )
            DropdownMenuItem(
                text = { Text("Add another account") },
                onClick = { open = false; store.addAnother() },
            )
            DropdownMenuItem(
                text = { Text("Log out") },
                onClick = { open = false; onLogOut() },
            )
        }
    }
}

/** Tells the two sides of the app apart when switching between them on one phone. */
@Composable
private fun ModeTag(driving: Boolean) = Text(
    if (driving) "Driver" else "Rider",
    Modifier
        .clip(RoundedCornerShape(4.dp))
        .background(if (driving) Palette.AutoGreen else Palette.PlateYellow)
        .padding(horizontal = 8.dp, vertical = 2.dp),
    color = if (driving) Color.White else Palette.Ink,
    style = MaterialTheme.typography.labelMedium,
)
