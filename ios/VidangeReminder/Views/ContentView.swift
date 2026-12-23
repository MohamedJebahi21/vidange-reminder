import SwiftUI

struct ContentView: View {
    @EnvironmentObject private var cloud: CloudAccountStore
    @State private var showAccount = false
    @EnvironmentObject private var store: AppStore
    @State private var showAddVehicle = false
    @State private var showAddRecord = false
    @State private var showMileage = false
    @State private var editingVehicle: Vehicle?
    @State private var editingRecord: MaintenanceRecord?
    @State private var tab = 0

    private var selectedVehicle: Vehicle? {
        store.state.vehicles.first(where: { $0.id == store.state.selectedVehicleId }) ?? store.state.vehicles.first
    }

    var body: some View {
        Group {
        if store.storageUnavailable {
            Text(label("Les données locales n’ont pas pu être lues. Les fichiers existants ont été conservés. Fermez puis rouvrez l’application pour réessayer.", "Local data could not be read. Existing files have been preserved. Close and reopen the app to retry.", "تعذرت قراءة البيانات المحلية. تم الاحتفاظ بالملفات الموجودة. أغلق التطبيق وافتحه للمحاولة مجددًا."))
                .padding(24)
        } else if !store.state.onboardingDone && store.state.vehicles.isEmpty {
            OnboardingView(onStart: { showAddVehicle = true }, onAccount: { showAccount = true })
                .sheet(isPresented: $showAccount) { NavigationStack { CloudAccountView() } }
                .onChange(of: cloud.recovery) { value in if value { showAccount = true } }
                .sheet(isPresented: $showAddVehicle) {
                    VehicleFormSheet(existing: nil)
                }
        } else {
            TabView(selection: $tab) {
                DashboardView(
                    vehicle: selectedVehicle,
                    onAddVehicle: { editingVehicle = nil; showAddVehicle = true },
                    onAddRecord: { editingRecord = nil; showAddRecord = true },
                    onUpdateMileage: { showMileage = true },
                    onSelectVehicle: { id in store.update { $0.selectedVehicleId = id } }
                )
                .tabItem { Label(label("Accueil", "Home", "الرئيسية"), systemImage: "house.fill") }
                .tag(0)

                VehiclesView(onAdd: { editingVehicle = nil; showAddVehicle = true }, onEdit: { editingVehicle = $0; showAddVehicle = true })
                    .tabItem { Label(label("Véhicules", "Vehicles", "السيارات"), systemImage: "car.fill") }
                    .tag(1)

                HistoryView(onAdd: { editingRecord = nil; showAddRecord = true }, onEdit: { editingRecord = $0; showAddRecord = true })
                    .tabItem { Label(label("Historique", "History", "السجل"), systemImage: "clock.arrow.circlepath") }
                    .tag(2)

                SettingsView()
                    .tabItem { Label(label("Réglages", "Settings", "الإعدادات"), systemImage: "gearshape.fill") }
                    .tag(3)
            }
            .tint(store.state.theme == .dark ? .vrAccent : .vrAccentDark)
            .sheet(isPresented: $showAccount) { NavigationStack { CloudAccountView() } }
            .onChange(of: cloud.recovery) { value in if value { showAccount = true } }
            .sheet(isPresented: $showAddVehicle) {
                VehicleFormSheet(existing: editingVehicle)
            }
            .sheet(isPresented: $showAddRecord) {
                if let vehicle = editingRecord.flatMap({ record in store.state.vehicles.first { $0.id == record.vehicleId } }) ?? selectedVehicle {
                    RecordFormSheet(vehicle: vehicle, existing: editingRecord)
                }
            }
            .sheet(isPresented: $showMileage) {
                if let vehicle = selectedVehicle {
                    MileageSheet(vehicle: vehicle)
                }
            }
        }
        }
        .onAppear { openPendingReminder() }
        .onReceive(NotificationCenter.default.publisher(for: .vidangeReminderOpened)) { _ in openPendingReminder() }
        .alert(label("Enregistrement impossible", "Unable to save", "تعذر الحفظ"),
               isPresented: Binding(get: { store.error == "save_failed" || store.error == "storage_failed" }, set: { if !$0 { store.clearError() } })) {
            Button(label("OK", "OK", "موافق")) { store.clearError() }
        } message: {
            if store.error == "storage_failed" {
                Text(label("Les données locales n’ont pas pu être lues. Les fichiers existants ont été conservés.", "Local data could not be read. Existing files have been preserved.", "تعذرت قراءة البيانات المحلية. تم الاحتفاظ بالملفات الموجودة."))
            }
        }
    }

    private func openPendingReminder() {
        guard let id = VidangeNotificationDelegate.takeVehicle(),
              store.state.vehicles.contains(where: { $0.id == id }) else { return }
        store.update { $0.selectedVehicleId = id }
        showAddVehicle = false
        showAddRecord = false
        showMileage = false
        showAccount = false
        tab = 0
    }

    private func label(_ fr: String, _ en: String, _ ar: String) -> String {
        switch store.state.language {
        case .fr: return fr
        case .en: return en
        case .ar: return ar
        }
    }
}
