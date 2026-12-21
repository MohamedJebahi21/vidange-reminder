import Foundation

enum MaintenanceCalculator {
    // Use Gregorian calendar days, matching Android's LocalDate calculations.
    static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        return calendar
    }

    static func addCalendarMonths(to date: Date, months: Int, calendar: Calendar = MaintenanceCalculator.calendar) -> Date {
        let components = calendar.dateComponents([.year, .month, .day], from: date)
        guard let startOfMonth = calendar.date(from: DateComponents(year: components.year, month: components.month, day: 1)),
              let targetMonth = calendar.date(byAdding: .month, value: months, to: startOfMonth),
              let range = calendar.range(of: .day, in: .month, for: targetMonth)
        else { return date }
        let clampedDay = min(components.day ?? 1, range.count)
        let targetComponents = calendar.dateComponents([.year, .month], from: targetMonth)
        return calendar.date(from: DateComponents(year: targetComponents.year, month: targetComponents.month, day: clampedDay)) ?? targetMonth
    }

    static func latestRecord(for vehicleId: String, in records: [MaintenanceRecord]) -> MaintenanceRecord? {
        let calendar = Self.calendar
        return records.filter { $0.vehicleId == vehicleId }.max { lhs, rhs in
            let leftDay = calendar.startOfDay(for: lhs.date)
            let rightDay = calendar.startOfDay(for: rhs.date)
            if leftDay != rightDay { return leftDay < rightDay }
            if lhs.mileage != rhs.mileage { return lhs.mileage < rhs.mileage }
            return lhs.id < rhs.id
        }
    }

    static func summary(
        for vehicle: Vehicle,
        records: [MaintenanceRecord],
        now: Date = Date(),
        kmFirstThreshold: Int = 1000,
        daysBeforeThreshold: Int = 30
    ) -> MaintenanceSummary {
        let latest = latestRecord(for: vehicle.id, in: records)
        let baselineDate = latest?.date ?? vehicle.createdAt
        let baselineMileage = latest?.mileage ?? vehicle.initialMileage
        let nextMileage = baselineMileage + vehicle.kmInterval
        let nextDate = addCalendarMonths(to: baselineDate, months: vehicle.monthInterval)

        let remainingKm = nextMileage - vehicle.currentMileage
        let calendar = Self.calendar
        let today = calendar.startOfDay(for: now)
        let baselineDay = calendar.startOfDay(for: baselineDate)
        let dueDay = calendar.startOfDay(for: nextDate)
        let remainingDays = calendar.dateComponents([.day], from: today, to: dueDay).day ?? 0

        let kmProgress = vehicle.kmInterval > 0 ? 1.0 - (Double(remainingKm) / Double(vehicle.kmInterval)) : 1.0
        let totalDays = calendar.dateComponents([.day], from: baselineDay, to: dueDay).day ?? 0
        let elapsedDays = calendar.dateComponents([.day], from: baselineDay, to: today).day ?? 0
        let timeProgress = totalDays > 0 ? Double(elapsedDays) / Double(totalDays) : 1.0
        let progress = min(1.0, max(0.0, max(kmProgress, timeProgress)))

        let overdue = remainingKm <= 0 || dueDay <= today
        let approaching = !overdue && (remainingKm <= kmFirstThreshold || remainingDays <= daysBeforeThreshold)
        let status: MaintenanceStatus = overdue ? .overdue : (approaching ? .approaching : .upToDate)

        return MaintenanceSummary(
            latest: latest,
            nextMileage: nextMileage,
            nextDate: nextDate,
            remainingKm: remainingKm,
            remainingDays: remainingDays,
            progress: progress,
            status: status
        )
    }
}
