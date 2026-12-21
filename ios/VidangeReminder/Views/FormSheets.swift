import SwiftUI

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

    var body: some View {
        NavigationStack {
            Form {
                TextField(store.state.language.text("Nom du véhicule", "Vehicle name", "اسم السيارة"), text: $name)
                TextField(store.state.language.text("Marque", "Brand", "العلامة التجارية"), text: $brand)
                TextField(store.state.language.text("Modèle", "Model", "الطراز"), text: $model)
                TextField(store.state.language.text("Année", "Year", "السنة"), text: $year).keyboardType(.numberPad)
                TextField(store.state.language.text("Kilométrage actuel (km)", "Current mileage (km)", "المسافة الحالية (كم)"), text: $mileage).keyboardType(.numberPad)
                TextField(store.state.language.text("Intervalle (km)", "Interval (km)", "الفاصل (كم)"), text: $kmInterval).keyboardType(.numberPad)
                TextField(store.state.language.text("Intervalle (mois)", "Interval (months)", "الفاصل (أشهر)"), text: $monthInterval).keyboardType(.numberPad)
                TextField(store.state.language.text("Immatriculation", "Registration", "رقم التسجيل"), text: $registration)
                TextField(store.state.language.text("Type d’huile", "Oil type", "نوع الزيت"), text: $oilType)
                Picker(store.state.language.text("Carburant", "Fuel", "الوقود"), selection: $fuel) {
                    ForEach(FuelType.allCases) { Text($0.label(in: store.state.language)).tag($0) }
                }
                if inputError || store.error == "invalid" { Text(store.state.language.text("Vérifiez les champs saisis.", "Check the entered fields.", "تحقق من الحقول المدخلة.")).foregroundColor(.red) }
            }
            .navigationTitle(existing == nil ? store.state.language.text("Ajouter un véhicule", "Add vehicle", "إضافة سيارة") :
                store.state.language.text("Modifier le véhicule", "Edit vehicle", "تعديل السيارة"))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let m = InputNumber.integer(mileage), let modelYear = InputNumber.integer(year),
                              let km = InputNumber.integer(kmInterval),
                              let months = InputNumber.integer(monthInterval) else { inputError = true; return }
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
    @State private var inputError = false

    var body: some View {
        NavigationStack {
            Form {
                DatePicker(store.state.language.text("Date", "Date", "التاريخ"), selection: $date, displayedComponents: .date)
                TextField(store.state.language.text("Kilométrage (km)", "Mileage (km)", "المسافة (كم)"), text: $mileage).keyboardType(.numberPad)
                TextField(store.state.language.text("Marque d’huile", "Oil brand", "علامة الزيت"), text: $oilBrand)
                TextField(store.state.language.text("Viscosité", "Viscosity", "اللزوجة"), text: $viscosity)
                TextField(store.state.language.text("Type d’huile", "Oil type", "نوع الزيت"), text: $oilType)
                TextField(store.state.language.text("Coût", "Cost", "التكلفة"), text: $cost).keyboardType(.decimalPad)
                TextField(store.state.language.text("Garage", "Garage", "الورشة"), text: $garage)
                TextField(store.state.language.text("Notes", "Notes", "ملاحظات"), text: $notes, axis: .vertical)
                Toggle(store.state.language.text("Filtre remplacé", "Filter replaced", "تم تغيير الفلتر"), isOn: $filterReplaced)
                if inputError || store.error == "invalid" { Text(store.state.language.text("Vérifiez les champs saisis.", "Check the entered fields.", "تحقق من الحقول المدخلة.")).foregroundColor(.red) }
            }
            .navigationTitle(store.state.language.text("Ajouter une vidange", "Log oil change", "تسجيل تغيير الزيت"))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let distance = InputNumber.integer(mileage),
                              cost.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || InputNumber.decimal(cost) != nil
                        else { inputError = true; return }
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
                        if store.upsertRecord(r) { dismiss() }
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

    var body: some View {
        NavigationStack {
            Form {
                TextField(store.state.language.text("Kilométrage actuel (km)", "Current mileage (km)", "المسافة الحالية (كم)"), text: $value).keyboardType(.numberPad)
                if inputError || store.error != nil { Text(store.state.language.text("Vérifiez le kilométrage.", "Check the mileage.", "تحقق من المسافة.")).foregroundColor(.red) }
                if (Int(value) ?? vehicle.currentMileage) < vehicle.currentMileage {
                    Button(store.state.language.text("Corriger le kilométrage précédent", "Correct previous mileage", "تصحيح المسافة السابقة")) { correctionRequested = true }
                }
            }
            .navigationTitle(store.state.language.text("Modifier le kilométrage", "Update mileage", "تحديث المسافة"))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(store.state.language.text("Annuler", "Cancel", "إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.language.text("Enregistrer", "Save", "حفظ")) {
                        guard let mileage = InputNumber.integer(value) else { inputError = true; return }
                        if store.updateMileage(vehicleId: vehicle.id, mileage: mileage, correction: correctionRequested) { dismiss() }
                    }
                }
            }
            .onAppear { value = String(vehicle.currentMileage) }
        }
    }
}
