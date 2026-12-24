import Foundation
import Combine
import Network

@MainActor
final class CloudAccountStore: ObservableObject {
    @Published private(set) var email: String?
    @Published private(set) var busy = false
    @Published private(set) var message: String?
    @Published private(set) var error: String?
    @Published private(set) var recovery = false
    @Published private(set) var preview: [String: CloudMutation]?
    @Published private(set) var conflicts: [CloudConflict] = []
    var configured: Bool { SupabaseConfig.isConfigured }
    var syncHealth: CloudScope? {
        guard let owner = client?.session?.userId else { return nil }
        return engine?.journal.scope(owner)
    }
    unowned let store: AppStore
    private let directory: URL
    private let client: SupabaseClient?
    private let engine: CloudSyncEngine?
    private let monitor = NWPathMonitor()
    private var running: Task<Void, Never>?
    private var retryTask: Task<Void, Never>?
    private var retryAttempt = 0
    private var resyncRequested = false
    private var deferredAuthURL: URL?

    init(store: AppStore, directory: URL) {
        self.store = store; self.directory = directory
        do {
            let journal = try CloudJournal(directory: directory)
            if let url = SupabaseConfig.url, SupabaseConfig.isConfigured {
                let transport = SupabaseHTTPTransport(baseURL: url, publishableKey: SupabaseConfig.anonKey)
                client = SupabaseClient(transport: transport)
                engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: transport))
                email = client?.session?.email
            } else { client = nil; engine = nil }
        } catch {
            client = nil; engine = nil
            self.error = "Cloud queue could not be read. Local data is preserved: \(error.localizedDescription)"
        }
        monitor.pathUpdateHandler = { [weak self] path in
            if path.status == .satisfied { Task { @MainActor [weak self] in self?.syncNow() } }
        }
        monitor.start(queue: DispatchQueue(label: "vidange.cloud.connectivity"))
        if email != nil { perform { try await self.prepareAccount() } }
    }

    deinit { monitor.cancel(); retryTask?.cancel() }

    func recordLocalChange(old: AppState, new: AppState) async {
        guard let owner = new.ownerId, let journal = engine?.journal else { return }
        do {
            try await Task.detached(priority: .utility) { try journal.recordChanges(owner, old: old, new: new) }.value
            CloudBackgroundSync.schedule()
            syncNow()
        }
        catch { self.error = "Saved locally. Cloud queue needs attention: \(error.localizedDescription)" }
    }

    func rememberApplied(_ state: AppState) async throws {
        guard let owner = state.ownerId, let journal = engine?.journal, journal.scope(owner).initialized else { return }
        try await Task.detached(priority: .utility) {
            try journal.update(owner) {
                $0.baseline = CloudMapping.rows(state, userId: owner)
                $0.lastSync = Date().timeIntervalSince1970
            }
        }.value
    }

    func signIn(email: String, password: String) { perform {
        guard let client = self.client else { throw CloudError.invalid("Supabase is not configured") }
        try await client.signIn(email: email, password: password)
        try await self.prepareAccount()
    } }
    func signUp(email: String, password: String) { perform {
        guard let client = self.client else { throw CloudError.invalid("Supabase is not configured") }
        if try await client.signUp(email: email, password: password) == nil { self.message = "Check your email to confirm your account, then sign in." }
        else { try await self.prepareAccount() }
    } }
    func resetPassword(email: String) { perform {
        try await self.client?.resetPassword(email: email)
        self.message = "If the address is registered, a password reset email has been sent."
    } }
    func receiveAuthLink(_ url: URL) {
        if busy { deferredAuthURL = url; return }
        perform {
            guard let client = self.client else { throw CloudError.invalid("Cloud sync is unavailable") }
            try await client.receiveAuthLink(url)
            try await self.prepareAccount()
        }
    }
    func updatePassword(_ password: String) { perform {
        try await self.client?.updatePassword(password)
        self.recovery = false
        self.message = "Password updated"
    } }
    func signOut() { perform {
        try await self.client?.signOut()
        try await self.switchProfile(nil)
        self.email = nil; self.recovery = false; self.preview = nil; self.conflicts = []
        self.message = "Signed out. Guest data is available; account data remains cached separately."
    } }

    func deleteAccount() { perform {
        guard let client = self.client, let engine = self.engine else { throw CloudError.invalid("Cloud sync is unavailable") }
        let owner = try await client.deleteAccount()
        self.email = nil; self.recovery = false; self.preview = nil; self.conflicts = []
        let directory = self.directory, journal = engine.journal
        do {
            if self.store.state.ownerId == owner { try await self.switchProfile(nil) }
            try await Task.detached(priority: .utility) {
            try journal.removeAccount(owner)
            let files = FileManager.default
            let profile = directory.appendingPathComponent("profile_" + owner.filter { $0.isLetter || $0.isNumber || $0 == "-" } + ".json")
            let backup = directory.appendingPathComponent("vidange_state_v1.json.bak")
            for url in [profile, profile.appendingPathExtension("bak"), backup] where files.fileExists(atPath: url.path) {
                try files.removeItem(at: url)
            }
            for url in try files.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil) where url.lastPathComponent.hasPrefix("before_cloud_") {
                if let data = try? Data(contentsOf: url), let state = try? JSONDecoder().decode(AppState.self, from: data), state.ownerId == owner {
                    try files.removeItem(at: url)
                }
            }
            }.value
            self.message = "Account deleted"
        } catch {
            self.message = "Account deleted online. Local cleanup failed; clear app storage to remove remaining copies."
        }
    } }

    private func prepareAccount() async throws {
        guard let client, let engine else { throw CloudError.invalid("Cloud sync is unavailable") }
        self.email = client.session?.email; self.recovery = client.session?.recovery ?? false
        guard let session = try await client.validSession() else { throw CloudError.invalid("Sign in again to continue") }
        if store.state.ownerId != session.userId {
            try await switchProfile(engine.journal.scope(session.userId).initialized ? session.userId : nil)
        }
        if !engine.journal.scope(session.userId).initialized {
            preview = try await engine.api.snapshot(session)
        } else { try await synchronize(session) }
    }

    func mergeLocal() { perform {
        guard let session = try await self.client?.validSession(), let engine = self.engine, let preview = self.preview else { return }
        try await self.archiveLocal()
        try await self.switchProfile(session.userId, replacement: self.store.state)
        let local = self.store.state
        try await Task.detached(priority: .utility) { try engine.importLocal(local, session: session, remote: preview) }.value
        self.preview = nil
        try await self.synchronize(session)
    } }
    func useCloud() { perform {
        guard let session = try await self.client?.validSession(), let engine = self.engine, let preview = self.preview else { return }
        try await self.archiveLocal()
        let state = try CloudMapping.state(preview, fallback: AppState())
        try await self.switchProfile(session.userId, replacement: state)
        let local = self.store.state
        let journal = engine.journal
        try await Task.detached(priority: .utility) {
            try journal.update(session.userId) { scope in
                scope.initialized = true; scope.pending = [:]; scope.conflicts = [:]
                for (key, mutation) in preview { scope.known[key] = mutation.baseRevision }
                scope.baseline = CloudMapping.rows(local, userId: session.userId)
            }
        }.value
        self.preview = nil
        try await self.synchronize(session)
    } }
    func resolve(_ conflict: CloudConflict, local: Bool) { perform {
        guard let session = try await self.client?.validSession(), let engine = self.engine else { return }
        let conflict = engine.journal.scope(session.userId).conflicts[conflict.id] ?? conflict
        if local && conflict.entity == "maintenance_records" && engine.journal.scope(session.userId).conflicts["vehicles:" + conflict.local.text("vehicle_id")] != nil {
            throw CloudError.invalid("Resolve the vehicle conflict before choosing its history")
        }
        let journal = engine.journal
        try await Task.detached(priority: .utility) {
            if !local && conflict.entity == "vehicles" && (conflict.remote.isEmpty || !conflict.remote.isLive) {
                try journal.update(session.userId) { scope in
                    for (key, mutation) in scope.pending where mutation.entity == "maintenance_records" && mutation.row.text("vehicle_id") == conflict.recordId {
                        scope.resolved.append(CloudConflict(entity: mutation.entity, recordId: mutation.id, local: mutation.row, remote: [:], remoteRevision: mutation.baseRevision ?? 0))
                        scope.pending.removeValue(forKey: key)
                    }
                    for (key, child) in scope.conflicts where child.entity == "maintenance_records" && child.local.text("vehicle_id") == conflict.recordId {
                        scope.resolved.append(child); scope.conflicts.removeValue(forKey: key)
                    }
                }
            }
            try journal.choose(session.userId, conflict: conflict, local: local)
        }.value
        try await self.synchronize(session)
    } }
    func syncNow() {
        guard client?.session != nil else { return }
        if busy { resyncRequested = true; return }
        perform { try await self.prepareAccount() }
    }
    func refreshInBackground() async -> Bool {
        do {
            while busy { try await Task.sleep(nanoseconds: 100_000_000) }
            try Task.checkCancellation()
            guard client?.session != nil, preview == nil else { return true }
            busy = true
            defer { busy = false }
            try await prepareAccount()
            return true
        } catch {
            self.error = error.localizedDescription
            if client?.session == nil, store.state.ownerId != nil { try? await switchProfile(nil) }
            return false
        }
    }
    private func synchronize(_ session: CloudSession) async throws {
        guard let engine, store.state.ownerId == session.userId else { return }
        let local = store.state
        let journal = engine.journal
        try await Task.detached(priority: .utility) { try journal.recoverUnqueued(session.userId, state: local) }.value
        var state = try await engine.sync(session, local: local)
        guard store.state == local else { resyncRequested = true; return }
        state.ownerId = session.userId
        try await store.applyCloud(state, expected: local, rememberCloud: true)
        conflicts = Array(engine.journal.scope(session.userId).conflicts.values).sorted { $0.id < $1.id }
        message = conflicts.isEmpty ? "Last sync just now" : "\(conflicts.count) conflict(s) need your choice"
        email = client?.session?.email
    }

    private func profileURL(_ owner: String?) -> URL { directory.appendingPathComponent("profile_" + (owner ?? "guest").filter { $0.isLetter || $0.isNumber || $0 == "-" } + ".json") }
    private func switchProfile(_ owner: String?, replacement: AppState? = nil) async throws {
        let local = store.state
        if local.ownerId == owner && replacement == nil { return }
        let previousURL = profileURL(local.ownerId), nextURL = profileURL(owner)
        var state = try await Task.detached(priority: .utility) {
            try JSONEncoder().encode(local).write(to: previousURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            if let replacement { return replacement }
            if FileManager.default.fileExists(atPath: nextURL.path) {
                return try JSONDecoder().decode(AppState.self, from: Data(contentsOf: nextURL))
            }
            return AppState()
        }.value
        state.ownerId = owner
        try await store.applyCloud(state, expected: local)
    }
    private func archiveLocal() async throws {
        let local = store.state
        let url = directory.appendingPathComponent("before_cloud_" + UUID().uuidString + ".json")
        try await Task.detached(priority: .utility) {
            try JSONEncoder().encode(local).write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        }.value
    }
    private func perform(_ action: @escaping @MainActor () async throws -> Void) {
        guard !busy else { return }
        busy = true; error = nil; message = nil
        running = Task {
            do { try await action(); retryAttempt = 0; retryTask?.cancel() }
            catch {
                self.error = error.localizedDescription
                if client?.session == nil {
                    email = nil
                    if store.state.ownerId != nil { try? await switchProfile(nil) }
                }
                scheduleRetry()
            }
            busy = false
            if let url = deferredAuthURL { deferredAuthURL = nil; receiveAuthLink(url) }
            else if resyncRequested { resyncRequested = false; syncNow() }
        }
    }
    private func scheduleRetry() {
        guard client?.session != nil, retryAttempt < 8 else { return }
        let delay = min(300.0, pow(2, Double(retryAttempt)) * 5)
        retryAttempt += 1
        retryTask?.cancel()
        retryTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
            guard !Task.isCancelled else { return }
            self?.syncNow()
        }
    }
}
