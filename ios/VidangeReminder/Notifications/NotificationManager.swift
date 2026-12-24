import Foundation
import UserNotifications

final class VidangeNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = VidangeNotificationDelegate()
    private static let pendingKey = "vidange.pending.notification.vehicle"

    static func takeVehicle() -> String? {
        let defaults = UserDefaults.standard
        let id = defaults.string(forKey: pendingKey)
        defaults.removeObject(forKey: pendingKey)
        return id
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .sound, .badge])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        if let id = response.notification.request.content.userInfo["vehicleId"] as? String {
            UserDefaults.standard.set(id, forKey: Self.pendingKey)
            DispatchQueue.main.async {
                NotificationCenter.default.post(name: .vidangeReminderOpened, object: nil)
            }
        }
        completionHandler()
    }
}

extension Notification.Name {
    static let vidangeReminderOpened = Notification.Name("VidangeReminderOpened")
}

@MainActor
enum NotificationManager {
    private static let appTag = "vidange-reminder."
    private static let deliveredKey = "vidange.delivered.reminders"
    private static let scheduledKey = "vidange.scheduled.reminders"
    private static var revision = 0

    static func requestPermission() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func reconcile(state: AppState) {
        revision += 1
        let current = revision
        Task { @MainActor in
            let center = UNUserNotificationCenter.current()
            let delivered = await center.deliveredNotifications()
            var keys = UserDefaults.standard.stringArray(forKey: deliveredKey) ?? []
            for notification in delivered where notification.request.identifier.hasPrefix(appTag) {
                let key = String(notification.request.identifier.dropFirst(appTag.count))
                if !keys.contains(key) { keys.append(key) }
            }
            guard current == revision else { return }
            let pending = await center.pendingNotificationRequests()
            guard current == revision else { return }
            // A one-shot request that has disappeared after its fire time is
            // treated as consumed, including when the user dismissed it.
            var scheduled = UserDefaults.standard.dictionary(forKey: scheduledKey) as? [String: Double] ?? [:]
            let pendingIds = Set(pending.map(\.identifier))
            let now = Date().timeIntervalSince1970
            for (key, fireTime) in scheduled where fireTime <= now && !pendingIds.contains(appTag + key) {
                if !keys.contains(key) { keys.append(key) }
                scheduled.removeValue(forKey: key)
            }
            UserDefaults.standard.set(Array(keys.suffix(300)), forKey: deliveredKey)
            center.removePendingNotificationRequests(withIdentifiers: pending.filter { $0.identifier.hasPrefix(appTag) }.map(\.identifier))
            let settings = await center.notificationSettings()
            guard current == revision, state.reminders.localEnabled,
                  settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional else { return }
            let deliveredKeys = Set(keys)
            let plans = await Task.detached(priority: .utility) {
                LocalReminderPlanner.plan(state: state, delivered: deliveredKeys)
            }.value
            guard current == revision else { return }
            scheduled = [:]
            for plan in plans {
                guard current == revision, let vehicle = state.vehicles.first(where: { $0.id == plan.vehicleId }) else { return }
                let content = UNMutableNotificationContent()
                let title: String
                switch plan.kind {
                case .kmFirst, .kmSecond, .dateApproaching:
                    title = state.language.text("Vidange bientôt", "Oil change coming up", "اقترب موعد تغيير الزيت")
                case .kmDue, .dateDue:
                    title = state.language.text("Vidange à effectuer", "Oil change due", "حان موعد تغيير الزيت")
                case .overdue:
                    title = state.language.text("Vidange en retard", "Oil change overdue", "تغيير الزيت متأخر")
                case .mileageCheck:
                    title = state.language.text("Mettre à jour le kilométrage", "Update mileage", "تحديث المسافة")
                }
                content.title = title
                content.body = plan.threshold > 0 && (plan.kind == .kmFirst || plan.kind == .kmSecond)
                    ? "\(vehicle.name) — \(plan.threshold) km" : "\(vehicle.name) — \(title)"
                content.sound = .default
                content.userInfo = ["vehicleId": vehicle.id, "reminderKey": plan.key]
                let delay = plan.fireDate.timeIntervalSinceNow
                let trigger: UNNotificationTrigger
                if plan.kind == .mileageCheck {
                    var calendar = MaintenanceCalculator.calendar
                    calendar.timeZone = .current
                    var components = DateComponents()
                    components.calendar = calendar
                    components.timeZone = calendar.timeZone
                    components.weekday = 2
                    components.hour = 9
                    components.minute = 0
                    trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: true)
                } else if delay < 60 {
                    trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, delay), repeats: false)
                } else {
                    var calendar = MaintenanceCalculator.calendar
                    calendar.timeZone = .current
                    var components = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: plan.fireDate)
                    components.calendar = calendar
                    components.timeZone = calendar.timeZone
                    trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
                }
                do {
                    try await center.add(UNNotificationRequest(identifier: appTag + plan.key, content: content, trigger: trigger))
                    guard current == revision else { return }
                    if plan.kind != .mileageCheck { scheduled[plan.key] = plan.fireDate.timeIntervalSince1970 }
                } catch {
                    continue
                }
            }
            if current == revision { UserDefaults.standard.set(scheduled, forKey: scheduledKey) }
        }
    }
}
