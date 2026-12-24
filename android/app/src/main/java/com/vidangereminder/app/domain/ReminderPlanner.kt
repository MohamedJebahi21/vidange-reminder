package com.vidangereminder.app.domain

import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.PlannedReminder
import com.vidangereminder.app.model.ReminderKind
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object ReminderPlanner {
    const val CHANNEL_ID = "maintenance-reminders"
    const val MAX_PENDING_ALARMS = 60

    fun stableId(value: String): Int {
        var hash = 2166136261u.toInt()
        for (ch in value) {
            hash = (hash xor ch.code) * 16777619
        }
        val unsigned = hash.toLong() and 0xFFFFFFFFL
        return (1_000_000_000L + (unsigned % 1_100_000_000L)).toInt()
    }

    private fun formatMessage(
        language: AppLanguage,
        kind: ReminderKind,
        vehicleName: String,
        threshold: Int,
    ): Pair<String, String> {
        val locale = when (language) {
            AppLanguage.FR -> Locale.FRENCH
            AppLanguage.EN -> Locale.ENGLISH
            AppLanguage.AR -> Locale.forLanguageTag("ar-TN")
        }
        val number = NumberFormat.getNumberInstance(locale).format(threshold)
        val title = when (language) {
            AppLanguage.FR -> when (kind) {
                ReminderKind.KM_FIRST, ReminderKind.KM_SECOND, ReminderKind.DATE_APPROACHING -> "Vidange bientôt"
                ReminderKind.KM_DUE, ReminderKind.DATE_DUE -> "Vidange à effectuer"
                ReminderKind.OVERDUE -> "Vidange en retard"
                ReminderKind.MILEAGE_CHECK -> "Mettre à jour le kilométrage"
            }
            AppLanguage.EN -> when (kind) {
                ReminderKind.KM_FIRST, ReminderKind.KM_SECOND, ReminderKind.DATE_APPROACHING -> "Oil change coming up"
                ReminderKind.KM_DUE, ReminderKind.DATE_DUE -> "Oil change due"
                ReminderKind.OVERDUE -> "Oil change overdue"
                ReminderKind.MILEAGE_CHECK -> "Update mileage"
            }
            AppLanguage.AR -> when (kind) {
                ReminderKind.KM_FIRST, ReminderKind.KM_SECOND, ReminderKind.DATE_APPROACHING -> "اقترب موعد تغيير الزيت"
                ReminderKind.KM_DUE, ReminderKind.DATE_DUE -> "حان موعد تغيير الزيت"
                ReminderKind.OVERDUE -> "تغيير الزيت متأخر"
                ReminderKind.MILEAGE_CHECK -> "تحديث المسافة"
            }
        }
        val body = if (kind == ReminderKind.KM_FIRST || kind == ReminderKind.KM_SECOND) {
            when (language) {
                AppLanguage.FR -> "$vehicleName : seuil de rappel de $number km atteint."
                AppLanguage.EN -> "$vehicleName: the $number km reminder threshold has been reached."
                AppLanguage.AR -> "$vehicleName: تم بلوغ حد التذكير $number كم."
            }
        } else {
            "$vehicleName — $title"
        }
        return title to body
    }

    fun planReminders(
        state: AppState,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        deliveredKeys: Set<String> = emptySet(),
    ): List<PlannedReminder> {
        if (!state.reminders.localEnabled) return emptyList()
        val first = max(0, max(state.reminders.kmFirst, state.reminders.kmSecond))
        val second = max(0, min(state.reminders.kmFirst, state.reminders.kmSecond))
        val days = max(0, state.reminders.daysBefore)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()

        val plans = mutableListOf<PlannedReminder>()
        fun toMillis(date: LocalDate): Long =
            date.atTime(LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli()

        val recordsByVehicle = state.records.groupBy { it.vehicleId }
        for (vehicle in state.vehicles) {
            if (vehicle.id in state.disabledReminderVehicleIds) continue
            if (vehicle.fuel == com.vidangereminder.app.model.FuelType.ELECTRIC) continue
            if (vehicle.kmInterval <= 0 || vehicle.monthInterval <= 0) continue
            val summary = MaintenanceCalculator.getSummary(
                vehicle = vehicle,
                records = recordsByVehicle[vehicle.id].orEmpty(),
                today = today,
                kmFirstThreshold = first,
                daysBeforeThreshold = days,
            )
            val cycle = listOf(
                summary.latest?.id ?: vehicle.createdAt,
                summary.latest?.date ?: "",
                summary.latest?.mileage ?: vehicle.initialMileage,
                vehicle.kmInterval,
                vehicle.monthInterval,
            ).joinToString("|")

            fun add(kind: ReminderKind, targetMillis: Long, threshold: Int = 0) {
                val settingsKey = when (kind) {
                    ReminderKind.KM_FIRST, ReminderKind.KM_SECOND -> threshold.toString()
                    ReminderKind.DATE_APPROACHING -> days.toString()
                    ReminderKind.MILEAGE_CHECK -> threshold.toString()
                    else -> ""
                }
                val key = "${vehicle.id}:$cycle:${kind.name}:$settingsKey"
                if (key in deliveredKeys) return
                val id = stableId(key)
                val (title, body) = formatMessage(state.language, kind, vehicle.name, threshold)
                plans += PlannedReminder(
                    id = id,
                    key = key,
                    title = title,
                    body = body,
                    triggerAtMillis = max(targetMillis, nowMillis + 2_000L),
                    vehicleId = vehicle.id,
                    cycle = cycle,
                    kind = kind,
                )
            }

            val tomorrowMillis = toMillis(today.plusDays(1))
            if (state.reminders.mileagePrompts) {
                var monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                if (toMillis(monday) <= nowMillis) monday = monday.plusWeeks(1)
                add(ReminderKind.MILEAGE_CHECK, toMillis(monday), monday.toEpochDay().toInt())
            }
            val dateOverdue = summary.nextDate.plusDays(1)
            val dateOverdueMillis = toMillis(dateOverdue)
            val dateDueMillis = toMillis(summary.nextDate)

            when {
                summary.remainingKm < 0 || !dateOverdue.isAfter(today) -> {
                    add(ReminderKind.OVERDUE, nowMillis)
                }
                summary.remainingKm == 0 -> {
                    add(ReminderKind.KM_DUE, nowMillis)
                    add(ReminderKind.OVERDUE, min(tomorrowMillis, dateOverdueMillis))
                }
                !summary.nextDate.isAfter(today) -> {
                    add(ReminderKind.DATE_DUE, nowMillis)
                    add(ReminderKind.OVERDUE, dateOverdueMillis)
                }
                else -> {
                    if (first > 0 && summary.remainingKm <= first) {
                        add(ReminderKind.KM_FIRST, nowMillis, first)
                    }
                    if (second > 0 && second != first && summary.remainingKm <= second) {
                        add(ReminderKind.KM_SECOND, nowMillis, second)
                    }
                    if (days > 0) {
                        add(ReminderKind.DATE_APPROACHING, toMillis(summary.nextDate.minusDays(days.toLong())))
                    }
                    add(ReminderKind.DATE_DUE, dateDueMillis)
                    add(ReminderKind.OVERDUE, dateOverdueMillis)
                }
            }
        }

        val order = compareBy<PlannedReminder> { it.triggerAtMillis }.thenBy { it.id }
        val sorted = plans.sortedWith(order)
        if (sorted.size <= MAX_PENDING_ALARMS) return sorted
        // Give each vehicle its earliest reminder before filling remaining slots.
        val firstPerVehicle = sorted.distinctBy { it.vehicleId }.take(MAX_PENDING_ALARMS)
        val reserved = firstPerVehicle.mapTo(mutableSetOf()) { it.key }
        return (firstPerVehicle + sorted.filterNot { it.key in reserved }
            .take(MAX_PENDING_ALARMS - firstPerVehicle.size)).sortedWith(order)
    }
}
