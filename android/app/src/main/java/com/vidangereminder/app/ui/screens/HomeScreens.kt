package com.vidangereminder.app.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.MaintenanceStatus
import com.vidangereminder.app.model.Vehicle
import com.vidangereminder.app.ui.i18n.AppCopy
import com.vidangereminder.app.ui.theme.LocalVidangePalette
import kotlin.math.max
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
private fun AdaptivePair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp || LocalDensity.current.fontScale > 1.2f) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun OnboardingScreen(copy: AppCopy, language: AppLanguage, onAccount: () -> Unit, onGetStarted: () -> Unit) {
    val palette = LocalVidangePalette.current
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.background)) {
    val availableHeight = maxHeight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = availableHeight)
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Build, contentDescription = null, tint = palette.accentOn)
            }
            Text("Vidange Reminder", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(
                text = copy.welcome,
                color = palette.textPrimary,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = copy.welcomeBody,
                color = palette.textMuted,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onGetStarted,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text(copy.getStarted, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = onAccount) {
                Text(when (language) {
                    AppLanguage.FR -> "Compte et synchronisation"
                    AppLanguage.EN -> "Account & sync"
                    AppLanguage.AR -> "الحساب والمزامنة"
                })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Text(copy.privacy, color = palette.textMuted, fontSize = 13.sp)
        }
    }
    }
}

