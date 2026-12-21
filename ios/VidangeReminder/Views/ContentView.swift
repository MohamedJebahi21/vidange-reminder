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

    private var selectedVehicle: Vehicle? {
        store.state.vehicles.first(where: { $0.id == store.state.selectedVehicleId }) ?? store.state.vehicles.first
    }

    var body: some View {
        if !store.state.onboardingDone && store.state.vehicles.isEmpty {
            OnboardingView(onStart: { showAddVehicle = true })
                .overlay(alignment: .bottom) {
                    Button("Compte / Account / الحساب") { showAccount = true }.padding(.bottom, 50)
                }
                .sheet(isPresented: $showAccount) { NavigationStack { CloudAccountView() } }
                .onChange(of: cloud.recovery) { value in if value { showAccount = true } }
                .sheet(isPresented: $showAddVehicle) {
                    VehicleFormSheet(existing: nil)
                }
        } else {
            TabView {
                DashboardView(
                    vehicle: selectedVehicle,
                    onAddVehicle: { editingVehicle = nil; showAddVehicle = true },
                    onAddRecord: { editingRecord = nil; showAddRecord = true },
                    onUpdateMileage: { showMileage = true }
                )
                .tabItem { Label(label("Accueil", "Home", "الرئيسية"), systemImage: "house.fill") }

                VehiclesView(onAdd: { editingVehicle = nil; showAddVehicle = true }, onEdit: { editingVehicle = $0; showAddVehicle = true })
                    .tabItem { Label(label("Véhicules", "Vehicles", "السيارات"), systemImage: "car.fill") }

                HistoryView(onAdd: { editingRecord = nil; showAddRecord = true }, onEdit: { editingRecord = $0; showAddRecord = true })
                    .tabItem { Label(label("Historique", "History", "السجل"), systemImage: "clock.arrow.circlepath") }

                SettingsView()
                    .tabItem { Label(label("Réglages", "Settings", "الإعدادات"), systemImage: "gearshape.fill") }
            }
            .tint(store.state.theme == .dark ? .vrAccent : .vrAccentDark)
            .sheet(isPresented: $showAccount) { NavigationStack { CloudAccountView() } }
            .onChange(of: cloud.recovery) { value in if value { showAccount = true } }
            .sheet(isPresented: $showAddVehicle) {
                VehicleFormSheet(existing: editingVehicle)
            }
            .sheet(isPresented: $showAddRecord) {
                if let vehicle = selectedVehicle {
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

    private func label(_ fr: String, _ en: String, _ ar: String) -> String {
        switch store.state.language {
        case .fr: return fr
        case .en: return en
        case .ar: return ar
        }
    }
}

struct OnboardingView: View {
    @EnvironmentObject private var store: AppStore
    let onStart: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            HStack(spacing: 12) {
                RoundedRectangle(cornerRadius: 12)
                    .fill(Color.vrAccent)
                    .frame(width: 40, height: 40)
                    .overlay(Image(systemName: "wrench.and.screwdriver.fill").foregroundColor(.black))
                Text("Vidange Reminder").font(.title3.bold())
            }
            Spacer()
            Text(store.state.language == .en ? "Maintenance, right on time." : (store.state.language == .ar ? "الصيانة في وقتها." : "L’entretien, au bon moment."))
                .font(.system(size: 38, weight: .bold))
            Text(store.state.language == .en ? "Track oil changes, mileage thresholds, and reminders privately on your iPhone." : "Suivez vos vidanges, seuils kilométriques et rappels en toute confidentialité.")
                .foregroundColor(.vrMuted)
            Button(action: onStart) {
                HStack {
                    Text(store.state.language == .en ? "Get started" : (store.state.language == .ar ? "ابدأ الآن" : "Commencer")).bold()
                    Image(systemName: "arrow.right")
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 14)
                .background(Color.vrAccent)
                .foregroundColor(.black)
                .cornerRadius(16)
            }
            Spacer()
            Label(store.state.language == .en ? "Your data stays private on this device" : "Vos données restent privées sur cet appareil", systemImage: "checkmark.shield.fill")
                .font(.footnote)
                .foregroundColor(.vrMuted)
        }
        .padding(24)
        .background((store.state.theme == .dark ? Color.vrDarkBg : Color.vrLightBg).ignoresSafeArea())
    }
}

struct DashboardView: View {
    @EnvironmentObject private var store: AppStore
    let vehicle: Vehicle?
    let onAddVehicle: () -> Void
    let onAddRecord: () -> Void
    let onUpdateMileage: () -> Void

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
                                .font(.system(size: 36, weight: .bold))
                                .foregroundColor(summary.status == .overdue ? .vrDanger : .primary)
                            ProgressView(value: summary.progress)
                                .tint(statusColor(summary.status))
                            HStack {
                                Text("\(max(0, summary.remainingDays)) j").font(.subheadline).foregroundColor(.vrMuted)
                                Spacer()
                                Text("\(summary.nextMileage.formatted()) km").font(.subheadline).foregroundColor(.vrMuted)
                            }
                        }
                        .padding(20)
                        .background(store.state.theme == .dark ? Color.vrDarkPanel : Color.white)
                        .cornerRadius(22)

                        HStack(spacing: 12) {
                            Button(action: onUpdateMileage) {
                                Label(store.state.language == .en ? "Mileage" : "Kilométrage", systemImage: "speedometer")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(store.state.theme == .dark ? Color.vrDarkPanel : Color.white)
                                    .cornerRadius(16)
                            }
                            Button(action: onAddRecord) {
                                Label(store.state.language == .en ? "Log oil" : "Vidange", systemImage: "plus")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(Color.vrAccent)
                                    .foregroundColor(.black)
                                    .cornerRadius(16)
                            }
                        }
                    } else {
                        Button(action: onAddVehicle) {
                            Label("Add vehicle", systemImage: "plus.circle.fill")
                        }
                    }
                }
                .padding(16)
            }
            .background((store.state.theme == .dark ? Color.vrDarkBg : Color.vrLightBg).ignoresSafeArea())
            .navigationTitle(vehicle?.name ?? "Vidange Reminder")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: onAddVehicle) { Image(systemName: "plus") }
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
        case .upToDate: return .vrAccent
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
                    Button { store.state.selectedVehicleId = vehicle.id } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(vehicle.name).font(.headline)
                                Text("\(vehicle.brand) \(vehicle.model) · \(vehicle.year)").font(.caption).foregroundColor(.vrMuted)
                            }
                            Spacer()
                            Text("\(vehicle.currentMileage.formatted()) km").font(.subheadline)
                        }
                    }
                    .contextMenu { Button { onEdit(vehicle) } label: { Label("Edit", systemImage: "pencil") } }
                }
                .onDelete { indices in pendingDelete = indices.first.map { store.state.vehicles[$0] } }
            }
            .navigationTitle(store.state.language == .en ? "Vehicles" : (store.state.language == .ar ? "السيارات" : "Véhicules"))
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button(action: onAdd) { Image(systemName: "plus") } } }
            .alert("Delete vehicle?", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } })) {
                Button("Delete", role: .destructive) { if let pendingDelete { store.deleteVehicle(id: pendingDelete.id) }; pendingDelete = nil }
                Button("Cancel", role: .cancel) { pendingDelete = nil }
            }
        }
    }
}

