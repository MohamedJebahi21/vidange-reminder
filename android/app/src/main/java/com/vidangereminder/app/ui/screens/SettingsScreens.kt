package com.vidangereminder.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.ui.i18n.AppCopy
import com.vidangereminder.app.ui.i18n.cloudMessage
import com.vidangereminder.app.ui.i18n.copyFor
import com.vidangereminder.app.ui.theme.LocalVidangePalette
import java.util.Locale

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun SettingsScreen(
    state: AppState,
    copy: AppCopy,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onCurrency: (String) -> Unit,
    onExport: () -> String,
    onImport: suspend (String) -> Boolean,
    onPreview: (String) -> com.vidangereminder.app.domain.BackupMerger.Preview?,
    onOpenReminders: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenCloud: () -> Unit,
) {
    val palette = LocalVidangePalette.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var pendingCurrency by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(copy.settings, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        SettingsNavRow(copy.reminders, Icons.Rounded.Notifications, onOpenReminders)
        SettingsNavRow(copy.statistics, Icons.Rounded.BarChart, onOpenStats)
        SettingsNavRow(when (state.language) { AppLanguage.FR -> "Compte et synchronisation"; AppLanguage.EN -> "Account & sync"; AppLanguage.AR -> "الحساب والمزامنة" }, Icons.Rounded.Shield, onOpenCloud)
        BackupControls(state.language, onExport, onImport, onPreview)
        SettingsNavRow(when (state.language) { AppLanguage.FR -> "Confidentialité"; AppLanguage.EN -> "Privacy policy"; AppLanguage.AR -> "سياسة الخصوصية" }, Icons.Rounded.Shield) {
            runCatching { uriHandler.openUri("https://mohamedjebahi21.github.io/vidange-reminder/privacy.html") }
        }
        SettingsNavRow(when (state.language) { AppLanguage.FR -> "Assistance"; AppLanguage.EN -> "Support"; AppLanguage.AR -> "الدعم" }, Icons.Rounded.Shield) {
            runCatching { uriHandler.openUri("https://github.com/MohamedJebahi21/vidange-reminder/issues") }
        }

        Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(copy.theme, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = state.theme == ThemeMode.SYSTEM, onClick = { onTheme(ThemeMode.SYSTEM) }, label = { Text(when (state.language) { AppLanguage.FR -> "Système"; AppLanguage.EN -> "System"; AppLanguage.AR -> "النظام" }) })
                    FilterChip(selected = state.theme == ThemeMode.DARK, onClick = { onTheme(ThemeMode.DARK) }, label = { Text(copy.dark) })
                    FilterChip(selected = state.theme == ThemeMode.LIGHT, onClick = { onTheme(ThemeMode.LIGHT) }, label = { Text(copy.light) })
                }

                Text(copy.language, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(selected = state.language == lang, onClick = { onLanguage(lang) }, label = { Text(lang.displayName) })
                    }
                }

                Text(copy.currency, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("TND", "EUR", "USD").forEach { cur ->
                        FilterChip(selected = state.currency == cur, onClick = {
                            if (cur != state.currency && state.records.any { it.cost != null }) pendingCurrency = cur else onCurrency(cur)
                        }, label = { Text(cur) })
                    }
                }
            }
        }
    }
    pendingCurrency?.let { currency ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingCurrency = null },
            title = { Text(when (state.language) { AppLanguage.FR -> "Changer la devise ?"; AppLanguage.EN -> "Change currency?"; AppLanguage.AR -> "تغيير العملة؟" }) },
            text = { Text(when (state.language) {
                AppLanguage.FR -> "Les montants existants seront affichés en $currency sans conversion."
                AppLanguage.EN -> "Existing amounts will be displayed in $currency without conversion."
                AppLanguage.AR -> "ستعرض المبالغ الحالية بعملة $currency دون تحويل."
            }) },
            confirmButton = { TextButton(onClick = { onCurrency(currency); pendingCurrency = null }) { Text(copy.save) } },
            dismissButton = { TextButton(onClick = { pendingCurrency = null }) { Text(copy.cancel) } },
        )
    }
}

