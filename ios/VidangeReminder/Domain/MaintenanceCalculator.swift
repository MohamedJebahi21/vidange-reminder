import Foundation

enum MaintenanceCalculator {
    struct Forecast: Identifiable {
        var id: String { vehicle.id }
        let vehicle: Vehicle
        let summary: MaintenanceSummary
    }
    struct VehicleCosts: Identifiable {
        var id: String { vehicle.id }
        let vehicle: Vehicle
        let services: Int
        let total: Double
    }

    static func serviceQueue(state: AppState, now: Date = Date()) -> [Forecast] {
        func priority(_ status: MaintenanceStatus) -> Int {
            switch status {
            case .overdue: return 0
            case .approaching: return 1
            case .upToDate: return 2
            }
        }
        let recordsByVehicle = Dictionary(grouping: state.records, by: \.vehicleId)
        return state.vehicles.filter { $0.fuel != .electric }.map { vehicle in
            Forecast(vehicle: vehicle, summary: summary(for: vehicle, records: recordsByVehicle[vehicle.id] ?? [], now: now,
                kmFirstThreshold: state.reminders.kmFirst, daysBeforeThreshold: state.reminders.daysBefore))
        }.sorted {
            let left = (priority($0.summary.status), $0.summary.remainingDays, $0.summary.remainingKm, $0.vehicle.id)
            let right = (priority($1.summary.status), $1.summary.remainingDays, $1.summary.remainingKm, $1.vehicle.id)
            return left < right
        }
    }

    static func vehicleCosts(state: AppState) -> [VehicleCosts] {
        let recordsByVehicle = Dictionary(grouping: state.records, by: \.vehicleId)
        return state.vehicles.compactMap { vehicle in
            let records = recordsByVehicle[vehicle.id] ?? []
            guard !records.isEmpty else { return nil }
            return VehicleCosts(vehicle: vehicle, services: records.count, total: records.compactMap(\.cost).reduce(0, +))
        }.sorted { $0.total == $1.total ? $0.vehicle.id < $1.vehicle.id : $0.total > $1.total }
    }
    struct MonthlyCost: Identifiable {
        var id: Date { month }
        let month: Date
        let amount: Double
    }

    static func monthlyCosts(records: [MaintenanceRecord], now: Date = Date()) -> [MonthlyCost] {
        let calendar = Self.calendar
        let current = calendar.dateInterval(of: .month, for: now)?.start ?? now
        var totals: [Date: Double] = [:]
        for record in records {
            guard let cost = record.cost, let month = calendar.dateInterval(of: .month, for: record.date)?.start else { continue }
            totals[month, default: 0] += cost
        }
        return (0..<6).reversed().compactMap { offset in
            guard let month = calendar.date(byAdding: .month, value: -offset, to: current) else { return nil }
            return MonthlyCost(month: month, amount: totals[month, default: 0])
        }
    }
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