struct HistoryView: View {
    @EnvironmentObject private var store: AppStore
    let onAdd: () -> Void
    let onEdit: (MaintenanceRecord) -> Void
    @State private var pendingDelete: MaintenanceRecord?

    var body: some View {
        NavigationStack {
            List {
                ForEach(store.state.records.sorted(by: { $0.date > $1.date })) { record in
                    HStack {
                        VStack(alignment: .leading) {
                            Text(record.date.formatted(date: .abbreviated, time: .omitted)).font(.headline)
                            Text("\(record.mileage.formatted()) km \(record.garage.isEmpty ? "" : "· \(record.garage)")")
                                .font(.caption)
                                .foregroundColor(.vrMuted)
                        }
                        Spacer()
                        if let cost = record.cost {
                            Text("\(Int(cost)) \(store.state.currency)").bold().foregroundColor(.vrAccent)
                        }
                    }
                    .contentShape(Rectangle())
                    .onTapGesture { onEdit(record) }
                }
                .onDelete { indices in
                    let sorted = store.state.records.sorted(by: { $0.date > $1.date })
                    pendingDelete = indices.first.map { sorted[$0] }
                }
            }
            .navigationTitle(store.state.language == .en ? "History" : (store.state.language == .ar ? "السجل" : "Historique"))
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button(action: onAdd) { Image(systemName: "plus") } } }
            .alert("Delete record?", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } })) {
                Button("Delete", role: .destructive) { if let pendingDelete { store.deleteRecord(id: pendingDelete.id) }; pendingDelete = nil }
                Button("Cancel", role: .cancel) { pendingDelete = nil }
            }
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject private var store: AppStore

    var body: some View {
        NavigationStack {
            Form {
                Section { NavigationLink { CloudAccountView() } label: { Label("Compte / Account / الحساب", systemImage: "person.crop.circle") } }
                Section(header: Text(store.state.language == .en ? "Appearance" : "Apparence")) {
                    Picker("Theme", selection: $store.state.theme) {
                        Text("Dark").tag(ThemeMode.dark)
                        Text("Light").tag(ThemeMode.light)
                    }
                    Picker("Language", selection: $store.state.language) {
                        ForEach(AppLanguage.allCases) { Text($0.displayName).tag($0) }
                    }
                    Picker("Currency", selection: $store.state.currency) {
                        ForEach(["TND", "EUR", "USD"], id: \.self) { Text($0).tag($0) }
                    }
                }
                Section(header: Text(store.state.language == .en ? "Reminders" : "Rappels")) {
                    NavigationLink { StatisticsView() } label: {
                        Label(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"), systemImage: "chart.bar.fill")
                    }
                    Toggle("Local notifications", isOn: $store.state.reminders.localEnabled)
                    Button("Allow notifications") {
                        Task { _ = await NotificationManager.requestPermission() }
                    }
                    Stepper("1st threshold: \(store.state.reminders.kmFirst) km", value: $store.state.reminders.kmFirst, in: 100...5000, step: 100)
                    Stepper("2nd threshold: \(store.state.reminders.kmSecond) km", value: $store.state.reminders.kmSecond, in: 100...5000, step: 100)
                    Stepper("Days before: \(store.state.reminders.daysBefore) d", value: $store.state.reminders.daysBefore, in: 1...90)
                }
            }
            .navigationTitle(store.state.language == .en ? "Settings" : (store.state.language == .ar ? "الإعدادات" : "Réglages"))
        }
    }
}

