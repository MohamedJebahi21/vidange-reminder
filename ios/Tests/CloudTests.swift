import XCTest
@testable import VidangeCloudCore

private final class MemorySessions: CloudSessionStorage {
    var value: CloudSession?
    var proof: CloudAuthProof?
    func load() throws -> CloudSession? { value }
    func save(_ session: CloudSession) throws { value = session }
    func clear() throws { value = nil }
    func loadProof() throws -> CloudAuthProof? { proof }
    func saveProof(_ proof: CloudAuthProof) throws { self.proof = proof }
    func clearProof() throws { proof = nil }
}

private final class FakeCloud: CloudTransport {
    var online = true
    var failAfterCommit = false
    var authReply: CloudRow = [:]
    var authError: Error?
    var rows: [String: [String: CloudRow]] = [:]
    var calls: [String] = []
    func request(_ method: String, _ path: String, token: String?, body: CloudRow?, prefer: String?) async throws -> Data {
        calls.append(method + " " + path)
        guard online else { throw URLError(.notConnectedToInternet) }
        if path.hasPrefix("/auth/") {
            if let authError { throw authError }
            return try JSONEncoder().encode(authReply)
        }
        let components = URLComponents(string: "https://test.invalid" + path)!
        let query = (components.queryItems ?? []).reduce(into: [String: String]()) { $0[$1.name] = $1.value }
        let table = components.path.components(separatedBy: "/").last!
        let identity = table == "app_settings" ? "user_id" : "id"
        if method == "GET" {
            let list = Array(rows[table, default: [:]].values).sorted { $0.text(identity) < $1.text(identity) }
            let cursor = query[identity].flatMap { $0.hasPrefix("gt.") ? String($0.dropFirst(3)) : nil }
            return try JSONEncoder().encode(Array(list.filter { cursor == nil || $0.text(identity) > cursor! }.prefix(500)))
        }
        var row = body!
        let id = row.text(identity)
        let existing = rows[table]?[id]
        if method == "POST" && existing != nil { return Data("[]".utf8) }
        if method == "PATCH", existing?.integer("revision") != Int((query["revision"] ?? "").replacingOccurrences(of: "eq.", with: "")) { return Data("[]".utf8) }
        row["revision"] = .number(Double((existing?.integer("revision") ?? 0) + 1))
        rows[table, default: [:]][id] = row
        if failAfterCommit { failAfterCommit = false; throw URLError(.networkConnectionLost) }
        return try JSONEncoder().encode([row])
    }
}