@Composable
internal fun StatusBadge(status: MaintenanceStatus, copy: AppCopy) {
    val palette = LocalVidangePalette.current
    val (bg, fg, label) = when (status) {
        MaintenanceStatus.OVERDUE -> Triple(palette.dangerSoft, palette.danger, copy.overdue)
        MaintenanceStatus.APPROACHING -> Triple(palette.warningSoft, palette.warning, copy.near)
        MaintenanceStatus.UP_TO_DATE -> Triple(palette.successSoft, palette.success, copy.good)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun DashboardScreen(
    state: AppState,
    vehicle: Vehicle?,
    copy: AppCopy,
    onAddVehicle: () -> Unit,
    onAddRecord: () -> Unit,
    onUpdateMileage: () -> Unit,
    onViewHistory: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onViewVehicles: () -> Unit,
) {
    val palette = LocalVidangePalette.current
    val shareContext = androidx.compose.ui.platform.LocalContext.current
    if (vehicle == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = palette.accent, modifier = Modifier.size(32.dp))
                }
                Text(copy.noVehicle, color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(copy.noVehicleBody, color = palette.textMuted, fontSize = 14.sp)
                Button(
                    onClick = onAddVehicle,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(copy.addVehicle, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val summary = MaintenanceCalculator.getSummary(
        vehicle = vehicle,
        records = state.records,
        kmFirstThreshold = state.reminders.kmFirst,
        daysBeforeThreshold = state.reminders.daysBefore,
    )
    val recentRecords = state.records
        .filter { it.vehicleId == vehicle.id }
        .sortedByDescending { it.date }
        .take(3)

    val progressColor = when (summary.status) {
        MaintenanceStatus.OVERDUE -> palette.danger
        MaintenanceStatus.APPROACHING -> palette.warning
        MaintenanceStatus.UP_TO_DATE -> palette.success
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(when (state.language) {
                        AppLanguage.FR -> "Tableau de bord"
                        AppLanguage.EN -> "Dashboard"
                        AppLanguage.AR -> "لوحة القيادة"
                    }, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("${vehicle.brand} · ${vehicle.model} · ${vehicle.year}", color = palette.textMuted, fontSize = 13.sp)
                }
            }
        }

        item {
            var expanded by remember { mutableStateOf(false) }
            val choose = when (state.language) {
                AppLanguage.FR -> "Véhicule actif"
                AppLanguage.EN -> "Active vehicle"
                AppLanguage.AR -> "السيارة الحالية"
            }
            Surface(
                color = palette.panel,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Box {
                    Row(
                        Modifier.fillMaxWidth().clickable { expanded = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = palette.accent)
                        Column(Modifier.weight(1f)) {
                            Text(choose, color = palette.textMuted, fontSize = 12.sp)
                            Text(vehicle.name, color = palette.textPrimary, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = palette.accent)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = palette.panelElevated) {
                        state.vehicles.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.name) },
                                trailingIcon = { if (item.id == vehicle.id) Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { expanded = false; onSelectVehicle(item.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(copy.addVehicle) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            onClick = { expanded = false; onAddVehicle() },
                        )
                    }
                }
            }
        }

        item {
            Surface(
                color = palette.panelElevated,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(modifier = Modifier.fillMaxWidth().background(palette.panelElevated).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(summary.status, copy)
                        Column(horizontalAlignment = Alignment.End) {
                            Text(copy.current, color = palette.textMuted, fontSize = 11.sp)
                            Text("${formatNum(vehicle.currentMileage, state.language)} ${copy.km}", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(copy.remaining, color = palette.textMuted, fontSize = 12.sp)
                            Text(
                                text = "${formatNum(max(0, summary.remainingKm), state.language)} ${copy.km}",
                                color = if (summary.status == MaintenanceStatus.OVERDUE) palette.danger else palette.textPrimary,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("${(summary.progress * 100).toInt()}%", color = palette.textMuted, fontSize = 13.sp)
                    }

                    LinearProgressIndicator(
                        progress = { summary.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        color = progressColor,
                        trackColor = palette.track,
                    )

                    Text("${copy.dueDate} · ${formatDate(summary.nextDate, state.language)} · ${max(0L, summary.remainingDays)} ${copy.days}", color = palette.textMuted, fontSize = 13.sp)
                    Text("${copy.dueMileage} · ${formatNum(summary.nextMileage, state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
                    Text("${copy.last} · ${summary.latest?.let { formatDate(MaintenanceCalculator.parseLocalDate(it.date), state.language) } ?: "—"}", color = palette.textMuted, fontSize = 13.sp)
                }
            }
        }

        item {
            if (vehicle.fuel == FuelType.ELECTRIC) {
                Button(onClick = onUpdateMileage, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn)) {
                    Icon(Icons.Rounded.Speed, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(copy.updateMileage)
                }
            } else AdaptivePair(
                first = { modifier ->
                    Button(
                        onClick = onUpdateMileage,
                        modifier = modifier.heightIn(min = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.panel, contentColor = palette.textPrimary),
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.updateMileage, fontWeight = FontWeight.SemiBold)
                    }
                },
                second = { modifier ->
                    Button(
                        onClick = onAddRecord,
                        modifier = modifier.heightIn(min = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.addChange, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        val queue = MaintenanceCalculator.serviceQueue(state)
        if (state.vehicles.size > 1 && queue.isNotEmpty()) {
            item {
                Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(when (state.language) {
                            AppLanguage.FR -> "Priorités d’entretien"
                            AppLanguage.EN -> "Service priorities"
                            AppLanguage.AR -> "أولويات الصيانة"
                        }, color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        queue.take(3).forEach { forecast ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelectVehicle(forecast.vehicle.id) }.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(forecast.vehicle.name, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("${formatNum(max(0, forecast.summary.remainingKm), state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
                                }
                                StatusBadge(forecast.summary.status, copy)
                            }
                        }
                        if (queue.size > 3) TextButton(onClick = onViewVehicles) {
                            Text(when (state.language) { AppLanguage.FR -> "Voir tous les véhicules"; AppLanguage.EN -> "View all vehicles"; AppLanguage.AR -> "عرض جميع السيارات" }, color = palette.accent)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = palette.panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, palette.border),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(copy.recentHistory, color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onViewHistory) {
                            Text(copy.viewAll, color = palette.accent)
                        }
                    }
                    if (recentRecords.isEmpty()) {
                        Text(copy.noHistory, color = palette.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        recentRecords.forEach { rec ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(formatDate(MaintenanceCalculator.parseLocalDate(rec.date), state.language), color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${formatNum(rec.mileage, state.language)} ${copy.km}" + if (rec.garage.isNotBlank()) " · ${rec.garage}" else "",
                                        color = palette.textMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(formatMoney(rec.cost, state.currency), color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item {
            TextButton(onClick = {
                val report = com.vidangereminder.app.domain.ServiceReport.text(vehicle, state)
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, report)
                }
                runCatching { shareContext.startActivity(android.content.Intent.createChooser(intent, null)) }
            }) {
                Text(when (state.language) { AppLanguage.FR -> "Partager le bilan d’entretien"; AppLanguage.EN -> "Share service summary"; AppLanguage.AR -> "مشاركة ملخص الصيانة" }, color = palette.accent)
            }
        }
    }
}

@Composable
internal fun MetricTile(modifier: Modifier, label: String, value: String, icon: ImageVector) {
    val palette = LocalVidangePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.panel)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
        Text(label, color = palette.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun VehiclesScreen(
    state: AppState,
    selectedId: String?,
    copy: AppCopy,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Vehicle) -> Unit,
    onDelete: (String) -> Unit,
    onReminders: (String, Boolean) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(copy.vehicles, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(copy.addVehicle)
                }
            }
        }
        items(state.vehicles, key = { it.id }) { vehicle ->
            val summary = MaintenanceCalculator.getSummary(vehicle, state.records,
                kmFirstThreshold = state.reminders.kmFirst, daysBeforeThreshold = state.reminders.daysBefore)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(vehicle.id) },
                color = palette.panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, if (vehicle.id == selectedId) palette.accent else palette.border),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(summary.status, copy)
                    }
                    Text(vehicle.name, color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (vehicle.fuel != FuelType.ELECTRIC) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(when (state.language) {
                                AppLanguage.FR -> "Rappels"
                                AppLanguage.EN -> "Reminders"
                                AppLanguage.AR -> "التذكيرات"
                            }, color = palette.textMuted)
                            androidx.compose.material3.Switch(
                                checked = vehicle.id !in state.disabledReminderVehicleIds,
                                onCheckedChange = { onReminders(vehicle.id, it) },
                            )
                        }
                    }
                    Text("${vehicle.brand} ${vehicle.model} · ${vehicle.year}", color = palette.textMuted, fontSize = 13.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${formatNum(vehicle.currentMileage, state.language)} ${copy.km}", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("${copy.intervalLabel}: ${formatNum(vehicle.kmInterval, state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onEdit(vehicle) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = palette.accent)
                            Text(copy.edit, color = palette.accent)
                        }
                        TextButton(onClick = { pendingDelete = vehicle.id }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = palette.danger)
                            Text(copy.delete, color = palette.danger)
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
            text = { Text(when (state.language) {
                AppLanguage.FR -> "Ce véhicule et son historique seront supprimés."
                AppLanguage.EN -> "This vehicle and its service history will be deleted."
                AppLanguage.AR -> "سيتم حذف السيارة وسجل صيانتها."
            }) },
            confirmButton = { TextButton(onClick = { onDelete(id); pendingDelete = null }) { Text(copy.delete) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(copy.cancel) } },
        )
    }
}
