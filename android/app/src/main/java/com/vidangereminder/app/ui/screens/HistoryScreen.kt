package com.vidangereminder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.ui.i18n.AppCopy
import com.vidangereminder.app.ui.theme.LocalVidangePalette

@Composable
internal fun HistoryScreen(
    state: AppState,
    copy: AppCopy,
    onAdd: (String?) -> Unit,
    onEdit: (MaintenanceRecord) -> Unit,
    onDelete: (String) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var filterVehicleId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val vehicleNames = state.vehicles.associate { it.id to it.name }
    val canAdd = state.vehicles.any { it.fuel != com.vidangereminder.app.model.FuelType.ELECTRIC &&
        (filterVehicleId == null || it.id == filterVehicleId) }
    val filtered = state.records
        .filter { filterVehicleId == null || it.vehicleId == filterVehicleId }
        .filter { record ->
            val needle = query.trim()
            needle.isEmpty() || listOf(vehicleNames[record.vehicleId].orEmpty(), record.date, record.mileage.toString(),
                record.oilBrand, record.oilType, record.viscosity, record.garage, record.notes).any { it.contains(needle, ignoreCase = true) }
        }
        .sortedByDescending { it.date }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(when (state.language) { AppLanguage.FR -> "Rechercher dans l’historique"; AppLanguage.EN -> "Search history"; AppLanguage.AR -> "البحث في السجل" }) },
                trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("×") } },
            )
        }
        item {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(copy.history, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                if (canAdd && filtered.isNotEmpty()) {
                    Button(
                        onClick = { onAdd(filterVehicleId) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(copy.addChange)
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = filterVehicleId == null, onClick = { filterVehicleId = null }, label = { Text(copy.all) })
                }
                items(state.vehicles, key = { it.id }) { v ->
                    FilterChip(selected = filterVehicleId == v.id, onClick = { filterVehicleId = v.id }, label = { Text(v.name) })
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (query.isBlank()) copy.noHistory else when (state.language) { AppLanguage.FR -> "Aucun résultat"; AppLanguage.EN -> "No results"; AppLanguage.AR -> "لا توجد نتائج" }, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        if (query.isBlank()) Text(copy.noHistoryBody, color = palette.textMuted, fontSize = 13.sp)
                        if (canAdd && query.isBlank()) {
                            Button(onClick = { onAdd(filterVehicleId) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn)) {
                                Text(copy.addChange)
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { rec ->
                val veh = state.vehicles.find { it.id == rec.vehicleId }
                Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(formatDate(MaintenanceCalculator.parseLocalDate(rec.date), state.language), color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("${veh?.name ?: "—"} · ${formatNum(rec.mileage, state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
                        Text(formatMoney(rec.cost, state.currency), color = palette.accent, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onEdit(rec) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = copy.edit, tint = palette.textMuted)
                            }
                            IconButton(onClick = { pendingDelete = rec.id }) {
                                Icon(Icons.Rounded.Delete, contentDescription = copy.delete, tint = palette.danger)
                            }
                        }
                        val meta = listOfNotNull(
                            rec.oilBrand.takeIf { it.isNotBlank() },
                            rec.viscosity.takeIf { it.isNotBlank() },
                            rec.garage.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, color = palette.textMuted, fontSize = 12.sp)
                        }
                        if (rec.notes.isNotBlank()) {
                            Text(rec.notes, color = palette.textPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(copy.delete) },
            text = { Text(copy.deleteConfirm) },
            confirmButton = { TextButton(onClick = { onDelete(id); pendingDelete = null }) { Text(copy.delete) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(copy.cancel) } },
        )
    }
}
