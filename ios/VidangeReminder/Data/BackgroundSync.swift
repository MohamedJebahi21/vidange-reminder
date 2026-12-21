import BackgroundTasks
import Foundation

@MainActor
enum CloudBackgroundSync {
    static let identifier = "com.vidangereminder.app.cloud-sync"
    static weak var store: AppStore?

    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: identifier, using: nil) { backgroundTask in
            let operation = Task { @MainActor in
                // Reuse the foreground journal if it exists; otherwise create the normal local store.
                let active = CloudBackgroundSync.store ?? AppStore()
                let success = await active.cloud.refreshInBackground()
                CloudBackgroundSync.schedule()
                backgroundTask.setTaskCompleted(success: success)
            }
            backgroundTask.expirationHandler = { operation.cancel() }
        }
    }

    static func schedule() {
        guard SupabaseConfig.isConfigured else { return }
        let request = BGProcessingTaskRequest(identifier: identifier)
        request.requiresNetworkConnectivity = true
        request.requiresExternalPower = false
        request.earliestBeginDate = Date(timeIntervalSinceNow: 60)
        // iOS controls execution timing. Foreground network monitoring is the immediate path.
        try? BGTaskScheduler.shared.submit(request)
    }
}
