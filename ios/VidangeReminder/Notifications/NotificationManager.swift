import Foundation
import UserNotifications

final class VidangeNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = VidangeNotificationDelegate()

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .sound, .badge])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler completionHandler: @escaping () -> Void) {
        NotificationCenter.default.post(name: .vidangeReminderOpened, object: nil, userInfo: response.notification.request.content.userInfo)
        completionHandler()
    }
}

extension Notification.Name {
    static let vidangeReminderOpened = Notification.Name("VidangeReminderOpened")
}

enum NotificationManager {
    private static let appTag = "vidange-reminder"
    private static let deliveredKey = "vidange.delivered.reminders"
    private static let maxPending = 60

    static func requestPermission() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func reconcile(state: AppState) {
        let center = UNUserNotificationCenter.current()
        syncDelivered(center: center) {
            center.getPendingNotificationRequests { requests in
                let owned = requests.filter { $0.identifier.hasPrefix("\(appTag).") }.map(\.identifier)
                center.removePendingNotificationRequests(withIdentifiers: owned)
                guard state.reminders.localEnabled else { return }
                center.getNotificationSettings { settings in
                    guard settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional else { return }
                    schedule(state: state, center: center)
                }
            }
        }
    }

    private static func syncDelivered(center: UNUserNotificationCenter, completion: @escaping () -> Void) {
        center.getDeliveredNotifications { notifications in
            var delivered = UserDefaults.standard.stringArray(forKey: deliveredKey) ?? []
            for notification in notifications where notification.request.identifier.hasPrefix("\(appTag).") {
                let key = String(notification.request.identifier.dropFirst(appTag.count + 1))
                if !delivered.contains(key) { delivered.append(key) }
            }
            UserDefaults.standard.set(Array(delivered.suffix(300)), forKey: deliveredKey)
            completion()
        }
    }

    private static func schedule(state: AppState, center: UNUserNotificationCenter) {
        let now = Date()
        let first = max(0, max(state.reminders.kmFirst, state.reminders.kmSecond))
        let second = max(0, min(state.reminders.kmFirst, state.reminders.kmSecond))
        let daysBefore = max(0, state.reminders.daysBefore)
        var count = 0
        let delivered = Set(UserDefaults.standard.stringArray(forKey: deliveredKey) ?? [])

        for vehicle in state.vehicles where vehicle.fuel != .electric && vehicle.kmInterval > 0 && vehicle.monthInterval > 0 {
            if count >= maxPending { break }
            let summary = MaintenanceCalculator.summary(for: vehicle, records: state.records, now: now, kmFirstThreshold: first, daysBeforeThreshold: daysBefore)
            let cycle = "\(summary.latest?.id ?? vehicle.createdAt.timeIntervalSince1970)|\(summary.latest?.date.timeIntervalSince1970 ?? 0)|\(summary.latest?.mileage ?? vehicle.initialMileage)|\(vehicle.kmInterval)|\(vehicle.monthInterval)"
            let titleApproaching = state.language == .fr ? "Vidange bientôt" : (state.language == .ar ? "اقترب موعد تغيير الزيت" : "Oil change coming up")
            let titleDue = state.language == .fr ? "Vidange à effectuer" : (state.language == .ar ? "حان موعد تغيير الزيت" : "Oil change due")
            let titleOverdue = state.language == .fr ? "Vidange en retard" : (state.language == .ar ? "تغيير الزيت متأخر" : "Oil change overdue")

            func enqueue(kind: String, threshold: Int = 0, title: String, body: String, at date: Date) {
                guard count < maxPending else { return }
                let key = "\(vehicle.id)|\(cycle)|\(kind)|\(threshold)"
                guard !delivered.contains(key) else { return }
                let fireDate = max(date, now.addingTimeInterval(3))
                let content = UNMutableNotificationContent()
                content.title = title
                content.body = body
                content.sound = .default
                content.userInfo = ["vehicleId": vehicle.id, "reminderKey": key]
                let calendar = Calendar(identifier: .gregorian)
                let comps = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: fireDate)
                let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
                center.add(UNNotificationRequest(identifier: "\(appTag).\(key)", content: content, trigger: trigger))
                count += 1
            }

            if summary.remainingKm <= 0 || summary.nextDate <= now {
                enqueue(kind: "overdue", title: titleOverdue, body: "\(vehicle.name) — \(titleOverdue)", at: now.addingTimeInterval(5))
            } else {
                if first > 0 && summary.remainingKm <= first { enqueue(kind: "km", threshold: first, title: titleApproaching, body: "\(vehicle.name) — \(first) km", at: now.addingTimeInterval(5)) }
                if second > 0 && second != first && summary.remainingKm <= second { enqueue(kind: "km", threshold: second, title: titleApproaching, body: "\(vehicle.name) — \(second) km", at: now.addingTimeInterval(8)) }
                if daysBefore > 0 {
                    let approDate = Calendar.current.date(byAdding: .day, value: -daysBefore, to: summary.nextDate) ?? summary.nextDate
                    enqueue(kind: "date-approaching", threshold: daysBefore, title: titleApproaching, body: "\(vehicle.name) — \(titleApproaching)", at: approDate)
                }
                enqueue(kind: "date-due", title: titleDue, body: "\(vehicle.name) — \(titleDue)", at: summary.nextDate)
                let overdueDate = Calendar.current.date(byAdding: .day, value: 1, to: summary.nextDate) ?? summary.nextDate
                enqueue(kind: "overdue", title: titleOverdue, body: "\(vehicle.name) — \(titleOverdue)", at: overdueDate)
            }
        }
    }
}
