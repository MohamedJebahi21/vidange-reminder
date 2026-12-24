import SwiftUI

struct OnboardingView: View {
    @EnvironmentObject private var store: AppStore
    let onStart: () -> Void
    let onAccount: () -> Void

    var body: some View {
        GeometryReader { geometry in
        ScrollView {
        VStack(alignment: .leading, spacing: 24) {
            HStack(spacing: 12) {
                RoundedRectangle(cornerRadius: 12)
                    .fill(Color.vrAccent)
                    .frame(width: 40, height: 40)
                    .overlay(Image(systemName: "wrench.and.screwdriver.fill").foregroundColor(.vrOnAccent))
                Text("Vidange Reminder").font(.title3.bold())
            }
            Spacer()
            Text(store.state.language == .en ? "Maintenance, right on time." : (store.state.language == .ar ? "الصيانة في وقتها." : "L’entretien, au bon moment."))
                .font(.largeTitle.bold())
            Text(store.state.language.text("Suivez vos vidanges, kilométrages et rappels.", "Track oil changes, mileage and reminders.", "تابع تغييرات الزيت والمسافات والتذكيرات."))
                .foregroundColor(.vrMuted)
            Button(action: onStart) {
                HStack {
                    Text(store.state.language == .en ? "Get started" : (store.state.language == .ar ? "ابدأ الآن" : "Commencer")).bold()
                    Image(systemName: "arrow.right")
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 14)
                .background(Color.vrAccent)
                .foregroundColor(.vrOnAccent)
                .cornerRadius(16)
            }
            Button(store.state.language.text("Compte et synchronisation", "Account & sync", "الحساب والمزامنة"), action: onAccount)
                .frame(minHeight: 44)
            Spacer()
            Label(store.state.language.text("Vos données sont disponibles hors ligne", "Your data is available offline", "بياناتك متاحة دون اتصال"), systemImage: "checkmark.shield.fill")
                .font(.footnote)
                .foregroundColor(.vrMuted)
        }
        .padding(24)
        .frame(minHeight: geometry.size.height, alignment: .leading)
        }
        }
        .background(Color.vrBackground.ignoresSafeArea())
    }
}

