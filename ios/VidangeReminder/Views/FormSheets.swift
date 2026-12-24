import SwiftUI

private enum FormField: Hashable {
    case name, brand, model, year, mileage, kmInterval, monthInterval
    case registration, oilType, oilBrand, viscosity, cost, garage, notes
}

private extension View {
    func formFocus(_ field: FormField, focus: FocusState<FormField?>.Binding, next: FormField? = nil) -> some View {
        focused(focus, equals: field)
            .submitLabel(next == nil ? .done : .next)
            .onSubmit { focus.wrappedValue = next }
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
    @State private var inputError = false
    @State private var saving = false
    @FocusState private var focus: FormField?

    private var firstInvalidField: FormField {
        if brand.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .brand }
        if model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .model }
        if let y = InputNumber.integer(year), !(1900...(Calendar.current.component(.year, from: Date()) + 1)).contains(y) { return .year }
        if InputNumber.integer(mileage) == nil || (InputNumber.integer(mileage) ?? -1) > 10_000_000 { return .mileage }
        if let km = InputNumber.integer(kmInterval), !(500...100_000).contains(km) { return .kmInterval }
        if let months = InputNumber.integer(monthInterval), !(1...120).contains(months) { return .monthInterval }
        return .mileage
    }

    private var validationHint: String {
        let language = store.state.language
        if brand.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return language.text("Renseignez la marque et le modèle.", "Enter the brand and model.", "أدخل العلامة التجارية والطراز.")
        }
        if let y = InputNumber.integer(year), !(1900...(Calendar.current.component(.year, from: Date()) + 1)).contains(y) {
            return language.text("Vérifiez l’année.", "Check the year.", "تحقق من السنة.")
        }
        if let km = InputNumber.integer(kmInterval), !(500...100_000).contains(km) {
            return language.text("L’intervalle doit être compris entre 500 et 100 000 km.", "The interval must be 500–100,000 km.", "يجب أن يكون الفاصل بين 500 و100000 كم.")
        }
        if let months = InputNumber.integer(monthInterval), !(1...120).contains(months) {
            return language.text("L’intervalle doit être compris entre 1 et 120 mois.", "The interval must be 1–120 months.", "يجب أن يكون الفاصل بين شهر و120 شهرًا.")
        }
        return language.text("Vérifiez le kilométrage et les valeurs saisies.", "Check mileage and the entered values.", "تحقق من المسافة والقيم المدخلة.")
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField(store.state.language.text("Nom du véhicule", "Vehicle name", "اسم السيارة"), text: $name).formFocus(.name, focus: $focus, next: .brand)
                TextField(store.state.language.text("Marque", "Brand", "العلامة التجارية"), text: $brand).formFocus(.brand, focus: $focus, next: .model)
                TextField(store.state.language.text("Modèle", "Model", "الطراز"), text: $model).formFocus(.model, focus: $focus, next: .year)
                TextField(store.state.language.text("Année", "Year", "السنة"), text: $year).keyboardType(.numberPad).formFocus(.year, focus: $focus, next: .mileage)
                TextField(store.state.language.text("Kilométrage actuel (km)", "Current mileage (km)", "المسافة الحالية (كم)"), text: $mileage).keyboardType(.numberPad).formFocus(.mileage, focus: $focus, next: .kmInterval)
                TextField(store.state.language.text("Intervalle (km)", "Interval (km)", "الفاصل (كم)"), text: $kmInterval).keyboardType(.numberPad).formFocus(.kmInterval, focus: $focus, next: .monthInterval)
                TextField(store.state.language.text("Intervalle (mois)", "Interval (months)", "الفاصل (أشهر)"), text: $monthInterval).keyboardType(.numberPad).formFocus(.monthInterval, focus: $focus, next: .registration)
                TextField(store.state.language.text("Immatriculation", "Registration", "رقم التسجيل"), text: $registration).formFocus(.registration, focus: $focus, next: .oilType)
                TextField(store.state.language.text("Type d’huile", "Oil type", "نوع الزيت"), text: $oilType).formFocus(.oilType, focus: $focus)
                Picker(store.state.language.text("Carburant", "Fuel", "الوقود"), selection: $fuel) {
                    ForEach(FuelType.allCases) { Text($0.label(in: store.state.language)).tag($0) }
                }
                if inputError || store.error == "invalid" { Text(validationHint).foregroundColor(.red) }
            }
            .scrollDismissesKeyboard(.interactively)
            .interactiveDismissDisabled(saving)
            .navigationTitle(existing == nil ? store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة") :
                store.state.language.text("Modifier le véhicule", "Edit vehicle", "تعديل السيارة"))
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button(store.state.language.text("Terminé", "Done", "تم")) { focus = nil }
                }
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() }.disabled(saving) }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let m = InputNumber.integer(mileage), let modelYear = InputNumber.integer(year),
                              let km = InputNumber.integer(kmInterval),
                              let months = InputNumber.integer(monthInterval) else {
                            inputError = true
                            focus = InputNumber.integer(year) == nil ? .year : (InputNumber.integer(mileage) == nil ? .mileage : (InputNumber.integer(kmInterval) == nil ? .kmInterval : .monthInterval))
                            return
                        }
                        let v = Vehicle(
                            id: existing?.id ?? "veh_\(UUID().uuidString)",
                            name: name.isEmpty ? "\(brand) \(model)".trimmingCharacters(in: .whitespaces) : name,
                            brand: brand, model: model, year: String(modelYear),
                            fuel: fuel,
                            initialMileage: existing?.initialMileage ?? m,
                            currentMileage: m,
                            registration: registration,
                            kmInterval: km,
                            monthInterval: months,
                            oilType: oilType,
                            createdAt: existing?.createdAt ?? Date()
                        )
                        guard !saving else { return }
                        saving = true
                        Task {
                            defer { saving = false }
                            if await store.upsertVehicle(v) { dismiss() } else if store.error == "invalid" { focus = firstInvalidField }
                        }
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
    @State private var inputError = false
    @State private var saving = false
    @FocusState private var focus: FormField?

    private var validationHint: String {
        let language = store.state.language
        if !cost.isEmpty && (InputNumber.decimal(cost) ?? -1) < 0 {
            return language.text("Saisissez un coût valide et positif.", "Enter a valid nonnegative cost.", "أدخل تكلفة صحيحة غير سالبة.")
        }
        return language.text("Vérifiez le kilométrage et l’ordre des dates de service.", "Check mileage and service date order.", "تحقق من المسافة وترتيب تواريخ الخدمات.")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text(vehicle.name).font(.headline)
                }
                DatePicker(store.state.language.text("Date", "Date", "التاريخ"), selection: $date, in: ...Date(), displayedComponents: .date)
                TextField(store.state.language.text("Kilométrage (km)", "Mileage (km)", "المسافة (كم)"), text: $mileage).keyboardType(.numberPad).formFocus(.mileage, focus: $focus, next: .oilBrand)
                TextField(store.state.language.text("Marque d’huile", "Oil brand", "علامة الزيت"), text: $oilBrand).formFocus(.oilBrand, focus: $focus, next: .viscosity)
                TextField(store.state.language.text("Viscosité", "Viscosity", "اللزوجة"), text: $viscosity).formFocus(.viscosity, focus: $focus, next: .oilType)
                TextField(store.state.language.text("Type d’huile", "Oil type", "نوع الزيت"), text: $oilType).formFocus(.oilType, focus: $focus, next: .cost)
                TextField(store.state.language.text("Coût", "Cost", "التكلفة"), text: $cost).keyboardType(.decimalPad).formFocus(.cost, focus: $focus, next: .garage)
                TextField(store.state.language.text("Garage", "Garage", "الورشة"), text: $garage).formFocus(.garage, focus: $focus, next: .notes)
                TextField(store.state.language.text("Notes", "Notes", "ملاحظات"), text: $notes, axis: .vertical).formFocus(.notes, focus: $focus)
                Toggle(store.state.language.text("Filtre remplacé", "Filter replaced", "تم تغيير الفلتر"), isOn: $filterReplaced)
                if inputError || store.error == "invalid" { Text(validationHint).foregroundColor(.red) }
            }
            .scrollDismissesKeyboard(.interactively)
            .interactiveDismissDisabled(saving)
            .navigationTitle(store.state.language.text("Ajouter une vidange", "Log oil change", "تسجيل تغيير الزيت"))
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button(store.state.language.text("Terminé", "Done", "تم")) { focus = nil }
                }
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() }.disabled(saving) }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let distance = InputNumber.integer(mileage),
                              cost.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || InputNumber.decimal(cost) != nil
                        else {
                            inputError = true
                            focus = InputNumber.integer(mileage) == nil ? .mileage : .cost
                            return
                        }
                        let r = MaintenanceRecord(
                            id: existing?.id ?? "rec_\(UUID().uuidString)",
                            vehicleId: vehicle.id,
                            date: date,
                            mileage: distance,
                            oilBrand: oilBrand,
                            oilType: oilType,
                            viscosity: viscosity,
                            filterReplaced: filterReplaced,
                            cost: InputNumber.decimal(cost),
                            garage: garage,
                            notes: notes
                        )
                        guard !saving else { return }
                        saving = true
                        Task {
                            defer { saving = false }
                            if await store.upsertRecord(r) { dismiss() } else if store.error == "invalid" {
                                focus = (InputNumber.decimal(cost) ?? 0) < 0 ? .cost : .mileage
                            }
                        }
                    }
                }
            }
            .onAppear {
                if let existing {
                    date = existing.date; mileage = String(existing.mileage); oilBrand = existing.oilBrand; oilType = existing.oilType
                    viscosity = existing.viscosity; cost = existing.cost.map { String($0) } ?? ""; garage = existing.garage; notes = existing.notes; filterReplaced = existing.filterReplaced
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
    @State private var inputError = false
    @State private var saving = false
    @FocusState private var focus: FormField?

    var body: some View {
        NavigationStack {
            Form {
                TextField(store.state.language.text("Kilométrage actuel (km)", "Current mileage (km)", "المسافة الحالية (كم)"), text: $value).keyboardType(.numberPad).formFocus(.mileage, focus: $focus)
                if inputError || store.error != nil { Text(store.state.language.text("Vérifiez le kilométrage.", "Check the mileage.", "تحقق من المسافة.")).foregroundColor(.red) }
                if (Int(value) ?? vehicle.currentMileage) < vehicle.currentMileage {
                    Button(store.state.language.text("Corriger le kilométrage précédent", "Correct previous mileage", "تصحيح المسافة السابقة")) { correctionRequested = true }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .interactiveDismissDisabled(saving)
            .navigationTitle(store.state.language.text("Modifier le kilométrage", "Update mileage", "تحديث المسافة"))
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button(store.state.language.text("Terminé", "Done", "تم")) { focus = nil }
                }
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() }.disabled(saving) }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let mileage = InputNumber.integer(value) else { inputError = true; focus = .mileage; return }
                        guard !saving else { return }
                        saving = true
                        Task {
                            defer { saving = false }
                            if await store.updateMileage(vehicleId: vehicle.id, mileage: mileage, correction: correctionRequested) { dismiss() }
                        }
                    }
                }
            }
            .onAppear { value = String(vehicle.currentMileage) }
        }
    }
}
