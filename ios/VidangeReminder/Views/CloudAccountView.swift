import SwiftUI

struct CloudAccountView: View {
    private enum Field: Hashable { case email, password }
    @EnvironmentObject private var store: AppStore
    @EnvironmentObject private var cloud: CloudAccountStore
    @State private var email = ""
    @State private var password = ""
    @State private var registering = false
    @State private var confirmCloud = false
    @State private var confirmDelete = false
    @FocusState private var focusedField: Field?

    private func text(_ fr: String, _ en: String, _ ar: String) -> String {
        switch store.state.language { case .fr: return fr; case .en: return en; case .ar: return ar }
    }
    var body: some View {
        Form {
            if !cloud.configured {
                Section { Text(text("Le cloud n’est pas configuré. Vos données et rappels locaux restent disponibles.", "Cloud sync is not configured. Local data and reminders remain available.", "المزامنة السحابية غير مهيأة. تظل البيانات والتذكيرات المحلية متاحة.")) }
            } else if let account = cloud.email {
                Section(header: Text(text("Compte", "Account", "الحساب"))) {
                    Text(account).textSelection(.enabled)
                    if let scope = cloud.syncHealth {
                        Text(text("Modifications en attente : \(scope.pending.count)", "Pending changes: \(scope.pending.count)", "التغييرات المعلقة: \(scope.pending.count)"))
                            .font(.footnote).foregroundColor(.secondary)
                        if let last = scope.lastSync {
                            Text(text("Dernière synchronisation : ", "Last sync: ", "آخر مزامنة: ") + Date(timeIntervalSince1970: last).formatted())
                                .font(.footnote).foregroundColor(.secondary)
                        }
                    }
                    if cloud.recovery {
                        SecureField(text("Nouveau mot de passe", "New password", "كلمة المرور الجديدة"), text: $password)
                            .textContentType(.newPassword).focused($focusedField, equals: .password)
                            .submitLabel(.done).onSubmit { focusedField = nil }
                        Button(text("Enregistrer le mot de passe", "Save new password", "حفظ كلمة المرور")) { cloud.updatePassword(password); password = "" }.disabled(password.count < 6)
                    }
                    Button(text("Synchroniser", "Sync now", "مزامنة الآن")) { cloud.syncNow() }
                    Button(text("Se déconnecter", "Sign out", "تسجيل الخروج")) { cloud.signOut() }
                    Button(role: .destructive) { confirmDelete = true } label: { Text(text("Supprimer le compte", "Delete account", "حذف الحساب")) }
                }
            } else {
                Section(header: Text(registering ? text("Créer un compte", "Create account", "إنشاء حساب") : text("Connexion", "Sign in", "تسجيل الدخول"))) {
                    TextField(text("Adresse e-mail", "Email address", "البريد الإلكتروني"), text: $email)
                        .keyboardType(.emailAddress).textContentType(.emailAddress).textInputAutocapitalization(.never).autocorrectionDisabled()
                        .focused($focusedField, equals: .email).submitLabel(.next).onSubmit { focusedField = .password }
                    SecureField(text("Mot de passe", "Password", "كلمة المرور"), text: $password)
                        .textContentType(registering ? .newPassword : .password)
                        .focused($focusedField, equals: .password).submitLabel(.done).onSubmit { focusedField = nil }
                    Button(registering ? text("Créer un compte", "Create account", "إنشاء حساب") : text("Se connecter", "Sign in", "تسجيل الدخول")) {
                        focusedField = nil
                        if registering { cloud.signUp(email: email, password: password) } else { cloud.signIn(email: email, password: password) }
                        password = ""
                    }
                    Button(registering ? text("J’ai déjà un compte", "I already have an account", "لدي حساب بالفعل") : text("Créer un compte", "Create account", "إنشاء حساب")) { registering.toggle() }
                    if !registering { Button(text("Mot de passe oublié", "Reset password", "إعادة تعيين كلمة المرور")) { cloud.resetPassword(email: email) }.disabled(!email.contains("@")) }
                }
            }
            if let preview = cloud.preview {
                Section(header: Text(text("Choisir vos données", "Choose your data", "اختر بياناتك"))) {
                    Text(text("Sur cet appareil", "On this device", "على هذا الجهاز") + ": \(store.state.vehicles.count) / \(store.state.records.count)")
                    Text(text("Dans le cloud", "In the cloud", "في السحابة") + ": \(preview.values.filter { $0.entity == "vehicles" && $0.row.isLive }.count) / \(preview.values.filter { $0.entity == "maintenance_records" && $0.row.isLive }.count)")
                    Text(text("Véhicules / vidanges. Les conflits sont conservés pour votre choix. Aucune donnée cloud n’est écrasée automatiquement.", "Vehicles / oil changes. Conflicts are retained for your review. Cloud data is never overwritten automatically.", "السيارات / تغييرات الزيت. يتم الاحتفاظ بالتعارضات لمراجعتها ولا تستبدل البيانات تلقائياً."))
                    Button(text("Fusionner appareil et cloud", "Merge device and cloud", "دمج بيانات الجهاز والسحابة")) { cloud.mergeLocal() }
                    Button(text("Utiliser les données cloud", "Use cloud data", "استخدام البيانات السحابية")) { confirmCloud = true }
                }
            }
            ForEach(cloud.conflicts) { conflict in
                Section(header: Text(conflict.entity + " · " + conflict.recordId)) {
                    DisclosureGroup(text("Comparer les versions", "Compare versions", "مقارنة النسخ")) {
                        Text(text("Appareil", "Device", "الجهاز")).bold()
                        Text(describe(conflict.local)).font(.caption).textSelection(.enabled)
                        Text(text("Cloud", "Cloud", "السحابة")).bold()
                        Text(describe(conflict.remote)).font(.caption).textSelection(.enabled)
                    }
                    Button(text("Garder la version appareil", "Keep device version", "الاحتفاظ بنسخة الجهاز")) { cloud.resolve(conflict, local: true) }
                    Button(text("Garder la version cloud", "Keep cloud version", "الاحتفاظ بالنسخة السحابية")) { cloud.resolve(conflict, local: false) }
                }
            }
            if let message = cloud.message { Section { Text(localizedMessage(message)).foregroundColor(.secondary) } }
            if let error = cloud.error { Section { Text(localizedMessage(error, error: true)).foregroundColor(.red); Button(text("Réessayer", "Retry", "إعادة المحاولة")) { cloud.syncNow() } } }
        }
        .scrollDismissesKeyboard(.interactively)
        .alert(text("Supprimer le compte ?", "Delete account?", "حذف الحساب؟"), isPresented: $confirmDelete) {
            Button(text("Supprimer", "Delete", "حذف"), role: .destructive) { cloud.deleteAccount() }
            Button(text("Annuler", "Cancel", "إلغاء"), role: .cancel) {}
        } message: { Text(text("Le compte et ses données seront supprimés définitivement.", "Your account and synced data will be permanently deleted.", "سيتم حذف حسابك وبياناتك المتزامنة نهائيًا.")) }
        .disabled(cloud.busy)
        .overlay { if cloud.busy { ProgressView().padding(20).background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16)) } }
        .navigationTitle(text("Compte et sync", "Account & sync", "الحساب والمزامنة"))
        .alert(text("Charger le cloud ?", "Load cloud data?", "تحميل البيانات السحابية؟"), isPresented: $confirmCloud) {
            Button(text("Continuer", "Continue", "متابعة")) { cloud.useCloud() }
            Button(text("Annuler", "Cancel", "إلغاء"), role: .cancel) {}
        } message: { Text(text("Une copie locale est conservée avant le remplacement des données affichées.", "A local backup is kept before replacing the data shown on this device.", "يتم حفظ نسخة محلية قبل استبدال البيانات المعروضة على الجهاز.")) }
    }
    private func localizedMessage(_ message: String, error: Bool = false) -> String {
        if store.state.language == .en { return message }
        if error { return text("La synchronisation a échoué. Vérifiez la connexion et réessayez.", "", "فشلت المزامنة. تحقق من الاتصال وحاول مجددًا.") }
        if message.hasPrefix("Check your email") { return text("Vérifiez votre e-mail pour confirmer votre compte.", "", "تحقق من بريدك لتأكيد الحساب.") }
        if message.hasPrefix("If the address") { return text("Un e-mail de réinitialisation a été envoyé si le compte existe.", "", "إذا كان الحساب موجودًا فسيصلك بريد لإعادة التعيين.") }
        if message.hasPrefix("Signed out") { return text("Déconnexion effectuée.", "", "تم تسجيل الخروج.") }
        if message.hasPrefix("Account deleted online") { return text("Compte supprimé en ligne. Effacez les données de l’application pour retirer les copies locales restantes.", "", "تم حذف الحساب عبر الإنترنت. امسح بيانات التطبيق لإزالة النسخ المحلية المتبقية.") }
        if message.hasPrefix("Account deleted") { return text("Compte supprimé.", "", "تم حذف الحساب.") }
        if message.hasPrefix("Password updated") { return text("Mot de passe modifié.", "", "تم تحديث كلمة المرور.") }
        if message.contains("conflict") { return text("Des conflits nécessitent votre attention.", "", "توجد تعارضات تحتاج إلى مراجعة.") }
        return text("Synchronisation terminée.", "", "اكتملت المزامنة.")
    }
    private func describe(_ row: CloudRow) -> String {
        let encoder = JSONEncoder(); encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(row.filter { !["user_id", "updated_at", "revision"].contains($0.key) }) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }
}