@Composable
internal fun CloudAccountScreen(
    state: AppState,
    cloud: com.vidangereminder.app.ui.CloudAccountUiState,
    onBack: () -> Unit,
    onRegister: (String, String) -> Unit,
    onSignIn: (String, String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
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
    var confirmDelete by remember { mutableStateOf(false) }
    val localVehicleCount = state.vehicles.size
    val localRecordCount = state.records.size
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        OutlinedTextField(password, { password = it }, label = { Text(t("Nouveau mot de passe", "New password", "كلمة المرور الجديدة")) }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
                        Button(onClick = { onUpdatePassword(password); password = "" }, enabled = !cloud.busy && password.length >= 6) { Text(t("Enregistrer le mot de passe", "Save new password", "حفظ كلمة المرور")) }
                    }
                    cloud.lastSyncMessage?.let { Text(cloudMessage(it, state.language), color = palette.textMuted) }
                    Text(t("Modifications en attente : ${cloud.pendingCount}", "Pending changes: ${cloud.pendingCount}", "التغييرات المعلقة: ${cloud.pendingCount}"), color = palette.textMuted)
                    cloud.lastSyncMillis?.let { timestamp ->
                        val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(timestamp))
                        Text(t("Dernière synchronisation : $date", "Last sync: $date", "آخر مزامنة: $date"), color = palette.textMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onSync, enabled = cloud.configured && !cloud.busy, modifier = Modifier.weight(1f)) { Text(t("Synchroniser", "Sync now", "مزامنة الآن")) }
                        OutlinedButton(onClick = onSignOut, enabled = !cloud.busy, modifier = Modifier.weight(1f)) { Text(t("Se déconnecter", "Sign out", "تسجيل الخروج")) }
                    }
                    TextButton(onClick = { confirmDelete = true }, enabled = !cloud.busy) {
                        Text(t("Supprimer le compte", "Delete account", "حذف الحساب"), color = palette.danger)
                    }
                }
            }
        } ?: if (cloud.configured) {
            Surface(color = palette.panel, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, palette.border)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (registering) t("Créer un compte", "Create account", "إنشاء حساب") else t("Se connecter", "Sign in", "تسجيل الدخول"), color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(email, { email = it }, label = { Text(t("Adresse e-mail", "Email", "البريد الإلكتروني")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                    OutlinedTextField(password, { password = it }, label = { Text(t("Mot de passe", "Password", "كلمة المرور")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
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
        cloud.error?.let { Text(cloudMessage(it, state.language, error = true), color = palette.danger) }
        cloud.message?.let { Text(cloudMessage(it, state.language), color = palette.accent) }
        if (cloud.busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = palette.accent)
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(t("Supprimer le compte ?", "Delete account?", "حذف الحساب؟")) },
        text = { Text(t("Le compte et ses données synchronisées seront supprimés définitivement.", "Your account and synced data will be permanently deleted.", "سيتم حذف حسابك وبياناتك المتزامنة نهائيًا.")) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDeleteAccount() }) { Text(t("Supprimer", "Delete", "حذف"), color = palette.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(copyFor(state.language).cancel) } },
    )
    if (confirmCloud) AlertDialog(
        onDismissRequest = { confirmCloud = false },
        title = { Text(t("Charger le cloud ?", "Load cloud data?", "تحميل البيانات السحابية؟")) },
        text = { Text(t("Une copie locale est conservée avant le remplacement des données affichées.", "A local backup is kept before replacing the data shown on this device.", "يتم حفظ نسخة محلية قبل استبدال البيانات المعروضة على الجهاز.")) },
        confirmButton = { TextButton(onClick = { confirmCloud = false; onUseCloud() }) { Text(copyFor(state.language).save) } },
        dismissButton = { TextButton(onClick = { confirmCloud = false }) { Text(copyFor(state.language).cancel) } },
    )
}

@Composable
internal fun SettingsNavRow(title: String, icon: ImageVector, onClick: () -> Unit) {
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
internal fun RemindersScreen(
    state: AppState,
    copy: AppCopy,
    onBack: () -> Unit,
    onSave: suspend (com.vidangereminder.app.model.ReminderSettings) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val palette = LocalVidangePalette.current
    val context = LocalContext.current
    var enabled by remember(state.reminders) { mutableStateOf(state.reminders.localEnabled) }
    var mileagePrompts by remember(state.reminders) { mutableStateOf(state.reminders.mileagePrompts) }
    var kmFirst by remember(state.reminders) { mutableStateOf(state.reminders.kmFirst.toString()) }
    var kmSecond by remember(state.reminders) { mutableStateOf(state.reminders.kmSecond.toString()) }
    var daysBefore by remember(state.reminders) { mutableStateOf(state.reminders.daysBefore.toString()) }
    var inputError by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch { onSave(state.reminders.copy(localEnabled = granted)) }
    }

    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var permissionRefresh by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permissionRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsBlocked = remember(permissionRefresh) {
        !com.vidangereminder.app.notifications.ReminderScheduler.canNotify(context)
    }
    val coverage = remember(state) {
        val eligible = state.vehicles.count {
            it.fuel != com.vidangereminder.app.model.FuelType.ELECTRIC && it.kmInterval > 0 && it.monthInterval > 0 &&
                it.id !in state.disabledReminderVehicleIds
        }
        val planned = com.vidangereminder.app.domain.ReminderPlanner.planReminders(state).map { it.vehicleId }.distinct().size
        planned to eligible
    }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack) { Text("← ${copy.settings}", color = palette.accent) }
        Text(copy.reminders, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        if (needsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Text(when (state.language) {
                AppLanguage.FR -> "Les notifications sont bloquées par Android. Autorisez-les pour recevoir les rappels."
                AppLanguage.EN -> "Android notifications are not allowed. Allow them to receive reminders."
                AppLanguage.AR -> "إشعارات Android غير مسموح بها. اسمح بها لتلقي التذكيرات."
            }, color = palette.warning)
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(copy.grantPermission, fontWeight = FontWeight.Bold)
            }
        }

        if (notificationsBlocked) {
            TextButton(onClick = {
                val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                runCatching { context.startActivity(intent) }
            }) {
                Text(when (state.language) {
                    AppLanguage.FR -> "Ouvrir les réglages des notifications"
                    AppLanguage.EN -> "Open notification settings"
                    AppLanguage.AR -> "فتح إعدادات الإشعارات"
                })
            }
        }

        Text(when (state.language) {
            AppLanguage.FR -> "Jusqu’à 60 rappels sont planifiés. Les véhicules les plus proches de leur échéance sont prioritaires."
            AppLanguage.EN -> "Up to 60 reminders are scheduled. Each vehicle’s next reminder is prioritized."
            AppLanguage.AR -> "تتم جدولة ما يصل إلى 60 تذكيرًا مع إعطاء الأولوية للتذكير التالي لكل سيارة."
        }, color = palette.textMuted)
        if (state.reminders.localEnabled) Text(when (state.language) {
            AppLanguage.FR -> "Planification pour ${coverage.first} véhicule(s) sur ${coverage.second}. Le kilométrage dépend de vos saisies."
            AppLanguage.EN -> "Plans cover ${coverage.first} of ${coverage.second} vehicles. Mileage depends on your updates."
            AppLanguage.AR -> "تغطي الخطط ${coverage.first} من ${coverage.second} سيارة. تعتمد المسافة على تحديثاتك."
        }, color = palette.textMuted)
        Surface(color = palette.panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, palette.border)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(copy.enableReminders, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    Switch(checked = enabled && !notificationsBlocked, enabled = !notificationsBlocked, onCheckedChange = { enabled = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(when (state.language) {
                        AppLanguage.FR -> "Rappel hebdomadaire du kilométrage"
                        AppLanguage.EN -> "Weekly mileage prompt"
                        AppLanguage.AR -> "تذكير أسبوعي بالمسافة"
                    }, modifier = Modifier.weight(1f), color = palette.textPrimary)
                    Switch(checked = mileagePrompts, onCheckedChange = { mileagePrompts = it })
                }
                FormTextField(
                    value = kmFirst, onValueChange = { kmFirst = it.filter(Char::isDigit) },
                    label = { Text(copy.firstThresholdKm) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                FormTextField(
                    value = kmSecond, onValueChange = { kmSecond = it.filter(Char::isDigit) },
                    label = { Text(copy.secondThresholdKm) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                FormTextField(
                    value = daysBefore, onValueChange = { daysBefore = it.filter(Char::isDigit) },
                    label = { Text(copy.daysBefore) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    last = true,
                )
                Button(
                    onClick = {
                        val first = kmFirst.toIntOrNull()
                        val second = kmSecond.toIntOrNull()
                        val days = daysBefore.toIntOrNull()
                        if (first == null || second == null || days == null ||
                            first !in 0..100_000 || second !in 0..first || days !in 0..365) {
                            inputError = true
                            return@Button
                        }
                        scope.launch {
                        if (onSave(
                            state.reminders.copy(
                                localEnabled = enabled,
                                mileagePrompts = mileagePrompts,
                                kmFirst = first,
                                kmSecond = second,
                                daysBefore = days,
                            )
                        )) onBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentOn),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(copy.save, fontWeight = FontWeight.Bold)
                }
                if (inputError) Text(copy.invalidInput, color = palette.danger)
            }
        }
    }
}

@Composable
internal fun StatisticsScreen(state: AppState, copy: AppCopy, onBack: () -> Unit) {
    val palette = LocalVidangePalette.current
    val costs = state.records.mapNotNull { it.cost }
    val totalSpent = costs.sum()
    val avgCost = if (costs.isNotEmpty()) totalSpent / costs.size else 0.0
    val months = MaintenanceCalculator.monthlyCosts(state.records)
    val peak = months.maxOfOrNull { it.amount } ?: 0.0
    val locale = when (state.language) {
        AppLanguage.FR -> Locale.FRENCH
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.AR -> Locale.forLanguageTag("ar-TN")
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack) { Text("← ${copy.settings}", color = palette.accent) }
        Text(copy.statistics, color = palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile(Modifier.weight(1f), copy.totalSpent, formatMoney(totalSpent, state.currency), Icons.Rounded.BarChart)
            MetricTile(Modifier.weight(1f), copy.totalServices, state.records.size.toString(), Icons.Rounded.Build)
        }
        MetricTile(Modifier.fillMaxWidth(), copy.avgCost, if (costs.isEmpty()) "—" else formatMoney(avgCost, state.currency), Icons.Rounded.Speed)
        val vehicleCosts = MaintenanceCalculator.vehicleCosts(state)
        if (vehicleCosts.isNotEmpty()) {
            Text(when (state.language) {
                AppLanguage.FR -> "Dépenses par véhicule"
                AppLanguage.EN -> "Spending by vehicle"
                AppLanguage.AR -> "الإنفاق حسب السيارة"
            }, color = palette.textPrimary, fontWeight = FontWeight.Bold)
            vehicleCosts.forEach { entry ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.vehicle.name, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("${entry.services} ${copy.totalServices}", color = palette.textMuted, fontSize = 12.sp)
                    }
                    Text(formatMoney(entry.total, state.currency), color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(when (state.language) {
            AppLanguage.FR -> "Dépenses sur six mois"
            AppLanguage.EN -> "Spending over six months"
            AppLanguage.AR -> "الإنفاق خلال ستة أشهر"
        }, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        val hasRecentCosts = state.records.any { record ->
            record.cost != null && runCatching {
                !java.time.LocalDate.parse(record.date).isBefore(months.first().month) &&
                    !java.time.LocalDate.parse(record.date).isAfter(java.time.LocalDate.now())
            }.getOrDefault(false)
        }
        if (peak <= 0) {
            Surface(color = palette.panel, shape = RoundedCornerShape(16.dp)) {
                Text(if (hasRecentCosts) when (state.language) {
                    AppLanguage.FR -> "Les coûts enregistrés sur cette période sont nuls."
                    AppLanguage.EN -> "Recorded costs in this period are zero."
                    AppLanguage.AR -> "التكاليف المسجلة في هذه الفترة تساوي صفرًا."
                } else when (state.language) {
                    AppLanguage.FR -> "Aucune dépense renseignée sur les six derniers mois. Ajoutez un coût à une vidange pour voir le graphique."
                    AppLanguage.EN -> "No costs recorded in the last six months. Add a cost to a service to see the chart."
                    AppLanguage.AR -> "لا توجد تكاليف مسجلة خلال الأشهر الستة الماضية. أضف تكلفة لخدمة لعرض الرسم."
                }, Modifier.padding(16.dp), color = palette.textMuted)
            }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            months.forEach { month ->
                val label = month.month.month.getDisplayName(java.time.format.TextStyle.SHORT, locale)
                Column(Modifier.weight(1f).semantics {
                    contentDescription = label + " " + formatMoney(month.amount, state.currency)
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(if (peak > 0) (month.amount / peak).toFloat() else 0f)
                            .background(palette.accent, RoundedCornerShape(5.dp)))
                    }
                    Text(label, color = palette.textMuted, fontSize = 11.sp)
                }
            }
        }
    }
}
