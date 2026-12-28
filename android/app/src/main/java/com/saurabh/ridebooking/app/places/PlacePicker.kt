package com.saurabh.ridebooking.app.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.saurabh.ridebooking.app.data.GeoPoint
import com.saurabh.ridebooking.app.map.MapPicker
import com.saurabh.ridebooking.app.ui.MainButton
import com.saurabh.ridebooking.app.ui.Notice
import com.saurabh.ridebooking.app.ui.SecondaryButton
import com.saurabh.ridebooking.app.ui.Title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePicker(
    title: String,
    current: GeoPoint?,
    onPick: (GeoPoint) -> Unit,
    onDismiss: () -> Unit,
) {
    var onMap by remember { mutableStateOf(false) }
    var coordinates by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val findPhone = rememberPhoneLocation { result ->
        finding = false
        when (result) {
            is LocationResult.Found -> onPick(result.point)
            is LocationResult.Failed -> error = result.reason
        }
    }
    val useCoordinates = {
        val point = parseCoordinates(coordinates)
        if (point != null) onPick(point)
        else error = "Enter latitude and longitude, for example 12.9716, 77.5946"
    }

    if (onMap) {
        MapPicker(title, current, onPick, onDismiss = { onMap = false })
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Title(title)
            error?.let { Notice(it, isError = true) }
            MainButton("Use this phone's location", {
                finding = true
                error = null
                findPhone()
            }, busy = finding)
            SecondaryButton("Choose on the map", { onMap = true })
            Column {
                KnownPlaces.forEach { place ->
                    Text(
                        place.name,
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPick(place.point) }
                            .heightIn(min = 48.dp)
                            .wrapContentHeight(Alignment.CenterVertically),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    HorizontalDivider()
                }
            }
            OutlinedTextField(
                coordinates,
                { coordinates = it },
                Modifier.fillMaxWidth(),
                label = { Text("Latitude, longitude") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { useCoordinates() }),
                trailingIcon = {
                    TextButton(onClick = { useCoordinates() }) { Text("Use") }
                },
            )
        }
    }
}
