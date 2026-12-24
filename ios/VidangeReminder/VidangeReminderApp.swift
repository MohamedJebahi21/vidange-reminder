import SwiftUI
import UserNotifications

@main
@MainActor
struct VidangeReminderApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var store = AppStore()

    init() {
        CloudBackgroundSync.register()
        UNUserNotificationCenter.current().delegate = VidangeNotificationDelegate.shared
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .environmentObject(store.cloud!)
                .onOpenURL { store.cloud.receiveAuthLink($0) }
                .onChange(of: scenePhase) { phase in
                    if phase == .active { store.cloud.syncNow() }
                    if phase == .background { CloudBackgroundSync.schedule() }
                }
                .preferredColorScheme(store.state.theme == .system ? nil : (store.state.theme == .dark ? .dark : .light))
                .environment(\.layoutDirection, store.state.language == .ar ? .rightToLeft : .leftToRight)
                .environment(\.locale, Locale(identifier: store.state.language.localeIdentifier))
        }
    }
}
