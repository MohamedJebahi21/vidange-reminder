import SwiftUI
import UniformTypeIdentifiers
import Charts

struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data
    init(data: Data = Data()) { self.data = data }
    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents else { throw CocoaError(.fileReadCorruptFile) }
        self.data = data
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

struct SettingsView: View {
    @EnvironmentObject private var store: AppStore
    @State private var document = BackupDocument()
    @State private var exporting = false
    @State private var importing = false
    @State private var pending: Data?
    @State private var showMerge = false
    @State private var message: String?

    var body: some View {
        NavigationStack {
            Form {
                Section { NavigationLink { CloudAccountView() } label: { Label(store.state.language.text("Compte", "Account", "الحساب"), systemImage: "person.crop.circle") } }
                Section(store.state.language.text("Sauvegarde", "Backup", "نسخة احتياطية")) {
                    Button(store.state.language.text("Exporter", "Export backup", "تصدير نسخة احتياطية")) {
                        do { document = BackupDocument(data: try store.exportBackup()); exporting = true }
                        catch { message = store.state.language.text("Export impossible.", "Export failed.", "تعذر التصدير.") }
                    }
                    Button(store.state.language.text("Importer", "Import backup", "استيراد نسخة احتياطية")) { importing = true }
                }
                Section(header: Text(store.state.language.text("Apparence", "Appearance", "المظهر"))) {
                    Picker(store.state.language.text("Thème", "Theme", "المظهر"), selection: store.binding(\.theme)) {
                        Text(store.state.language.text("Sombre", "Dark", "داكن")).tag(ThemeMode.dark)
                        Text(store.state.language.text("Clair", "Light", "فاتح")).tag(ThemeMode.light)
                    }
                    Picker(store.state.language.text("Langue", "Language", "اللغة"), selection: store.binding(\.language)) {
                        ForEach(AppLanguage.allCases) { Text($0.displayName).tag($0) }
                    }
                    Picker(store.state.language.text("Devise", "Currency", "العملة"), selection: store.binding(\.currency)) {
                        ForEach(["TND", "EUR", "USD"], id: \.self) { Text($0).tag($0) }
                    }
                }
                Section(header: Text(store.state.language.text("Rappels", "Reminders", "التذكيرات"))) {
                    NavigationLink { StatisticsView() } label: {
                        Label(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"), systemImage: "chart.bar.fill")
                    }
                    Toggle(store.state.language.text("Notifications locales", "Local notifications", "الإشعارات المحلية"), isOn: store.binding(\.reminders.localEnabled))
                    Toggle(store.state.language.text("Rappel hebdomadaire du kilométrage", "Weekly mileage prompt", "تذكير أسبوعي بالمسافة"),
                           isOn: Binding(get: { store.state.reminders.mileagePrompts ?? false },
                                         set: { value in store.update { $0.reminders.mileagePrompts = value } }))
                    Button(store.state.language.text("Autoriser les notifications", "Allow notifications", "السماح بالإشعارات")) {
                        Task { if await NotificationManager.requestPermission() { NotificationManager.reconcile(state: store.state) } }
                    }
                    Stepper(store.state.language.text("Premier seuil : \(store.state.reminders.kmFirst) km", "First threshold: \(store.state.reminders.kmFirst) km", "الحد الأول: \(store.state.reminders.kmFirst) كم"), value: store.binding(\.reminders.kmFirst), in: 100...5000, step: 100)
                    Stepper(store.state.language.text("Deuxième seuil : \(store.state.reminders.kmSecond) km", "Second threshold: \(store.state.reminders.kmSecond) km", "الحد الثاني: \(store.state.reminders.kmSecond) كم"), value: store.binding(\.reminders.kmSecond), in: 100...5000, step: 100)
                    Stepper(store.state.language.text("Jours avant : \(store.state.reminders.daysBefore)", "Days before: \(store.state.reminders.daysBefore)", "أيام قبل الموعد: \(store.state.reminders.daysBefore)"), value: store.binding(\.reminders.daysBefore), in: 1...90)
                }
            }
            .navigationTitle(store.state.language == .en ? "Settings" : (store.state.language == .ar ? "الإعدادات" : "Réglages"))
            .fileExporter(isPresented: $exporting, document: document, contentType: .json, defaultFilename: "vidange-backup") { result in
                if case .failure = result { message = store.state.language.text("Export impossible.", "Export failed.", "تعذر التصدير.") }
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
                do {
                    let url = try result.get()
                    let access = url.startAccessingSecurityScopedResource()
                    defer { if access { url.stopAccessingSecurityScopedResource() } }
                    pending = try Data(contentsOf: url)
                    showMerge = true
                } catch { message = store.state.language.text("Lecture impossible.", "Could not read backup.", "تعذرت قراءة النسخة.") }
            }
            .confirmationDialog(store.state.language.text("Fusionner la sauvegarde ?", "Merge backup?", "دمج النسخة؟"),
                isPresented: $showMerge, titleVisibility: .visible) {
                Button(store.state.language.text("Fusionner", "Merge", "دمج")) {
                    let ok = pending.map { store.mergeBackup($0) } ?? false
                    pending = nil
                    message = ok ? store.state.language.text("Sauvegarde importée.", "Backup imported.", "تم استيراد النسخة.") :
                        store.state.language.text("Import impossible.", "Import failed.", "تعذر الاستيراد.")
                }
                Button(store.state.language.text("Annuler", "Cancel", "إلغاء"), role: .cancel) { pending = nil }
            } message: {
                Text(store.state.language.text("Les éléments existants seront conservés.", "Existing items will be kept.", "سيتم الاحتفاظ بالعناصر الموجودة."))
            }
            .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button("OK") { message = nil }
            }
        }
    }
}

