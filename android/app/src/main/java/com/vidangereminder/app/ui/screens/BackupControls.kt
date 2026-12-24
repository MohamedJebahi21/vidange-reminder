package com.vidangereminder.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.vidangereminder.app.model.AppLanguage
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BackupControls(language: AppLanguage, onExport: () -> String, onImport: (String) -> Boolean, recovery: Boolean = false, onExportPrevious: (() -> String)? = null) {
    fun t(fr: String, en: String, ar: String) = when (language) {
        AppLanguage.FR -> fr
        AppLanguage.EN -> en
        AppLanguage.AR -> ar
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportText by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
            }
            message = if (ok) t("Sauvegarde exportée.", "Backup exported.", "تم تصدير النسخة.") else t("Export impossible.", "Export failed.", "تعذر التصدير.")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull()
            }
            if (data == null) message = t("Lecture impossible.", "Could not read backup.", "تعذرت قراءة النسخة.")
            else pending = data
        }
    }
    TextButton(onClick = { exportText = onExport(); export.launch("vidange-backup.json") }) {
        Text(t("Exporter une sauvegarde", "Export backup", "تصدير نسخة احتياطية"))
    }
    if (onExportPrevious != null) TextButton(onClick = {
        exportText = onExportPrevious()
        export.launch("vidange-previous.json")
    }) { Text(t("Exporter la copie précédente", "Export previous copy", "تصدير النسخة السابقة")) }
    TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) {
        Text(t("Importer une sauvegarde", "Import backup", "استيراد نسخة احتياطية"))
    }
    val preview = pending?.let { raw ->
        runCatching {
            val incoming = JSONObject(raw)
            val local = JSONObject(onExport())
            fun ids(root: JSONObject, key: String): Set<String> {
                val rows = root.getJSONArray(key)
                return (0 until rows.length()).map { rows.getJSONObject(it).getString("id") }.toSet()
            }
            val vehicles = ids(incoming, "vehicles")
            val records = ids(incoming, "records")
            val existingVehicles = ids(local, "vehicles")
            val existingRecords = ids(local, "records")
            Triple((vehicles - existingVehicles).size, (records - existingRecords).size,
                (vehicles intersect existingVehicles).size + (records intersect existingRecords).size)
        }.getOrNull()
    }
    if (pending != null) AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text(if (recovery) t("Restaurer la sauvegarde ?", "Restore backup?", "استعادة النسخة؟") else t("Fusionner la sauvegarde ?", "Merge backup?", "دمج النسخة؟")) },
        text = { Text(if (recovery) t("Les fichiers locaux seront conservés dans une archive.", "Existing files will be preserved in an archive.", "سيتم حفظ الملفات المحلية في أرشيف.") else preview?.let { (vehicles, records, kept) ->
            t("Nouveaux véhicules : $vehicles · Nouvelles vidanges : $records · Déjà présents : $kept",
              "New vehicles: $vehicles · New services: $records · Existing items kept: $kept",
              "سيارات جديدة: $vehicles · خدمات جديدة: $records · عناصر موجودة: $kept")
        } ?: t("Fichier invalide.", "Invalid backup file.", "ملف النسخة غير صالح.")) },
        confirmButton = { TextButton(onClick = {
            val ok = pending?.let(onImport) == true
            pending = null
            message = if (ok) t("Sauvegarde importée.", "Backup imported.", "تم استيراد النسخة.") else t("Import impossible. Vérifiez le fichier.", "Import failed. Check the file.", "تعذر الاستيراد. تحقق من الملف.")
        }) { Text(if (recovery) t("Restaurer", "Restore", "استعادة") else t("Fusionner", "Merge", "دمج")) } },
        dismissButton = { TextButton(onClick = { pending = null }) { Text(t("Annuler", "Cancel", "إلغاء")) } },
    )
    message?.let { text -> AlertDialog(
        onDismissRequest = { message = null },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
    ) }
}
