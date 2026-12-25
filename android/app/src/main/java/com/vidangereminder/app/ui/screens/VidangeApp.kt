package com.vidangereminder.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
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
        Column(Modifier.fillMaxSize().background(palette.background).padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(
                when (state.language) {
                    AppLanguage.FR -> "Les données locales n’ont pas pu être lues. Les fichiers existants ont été conservés. Fermez puis rouvrez l’application pour réessayer."
                    AppLanguage.EN -> "Local data could not be read. Existing files have been preserved. Close and reopen the app to retry."
                    AppLanguage.AR -> "تعذرت قراءة البيانات المحلية. تم الاحتفاظ بالملفات الموجودة. أغلق التطبيق وافتحه للمحاولة مجددًا."
                },
                color = palette.textPrimary,
            )
            BackupControls(language = state.language, onExport = { viewModel.recoveryFile(false) },
                onImport = viewModel::recoverBackupAsync, recovery = true, onExportPrevious = { viewModel.recoveryFile(true) })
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
    var newRecordVehicleId by remember { mutableStateOf<String?>(null) }
    var savingSheet by remember { mutableStateOf(false) }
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
            if (!savingSheet) {
                activeSheet = null
                viewModel.clearError()
            }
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
                                newRecordVehicleId = selectedVehicle?.id
                                activeSheet = SheetMode.RECORD
                            },
                            onUpdateMileage = { activeSheet = SheetMode.MILEAGE },
                            onViewHistory = { currentView = AppView.HISTORY },
                            onViewVehicles = { currentView = AppView.VEHICLES },
                            onSelectVehicle = { id -> viewModel.submitLocal({ viewModel.selectVehicle(id) }) },
                        )
                        AppView.VEHICLES -> VehiclesScreen(
                            state = state,
                            selectedId = selectedVehicle?.id,
                            copy = copy,
                            onSelect = {
                                val id = it
                                viewModel.submitLocal({ viewModel.selectVehicle(id) }) { saved ->
                                    if (saved) currentView = AppView.HOME
                                }
                            },
                            onAdd = {
                                editingVehicle = null
                                activeSheet = SheetMode.VEHICLE
                            },
                            onEdit = {
                                editingVehicle = it
                                activeSheet = SheetMode.VEHICLE
                            },
                            onDelete = { id -> viewModel.submitLocal({ viewModel.deleteVehicle(id) }) },
                            onReminders = { id, enabled -> viewModel.submitLocal({ viewModel.setVehicleReminders(id, enabled) }) },
                        )
                        AppView.HISTORY -> HistoryScreen(
                            state = state,
                            copy = copy,
                            onAdd = { vehicleId ->
                                val target = vehicleId ?: selectedVehicle?.takeIf { it.fuel != com.vidangereminder.app.model.FuelType.ELECTRIC }?.id
                                    ?: state.vehicles.firstOrNull { it.fuel != com.vidangereminder.app.model.FuelType.ELECTRIC }?.id
                                if (target == null) return@HistoryScreen
                                newRecordVehicleId = target
                                editingRecord = null
                                activeSheet = SheetMode.RECORD
                            },
                            onEdit = {
                                editingRecord = it
                                activeSheet = SheetMode.RECORD
                            },
                            onDelete = { id -> viewModel.submitLocal({ viewModel.deleteRecord(id) }) },
                        )
                        AppView.SETTINGS -> SettingsScreen(
                            state = state,
                            copy = copy,
                            onTheme = { value -> viewModel.submitLocal({ viewModel.setTheme(value) }) },
                            onLanguage = { value -> viewModel.submitLocal({ viewModel.setLanguage(value) }) },
                            onCurrency = { value -> viewModel.submitLocal({ viewModel.setCurrency(value) }) },
                            onExport = viewModel::exportBackup,
                            onImport = viewModel::importBackupAsync,
                            onPreview = viewModel::previewBackup,
                            onOpenReminders = { currentView = AppView.REMINDERS },
                            onOpenStats = { currentView = AppView.STATISTICS },
                            onOpenCloud = { currentView = AppView.CLOUD },
                        )
                        AppView.REMINDERS -> RemindersScreen(
                            state = state,
                            copy = copy,
                            onBack = { currentView = AppView.SETTINGS },
                            onSave = { value ->
                                // Settings saves use the same serialized persistence path as forms.
                                viewModel.saveRemindersAsync(value)
                            },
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
                            onDeleteAccount = viewModel::deleteAccount,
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
                onDismissRequest = { if (!savingSheet) activeSheet = null },
                sheetState = sheetState,
                containerColor = palette.panel,
                contentColor = palette.textPrimary,
            ) {
                if (savingSheet) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                if (error != null) {
                    Text(
                        text = when (state.language) {
                            AppLanguage.FR -> when (error) {
                                "required" -> "Renseignez la marque et le modèle."
                                "year" -> "Vérifiez l’année du véhicule."
                                "mileage", "correction", "recordMileage" -> "Vérifiez le kilométrage et les valeurs précédentes."
                                "interval", "thresholds" -> "Vérifiez les intervalles et les seuils."
                                "future", "date" -> "Vérifiez la date de la vidange."
                                "chronology" -> "Le kilométrage doit suivre l’ordre des vidanges."
                                "cost" -> "Saisissez un coût positif valide."
                                "vehicle" -> "Sélectionnez un véhicule compatible."
                                "save_failed" -> "Enregistrement impossible. Vérifiez l’espace disponible."
                                else -> copy.invalidInput
                            }
                            AppLanguage.EN -> when (error) {
                                "required" -> "Enter the vehicle brand and model."
                                "year" -> "Check the vehicle year."
                                "mileage", "correction", "recordMileage" -> "Check mileage and previous readings."
                                "interval", "thresholds" -> "Check the intervals and thresholds."
                                "future", "date" -> "Check the service date."
                                "chronology" -> "Mileage must follow service date order."
                                "cost" -> "Enter a valid nonnegative cost."
                                "vehicle" -> "Select a compatible vehicle."
                                "save_failed" -> "Could not save. Check available storage."
                                else -> copy.invalidInput
                            }
                            AppLanguage.AR -> when (error) {
                                "required" -> "أدخل العلامة التجارية والطراز."
                                "year" -> "تحقق من سنة السيارة."
                                "mileage", "correction", "recordMileage" -> "تحقق من المسافة والقراءات السابقة."
                                "interval", "thresholds" -> "تحقق من الفواصل والحدود."
                                "future", "date" -> "تحقق من تاريخ الخدمة."
                                "chronology" -> "يجب أن تتوافق المسافة مع ترتيب الخدمات."
                                "cost" -> "أدخل تكلفة صحيحة غير سالبة."
                                "vehicle" -> "اختر سيارة متوافقة."
                                "save_failed" -> "تعذر الحفظ. تحقق من مساحة التخزين."
                                else -> copy.invalidInput
                            }
                        },
                        color = palette.danger,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                when (activeSheet) {
                    SheetMode.VEHICLE -> VehicleFormSheet(
                        initial = editingVehicle,
                        language = state.language,
                        copy = copy,
                        error = error,
                        onCancel = { if (!savingSheet) activeSheet = null },
                        onSave = {
                            val vehicle = it
                            if (!savingSheet) {
                                savingSheet = true
                                viewModel.submitLocal({ viewModel.upsertVehicle(vehicle) }) {
                                    savingSheet = false
                                    if (it) activeSheet = null
                                }
                            }
                        },
                    )
                    SheetMode.RECORD -> {
                        val recordVehicle = editingRecord?.let { record -> state.vehicles.find { it.id == record.vehicleId } }
                            ?: state.vehicles.find { it.id == newRecordVehicleId } ?: selectedVehicle
                        if (recordVehicle != null) RecordFormSheet(
                            vehicle = recordVehicle,
                            initial = editingRecord,
                            language = state.language,
                            copy = copy,
                            error = error,
                            onCancel = { if (!savingSheet) activeSheet = null },
                            onSave = {
                                val record = it
                                if (!savingSheet) {
                                    savingSheet = true
                                    viewModel.submitLocal({ viewModel.upsertRecord(record) }) {
                                        savingSheet = false
                                        if (it) activeSheet = null
                                    }
                                }
                            },
                        )
                    }
                    SheetMode.MILEAGE -> if (selectedVehicle != null) {
                        MileageFormSheet(
                            vehicle = selectedVehicle,
                            copy = copy,
                            onCancel = { if (!savingSheet) activeSheet = null },
                            onSave = { mileage, correction ->
                                val vehicleId = selectedVehicle.id
                                if (!savingSheet) {
                                    savingSheet = true
                                    viewModel.submitLocal({ viewModel.updateMileage(vehicleId, mileage, correction) }) {
                                        savingSheet = false
                                        if (it) activeSheet = null
                                    }
                                }
                            },
                        )
                    }
                    null -> Unit
                }
            }
        }
        if (activeSheet == null && error == "save_failed") {
            val message = when (state.language) {
                AppLanguage.FR -> "Enregistrement impossible. Vérifiez l’espace disponible."
                AppLanguage.EN -> "Could not save. Check available storage."
                AppLanguage.AR -> "تعذر الحفظ. تحقق من مساحة التخزين."
            }
            AlertDialog(
                onDismissRequest = viewModel::clearError,
                text = { Text(message) },
                confirmButton = { TextButton(onClick = viewModel::clearError) { Text("OK") } },
            )
        }
    }
}
