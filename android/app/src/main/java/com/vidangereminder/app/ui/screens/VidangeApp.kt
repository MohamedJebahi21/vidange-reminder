package com.vidangereminder.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.Vehicle
import com.vidangereminder.app.ui.MainViewModel
import com.vidangereminder.app.ui.i18n.copyFor
import com.vidangereminder.app.ui.theme.LocalVidangePalette
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class AppView { HOME, VEHICLES, HISTORY, SETTINGS, REMINDERS, STATISTICS, CLOUD }
internal enum class SheetMode { VEHICLE, RECORD, MILEAGE }

internal fun formatNum(value: Int, language: AppLanguage): String =
    NumberFormat.getNumberInstance(
        when (language) {
            AppLanguage.FR -> Locale.FRENCH
            AppLanguage.EN -> Locale.ENGLISH
            AppLanguage.AR -> Locale.forLanguageTag("ar-TN")
        }
    ).format(value)

internal fun formatMoney(amount: Double?, currency: String): String =
    if (amount == null) "—" else "${NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = if (currency == "TND") 3 else 2
    }.format(amount)} $currency"

internal fun formatDate(date: LocalDate, language: AppLanguage): String =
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
    if (viewModel.storageUnavailable) {
        Box(Modifier.fillMaxSize().background(palette.background).padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                when (state.language) {
                    AppLanguage.FR -> "Les données locales n’ont pas pu être lues. Les fichiers existants ont été conservés. Fermez puis rouvrez l’application pour réessayer."
                    AppLanguage.EN -> "Local data could not be read. Existing files have been preserved. Close and reopen the app to retry."
                    AppLanguage.AR -> "تعذرت قراءة البيانات المحلية. تم الاحتفاظ بالملفات الموجودة. أغلق التطبيق وافتحه للمحاولة مجددًا."
                },
                color = palette.textPrimary,
            )
        }
        return
    }
    val layoutDirection = if (state.language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    var currentView by remember { mutableStateOf(AppView.HOME) }
    val screenStates = rememberSaveableStateHolder()
    LaunchedEffect(cloud.recovery) { if (cloud.recovery) currentView = AppView.CLOUD }
    var activeSheet by remember { mutableStateOf<SheetMode?>(null) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var editingRecord by remember { mutableStateOf<MaintenanceRecord?>(null) }
    val reminderRoute by viewModel.reminderRoute.collectAsState()
    LaunchedEffect(reminderRoute) {
        if (reminderRoute != null) {
            activeSheet = null
            currentView = AppView.HOME
            viewModel.clearReminderRoute()
        }
    }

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
                language = state.language,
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
                    AnimatedContent(
                        targetState = currentView,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                        label = "Screen navigation",
                    ) { view ->
                    screenStates.SaveableStateProvider(view) {
                    when (view) {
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
                            onReminders = viewModel::setVehicleReminders,
                        )
                        AppView.HISTORY -> HistoryScreen(
                            state = state,
                            copy = copy,
                            onAdd = { vehicleId ->
                                if (vehicleId != null) viewModel.selectVehicle(vehicleId)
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
                            onExport = viewModel::exportBackup,
                            onImport = viewModel::importBackup,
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
                        language = state.language,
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
                            language = state.language,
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