struct StatisticsView: View {
    @EnvironmentObject private var store: AppStore

    var body: some View {
        let costs = store.state.records.compactMap(\.cost)
        let total = costs.reduce(0, +)
        let average = costs.isEmpty ? 0 : total / Double(costs.count)
        List {
            LabeledContent(store.state.language == .en ? "Total spent" : "Total dépensé", value: "\(total.formatted()) \(store.state.currency)")
            LabeledContent(store.state.language == .en ? "Services" : "Vidanges", value: store.state.records.count.formatted())
            LabeledContent(store.state.language == .en ? "Average cost" : "Coût moyen", value: "\(average.formatted()) \(store.state.currency)")
        }
        .navigationTitle(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"))
    }
}

struct VehicleFormSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let existing: Vehicle?
    @State private var name = ""
    @State private var brand = ""
    @State private var model = ""
    @State private var year = String(Calendar.current.component(.year, from: Date()))
    @State private var mileage = ""
    @State private var kmInterval = "10000"
    @State private var monthInterval = "6"
    @State private var registration = ""
    @State private var oilType = ""
    @State private var fuel: FuelType = .petrol

    var body: some View {
        NavigationStack {
            Form {
                TextField("Vehicle name", text: $name)
                TextField("Brand", text: $brand)
                TextField("Model", text: $model)
                TextField("Year", text: $year).keyboardType(.numberPad)
                TextField("Current mileage (km)", text: $mileage).keyboardType(.numberPad)
                TextField("Interval (km)", text: $kmInterval).keyboardType(.numberPad)
                TextField("Interval (months)", text: $monthInterval).keyboardType(.numberPad)
                TextField("Registration", text: $registration)
                TextField("Oil type", text: $oilType)
                Picker("Fuel", selection: $fuel) {
                    ForEach(FuelType.allCases) { Text($0.rawValue).tag($0) }
                }
                if let error = store.error { Text(error).foregroundColor(.red).font(.footnote) }
            }
            .navigationTitle(existing == nil ? "Add vehicle" : "Edit vehicle")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let m = Int(mileage) ?? 0
                        let v = Vehicle(
                            id: existing?.id ?? "veh_\(UUID().uuidString)",
                            name: name.isEmpty ? "\(brand) \(model)".trimmingCharacters(in: .whitespaces) : name,
                            brand: brand, model: model, year: year,
                            fuel: fuel,
                            initialMileage: existing?.initialMileage ?? m,
                            currentMileage: m,
                            registration: registration,
                            kmInterval: max(500, Int(kmInterval) ?? 10000),
                            monthInterval: max(1, Int(monthInterval) ?? 6),
                            oilType: oilType,
                            createdAt: existing?.createdAt ?? Date()
                        )
                        if store.upsertVehicle(v) { dismiss() }
                    }
                }
            }
            .onAppear {
                guard let existing else { return }
                name = existing.name; brand = existing.brand; model = existing.model; year = existing.year
                mileage = String(existing.currentMileage); kmInterval = String(existing.kmInterval); monthInterval = String(existing.monthInterval)
                registration = existing.registration; oilType = existing.oilType; fuel = existing.fuel
            }
        }
    }
}

