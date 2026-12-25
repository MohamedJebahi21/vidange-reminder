import SwiftUI
import UniformTypeIdentifiers
import Charts
import UserNotifications
import UIKit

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
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @State private var notificationStatus: UNAuthorizationStatus = .notDetermined
    @State private var pendingCurrency: String?
    @State private var document = BackupDocument()
    @State private var exporting = false
    @State private var importing = false
    @State private var pending: Data?
    @State private var showMerge = false
    @State private var message: String?

    private var mergePreview: String {
        guard let pending, let incoming = try? JSONDecoder().decode(AppState.self, from: pending) else {
            return store.state.language.text("Fichier invalide.", "Invalid backup file.", "ملف النسخة غير صالح.")
        }
        let vehicles = Set(incoming.vehicles.map(\.id))
        let records = Set(incoming.records.map(\.id))
        let existingVehicles = Set(store.state.vehicles.map(\.id))
        let existingRecords = Set(store.state.records.map(\.id))
        let v = vehicles.subtracting(existingVehicles).count
        let r = records.subtracting(existingRecords).count
        let kept = vehicles.intersection(existingVehicles).count + records.intersection(existingRecords).count
        let localVehicles = Dictionary(store.state.vehicles.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let localRecords = Dictionary(store.state.records.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let differing = incoming.vehicles.filter { localVehicles[$0.id] != nil && localVehicles[$0.id] != $0 }.count +
            incoming.records.filter { localRecords[$0.id] != nil && localRecords[$0.id] != $0 }.count
        return store.state.language.text("Nouveaux véhicules : \(v) · Vidanges : \(r) · Déjà présents : \(kept) · Différents : \(differing). Les versions locales sont conservées.",
            "New vehicles: \(v) · New services: \(r) · Existing items kept: \(kept) · Differing: \(differing). Local versions are kept.",
            "سيارات جديدة: \(v) · خدمات جديدة: \(r) · عناصر موجودة: \(kept) · مختلفة: \(differing). يتم الاحتفاظ بالنسخ المحلية.")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section { NavigationLink { CloudAccountView() } label: { Label(store.state.language.text("Compte", "Account", "الحساب"), systemImage: "person.crop.circle") } }
                Section {
                    Link(destination: URL(string: "https://mohamedjebahi21.github.io/vidange-reminder/privacy.html")!) {
                        Label(store.state.language.text("Confidentialité", "Privacy policy", "سياسة الخصوصية"), systemImage: "hand.raised")
                    }
                    Link(destination: URL(string: "https://github.com/MohamedJebahi21/vidange-reminder/issues")!) {
                        Label(store.state.language.text("Assistance", "Support", "الدعم"), systemImage: "questionmark.circle")
                    }
                }
                Section(store.state.language.text("Sauvegarde", "Backup", "نسخة احتياطية")) {
                    Button(store.state.language.text("Exporter", "Export backup", "تصدير نسخة احتياطية")) {
                        do { document = BackupDocument(data: try store.exportBackup()); exporting = true }
                        catch { message = store.state.language.text("Export impossible.", "Export failed.", "تعذر التصدير.") }
                    }
                    Button(store.state.language.text("Importer", "Import backup", "استيراد نسخة احتياطية")) { importing = true }
                }
                Section(header: Text(store.state.language.text("Apparence", "Appearance", "المظهر"))) {
                    Picker(store.state.language.text("Thème", "Theme", "المظهر"), selection: store.binding(\.theme)) {
                        Text(store.state.language.text("Système", "System", "النظام")).tag(ThemeMode.system)
                        Text(store.state.language.text("Sombre", "Dark", "داكن")).tag(ThemeMode.dark)
                        Text(store.state.language.text("Clair", "Light", "فاتح")).tag(ThemeMode.light)
                    }
                    Picker(store.state.language.text("Langue", "Language", "اللغة"), selection: store.binding(\.language)) {
                        ForEach(AppLanguage.allCases) { Text($0.displayName).tag($0) }
                    }
                    Picker(store.state.language.text("Devise", "Currency", "العملة"), selection: Binding(get: { store.state.currency }, set: { currency in
                        if currency != store.state.currency && store.state.records.contains(where: { $0.cost != nil }) {
                            pendingCurrency = currency
                        } else { Task { await store.update { $0.currency = currency } } }
                    })) {
                        ForEach(["TND", "EUR", "USD"], id: \.self) { Text($0).tag($0) }
                    }
                }
                Section(header: Text(store.state.language.text("Rappels", "Reminders", "التذكيرات"))) {
                    NavigationLink { StatisticsView() } label: {
                        Label(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"), systemImage: "chart.bar.fill")
                    }
                    Text(store.state.language.text("Jusqu’à 60 rappels sont planifiés. Le prochain rappel de chaque véhicule est prioritaire.",
                        "Up to 60 reminders are scheduled. Each vehicle’s next reminder is prioritized.",
                        "تتم جدولة ما يصل إلى 60 تذكيرًا مع إعطاء الأولوية للتذكير التالي لكل سيارة."))
                        .font(.footnote).foregroundColor(.secondary)
                    if store.state.reminders.localEnabled {
                        let eligible = store.state.vehicles.filter {
                            $0.fuel != .electric && $0.kmInterval > 0 && $0.monthInterval > 0 &&
                                !(store.state.disabledReminderVehicleIds?.contains($0.id) ?? false)
                        }.count
                        let planned = Set(LocalReminderPlanner.plan(state: store.state).map(\.vehicleId)).count
                        Text(store.state.language.text("Planification pour \(planned) véhicule(s) sur \(eligible). Le kilométrage dépend de vos saisies.",
                            "Plans cover \(planned) of \(eligible) vehicles. Mileage depends on your updates.",
                            "تغطي الخطط \(planned) من \(eligible) سيارة. تعتمد المسافة على تحديثاتك."))
                            .font(.footnote).foregroundColor(.secondary)
                    }
                    Toggle(store.state.language.text("Notifications locales", "Local notifications", "الإشعارات المحلية"), isOn: store.binding(\.reminders.localEnabled))
                    Toggle(store.state.language.text("Rappel hebdomadaire du kilométrage", "Weekly mileage prompt", "تذكير أسبوعي بالمسافة"),
                           isOn: Binding(get: { store.state.reminders.mileagePrompts ?? false },
                                         set: { value in Task { await store.update { $0.reminders.mileagePrompts = value } } }))
                    if notificationStatus == .denied {
                        Button(store.state.language.text("Ouvrir les réglages des notifications", "Open notification settings", "فتح إعدادات الإشعارات")) {
                            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                        }
                    } else if notificationStatus == .notDetermined {
                        Button(store.state.language.text("Autoriser les notifications", "Allow notifications", "السماح بالإشعارات")) {
                            Task {
                                if await NotificationManager.requestPermission() { NotificationManager.reconcile(state: store.state) }
                                notificationStatus = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
                            }
                        }
                    }
                    Stepper(store.state.language.text("Premier seuil : \(store.state.reminders.kmFirst) km", "First threshold: \(store.state.reminders.kmFirst) km", "الحد الأول: \(store.state.reminders.kmFirst) كم"), value: store.binding(\.reminders.kmFirst), in: 100...5000, step: 100)
                    Stepper(store.state.language.text("Deuxième seuil : \(store.state.reminders.kmSecond) km", "Second threshold: \(store.state.reminders.kmSecond) km", "الحد الثاني: \(store.state.reminders.kmSecond) كم"), value: store.binding(\.reminders.kmSecond), in: 100...5000, step: 100)
                    Stepper(store.state.language.text("Jours avant : \(store.state.reminders.daysBefore)", "Days before: \(store.state.reminders.daysBefore)", "أيام قبل الموعد: \(store.state.reminders.daysBefore)"), value: store.binding(\.reminders.daysBefore), in: 1...90)
                }
            }
            .confirmationDialog(store.state.language.text("Changer la devise ?", "Change currency?", "تغيير العملة؟"),
                                isPresented: Binding(get: { pendingCurrency != nil }, set: { if !$0 { pendingCurrency = nil } })) {
                Button(store.state.language.text("Confirmer", "Confirm", "تأكيد")) {
                    if let currency = pendingCurrency { Task { await store.update { $0.currency = currency } } }
                    pendingCurrency = nil
                }
                Button(store.state.language.text("Annuler", "Cancel", "إلغاء"), role: .cancel) { pendingCurrency = nil }
            } message: {
                Text(store.state.language.text("Les montants existants seront affichés dans la nouvelle devise sans conversion.",
                    "Existing amounts will be displayed in the new currency without conversion.", "ستعرض المبالغ الحالية بالعملة الجديدة دون تحويل."))
            }
            .task(id: scenePhase) {
                notificationStatus = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
                if scenePhase == .active { NotificationManager.reconcile(state: store.state) }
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
                    let data = pending
                    pending = nil
                    Task {
                        let ok = if let data { await store.mergeBackup(data) } else { false }
                        message = ok ? store.state.language.text("Sauvegarde importée.", "Backup imported.", "تم استيراد النسخة.") :
                            store.state.language.text("Import impossible.", "Import failed.", "تعذر الاستيراد.")
                    }
                }
                Button(store.state.language.text("Annuler", "Cancel", "إلغاء"), role: .cancel) { pending = nil }
            } message: {
                Text(mergePreview)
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
            LabeledContent(store.state.language.text("Coût moyen", "Average cost", "متوسط التكلفة"), value: costs.isEmpty ? "—" : "\(average.formatted()) \(store.state.currency)")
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
                let calendar = MaintenanceCalculator.calendar
                let hasRecentCosts = store.state.records.contains { record in
                    record.cost != nil && record.date >= (months.first?.month ?? Date()) &&
                        calendar.startOfDay(for: record.date) <= calendar.startOfDay(for: Date())
                }
                if !hasRecentCosts {
                    Text(store.state.language.text("Ajoutez un coût à une vidange pour voir le graphique.", "Add a cost to a service to see the chart.", "أضف تكلفة لخدمة لعرض الرسم."))
                        .foregroundColor(.secondary)
                } else {
                Chart(months) { month in
                    BarMark(x: .value(store.state.language.text("Mois", "Month", "الشهر"), month.month, unit: .month),
                            y: .value(store.state.language.text("Coût", "Cost", "التكلفة"), month.amount))
                        .foregroundStyle(Color.vrAccent)
                }
                .frame(height: 180)
                DisclosureGroup(store.state.language.text("Valeurs mensuelles", "Monthly values", "القيم الشهرية")) {
                    ForEach(months) { month in
                        LabeledContent(month.month.formatted(.dateTime.month(.wide).year()),
                                       value: "\(month.amount.formatted()) \(store.state.currency)")
                    }
                }
                }
            }
        }
        .navigationTitle(store.state.language == .en ? "Statistics" : (store.state.language == .ar ? "الإحصائيات" : "Statistiques"))
    }
}