    static func serviceReport(vehicle: Vehicle, state: AppState) -> String {
        func label(_ fr: String, _ en: String, _ ar: String) -> String { state.language.text(fr, en, ar) }
        var lines = ["\(vehicle.name) · \(vehicle.brand) \(vehicle.model) (\(vehicle.year))",
            "\(label("Kilométrage", "Mileage", "المسافة")): \(vehicle.currentMileage) km"]
        if vehicle.fuel != .electric {
            let next = summary(for: vehicle, records: state.records)
            lines.append("\(label("Prochaine vidange", "Next oil change", "تغيير الزيت القادم")): \(CalendarDay.string(from: next.nextDate)) · \(next.nextMileage) km")
        }
        lines.append(label("Historique", "Service history", "سجل الصيانة"))
        for record in state.records.filter({ $0.vehicleId == vehicle.id }).sorted(by: { $0.date > $1.date }) {
            var line = "\(CalendarDay.string(from: record.date)) · \(record.mileage) km"
            if !record.oilType.isEmpty { line += " · \(record.oilType)" }
            if let cost = record.cost { line += " · \(cost) \(state.currency)" }
            lines.append(line)
        }
        return lines.joined(separator: "\n")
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

struct LocalReminderPlan: Equatable {
    enum Kind: String { case kmFirst, kmSecond, kmDue, dateApproaching, dateDue, overdue, mileageCheck }
    let key: String
    let vehicleId: String
    let kind: Kind
    let threshold: Int
    let fireDate: Date
}

enum LocalReminderPlanner {
    static let limit = 60

    static func plan(state: AppState, now: Date = Date(), calendar: Calendar = MaintenanceCalculator.calendar,
                     delivered: Set<String> = []) -> [LocalReminderPlan] {
        guard state.reminders.localEnabled else { return [] }
        let first = max(0, max(state.reminders.kmFirst, state.reminders.kmSecond))
        let second = max(0, min(state.reminders.kmFirst, state.reminders.kmSecond))
        let days = max(0, state.reminders.daysBefore)
        let today = calendar.startOfDay(for: now)
        func atNine(_ day: Date) -> Date {
            calendar.date(bySettingHour: 9, minute: 0, second: 0, of: day) ?? day
        }
        func addingDays(_ count: Int, to day: Date) -> Date {
            calendar.date(byAdding: .day, value: count, to: day) ?? day
        }
        var plans: [LocalReminderPlan] = []
        let recordsByVehicle = Dictionary(grouping: state.records, by: \.vehicleId)
        for vehicle in state.vehicles where vehicle.fuel != .electric && vehicle.kmInterval > 0 && vehicle.monthInterval > 0 &&
            !(state.disabledReminderVehicleIds?.contains(vehicle.id) ?? false) {
            let summary = MaintenanceCalculator.summary(for: vehicle, records: recordsByVehicle[vehicle.id] ?? [], now: now,
                kmFirstThreshold: first, daysBeforeThreshold: days)
            let cycle = [summary.latest?.id ?? CalendarDay.string(from: vehicle.createdAt),
                summary.latest.map { CalendarDay.string(from: $0.date) } ?? "",
                String(summary.latest?.mileage ?? vehicle.initialMileage),
                String(vehicle.kmInterval), String(vehicle.monthInterval)].joined(separator: "|")
            func add(_ kind: LocalReminderPlan.Kind, _ date: Date, _ threshold: Int = 0) {
                let key = "\(vehicle.id)|\(cycle)|\(kind.rawValue)|\(threshold)"
                guard kind == .mileageCheck || !delivered.contains(key) else { return }
                plans.append(LocalReminderPlan(key: key, vehicleId: vehicle.id, kind: kind, threshold: threshold,
                    fireDate: max(date, now.addingTimeInterval(2))))
            }
            if state.reminders.mileagePrompts == true {
                let weekday = calendar.component(.weekday, from: today)
                let daysUntilMonday = (2 - weekday + 7) % 7
                var monday = addingDays(daysUntilMonday, to: today)
                if atNine(monday) <= now { monday = addingDays(7, to: monday) }
                add(.mileageCheck, atNine(monday))
            }
            let due = calendar.startOfDay(for: summary.nextDate)
            let overdue = addingDays(1, to: due)
            if summary.remainingKm < 0 || overdue <= today {
                add(.overdue, now)
            } else if summary.remainingKm == 0 {
                add(.kmDue, now)
                add(.overdue, min(atNine(addingDays(1, to: today)), atNine(overdue)))
            } else if due <= today {
                add(.dateDue, now)
                add(.overdue, atNine(overdue))
            } else {
                if first > 0 && summary.remainingKm <= first { add(.kmFirst, now, first) }
                if second > 0 && second != first && summary.remainingKm <= second { add(.kmSecond, now, second) }
                if days > 0 { add(.dateApproaching, atNine(addingDays(-days, to: due)), days) }
                add(.dateDue, atNine(due))
                add(.overdue, atNine(overdue))
            }
        }
        func ordered(_ lhs: LocalReminderPlan, _ rhs: LocalReminderPlan) -> Bool {
            lhs.fireDate == rhs.fireDate ? lhs.key < rhs.key : lhs.fireDate < rhs.fireDate
        }
        let sorted = plans.sorted(by: ordered)
        guard sorted.count > limit else { return sorted }
        var vehicles = Set<String>()
        let reservedPlans = Array(sorted.filter { vehicles.insert($0.vehicleId).inserted }.prefix(limit))
        let reserved = Set(reservedPlans.map(\.key))
        return (reservedPlans + Array(sorted.filter { !reserved.contains($0.key) }.prefix(limit - reservedPlans.count))).sorted(by: ordered)
    }
}