struct DashboardView: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    let vehicle: Vehicle?
    let onAddVehicle: () -> Void
    let onAddRecord: () -> Void
    let onUpdateMileage: () -> Void
    let onSelectVehicle: (String) -> Void
    let onViewVehicles: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if let vehicle = vehicle {
                        let summary = MaintenanceCalculator.summary(
                            for: vehicle,
                            records: store.state.records,
                            kmFirstThreshold: store.state.reminders.kmFirst,
                            daysBeforeThreshold: store.state.reminders.daysBefore
                        )
                        Menu {
                            ForEach(store.state.vehicles) { item in
                                Button { onSelectVehicle(item.id) } label: {
                                    if item.id == vehicle.id {
                                        Label(item.name, systemImage: "checkmark")
                                    } else {
                                        Text(item.name)
                                    }
                                }
                            }
                            Button(action: onAddVehicle) {
                                Label(store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة"), systemImage: "plus")
                            }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "car.side").foregroundColor(.vrAccent)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(store.state.language.text("Véhicule actif", "Active vehicle", "السيارة الحالية"))
                                        .font(.caption).foregroundColor(.vrMuted)
                                    Text(vehicle.name).font(.subheadline.bold()).foregroundColor(.primary)
                                }
                                Spacer()
                                Image(systemName: "chevron.up.chevron.down").foregroundColor(.vrAccent)
                            }
                            .padding(16)
                            .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
                            .background(Color.vrHeroEnd)
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.vrBorder, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        VStack(alignment: .leading, spacing: 14) {
                            HStack {
                                Text(statusText(summary.status))
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 4)
                                    .background(statusColor(summary.status).opacity(0.18))
                                    .foregroundColor(statusColor(summary.status))
                                    .clipShape(Capsule())
                                Spacer()
                                Text("\(vehicle.currentMileage.formatted()) km").font(.headline)
                            }
                            Text("\(max(0, summary.remainingKm).formatted()) km")
                                .font(.largeTitle.bold())
                                .foregroundColor(summary.status == .overdue ? .vrDanger : .primary)
                            ProgressView(value: summary.progress)
                                .tint(statusColor(summary.status))
                            HStack {
                    Text(store.state.language.text("\(max(0, summary.remainingDays)) j", "\(max(0, summary.remainingDays)) days", "\(max(0, summary.remainingDays)) يوم")).font(.subheadline).foregroundColor(.vrMuted)
                                Spacer()
                                Text("\(summary.nextMileage.formatted()) km").font(.subheadline).foregroundColor(.vrMuted)
                            }
                        }
                        .padding(20)
                        .background(Color.vrHeroStart)
                        .clipShape(RoundedRectangle(cornerRadius: 22))
                        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.vrBorder, lineWidth: 1))

                        let actions = dynamicTypeSize.isAccessibilitySize
                            ? AnyLayout(VStackLayout(spacing: 12))
                            : AnyLayout(HStackLayout(spacing: 12))
                        actions {
                            Button(action: onUpdateMileage) {
                                Label(store.state.language.text("Kilométrage", "Mileage", "المسافة"), systemImage: "speedometer")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(Color.vrPanel)
                                    .cornerRadius(16)
                            }
                            if vehicle.fuel != .electric {
                            Button(action: onAddRecord) {
                                Label(store.state.language.text("Vidange", "Log oil", "تغيير الزيت"), systemImage: "plus")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(Color.vrAccent)
                                    .foregroundColor(.vrOnAccent)
                                    .cornerRadius(16)
                            }
                            }
                        }
                        ShareLink(item: MaintenanceCalculator.serviceReport(vehicle: vehicle, state: store.state)) {
                            Label(store.state.language.text("Partager le bilan d’entretien", "Share service summary", "مشاركة ملخص الصيانة"), systemImage: "square.and.arrow.up")
                                .frame(minHeight: 44)
                        }
                    } else {
                        Button(action: onAddVehicle) {
                            Label(store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة"), systemImage: "plus.circle.fill")
                        }
                    }
                    if store.state.vehicles.count > 1 {
                        let queue = MaintenanceCalculator.serviceQueue(state: store.state)
                        if !queue.isEmpty {
                            VStack(alignment: .leading, spacing: 12) {
                                Text(store.state.language.text("Priorités d’entretien", "Service priorities", "أولويات الصيانة"))
                                    .font(.headline)
                                ForEach(Array(queue.prefix(3))) { forecast in
                                    Button { onSelectVehicle(forecast.vehicle.id) } label: {
                                        HStack {
                                            VStack(alignment: .leading) {
                                                Text(forecast.vehicle.name).font(.subheadline.bold()).foregroundColor(.primary)
                                                Text("\(max(0, forecast.summary.remainingKm).formatted()) km")
                                                    .font(.caption).foregroundColor(.vrMuted)
                                            }
                                            Spacer()
                                            Text(statusText(forecast.summary.status)).font(.caption.bold())
                                                .foregroundColor(statusColor(forecast.summary.status))
                                        }
                                        .frame(minHeight: 44)
                                        .contentShape(Rectangle())
                                    }
                                }
                                if queue.count > 3 {
                                    Button(store.state.language.text("Voir tous les véhicules", "View all vehicles", "عرض جميع السيارات"), action: onViewVehicles)
                                        .frame(minHeight: 44, alignment: .leading)
                                }
                            }
                            .padding(18)
                            .background(Color.vrHeroEnd)
                            .clipShape(RoundedRectangle(cornerRadius: 20))
                        }
                    }
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(Color.vrBackground.ignoresSafeArea())
            .navigationTitle(vehicle?.name ?? "Vidange Reminder")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: onAddVehicle) { Image(systemName: "plus") }
                        .accessibilityLabel(store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة"))
                }
            }
        }
    }

    private func statusText(_ status: MaintenanceStatus) -> String {
        switch status {
        case .overdue: return store.state.language == .en ? "Overdue" : (store.state.language == .ar ? "متأخر" : "En retard")
        case .approaching: return store.state.language == .en ? "Approaching" : (store.state.language == .ar ? "اقترب الموعد" : "À prévoir")
        case .upToDate: return store.state.language == .en ? "Up to date" : (store.state.language == .ar ? "بحالة جيدة" : "À jour")
        }
    }

    private func statusColor(_ status: MaintenanceStatus) -> Color {
        switch status {
        case .overdue: return .vrDanger
        case .approaching: return .vrWarning
        case .upToDate: return .vrSuccess
        }
    }
}