@MainActor
final class CloudTests: XCTestCase {
    private let user = "11111111-1111-4111-8111-111111111111"
    private func session() -> CloudSession { CloudSession(userId: user, email: "a@b.test", accessToken: "access", refreshToken: "refresh", expiresAt: Date().timeIntervalSince1970 + 3600) }
    private func state(_ mileage: Int = 100) -> AppState {
        var s = AppState()
        s.vehicles = [Vehicle(id: "v1", name: "Car", brand: "A", model: "B", year: "2025", currentMileage: mileage, createdAt: try! CloudMapping.parseDay("2026-01-01"))]
        return s
    }
    private func directory() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: url) }
        return url
    }
    func testAuthenticationPersistsAndRefreshesTokens() async throws {
        let fake = FakeCloud(), memory = MemorySessions()
        fake.authReply = ["access_token": .string("a"), "refresh_token": .string("r"), "expires_in": .number(3600), "user": .object(["id": .string(user), "email": .string("a@b.test")])]
        let client = SupabaseClient(transport: fake, storage: memory, configured: true)
        try await client.signIn(email: "a@b.test", password: "password")
        XCTAssertEqual(memory.value?.userId, user)
        memory.value?.expiresAt = 0
        let refreshed = try await client.validSession()
        XCTAssertEqual(refreshed?.refreshToken, "r")
        XCTAssertTrue(fake.calls.last!.contains("refresh_token"))
    }
    func testSignupConfirmationAndAuthenticationError() async throws {
        let fake = FakeCloud(), memory = MemorySessions()
        fake.authReply = ["user": .object(["id": .string(user)])]
        let client = SupabaseClient(transport: fake, storage: memory, configured: true)
        let session = try await client.signUp(email: "a@b.test", password: "password")
        XCTAssertNil(session); XCTAssertNil(memory.value)
        fake.authError = CloudError.http(400, "Invalid credentials")
        do { try await client.signIn(email: "a@b.test", password: "password"); XCTFail("Expected authentication error") }
        catch { XCTAssertNil(memory.value) }
    }
    func testLogoutOfflineAndPasswordRecovery() async throws {
        let fake = FakeCloud(), memory = MemorySessions()
        memory.value = session()
        let client = SupabaseClient(transport: fake, storage: memory, configured: true)
        fake.online = false
        try await client.signOut(); XCTAssertNil(memory.value)
        fake.online = true
        fake.authReply = ["id": .string(user), "email": .string("a@b.test")]
        try await client.resetPassword(email: "a@b.test")
        fake.authReply = ["access_token": .string("a"), "refresh_token": .string("r"), "expires_in": .number(3600), "user": .object(["id": .string(user), "email": .string("a@b.test")])]
        try await client.receiveAuthLink(URL(string: "vidangereminder://auth?code=verified-code")!)
        XCTAssertTrue(memory.value!.recovery)
        try await client.updatePassword("new-password")
        XCTAssertFalse(memory.value!.recovery)
    }
    func testOfflineReplayAndDuplicatePrevention() async throws {
        let dir = try directory(), fake = FakeCloud()
        var journal = try CloudJournal(directory: dir)
        var engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        var local = state()
        local.records = [MaintenanceRecord(id: "r1", vehicleId: "v1", date: try CloudMapping.parseDay("2026-01-01"), mileage: 50)]
        try engine.importLocal(local, session: session(), remote: [:])
        fake.online = false
        do { _ = try await engine.sync(session(), local: local); XCTFail("Expected offline error") } catch {}
        journal = try CloudJournal(directory: dir)
        XCTAssertEqual(journal.scope(user).pending.count, 3)
        engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        fake.online = true
        let first = try await engine.sync(session(), local: local)
        let second = try await engine.sync(session(), local: first)
        XCTAssertEqual(second.vehicles.count, 1)
        XCTAssertEqual(second.records.count, 1)
        XCTAssertEqual(fake.rows["vehicles"]?.count, 1)
        XCTAssertTrue(journal.scope(user).pending.isEmpty)
    }
    func testInterruptedUploadIsIdempotent() async throws {
        let fake = FakeCloud(), journal = try CloudJournal(directory: directory())
        let engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        try engine.importLocal(state(), session: session(), remote: [:])
        fake.failAfterCommit = true
        do { _ = try await engine.sync(session(), local: state()); XCTFail("Expected lost response") } catch {}
        let result = try await engine.sync(session(), local: state())
        XCTAssertEqual(result.vehicles.count, 1); XCTAssertEqual(fake.rows["vehicles"]?.count, 1)
    }
    func testBidirectionalEditsAndConflictChoice() async throws {
        let fake = FakeCloud(), journal = try CloudJournal(directory: directory())
        let engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        try engine.importLocal(state(), session: session(), remote: [:])
        let original = try await engine.sync(session(), local: state())
        try journal.recordChanges(user, old: original, new: state(150))
        fake.rows["vehicles"]?["v1"]?["current_mileage"] = .number(200)
        fake.rows["vehicles"]?["v1"]?["revision"] = .number(2)
        let conflicted = try await engine.sync(session(), local: state(150))
        XCTAssertEqual(conflicted.vehicles.first?.currentMileage, 150)
        XCTAssertEqual(journal.scope(user).conflicts.count, 1)
        let conflict = journal.scope(user).conflicts.values.first!
        try journal.choose(user, conflict: conflict, local: false)
        let resolved = try await engine.sync(session(), local: conflicted)
        XCTAssertEqual(resolved.vehicles.first?.currentMileage, 200)
        XCTAssertEqual(journal.scope(user).resolved.count, 1)
    }
    func testQueueEditsDuringUploadKeepNewestOperation() throws {
        let journal = try CloudJournal(directory: directory())
        try journal.update(user) { $0.initialized = true }
        try journal.recordChanges(user, old: AppState(), new: state())
        let old = journal.scope(user).pending["vehicles:v1"]!
        try journal.recordChanges(user, old: state(), new: state(300))
        try journal.acknowledge(user, mutation: old, revision: 1)
        XCTAssertEqual(journal.scope(user).pending["vehicles:v1"]?.row.integer("current_mileage"), 300)
        XCTAssertEqual(journal.scope(user).pending["vehicles:v1"]?.baseRevision, 1)
        XCTAssertTrue(journal.scope("other-user").pending.isEmpty)
    }
    func testGuestImportRetainsCloudConflictsAndCalendarDays() throws {
        let journal = try CloudJournal(directory: directory()), fake = FakeCloud()
        let engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        let remote = CloudMapping.rows(state(500), userId: user)
        XCTAssertFalse(journal.scope(user).initialized)
        try engine.importLocal(state(100), session: session(), remote: remote)
        XCTAssertEqual(journal.scope(user).conflicts.count, 1)
        XCTAssertEqual(CloudMapping.day(try CloudMapping.parseDay("2026-01-31")), "2026-01-31")
    }
    func testPublicConfigurationRejectsPrivilegedKeys() {
        XCTAssertTrue(SupabaseConfig.isPublicClientKey("sb_publishable_test-public-key"))
        XCTAssertFalse(SupabaseConfig.isPublicClientKey("sb_secret_do-not-use-in-a-client"))
        XCTAssertFalse(SupabaseConfig.isPublicClientKey(""))
    }
    func testTombstonesAndOfflineHistoryRetainConflictCopies() async throws {
        let fake = FakeCloud(), journal = try CloudJournal(directory: directory())
        let engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        try engine.importLocal(state(), session: session(), remote: [:])
        let first = try await engine.sync(session(), local: state())
        var local = first
        local.records = [MaintenanceRecord(id: "r2", vehicleId: "v1", date: try CloudMapping.parseDay("2026-01-01"), mileage: 50)]
        try journal.recordChanges(user, old: first, new: local)
        fake.rows["vehicles"]?["v1"]?["deleted_at"] = .string("2026-12-19T00:00:00Z")
        fake.rows["vehicles"]?["v1"]?["revision"] = .number(2)
        let result = try await engine.sync(session(), local: local)
        XCTAssertEqual(result.vehicles.count, 1); XCTAssertEqual(result.records.count, 1)
        XCTAssertEqual(journal.scope(user).conflicts.count, 2)
    }
    func testLocalDeletionsReplayWithoutResurrection() async throws {
        let fake = FakeCloud(), journal = try CloudJournal(directory: directory())
        let engine = CloudSyncEngine(journal: journal, api: CloudDataAPI(transport: fake))
        try engine.importLocal(state(), session: session(), remote: [:])
        let first = try await engine.sync(session(), local: state())
        var deleted = first; deleted.vehicles = []
        try journal.recordChanges(user, old: first, new: deleted)
        let result = try await engine.sync(session(), local: deleted)
        XCTAssertTrue(result.vehicles.isEmpty)
        XCTAssertFalse(fake.rows["vehicles"]!["v1"]!.isLive)
    }
    func testUnrequestedEmailCallbackIsRejected() async throws {
        let client = SupabaseClient(transport: FakeCloud(), storage: MemorySessions(), configured: true)
        do { try await client.receiveAuthLink(URL(string: "vidangereminder://auth?code=unrequested")!); XCTFail("Expected PKCE request check") }
        catch { }
    }
}