struct RecoveryView: View {
    @EnvironmentObject private var store: AppStore
    @State private var document = BackupDocument()
    @State private var exporting = false
    @State private var importing = false
    @State private var pending: Data?
    @State private var confirm = false
    @State private var message: String?

    private func t(_ fr: String, _ en: String, _ ar: String) -> String {
        store.state.language.text(fr, en, ar)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(t("Récupération des données", "Data recovery", "استعادة البيانات")).font(.title.bold())
            Text(t("Les fichiers locaux ont été conservés. Exportez-les ou restaurez une sauvegarde valide.",
                   "Local files have been preserved. Export them or restore a valid backup.",
                   "تم الاحتفاظ بالملفات المحلية. صدّرها أو استعد نسخة صالحة."))
            ForEach([false, true], id: \.self) { backup in
                Button(backup ? t("Exporter la copie précédente", "Export previous copy", "تصدير النسخة السابقة")
                              : t("Exporter le fichier local", "Export local file", "تصدير الملف المحلي")) {
                    do { document = BackupDocument(data: try store.recoveryData(backup: backup)); exporting = true }
                    catch { message = t("Export impossible.", "Export failed.", "تعذر التصدير.") }
                }
            }
            Button(t("Restaurer une sauvegarde", "Restore backup", "استعادة نسخة")) { importing = true }
        }
        .padding(24)
        .fileExporter(isPresented: $exporting, document: document, contentType: .json, defaultFilename: "vidange-recovery") { result in
            if case .failure = result { message = t("Export impossible.", "Export failed.", "تعذر التصدير.") }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
            do {
                let url = try result.get()
                let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                pending = try Data(contentsOf: url)
                confirm = true
            } catch { message = t("Lecture impossible.", "Could not read backup.", "تعذرت قراءة النسخة.") }
        }
        .confirmationDialog(t("Restaurer la sauvegarde ?", "Restore backup?", "استعادة النسخة؟"), isPresented: $confirm) {
            Button(t("Restaurer", "Restore", "استعادة")) {
                let data = pending
                pending = nil
                Task {
                    let ok = if let data { await store.recoverBackup(data) } else { false }
                    if !ok { message = t("Restauration impossible.", "Restore failed.", "تعذرت الاستعادة.") }
                }
            }
            Button(t("Annuler", "Cancel", "إلغاء"), role: .cancel) { pending = nil }
        } message: {
            Text(t("Les fichiers existants seront conservés.", "Existing files will be preserved.", "سيتم الاحتفاظ بالملفات الموجودة."))
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK") { message = nil }
        }
    }
}