struct VehiclesView: View {
    @EnvironmentObject private var store: AppStore
    let onAdd: () -> Void
    let onEdit: (Vehicle) -> Void
    @State private var pendingDelete: Vehicle?

    var body: some View {
        NavigationStack {
            List {
                ForEach(store.state.vehicles) { vehicle in
                    VStack(alignment: .leading) {
                    Button { Task { await store.update { $0.selectedVehicleId = vehicle.id } } } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(vehicle.name).font(.headline)
                                Text("\(vehicle.brand) \(vehicle.model) · \(vehicle.year)").font(.caption).foregroundColor(.vrMuted)
                            }
                            Spacer()
                            Text("\(vehicle.currentMileage.formatted()) km").font(.subheadline)
                        }
                    }
                    .buttonStyle(.borderless)
                    Button { onEdit(vehicle) } label: {
                        Label(store.state.language.text("Modifier", "Edit", "تعديل"), systemImage: "pencil")
                    }
                    .buttonStyle(.borderless)
                    Button(role: .destructive) { pendingDelete = vehicle } label: {
                        Label(store.state.language.text("Supprimer", "Delete", "حذف"), systemImage: "trash")
                    }
                    .buttonStyle(.borderless)
                    if vehicle.fuel != .electric {
                        Toggle(store.state.language.text("Rappels", "Reminders", "التذكيرات"), isOn: Binding(
                            get: { !(store.state.disabledReminderVehicleIds?.contains(vehicle.id) ?? false) },
                            set: { enabled in Task { await store.setVehicleReminders(vehicle.id, enabled: enabled) } }
                        ))
                    }
                    }
                }
                .onDelete { indices in pendingDelete = indices.first.map { store.state.vehicles[$0] } }
            }
            .navigationTitle(store.state.language == .en ? "Vehicles" : (store.state.language == .ar ? "السيارات" : "Véhicules"))
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) {
                Button(action: onAdd) { Image(systemName: "plus") }
                    .accessibilityLabel(store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة"))
            } }
            .alert(store.state.language.text("Supprimer le véhicule ?", "Delete vehicle?", "حذف السيارة؟"), isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } })) {
                Button(store.state.language.text("Supprimer", "Delete", "حذف"), role: .destructive) { if let pendingDelete { Task { await store.deleteVehicle(id: pendingDelete.id) } }; pendingDelete = nil }
                Button(store.state.language.text("Annuler", "Cancel", "إلغاء"), role: .cancel) { pendingDelete = nil }
            } message: {
                Text(store.state.language.text("Ce véhicule et son historique seront supprimés.", "This vehicle and its service history will be deleted.", "سيتم حذف السيارة وسجل صيانتها."))
            }
        }
    }
}

struct HistoryView: View {
    @EnvironmentObject private var store: AppStore
    let onAdd: () -> Void
    let onEdit: (MaintenanceRecord) -> Void
    @State private var pendingDelete: MaintenanceRecord?
    @State private var query = ""
    @State private var vehicleFilter: String?

