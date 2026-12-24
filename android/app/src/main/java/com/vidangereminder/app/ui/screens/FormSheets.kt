package com.vidangereminder.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.localizedLabel
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.Vehicle
import com.vidangereminder.app.ui.i18n.AppCopy
import com.vidangereminder.app.ui.theme.LocalVidangePalette
import java.time.LocalDate
import java.time.Instant

@Composable
internal fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    last: Boolean = false,
    multiline: Boolean = false,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        keyboardOptions = keyboardOptions.copy(imeAction = if (last || multiline) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(
            onNext = { focus.moveFocus(FocusDirection.Next) },
            onDone = { focus.clearFocus(); keyboard?.hide() },
        ),
    )
}

@Composable
private fun FormPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp || LocalDensity.current.fontScale > 1.2f) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun VehicleFormSheet(
    initial: Vehicle?,
    language: AppLanguage,
    copy: AppCopy,
    error: String?,
    onCancel: () -> Unit,
    onSave: (Vehicle) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var brand by remember { mutableStateOf(initial?.brand ?: "") }
    var model by remember { mutableStateOf(initial?.model ?: "") }
    var year by remember { mutableStateOf(initial?.year ?: LocalDate.now().year.toString()) }
    var mileage by remember { mutableStateOf((initial?.currentMileage ?: 0).toString()) }
    var kmInterval by remember { mutableStateOf((initial?.kmInterval ?: 10000).toString()) }
    var monthInterval by remember { mutableStateOf((initial?.monthInterval ?: 6).toString()) }
    var registration by remember { mutableStateOf(initial?.registration ?: "") }
    var oilType by remember { mutableStateOf(initial?.oilType ?: "") }
    var fuel by remember { mutableStateOf(initial?.fuel ?: FuelType.PETROL) }
    var inputError by remember { mutableStateOf(false) }
    val brandFocus = remember { FocusRequester() }
    val modelFocus = remember { FocusRequester() }
    val yearFocus = remember { FocusRequester() }
    val mileageFocus = remember { FocusRequester() }
    val intervalFocus = remember { FocusRequester() }
    val monthsFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    LaunchedEffect(inputError, error) {
        when {
            inputError && mileage.toIntOrNull() == null -> mileageFocus.requestFocus()
            inputError && kmInterval.toIntOrNull() == null -> intervalFocus.requestFocus()
            inputError && monthInterval.toIntOrNull() == null -> monthsFocus.requestFocus()
            error == "required" && brand.isBlank() -> brandFocus.requestFocus()
            error == "required" -> modelFocus.requestFocus()
            error == "year" -> yearFocus.requestFocus()
            error in listOf("mileage", "correction", "recordMileage") -> mileageFocus.requestFocus()
            error == "interval" -> intervalFocus.requestFocus()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (initial == null) copy.addVehicle else copy.editVehicle, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (inputError) Text(copy.invalidInput, color = palette.danger)
        FormTextField(value = name, onValueChange = { name = it }, label = { Text(copy.vehicleName) }, modifier = Modifier.fillMaxWidth())
        FormPair(
            first = { FormTextField(value = brand, onValueChange = { brand = it }, label = { Text(copy.brand) }, modifier = it.focusRequester(brandFocus)) },
            second = { FormTextField(value = model, onValueChange = { model = it }, label = { Text(copy.model) }, modifier = it.focusRequester(modelFocus)) },
        )
        FormPair(
            first = { FormTextField(value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) }, label = { Text(copy.year) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = it.focusRequester(yearFocus)) },
            second = { FormTextField(value = mileage, onValueChange = { mileage = it.filter(Char::isDigit) }, label = { Text(copy.current) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = it.focusRequester(mileageFocus)) },
        )
        FormPair(
            first = { FormTextField(value = kmInterval, onValueChange = { kmInterval = it.filter(Char::isDigit) }, label = { Text(copy.intervalKm) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = it.focusRequester(intervalFocus)) },
            second = { FormTextField(value = monthInterval, onValueChange = { monthInterval = it.filter(Char::isDigit) }, label = { Text(copy.intervalMonths) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = it.focusRequester(monthsFocus)) },
        )
        FormTextField(value = registration, onValueChange = { registration = it }, label = { Text(copy.registration) }, modifier = Modifier.fillMaxWidth())
        FormTextField(value = oilType, onValueChange = { oilType = it }, label = { Text(copy.oilType) }, modifier = Modifier.fillMaxWidth(), last = true)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FuelType.entries) { f ->
                FilterChip(selected = fuel == f, onClick = { fuel = f }, label = {
                    Text(f.localizedLabel(language))
                })
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = {
                    val m = mileage.toIntOrNull()
                    val km = kmInterval.toIntOrNull()
                    val months = monthInterval.toIntOrNull()
                    if (m == null || km == null || months == null) {
                        inputError = true
                        return@Button
                    }
                    val veh = (initial ?: Vehicle(name = name, brand = brand, model = model, year = year)).copy(
                        name = name.ifBlank { "$brand $model".trim().ifBlank { "Vehicle" } },
                        brand = brand.trim(),
                        model = model.trim(),
                        year = year.trim(),
                        fuel = fuel,
                        initialMileage = initial?.initialMileage ?: m,
                        currentMileage = m,
                        kmInterval = km,
                        monthInterval = months,
                        registration = registration.trim(),
                        oilType = oilType.trim(),
                    )
                    onSave(veh)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
            ) { Text(copy.save, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun RecordFormSheet(
    vehicle: Vehicle,
    initial: MaintenanceRecord?,
    language: AppLanguage,
    copy: AppCopy,
    error: String?,
    onCancel: () -> Unit,
    onSave: (MaintenanceRecord) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var date by remember { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var mileage by remember { mutableStateOf((initial?.mileage ?: vehicle.currentMileage).toString()) }
    var oilBrand by remember { mutableStateOf(initial?.oilBrand ?: "") }
    var viscosity by remember { mutableStateOf(initial?.viscosity ?: "") }
    var cost by remember { mutableStateOf(initial?.cost?.toString() ?: "") }
    var garage by remember { mutableStateOf(initial?.garage ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var filterReplaced by remember { mutableStateOf(initial?.filterReplaced ?: true) }
    var oilType by remember { mutableStateOf(initial?.oilType ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var inputError by remember { mutableStateOf(false) }
    val mileageFocus = remember { FocusRequester() }
    val costFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    LaunchedEffect(inputError, error) {
        when {
            inputError && mileage.toIntOrNull() == null -> mileageFocus.requestFocus()
            inputError || error == "cost" -> costFocus.requestFocus()
            error in listOf("mileage", "chronology") -> mileageFocus.requestFocus()
            error in listOf("date", "future") -> scroll.animateScrollTo(0)
        }
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull(),
    )

    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (initial == null) copy.addChange else copy.editChange, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(vehicle.name, color = palette.textMuted, fontWeight = FontWeight.SemiBold)
        if (inputError) Text(copy.invalidInput, color = palette.danger)
        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
            val displayDate = runCatching { formatDate(LocalDate.parse(date), language) }.getOrDefault(date)
            Text("${copy.date} · $displayDate")
        }
        FormTextField(value = mileage, onValueChange = { mileage = it.filter(Char::isDigit) }, label = { Text(copy.current) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().focusRequester(mileageFocus))
        FormPair(
            first = { FormTextField(value = oilBrand, onValueChange = { oilBrand = it }, label = { Text(copy.oilBrand) }, modifier = it) },
            second = { FormTextField(value = viscosity, onValueChange = { viscosity = it }, label = { Text(copy.viscosity) }, modifier = it) },
        )
        FormTextField(value = oilType, onValueChange = { oilType = it }, label = { Text(copy.oilType) }, modifier = Modifier.fillMaxWidth())
        FormPair(
            first = { FormTextField(value = cost, onValueChange = { cost = it }, label = { Text(copy.cost) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = it.focusRequester(costFocus)) },
            second = { FormTextField(value = garage, onValueChange = { garage = it }, label = { Text(copy.garage) }, modifier = it) },
        )
        FormTextField(value = notes, onValueChange = { notes = it }, label = { Text(copy.notes) }, modifier = Modifier.fillMaxWidth(), multiline = true)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(copy.filterReplaced, color = palette.textPrimary)
            Switch(checked = filterReplaced, onCheckedChange = { filterReplaced = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = {
                    val distance = mileage.toIntOrNull()
                    val amount = com.vidangereminder.app.domain.Validation.decimal(cost)
                    if (distance == null || (cost.isNotBlank() && amount == null)) {
                        inputError = true
                        return@Button
                    }
                    val rec = (initial ?: MaintenanceRecord(vehicleId = vehicle.id, mileage = distance)).copy(
                        date = date.trim().ifBlank { LocalDate.now().toString() },
                        mileage = distance,
                        oilBrand = oilBrand.trim(),
                        oilType = oilType.trim(),
                        viscosity = viscosity.trim(),
                        cost = amount,
                        garage = garage.trim(),
                        notes = notes.trim(),
                        filterReplaced = filterReplaced,
                    )
                    onSave(rec)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
            ) { Text(copy.save, fontWeight = FontWeight.Bold) }
        }
        if (showDatePicker) {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        datePickerState.selectedDateMillis?.let {
                            date = Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                    }) { Text(copy.save) }
                },
                dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(copy.cancel) } },
            ) { DatePicker(state = datePickerState) }
        }
    }
}

@Composable
internal fun MileageFormSheet(
    vehicle: Vehicle,
    copy: AppCopy,
    onCancel: () -> Unit,
    onSave: (Int, Boolean) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var value by remember { mutableStateOf(vehicle.currentMileage.toString()) }
    var correctionRequested by remember { mutableStateOf(false) }
    var inputError by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().imePadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(copy.updateMileage, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (inputError) Text(copy.invalidInput, color = palette.danger)
        FormTextField(
            value = value,
            onValueChange = { value = it.filter(Char::isDigit) },
            label = { Text(copy.current) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            last = true,
        )
        if ((value.toIntOrNull() ?: vehicle.currentMileage) < vehicle.currentMileage) {
            Text(copy.invalidInput, color = palette.danger, fontSize = 13.sp)
            TextButton(onClick = { correctionRequested = true }) { Text(copy.correction, color = palette.warning) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = {
                    val mileage = value.toIntOrNull()
                    if (mileage == null) inputError = true else onSave(mileage, correctionRequested)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
            ) { Text(copy.save, fontWeight = FontWeight.Bold) }
        }
    }
}
