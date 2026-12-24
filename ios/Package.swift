// swift-tools-version: 5.9
import PackageDescription

// Pure sync/auth tests runnable with 'swift test' on macOS. The app remains an Xcode target.
let package = Package(
    name: "VidangeCloudCore",
    platforms: [.macOS(.v13), .iOS(.v16)],
    products: [.library(name: "VidangeCloudCore", targets: ["VidangeCloudCore"])],
    targets: [
        .target(name: "VidangeCloudCore", path: "VidangeReminder", exclude: ["Assets.xcassets", "Views", "Theme", "Notifications", "Info.plist", "VidangeReminderApp.swift", "Data/AppStore.swift", "Data/CloudAccountStore.swift", "Data/BackgroundSync.swift"],
            sources: ["Models/Models.swift", "Domain/MaintenanceCalculator.swift", "Data/CloudModels.swift", "Data/CloudSyncEngine.swift", "Data/SupabaseClient.swift", "Data/SupabaseConfig.swift"]),
        .testTarget(name: "VidangeCloudCoreTests", dependencies: ["VidangeCloudCore"], path: "Tests", resources: [.copy("Fixtures")])
    ]
)