struct StatisticsView: View {
    @EnvironmentObject private var store: AppStore

    var body: some View {
        let costs = store.state.records.compactMap(\.cost)
        let total = costs.reduce(0, +)
        let average = costs.isEmpty ? 0 : total / Double(costs.count)
        let months = MaintenanceCalculator.monthlyCosts(records: store.state.records)
        List {
            LabeledContent(store.state.language.text("Total dépensé", "Total spent", "إجمالي الإنفاق"), value: "\(total.formatted()) \(store.state.currency)")
            LabeledContent(store.state.language.text("Vidanges", "Services", "الخدمات"), value: store.state.records.count.formatted())
            LabeledContent(store.state.language.text("Coût moyen", "Average cost", "متوسط التكلفة"), value: "\(average.formatted()) \(store.state.currency)")
            Section(store.state.language.text("Dépenses par véhicule", "Spending by vehicle", "الإنفاق حسب السيارة")) {
                ForEach(MaintenanceCalculator.vehicleCosts(state: store.state)) { entry in
                    LabeledContent {
                        Text("\(entry.total.formatted()) \(store.state.currency)").foregroundColor(.vrAccent)
                    } label: {
                        VStack(alignment: .leading) {
                            Text(entry.vehicle.name)
                            Text("\(entry.services) " + store.state.language.text("vidanges", "services", "خدمات"))
                                .font(.caption).foregroundColor(.vrMuted)
                        }
                    }
                }
            }
            Section(store.state.language.text("Dépenses sur six mois", "Spending over six months", "الإنفاق خلال ستة أشهر")) {
                if months.allSatisfy({ $0.amount == 0 }) {
                    Text(store.state.language.text("Ajoutez un coût à une vidange pour voir le graphique.", "Add a cost to a service to see the chart.", "أضف تكلفة لخدمة لعرض الرسم."))
                        .foregroundColor(.secondary)
                } else {
                Chart(months) { month in
                    BarMark(x: .value(store.state.language.text("Mois", "Month", "الشهر"), month.month, unit: .month),
                            y: .value(store.state.language.text("Coût", "Cost", "التكلفة"), month.amount))
                        .foregroundStyle(Color.vrAccent)
                }
                .frame(height: 180)
                }
            }
        }
        .navigationTitle(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"))
    }
}