    private var filtered: [MaintenanceRecord] {
        let names = Dictionary(store.state.vehicles.map { ($0.id, $0.name) }, uniquingKeysWith: { first, _ in first })
        let needle = query.trimmingCharacters(in: .whitespacesAndNewlines)
        return store.state.records.filter { record in
            (vehicleFilter == nil || record.vehicleId == vehicleFilter) &&
            (needle.isEmpty || [names[record.vehicleId] ?? "", record.oilBrand, record.oilType, record.viscosity,
                record.garage, record.notes, String(record.mileage), CalendarDay.string(from: record.date)]
                .contains { $0.localizedCaseInsensitiveContains(needle) })
        }.sorted { $0.date > $1.date }
    }

    var body: some View {
        NavigationStack {
            List {
                if !store.state.vehicles.isEmpty {
                    Picker(store.state.language.text("Véhicule", "Vehicle", "السيارة"), selection: $vehicleFilter) {
                        Text(store.state.language.text("Tous", "All", "الكل")).tag(String?.none)
                        ForEach(store.state.vehicles) { vehicle in Text(vehicle.name).tag(Optional(vehicle.id)) }
                    }
                }
                if filtered.isEmpty && (!query.isEmpty || vehicleFilter != nil) {
                    Text(store.state.language.text("Aucun résultat", "No results", "لا توجد نتائج")).foregroundColor(.vrMuted)
                }
                if store.state.records.isEmpty {
                    VStack(alignment: .leading, spacing: 12) {
                        Text(store.state.language.text("Aucune vidange enregistrée", "No services recorded", "لا توجد خدمات مسجلة")).font(.headline)
                        Text(store.state.language.text("Votre historique apparaîtra après votre première vidange.", "Your history will appear after your first service.", "سيظهر السجل بعد أول خدمة."))
                            .foregroundColor(.vrMuted)
                        if store.state.vehicles.contains(where: { $0.fuel != .electric }) {
                            Button(store.state.language.text("Enregistrer une vidange", "Log oil change", "تسجيل تغيير الزيت"), action: onAdd)
                                .frame(minHeight: 44)
                        }
                    }
                }
                ForEach(filtered) { record in
                    Button { onEdit(record) } label: {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(record.date.formatted(date: .abbreviated, time: .omitted)).font(.headline)
                            Text("\(store.state.vehicles.first(where: { $0.id == record.vehicleId })?.name ?? "—") · \(record.mileage.formatted()) km \(record.garage.isEmpty ? "" : "· \(record.garage)")")
                                .font(.caption)
                                .foregroundColor(.vrMuted)
                            if let cost = record.cost {
                                Text("\(cost.formatted()) \(store.state.currency)").bold().foregroundColor(.vrAccent)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                .onDelete { indices in
                    let sorted = filtered
                    pendingDelete = indices.first.map { sorted[$0] }
                }
            }
            .searchable(text: $query, prompt: store.state.language.text("Rechercher", "Search history", "البحث في السجل"))
            .navigationTitle(store.state.language == .en ? "History" : (store.state.language == .ar ? "السجل" : "Historique"))
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) {
                if store.state.vehicles.contains(where: { $0.fuel != .electric }) {
                    Button(action: onAdd) { Image(systemName: "plus") }
                        .accessibilityLabel(store.state.language.text("Ajouter une vidange", "Log oil change", "تسجيل تغيير الزيت"))
                }
            } }
            .alert(store.state.language.text("Supprimer la vidange ?", "Delete record?", "حذف السجل؟"), isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } })) {
                Button(store.state.language.text("Supprimer", "Delete", "حذف"), role: .destructive) { if let pendingDelete { Task { await store.deleteRecord(id: pendingDelete.id) } }; pendingDelete = nil }
                Button(store.state.language.text("Annuler", "Cancel", "إلغاء"), role: .cancel) { pendingDelete = nil }
            }
        }
    }
}