struct RecordFormSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let vehicle: Vehicle
    let existing: MaintenanceRecord?
    @State private var date = Date()
    @State private var mileage = ""
    @State private var oilBrand = ""
    @State private var viscosity = ""
    @State private var cost = ""
    @State private var garage = ""
    @State private var filterReplaced = true
    @State private var oilType = ""
    @State private var notes = ""

    var body: some View {
        NavigationStack {
            Form {
                DatePicker("Date", selection: $date, displayedComponents: .date)
                TextField("Mileage (km)", text: $mileage).keyboardType(.numberPad)
                TextField("Oil brand", text: $oilBrand)
                TextField("Viscosity", text: $viscosity)
                TextField("Oil type", text: $oilType)
                TextField("Cost", text: $cost).keyboardType(.decimalPad)
                TextField("Garage", text: $garage)
                TextField("Notes", text: $notes, axis: .vertical)
                Toggle("Filter replaced", isOn: $filterReplaced)
                if let error = store.error { Text(error).foregroundColor(.red).font(.footnote) }
            }
            .navigationTitle("Log oil change")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let r = MaintenanceRecord(
                            id: existing?.id ?? "rec_\(UUID().uuidString)",
                            vehicleId: vehicle.id,
                            date: date,
                            mileage: Int(mileage) ?? vehicle.currentMileage,
                            oilBrand: oilBrand,
                            oilType: oilType,
                            viscosity: viscosity,
                            filterReplaced: filterReplaced,
                            cost: Double(cost),
                            garage: garage,
                            notes: notes
                        )
                        if store.upsertRecord(r) { dismiss() }
                    }
                }
            }
            .onAppear {
                if let existing {
                    date = existing.date; mileage = String(existing.mileage); oilBrand = existing.oilBrand; oilType = existing.oilType
                    viscosity = existing.viscosity; cost = existing.cost.map(String.init) ?? ""; garage = existing.garage; notes = existing.notes; filterReplaced = existing.filterReplaced
                } else { mileage = String(vehicle.currentMileage) }
            }
        }
    }
}

struct MileageSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let vehicle: Vehicle
    @State private var value = ""
    @State private var correctionRequested = false

    var body: some View {
        NavigationStack {
            Form {
                TextField("Current mileage (km)", text: $value).keyboardType(.numberPad)
                if let error = store.error { Text(error).foregroundColor(.red).font(.footnote) }
                if (Int(value) ?? vehicle.currentMileage) < vehicle.currentMileage {
                    Button("Correct previous mileage") { correctionRequested = true }
                }
            }
            .navigationTitle("Update mileage")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        if store.updateMileage(vehicleId: vehicle.id, mileage: Int(value) ?? vehicle.currentMileage, correction: correctionRequested) { dismiss() }
                    }
                }
            }
            .onAppear { value = String(vehicle.currentMileage) }
        }
    }
}
