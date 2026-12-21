package com.vidangereminder.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.MaintenanceStatus
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.model.Vehicle
import com.vidangereminder.app.ui.MainViewModel
import com.vidangereminder.app.ui.i18n.AppCopy
import com.vidangereminder.app.ui.i18n.copyFor
import com.vidangereminder.app.ui.theme.LocalVidangePalette
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

private enum class AppView { HOME, VEHICLES, HISTORY, SETTINGS, REMINDERS, STATISTICS, CLOUD }
private enum class SheetMode { VEHICLE, RECORD, MILEAGE }

private fun formatNum(value: Int, language: AppLanguage): String =
    NumberFormat.getNumberInstance(
        when (language) {
            AppLanguage.FR -> Locale.FRENCH
            AppLanguage.EN -> Locale.ENGLISH
            AppLanguage.AR -> Locale.forLanguageTag("ar-TN")
        }
    ).format(value)

private fun formatMoney(amount: Double?, currency: String): String =
    if (amount == null) "—" else "${NumberFormat.getNumberInstance(Locale.FRENCH).format(amount.toInt())} $currency"

private fun formatDate(date: LocalDate, language: AppLanguage): String =
    date.format(
        DateTimeFormatter.ofPattern(
            "dd MMM yyyy",
            when (language) {
                AppLanguage.FR -> Locale.FRENCH
                AppLanguage.EN -> Locale.ENGLISH
                AppLanguage.AR -> Locale.forLanguageTag("ar-TN")
            },
        )
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VidangeApp(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsState()
    val error by viewModel.error.collectAsState()
    val cloud by viewModel.cloud.collectAsState()
    val palette = LocalVidangePalette.current
    val copy = copyFor(state.language)
    val layoutDirection = if (state.language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    var currentView by remember { mutableStateOf(AppView.HOME) }
    LaunchedEffect(cloud.recovery) { if (cloud.recovery) currentView = AppView.CLOUD }
    var activeSheet by remember { mutableStateOf<SheetMode?>(null) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var editingRecord by remember { mutableStateOf<MaintenanceRecord?>(null) }

    val selectedVehicle = state.vehicles.find { it.id == state.selectedVehicleId } ?: state.vehicles.firstOrNull()

    BackHandler(enabled = activeSheet != null || currentView != AppView.HOME) {
        if (activeSheet != null) {
            activeSheet = null
            viewModel.clearError()
        } else {
            currentView = AppView.HOME
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        if (!state.onboardingDone && state.vehicles.isEmpty() && currentView != AppView.CLOUD) {
            OnboardingScreen(
                copy = copy,
                onAccount = { currentView = AppView.CLOUD },
                onGetStarted = {
                    editingVehicle = null
                    activeSheet = SheetMode.VEHICLE
                },
            )
        } else {
            Scaffold(
                containerColor = palette.background,
                bottomBar = {
                    val primaryTab = when (currentView) {
                        AppView.REMINDERS, AppView.STATISTICS, AppView.CLOUD -> AppView.SETTINGS
                        else -> currentView
                    }
                    NavigationBar(containerColor = palette.navBar, tonalElevation = 0.dp) {
                        val tabs = listOf(
                            Triple(AppView.HOME, copy.home, Icons.Rounded.Home),
                            Triple(AppView.VEHICLES, copy.vehicles, Icons.Rounded.DirectionsCar),
                            Triple(AppView.HISTORY, copy.history, Icons.Rounded.History),
                            Triple(AppView.SETTINGS, copy.settings, Icons.Rounded.Settings),
                        )
                        tabs.forEach { (view, label, icon) ->
                            NavigationBarItem(
                                selected = primaryTab == view,
                                onClick = { currentView = view },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    indicatorColor = palette.accentSoft,
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted,
                                ),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(palette.background),
                ) {
                    when (currentView) {
                        AppView.HOME -> DashboardScreen(
                            state = state,
                            vehicle = selectedVehicle,
                            copy = copy,
                            onAddVehicle = {
                                editingVehicle = null
                                activeSheet = SheetMode.VEHICLE
                            },
                            onAddRecord = {
                                editingRecord = null
                                activeSheet = SheetMode.RECORD
                            },
                            onUpdateMileage = { activeSheet = SheetMode.MILEAGE },
                            onViewHistory = { currentView = AppView.HISTORY },
                            onSelectVehicle = { viewModel.selectVehicle(it) },
                        )
                        AppView.VEHICLES -> VehiclesScreen(
                            state = state,
                            selectedId = selectedVehicle?.id,
                            copy = copy,
                            onSelect = {
                                viewModel.selectVehicle(it)
                                currentView = AppView.HOME
                            },
                            onAdd = {
                                editingVehicle = null
                                activeSheet = SheetMode.VEHICLE
                            },
                            onEdit = {
                                editingVehicle = it
                                activeSheet = SheetMode.VEHICLE
                            },
                            onDelete = { viewModel.deleteVehicle(it) },
                        )
                        AppView.HISTORY -> HistoryScreen(
                            state = state,
                            copy = copy,
                            onAdd = {
                                editingRecord = null
                                activeSheet = SheetMode.RECORD
                            },
                            onEdit = {
                                editingRecord = it
                                activeSheet = SheetMode.RECORD
                            },
                            onDelete = { viewModel.deleteRecord(it) },
                        )
                        AppView.SETTINGS -> SettingsScreen(
                            state = state,
                            copy = copy,
                            onTheme = { viewModel.setTheme(it) },
                            onLanguage = { viewModel.setLanguage(it) },
                            onCurrency = { viewModel.setCurrency(it) },
                            onOpenReminders = { currentView = AppView.REMINDERS },
                            onOpenStats = { currentView = AppView.STATISTICS },
                            onOpenCloud = { currentView = AppView.CLOUD },
                        )
                        AppView.REMINDERS -> RemindersScreen(
                            state = state,
                            copy = copy,
                            onBack = { currentView = AppView.SETTINGS },
                            onSave = { viewModel.updateReminders(it) },
                        )
                        AppView.STATISTICS -> StatisticsScreen(
                            state = state,
                            copy = copy,
                            onBack = { currentView = AppView.SETTINGS },
                        )
                        AppView.CLOUD -> CloudAccountScreen(
                            state = state,
                            cloud = cloud,
                            onBack = { currentView = AppView.SETTINGS },
                            onRegister = viewModel::register,
                            onSignIn = viewModel::signIn,
                            onResetPassword = viewModel::requestPasswordReset,
                            onSignOut = viewModel::signOut,
                            onSync = viewModel::syncNow,
                            onUseCloud = viewModel::chooseCloudData,
                            onMerge = viewModel::mergeLocalData,
                            onResolve = viewModel::resolveConflict,
                            onUpdatePassword = viewModel::updatePassword,
                        )
                    }
                }
            }
        }

        if (activeSheet != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                sheetState = sheetState,
                containerColor = palette.panel,
                contentColor = palette.textPrimary,
            ) {
                if (error != null) {
                    Text(
                        text = copy.invalidInput,
                        color = palette.danger,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                when (activeSheet) {
                    SheetMode.VEHICLE -> VehicleFormSheet(
                        initial = editingVehicle,
                        copy = copy,
                        onCancel = { activeSheet = null },
                        onSave = {
                            if (viewModel.upsertVehicle(it)) activeSheet = null
                        },
                    )
                    SheetMode.RECORD -> if (selectedVehicle != null) {
                        RecordFormSheet(
                            vehicle = selectedVehicle,
                            initial = editingRecord,
                            copy = copy,
                            onCancel = { activeSheet = null },
                            onSave = {
                                if (viewModel.upsertRecord(it)) activeSheet = null
                            },
                        )
                    }
                    SheetMode.MILEAGE -> if (selectedVehicle != null) {
                        MileageFormSheet(
                            vehicle = selectedVehicle,
                            copy = copy,
                            onCancel = { activeSheet = null },
                            onSave = { mileage, correction ->
                                if (viewModel.updateMileage(selectedVehicle.id, mileage, correction)) activeSheet = null
                            },
                        )
                    }
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun OnboardingScreen(copy: AppCopy, onAccount: () -> Unit, onGetStarted: () -> Unit) {
    val palette = LocalVidangePalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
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
            TextButton(onClick = onAccount) { Text("Account & sync") }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Text(copy.privacy, color = palette.textMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun StatusBadge(status: MaintenanceStatus, copy: AppCopy) {
    val palette = LocalVidangePalette.current
    val (bg, fg, label) = when (status) {
        MaintenanceStatus.OVERDUE -> Triple(palette.dangerSoft, palette.danger, copy.overdue)
        MaintenanceStatus.APPROACHING -> Triple(palette.warningSoft, palette.warning, copy.near)
        MaintenanceStatus.UP_TO_DATE -> Triple(palette.accentSoft, palette.accent, copy.good)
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
private fun DashboardScreen(
    state: AppState,
    vehicle: Vehicle?,
    copy: AppCopy,
    onAddVehicle: () -> Unit,
    onAddRecord: () -> Unit,
    onUpdateMileage: () -> Unit,
    onViewHistory: () -> Unit,
    onSelectVehicle: (String) -> Unit,
) {
    val palette = LocalVidangePalette.current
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
        MaintenanceStatus.UP_TO_DATE -> palette.accent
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
                    Text(vehicle.name, color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${vehicle.brand} · ${vehicle.model} · ${vehicle.year}", color = palette.textMuted, fontSize = 13.sp)
                }
                IconButton(
                    onClick = onAddVehicle,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(palette.accentSoft),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = copy.addVehicle, tint = palette.accent)
                }
            }
        }

        if (state.vehicles.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.vehicles, key = { it.id }) { item ->
                        FilterChip(
                            selected = item.id == vehicle.id,
                            onClick = { onSelectVehicle(item.id) },
                            label = { Text(item.name) },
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
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                            CircularProgressIndicator(
                                progress = { summary.progress },
                                modifier = Modifier.fillMaxSize(),
                                color = progressColor,
                                trackColor = palette.track,
                                strokeWidth = 6.dp,
                                strokeCap = StrokeCap.Round,
                            )
                            Text("${(summary.progress * 100).toInt()}%", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { summary.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        color = progressColor,
                        trackColor = palette.track,
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(Modifier.weight(1f), copy.remaining, "${max(0L, summary.remainingDays)} ${copy.days}", Icons.Rounded.CalendarToday)
                        MetricTile(Modifier.weight(1f), copy.dueMileage, "${formatNum(summary.nextMileage, state.language)} ${copy.km}", Icons.Rounded.Speed)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(Modifier.weight(1f), copy.dueDate, formatDate(summary.nextDate, state.language), Icons.Rounded.Notifications)
                        MetricTile(
                            Modifier.weight(1f),
                            copy.last,
                            summary.latest?.let { formatDate(MaintenanceCalculator.parseLocalDate(it.date), state.language) } ?: "—",
                            Icons.Rounded.Build,
                        )
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onUpdateMileage,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.panel, contentColor = palette.textPrimary),
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(copy.updateMileage, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onAddRecord,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(copy.addChange, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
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
    }
}

@Composable
private fun MetricTile(modifier: Modifier, label: String, value: String, icon: ImageVector) {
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
private fun VehiclesScreen(
    state: AppState,
    selectedId: String?,
    copy: AppCopy,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Vehicle) -> Unit,
    onDelete: (String) -> Unit,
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
            val summary = MaintenanceCalculator.getSummary(vehicle, state.records)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(vehicle.id) },
                color = palette.panel,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, if (vehicle.id == selectedId) palette.accent else palette.border),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(summary.status, copy)
                        Row {
                            IconButton(onClick = { onEdit(vehicle) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = copy.edit, tint = palette.textMuted)
                            }
                            IconButton(onClick = { pendingDelete = vehicle.id }) {
                                Icon(Icons.Rounded.Delete, contentDescription = copy.delete, tint = palette.danger)
                            }
                        }
                    }
                    Text(vehicle.name, color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("${vehicle.brand} ${vehicle.model} · ${vehicle.year}", color = palette.textMuted, fontSize = 13.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${formatNum(vehicle.currentMileage, state.language)} ${copy.km}", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("${copy.intervalLabel}: ${formatNum(vehicle.kmInterval, state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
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

@Composable
private fun HistoryScreen(
    state: AppState,
    copy: AppCopy,
    onAdd: () -> Unit,
    onEdit: (MaintenanceRecord) -> Unit,
    onDelete: (String) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var filterVehicleId by remember { mutableStateOf<String?>(null) }
    val filtered = state.records
        .filter { filterVehicleId == null || it.vehicleId == filterVehicleId }
        .sortedByDescending { it.date }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(copy.history, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                if (state.vehicles.isNotEmpty()) {
                    Button(
                        onClick = onAdd,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                        shape = RoundedCornerShape(12.dp),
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
                        Text(copy.noHistory, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        Text(copy.noHistoryBody, color = palette.textMuted, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { rec ->
                val veh = state.vehicles.find { it.id == rec.vehicleId }
                Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(formatDate(MaintenanceCalculator.parseLocalDate(rec.date), state.language), color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("${veh?.name ?: "—"} · ${formatNum(rec.mileage, state.language)} ${copy.km}", color = palette.textMuted, fontSize = 13.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatMoney(rec.cost, state.currency), color = palette.accent, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { onEdit(rec) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = copy.edit, tint = palette.textMuted)
                                }
                                IconButton(onClick = { pendingDelete = rec.id }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = copy.delete, tint = palette.danger)
                                }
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

@Composable
private fun SettingsScreen(
    state: AppState,
    copy: AppCopy,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onCurrency: (String) -> Unit,
    onOpenReminders: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenCloud: () -> Unit,
) {
    val palette = LocalVidangePalette.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(copy.settings, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        SettingsNavRow(copy.reminders, Icons.Rounded.Notifications, onOpenReminders)
        SettingsNavRow(copy.statistics, Icons.Rounded.BarChart, onOpenStats)
        SettingsNavRow(when (state.language) { AppLanguage.FR -> "Compte et synchronisation"; AppLanguage.EN -> "Account & sync"; AppLanguage.AR -> "الحساب والمزامنة" }, Icons.Rounded.Shield, onOpenCloud)

        Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(copy.theme, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = state.theme == ThemeMode.DARK, onClick = { onTheme(ThemeMode.DARK) }, label = { Text(copy.dark) })
                    FilterChip(selected = state.theme == ThemeMode.LIGHT, onClick = { onTheme(ThemeMode.LIGHT) }, label = { Text(copy.light) })
                }

                Text(copy.language, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(selected = state.language == lang, onClick = { onLanguage(lang) }, label = { Text(lang.displayName) })
                    }
                }

                Text(copy.currency, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("TND", "EUR", "USD").forEach { cur ->
                        FilterChip(selected = state.currency == cur, onClick = { onCurrency(cur) }, label = { Text(cur) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudAccountScreen(
    state: AppState,
    cloud: com.vidangereminder.app.ui.CloudAccountUiState,
    onBack: () -> Unit,
    onRegister: (String, String) -> Unit,
    onSignIn: (String, String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSignOut: () -> Unit,
    onSync: () -> Unit,
    onUseCloud: () -> Unit,
    onMerge: () -> Unit,
    onResolve: (com.vidangereminder.app.data.SyncConflict, Boolean) -> Unit,
    onUpdatePassword: (String) -> Unit,
) {
    fun t(fr: String, en: String, ar: String): String = when (state.language) { AppLanguage.FR -> fr; AppLanguage.EN -> en; AppLanguage.AR -> ar }
    val palette = LocalVidangePalette.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var registering by remember { mutableStateOf(false) }
    var confirmCloud by remember { mutableStateOf(false) }
    val localVehicleCount = state.vehicles.size
    val localRecordCount = state.records.size
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack) { Text("← ${copyFor(state.language).settings}", color = palette.accent) }
        Text(if (state.language == AppLanguage.FR) "Compte et synchronisation" else if (state.language == AppLanguage.AR) "الحساب والمزامنة" else "Account & sync",
            color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (!cloud.configured) {
            Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                Text(t("Le cloud n’est pas configuré. Les données et rappels locaux restent disponibles.", "Cloud sync is not configured. Local data and reminders continue to work on this device.", "المزامنة السحابية غير مهيأة. تظل البيانات والتذكيرات المحلية متاحة."), Modifier.padding(16.dp), color = palette.textPrimary)
            }
        }
        cloud.email?.let { signedIn ->
            Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(signedIn, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    if (cloud.recovery) {
                        OutlinedTextField(password, { password = it }, label = { Text(t("Nouveau mot de passe", "New password", "كلمة المرور الجديدة")) }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        Button(onClick = { onUpdatePassword(password); password = "" }, enabled = !cloud.busy && password.length >= 6) { Text(t("Enregistrer le mot de passe", "Save new password", "حفظ كلمة المرور")) }
                    }
                    cloud.lastSyncMessage?.let { Text(it, color = palette.textMuted) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onSync, enabled = cloud.configured && !cloud.busy, modifier = Modifier.weight(1f)) { Text(t("Synchroniser", "Sync now", "مزامنة الآن")) }
                        OutlinedButton(onClick = onSignOut, enabled = !cloud.busy, modifier = Modifier.weight(1f)) { Text(t("Se déconnecter", "Sign out", "تسجيل الخروج")) }
                    }
                }
            }
        } ?: if (cloud.configured) {
            Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (registering) t("Créer un compte", "Create account", "إنشاء حساب") else t("Se connecter", "Sign in", "تسجيل الدخول"), color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(email, { email = it }, label = { Text(t("Adresse e-mail", "Email", "البريد الإلكتروني")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(password, { password = it }, label = { Text(t("Mot de passe", "Password", "كلمة المرور")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Button(onClick = { if (registering) onRegister(email, password) else onSignIn(email, password) }, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) {
                        if (cloud.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (registering) t("Créer un compte", "Create account", "إنشاء حساب") else t("Se connecter", "Sign in", "تسجيل الدخول"))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { registering = !registering }) { Text(if (registering) t("J’ai déjà un compte", "I already have an account", "لدي حساب بالفعل") else t("Créer un compte", "Create account", "إنشاء حساب")) }
                        if (!registering) TextButton(onClick = { onResetPassword(email) }, enabled = email.contains('@')) { Text(t("Mot de passe oublié", "Reset password", "إعادة تعيين كلمة المرور")) }
                    }
                }
            }
        } else { Unit }
        if (cloud.migrationRequired && cloud.preview != null) {
            Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t("Choisir vos données", "Choose how to combine your data", "اختر بياناتك"), color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    Text("This device: $localVehicleCount vehicles, $localRecordCount service records. Cloud: ${cloud.preview.vehicles} vehicles, ${cloud.preview.records} service records.", color = palette.textMuted)
                    Text(t("La fusion conserve les données des deux côtés. Les versions en conflit sont conservées pour votre choix.", "Merge keeps different records from both places. If the same record changed on both, both copies are retained until you choose one.", "يحتفظ الدمج بالبيانات من الطرفين. يتم الاحتفاظ بالنسخ المتعارضة حتى تختار إحداها."), color = palette.textMuted)
                    Button(onClick = onMerge, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) { Text(t("Fusionner appareil et cloud", "Merge device and cloud", "دمج بيانات الجهاز والسحابة")) }
                    OutlinedButton(onClick = { confirmCloud = true }, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) { Text(t("Utiliser les données cloud", "Use cloud data on this device", "استخدام البيانات السحابية")) }
                }
            }
        }
        if (cloud.conflicts.isNotEmpty()) {
            Text("Needs your choice (${cloud.conflicts.size})", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            cloud.conflicts.forEach { conflict ->
                var compare by remember(conflict.id) { mutableStateOf(false) }
                Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${conflict.entity} · ${conflict.id}", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { compare = !compare }) { Text(t("Comparer les versions", "Compare versions", "مقارنة النسخ")) }
                        if (compare) {
                            fun details(row: org.json.JSONObject): String {
                                val clean = org.json.JSONObject(row.toString())
                                listOf("user_id", "updated_at", "revision").forEach { clean.remove(it) }
                                return clean.toString(2)
                            }
                            Text(t("Appareil", "Device", "الجهاز"), color = palette.accent)
                            Text(details(conflict.local), color = palette.textMuted, fontSize = 12.sp)
                            Text(t("Cloud", "Cloud", "السحابة"), color = palette.accent)
                            Text(details(conflict.remote), color = palette.textMuted, fontSize = 12.sp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onResolve(conflict, true) }, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) { Text(t("Garder la version appareil", "Keep device copy", "الاحتفاظ بنسخة الجهاز")) }
                            OutlinedButton(onClick = { onResolve(conflict, false) }, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) { Text(t("Garder la version cloud", "Keep cloud copy", "الاحتفاظ بالنسخة السحابية")) }
                        }
                    }
                }
            }
        }
        cloud.error?.let { Text(it, color = palette.danger) }
        cloud.message?.let { Text(it, color = palette.accent) }
        if (cloud.busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = palette.accent)
    }
    if (confirmCloud) AlertDialog(
        onDismissRequest = { confirmCloud = false },
        title = { Text(t("Charger le cloud ?", "Load cloud data?", "تحميل البيانات السحابية؟")) },
        text = { Text(t("Une copie locale est conservée avant le remplacement des données affichées.", "A local backup is kept before replacing the data shown on this device.", "يتم حفظ نسخة محلية قبل استبدال البيانات المعروضة على الجهاز.")) },
        confirmButton = { TextButton(onClick = { confirmCloud = false; onUseCloud() }) { Text(copyFor(state.language).save) } },
        dismissButton = { TextButton(onClick = { confirmCloud = false }) { Text(copyFor(state.language).cancel) } },
    )
}

@Composable
private fun SettingsNavRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = LocalVidangePalette.current
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = palette.panel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(palette.accentSoft), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = palette.accent)
                }
                Text(title, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun RemindersScreen(
    state: AppState,
    copy: AppCopy,
    onBack: () -> Unit,
    onSave: (com.vidangereminder.app.model.ReminderSettings) -> Unit,
) {
    val palette = LocalVidangePalette.current
    val context = LocalContext.current
    var enabled by remember(state.reminders) { mutableStateOf(state.reminders.localEnabled) }
    var kmFirst by remember(state.reminders) { mutableStateOf(state.reminders.kmFirst.toString()) }
    var kmSecond by remember(state.reminders) { mutableStateOf(state.reminders.kmSecond.toString()) }
    var daysBefore by remember(state.reminders) { mutableStateOf(state.reminders.daysBefore.toString()) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onSave(state.reminders.copy(localEnabled = granted))
    }

    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack) { Text("← ${copy.settings}", color = palette.accent) }
        Text(copy.reminders, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        if (needsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(copy.grantPermission, fontWeight = FontWeight.Bold)
            }
        }

        Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(copy.enableReminders, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = kmFirst, onValueChange = { kmFirst = it.filter(Char::isDigit) },
                    label = { Text(copy.firstThresholdKm) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = kmSecond, onValueChange = { kmSecond = it.filter(Char::isDigit) },
                    label = { Text(copy.secondThresholdKm) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = daysBefore, onValueChange = { daysBefore = it.filter(Char::isDigit) },
                    label = { Text(copy.daysBefore) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onSave(
                            state.reminders.copy(
                                localEnabled = enabled,
                                kmFirst = kmFirst.toIntOrNull() ?: 1000,
                                kmSecond = kmSecond.toIntOrNull() ?: 500,
                                daysBefore = daysBefore.toIntOrNull() ?: 30,
                            )
                        )
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(copy.save, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatisticsScreen(state: AppState, copy: AppCopy, onBack: () -> Unit) {
    val palette = LocalVidangePalette.current
    val costs = state.records.mapNotNull { it.cost }
    val totalSpent = costs.sum()
    val avgCost = if (costs.isNotEmpty()) totalSpent / costs.size else 0.0

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack) { Text("← ${copy.settings}", color = palette.accent) }
        Text(copy.statistics, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile(Modifier.weight(1f), copy.totalSpent, formatMoney(totalSpent, state.currency), Icons.Rounded.BarChart)
            MetricTile(Modifier.weight(1f), copy.totalServices, state.records.size.toString(), Icons.Rounded.Build)
        }
        MetricTile(Modifier.fillMaxWidth(), copy.avgCost, formatMoney(avgCost, state.currency), Icons.Rounded.Speed)
    }
}

@Composable
private fun VehicleFormSheet(
    initial: Vehicle?,
    copy: AppCopy,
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

    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (initial == null) copy.addVehicle else copy.editVehicle, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(copy.vehicleName) }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text(copy.brand) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text(copy.model) }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) }, label = { Text(copy.year) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = mileage, onValueChange = { mileage = it.filter(Char::isDigit) }, label = { Text(copy.current) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = kmInterval, onValueChange = { kmInterval = it.filter(Char::isDigit) }, label = { Text(copy.intervalKm) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(value = monthInterval, onValueChange = { monthInterval = it.filter(Char::isDigit) }, label = { Text(copy.intervalMonths) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = registration, onValueChange = { registration = it }, label = { Text(copy.registration) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = oilType, onValueChange = { oilType = it }, label = { Text(copy.oilType) }, modifier = Modifier.fillMaxWidth())
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FuelType.entries) { f ->
                FilterChip(selected = fuel == f, onClick = { fuel = f }, label = { Text(f.label) })
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = {
                    val m = mileage.toIntOrNull() ?: 0
                    val veh = (initial ?: Vehicle(name = name, brand = brand, model = model, year = year)).copy(
                        name = name.ifBlank { "$brand $model".trim().ifBlank { "Vehicle" } },
                        brand = brand.trim(),
                        model = model.trim(),
                        year = year.trim(),
                        fuel = fuel,
                        initialMileage = initial?.initialMileage ?: m,
                        currentMileage = m,
                        kmInterval = (kmInterval.toIntOrNull() ?: 10000).coerceAtLeast(500),
                        monthInterval = (monthInterval.toIntOrNull() ?: 6).coerceAtLeast(1),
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
private fun RecordFormSheet(
    vehicle: Vehicle,
    initial: MaintenanceRecord?,
    copy: AppCopy,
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
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull(),
    )

    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (initial == null) copy.addChange else copy.editChange, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = date,
                onValueChange = {},
                readOnly = true,
                label = { Text(copy.date) },
                modifier = Modifier.weight(1f).clickable { showDatePicker = true },
            )
            OutlinedTextField(value = mileage, onValueChange = { mileage = it.filter(Char::isDigit) }, label = { Text(copy.current) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = oilBrand, onValueChange = { oilBrand = it }, label = { Text(copy.oilBrand) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = viscosity, onValueChange = { viscosity = it }, label = { Text(copy.viscosity) }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = oilType, onValueChange = { oilType = it }, label = { Text(copy.oilType) }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text(copy.cost) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(value = garage, onValueChange = { garage = it }, label = { Text(copy.garage) }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(copy.notes) }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(copy.filterReplaced, color = palette.textPrimary)
            Switch(checked = filterReplaced, onCheckedChange = { filterReplaced = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = {
                    val rec = (initial ?: MaintenanceRecord(vehicleId = vehicle.id, mileage = mileage.toIntOrNull() ?: vehicle.currentMileage)).copy(
                        date = date.trim().ifBlank { LocalDate.now().toString() },
                        mileage = mileage.toIntOrNull() ?: vehicle.currentMileage,
                        oilBrand = oilBrand.trim(),
                        oilType = oilType.trim(),
                        viscosity = viscosity.trim(),
                        cost = cost.toDoubleOrNull(),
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
                            date = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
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
private fun MileageFormSheet(
    vehicle: Vehicle,
    copy: AppCopy,
    onCancel: () -> Unit,
    onSave: (Int, Boolean) -> Unit,
) {
    val palette = LocalVidangePalette.current
    var value by remember { mutableStateOf(vehicle.currentMileage.toString()) }
    var correctionRequested by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().imePadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(copy.updateMileage, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.filter(Char::isDigit) },
            label = { Text(copy.current) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if ((value.toIntOrNull() ?: vehicle.currentMileage) < vehicle.currentMileage) {
            Text(copy.invalidInput, color = palette.danger, fontSize = 13.sp)
            TextButton(onClick = { correctionRequested = true }) { Text(copy.correction, color = palette.warning) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(copy.cancel) }
            Button(
                onClick = { onSave(value.toIntOrNull() ?: vehicle.currentMileage, correctionRequested) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
            ) { Text(copy.save, fontWeight = FontWeight.Bold) }
        }
    }
}
