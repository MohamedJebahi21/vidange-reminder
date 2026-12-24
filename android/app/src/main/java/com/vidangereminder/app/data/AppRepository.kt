package com.vidangereminder.app.data

import android.content.Context
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.ReminderSettings
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.model.Vehicle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AppRepository(private val directory: File, val codec: LocalFileCodec = PlainFileCodec) {
    constructor(context: Context) : this(context.filesDir, AesFileCodec())
    private fun read(file: File) = codec.decode(file.readText())
    private fun store(file: File) = AtomicStore(file, codec)

    /** Upgrade legacy plaintext app-managed files without replacing their backups. */
    fun migrateLegacyFiles() = synchronized(lock) {
        if (codec === PlainFileCodec) return@synchronized
        directory.listFiles().orEmpty().filter {
            it.isFile && !it.name.endsWith(".tmp") && !it.name.endsWith(".encrypting") && (it.name.startsWith("profile_") ||
                it.name.startsWith("vidange_local_before_cloud_") || it.name.startsWith("recovery_preserved_") ||
                it.name == "vidange_state_v1.json" || it.name == "vidange_state_v1.json.bak")
        }.forEach { file ->
            val raw = file.readText()
            if (!codec.isEncoded(raw)) {
                val temp = File(file.path + ".encrypting")
                java.io.FileOutputStream(temp).use { output ->
                    output.write(codec.encode(raw).toByteArray(Charsets.UTF_8)); output.fd.sync()
                }
                try {
                    java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }
            }
        }
    }
    companion object { val lock = Any() }
    var recoveredFromBackup = false; private set
    var storageUnavailable = false; private set
    private val stateFile = File(directory, "vidange_state_v1.json")
    private val ledgerFile = File(directory, "notification_ledger_v1.json")
    var activeOwner: String? = null; private set

    fun loadState(): AppState {
        return synchronized(lock) {
            if (!stateFile.exists() && !File(stateFile.path + ".bak").exists()) return@synchronized AppState()
            try {
                val raw = stateFile.readText()
                val text = codec.decode(raw)
                activeOwner = JSONObject(text).optString("_owner").takeIf { it.isNotBlank() }
                val state = decode(text)
                if (!codec.isEncoded(raw)) store(stateFile).write(text)
                state
            } catch (error: Exception) {
                val backup = File(stateFile.path + ".bak")
                if (!backup.exists()) { storageUnavailable = true; return@synchronized AppState() }
                try {
                    val backupText = read(backup)
                    val restored = decode(backupText)
                    activeOwner = JSONObject(backupText).optString("_owner").takeIf { it.isNotBlank() }
                    val damaged = File(stateFile.path + ".damaged-" + System.currentTimeMillis())
                    if (stateFile.exists()) stateFile.copyTo(damaged)
                    backup.copyTo(stateFile, overwrite = true)
                    recoveredFromBackup = true
                    restored
                } catch (_: Exception) {
                    storageUnavailable = true
                    AppState()
                }
            }
        }
    }

    fun decode(text: String): AppState {
            val root = JSONObject(text)
            require(root.optInt("schemaVersion", 1) <= com.vidangereminder.app.model.CURRENT_SCHEMA_VERSION) { "version" }
            require(root.has("vehicles") && root.has("records")) { "Invalid backup" }
            val vehicles = buildList {
                val arr = root.optJSONArray("vehicles") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val current = o.optInt("currentMileage", 0)
                    add(
                        Vehicle(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            brand = o.optString("brand"),
                            model = o.optString("model"),
                            year = o.optString("year"),
                            fuel = runCatching { FuelType.valueOf(o.optString("fuel")) }.getOrDefault(FuelType.PETROL),
                            initialMileage = o.optInt("initialMileage", current),
                            currentMileage = current,
                            registration = o.optString("registration", ""),
                            kmInterval = o.optInt("kmInterval", 10000).coerceAtLeast(1),
                            monthInterval = o.optInt("monthInterval", 6).coerceAtLeast(1),
                            oilType = o.optString("oilType", ""),
                            createdAt = o.optString("createdAt"),
                        )
                    )
                }
            }
            val records = buildList {
                val arr = root.optJSONArray("records") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MaintenanceRecord(
                            id = o.optString("id"),
                            vehicleId = o.optString("vehicleId"),
                            date = o.optString("date"),
                            mileage = o.optInt("mileage", 0),
                            oilBrand = o.optString("oilBrand", ""),
                            oilType = o.optString("oilType", ""),
                            viscosity = o.optString("viscosity", ""),
                            filterReplaced = o.optBoolean("filterReplaced", true),
                            cost = if (o.has("cost") && !o.isNull("cost")) o.optDouble("cost") else null,
                            garage = o.optString("garage", ""),
                            notes = o.optString("notes", ""),
                        )
                    )
                }
            }
            val rem = root.optJSONObject("reminders")
            val reminders = ReminderSettings(
                kmFirst = rem?.optInt("kmFirst", 1000) ?: 1000,
                kmSecond = rem?.optInt("kmSecond", 500) ?: 500,
                daysBefore = rem?.optInt("daysBefore", 30) ?: 30,
                localEnabled = rem?.optBoolean("localEnabled", true) ?: true,
                mileagePrompts = rem?.optBoolean("mileagePrompts", false) ?: false,
            )
            val state = AppState(
                vehicles = vehicles,
                records = records,
                selectedVehicleId = root.optString("selectedVehicleId").takeIf { it.isNotBlank() },
                reminders = reminders,
                theme = runCatching { ThemeMode.valueOf(root.optString("theme")) }.getOrDefault(ThemeMode.DARK),
                language = runCatching { AppLanguage.valueOf(root.optString("language")) }.getOrDefault(AppLanguage.FR),
                currency = root.optString("currency", "TND"),
                onboardingDone = root.optBoolean("onboardingDone", false),
                disabledReminderVehicleIds = root.optJSONArray("disabledReminderVehicleIds")?.let { ids ->
                    (0 until ids.length()).map { ids.optString(it) }.filter { id -> vehicles.any { it.id == id } }.toSet()
                } ?: emptySet(),
                schemaVersion = root.optInt("schemaVersion", 1),
            )
            com.vidangereminder.app.domain.Validation.state(state)
            return state
    }

    fun encode(state: AppState): String {
        val root = JSONObject().apply {
            put("schemaVersion", com.vidangereminder.app.model.CURRENT_SCHEMA_VERSION)
            put("vehicles", JSONArray().apply {
                state.vehicles.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("name", v.name)
                        put("brand", v.brand)
                        put("model", v.model)
                        put("year", v.year)
                        put("fuel", v.fuel.name)
                        put("initialMileage", v.initialMileage)
                        put("currentMileage", v.currentMileage)
                        put("registration", v.registration)
                        put("kmInterval", v.kmInterval)
                        put("monthInterval", v.monthInterval)
                        put("oilType", v.oilType)
                        put("createdAt", v.createdAt)
                    })
                }
            })
            put("records", JSONArray().apply {
                state.records.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("vehicleId", r.vehicleId)
                        put("date", r.date)
                        put("mileage", r.mileage)
                        put("oilBrand", r.oilBrand)
                        put("oilType", r.oilType)
                        put("viscosity", r.viscosity)
                        put("filterReplaced", r.filterReplaced)
                        put("cost", r.cost ?: JSONObject.NULL)
                        put("garage", r.garage)
                        put("notes", r.notes)
                    })
                }
            })
            put("selectedVehicleId", state.selectedVehicleId ?: "")
            put("reminders", JSONObject().apply {
                put("kmFirst", state.reminders.kmFirst)
                put("kmSecond", state.reminders.kmSecond)
                put("daysBefore", state.reminders.daysBefore)
                put("localEnabled", state.reminders.localEnabled)
                put("mileagePrompts", state.reminders.mileagePrompts)
            })
            put("theme", state.theme.name)
            put("language", state.language.name)
            put("currency", state.currency)
            put("onboardingDone", state.onboardingDone)
            put("disabledReminderVehicleIds", JSONArray(state.disabledReminderVehicleIds.toList()))
        }
        return root.toString()
    }

    fun saveState(state: AppState) = synchronized(lock) {
        check(!storageUnavailable) { "Local data could not be read. Existing files have been preserved." }
        com.vidangereminder.app.domain.Validation.state(state)
        store(stateFile).write(JSONObject(encode(state)).put("_owner", activeOwner ?: "").toString())
    }

    private fun profileFile(owner: String?) = File(directory, "profile_" + (owner ?: "guest").replace(Regex("[^a-zA-Z0-9-]"), "") + ".json")

    fun switchProfile(owner: String?, replacement: AppState? = null): AppState = synchronized(lock) {
        val previousOwner = activeOwner
        val previous = loadState()
        store(profileFile(previousOwner)).write(encode(previous))
        val next = replacement ?: runCatching { decode(read(profileFile(owner))) }.getOrElse {
            runCatching { decode(read(File(profileFile(owner).path + ".bak"))) }.getOrDefault(AppState())
        }
        activeOwner = owner
        try { saveState(next) } catch (e: Exception) { activeOwner = previousOwner; throw e }
        next
    }

    fun recoveryFile(backup: Boolean): String = synchronized(lock) {
        val file = if (backup) File(stateFile.path + ".bak") else stateFile
        runCatching { read(file) }.getOrElse { runCatching { file.readText() }.getOrDefault("") }
    }

    fun recoverFromBackup(text: String): AppState = synchronized(lock) {
        check(storageUnavailable)
        val restored = decode(text)
        val stamp = System.currentTimeMillis()
        listOf(stateFile, File(stateFile.path + ".bak")).filter { it.exists() }.forEachIndexed { index, file ->
            file.copyTo(File(directory, "recovery_preserved_${stamp}_$index.json"), overwrite = false)
        }
        val previousOwner = activeOwner
        activeOwner = null
        storageUnavailable = false
        try {
            saveState(restored)
        } catch (error: Exception) {
            activeOwner = previousOwner
            storageUnavailable = true
            throw error
        }
        restored
    }

    fun exportState(state: AppState): String = encode(state)

    fun archiveBeforeCloudMigration(state: AppState) = synchronized(lock) {
        val archive = File(directory, "vidange_local_before_cloud_${System.currentTimeMillis()}.json")
        store(archive).write(JSONObject(encode(state)).put("_owner", activeOwner ?: "").toString())
    }

    /** Remove only this account's app-managed copies after server deletion. */
    fun purgeAccountFiles(owner: String) = synchronized(lock) {
        require(activeOwner != owner) { "Switch away from the account before removing its files" }
        val profile = profileFile(owner)
        val files = mutableListOf(profile, File(profile.path + ".bak"), File(profile.path + ".tmp"), File(stateFile.path + ".bak"))
        directory.listFiles().orEmpty().filter { it.name.startsWith("vidange_local_before_cloud_") }.forEach { file ->
            val archivedOwner = runCatching { JSONObject(read(file)).optString("_owner") }.getOrNull()
            if (archivedOwner == owner) files += file
        }
        files.filter { it.exists() }.forEach { check(it.delete()) { "Could not remove a local account copy" } }
    }

    fun deliveredKeys(): Set<String> = synchronized(lock) {
        val file = File(directory, "delivered_reminders_v2.json")
        val text = if(file.exists()) read(file) else return@synchronized emptySet()
        val arr = try { JSONArray(text) } catch (e: Exception) {
            val backup = File(file.path + ".bak")
            if (!backup.exists()) throw e
            JSONArray(read(backup))
        }
        (0 until arr.length()).map { arr.getString(it) }.toSet()
    }

    fun markDelivered(key: String) = synchronized(lock) {
        val keys = deliveredKeys() + key
        store(File(directory, "delivered_reminders_v2.json")).write(JSONArray(keys.toList()).toString())
    }

    fun loadScheduledIds(): Set<Int> {
        return try {
            if (!ledgerFile.exists()) return emptySet()
            val arr = JSONArray(read(ledgerFile))
            buildSet {
                for (i in 0 until arr.length()) add(arr.getInt(i))
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun saveScheduledIds(ids: Set<Int>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        synchronized(lock) { store(ledgerFile).write(arr.toString()) }
    }
}
