import Foundation
import Security
import CryptoKit

protocol CloudSessionStorage {
    func load() throws -> CloudSession?
    func save(_ session: CloudSession) throws
    func clear() throws
    func loadProof() throws -> CloudAuthProof?
    func saveProof(_ proof: CloudAuthProof) throws
    func clearProof() throws
}

struct KeychainSessionStorage: CloudSessionStorage {
    private let service = "com.vidangereminder.app.supabase"
    private let account: String
    init(account: String = "session") { self.account = account }
    private var query: [String: Any] { [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account] }
    func load() throws -> CloudSession? {
        guard let data = try read() else { return nil }
        return try JSONDecoder().decode(CloudSession.self, from: data)
    }
    private func read() throws -> Data? {
        var q = query
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(q as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = result as? Data else { throw CloudError.invalid("Could not read secure session (Keychain)") }
        return data
    }
    func save(_ session: CloudSession) throws {
        try write(JSONEncoder().encode(session))
    }
    private func write(_ data: Data) throws {
        let status = SecItemUpdate(query as CFDictionary, [kSecValueData as String: data] as CFDictionary)
        if status == errSecItemNotFound {
            var q = query
            q[kSecValueData as String] = data
            q[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            guard SecItemAdd(q as CFDictionary, nil) == errSecSuccess else { throw CloudError.invalid("Could not save secure session") }
        } else if status != errSecSuccess { throw CloudError.invalid("Could not update secure session") }
    }
    func clear() throws {
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw CloudError.invalid("Could not remove secure session") }
    }
    func loadProof() throws -> CloudAuthProof? {
        guard let data = try KeychainSessionStorage(account: "pkce").read() else { return nil }
        return try JSONDecoder().decode(CloudAuthProof.self, from: data)
    }
    func saveProof(_ proof: CloudAuthProof) throws { try KeychainSessionStorage(account: "pkce").write(JSONEncoder().encode(proof)) }
    func clearProof() throws { try KeychainSessionStorage(account: "pkce").clear() }
}

protocol CloudTransport {
    func request(_ method: String, _ path: String, token: String?, body: CloudRow?, prefer: String?) async throws -> Data
}

struct SupabaseHTTPTransport: CloudTransport {
    let baseURL: URL
    let publishableKey: String
    var session: URLSession = .shared
    func request(_ method: String, _ path: String, token: String?, body: CloudRow?, prefer: String?) async throws -> Data {
        guard let url = URL(string: baseURL.absoluteString.trimmingCharacters(in: CharacterSet(charactersIn: "/")) + path) else { throw CloudError.invalid("Invalid Supabase URL") }
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 25)
        request.httpMethod = method
        request.setValue(publishableKey, forHTTPHeaderField: "apikey")
        if let token { request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization") }
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body { request.httpBody = try JSONEncoder().encode(body); request.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        if let prefer { request.setValue(prefer, forHTTPHeaderField: "Prefer") }
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw CloudError.invalid("Invalid cloud response") }
        guard (200...299).contains(http.statusCode) else {
            let row = (try? JSONDecoder().decode(CloudRow.self, from: data)) ?? [:]
            let message = ["msg", "message", "error_description", "error"].compactMap { row[$0]?.text }.first ?? "Cloud request failed (HTTP \(http.statusCode))"
            throw CloudError.http(http.statusCode, message)
        }
        return data
    }
}

@MainActor
final class SupabaseClient {
    let transport: CloudTransport
    private let storage: CloudSessionStorage
    private let configured: Bool
    private var refreshTask: Task<CloudSession?, Error>?
    var session: CloudSession? { try? storage.load() }
    init(transport: CloudTransport, storage: CloudSessionStorage = KeychainSessionStorage(), configured: Bool = SupabaseConfig.isConfigured) {
        self.transport = transport; self.storage = storage; self.configured = configured
    }
    private func validate(_ email: String, _ password: String) throws {
        guard configured else { throw CloudError.invalid("Supabase is not configured; local use is available") }
        guard email.contains("@"), password.count >= 6 else { throw CloudError.invalid("Enter a valid email and a password of at least 6 characters") }
    }
    func signUp(email: String, password: String) async throws -> CloudSession? {
        try validate(email, password)
        var body: CloudRow = ["email": .string(email.trimmingCharacters(in: .whitespacesAndNewlines)), "password": .string(password)]
        try addProof(&body, recovery: false)
        let data = try await transport.request("POST", "/auth/v1/signup?redirect_to=vidangereminder%3A%2F%2Fauth", token: nil,
            body: body, prefer: nil)
        let value = try parseSession(data)
        if let value { try storage.save(value) }
        return value
    }
    func signIn(email: String, password: String) async throws {
        try validate(email, password)
        let data = try await transport.request("POST", "/auth/v1/token?grant_type=password", token: nil,
            body: ["email": .string(email.trimmingCharacters(in: .whitespacesAndNewlines)), "password": .string(password)], prefer: nil)
        guard let value = try parseSession(data) else { throw CloudError.invalid("Authentication response omitted its session") }
        try storage.save(value)
    }
    func resetPassword(email: String) async throws {
        guard configured, email.contains("@") else { throw CloudError.invalid("Enter your account email") }
        var body: CloudRow = ["email": .string(email.trimmingCharacters(in: .whitespacesAndNewlines))]
        try addProof(&body, recovery: true)
        _ = try await transport.request("POST", "/auth/v1/recover?redirect_to=vidangereminder%3A%2F%2Fauth", token: nil, body: body, prefer: nil)
    }
    func receiveAuthLink(_ url: URL) async throws {
        guard url.scheme == "vidangereminder", url.host == "auth" else { throw CloudError.invalid("Invalid authentication link") }
        let parts = URLComponents(string: "https://callback.invalid/?" + (url.fragment ?? url.query ?? ""))?.queryItems ?? []
        let values = parts.reduce(into: [String: String]()) { $0[$1.name] = $1.value }
        if let error = values["error_description"] { throw CloudError.invalid(error) }
        guard let code = values["code"], let proof = try storage.loadProof(), (0...86400).contains(Date().timeIntervalSince1970 - proof.createdAt) else {
            throw CloudError.invalid("Open the latest email link on the device that requested it, or request a new email")
        }
        let data = try await transport.request("POST", "/auth/v1/token?grant_type=pkce", token: nil,
            body: ["auth_code": .string(code), "code_verifier": .string(proof.verifier)], prefer: nil)
        guard var session = try parseSession(data) else { throw CloudError.invalid("Email verification returned no session") }
        session.recovery = proof.recovery
        try storage.save(session)
        try storage.clearProof()
    }
    func updatePassword(_ password: String) async throws {
        guard password.count >= 6, let session = try await validSession() else { throw CloudError.invalid("Open the reset email and enter at least 6 characters") }
        _ = try await transport.request("PUT", "/auth/v1/user", token: session.accessToken, body: ["password": .string(password)], prefer: nil)
        var updated = session; updated.recovery = false; try storage.save(updated)
    }
    func signOut() async throws {
        let current = session
        try storage.clear()
        // A failed remote revocation must not prevent local logout when offline.
        if let current { _ = try? await transport.request("POST", "/auth/v1/logout", token: current.accessToken, body: nil, prefer: nil) }
    }

    func deleteAccount() async throws -> String {
        guard let session = try await validSession() else { throw CloudError.invalid("Sign in again to delete your account") }
        _ = try await transport.request("POST", "/functions/v1/delete-account", token: session.accessToken, body: nil, prefer: nil)
        try storage.clear()
        try? storage.clearProof()
        return session.userId
    }
    func validSession() async throws -> CloudSession? {
        if let task = refreshTask { return try await task.value }
        guard let current = try storage.load() else { return nil }
        if current.expiresAt > Date().timeIntervalSince1970 + 60 { return current }
        let task = Task<CloudSession?, Error> {
            do {
                let data = try await transport.request("POST", "/auth/v1/token?grant_type=refresh_token", token: nil, body: ["refresh_token": .string(current.refreshToken)], prefer: nil)
                guard var session = try parseSession(data) else { throw CloudError.invalid("Session refresh omitted tokens") }
                session.recovery = current.recovery
                try storage.save(session)
                return session
            } catch {
                if case CloudError.http(let code, _) = error, code == 400 || code == 401 { try storage.clear() }
                throw error
            }
        }
        refreshTask = task
        defer { refreshTask = nil }
        return try await task.value
    }
    private func parseSession(_ data: Data) throws -> CloudSession? {
        let row = try JSONDecoder().decode(CloudRow.self, from: data)
        guard !row.text("access_token").isEmpty else { return nil }
        guard let user = row["user"]?.object, !user.text("id").isEmpty, !row.text("refresh_token").isEmpty else { throw CloudError.invalid("Authentication response omitted user or refresh token") }
        return CloudSession(userId: user.text("id"), email: user.text("email"), accessToken: row.text("access_token"), refreshToken: row.text("refresh_token"),
            expiresAt: row["expires_at"]?.number ?? Date().timeIntervalSince1970 + (row["expires_in"]?.number ?? 3600))
    }
    private func addProof(_ body: inout CloudRow, recovery: Bool) throws {
        var random = [UInt8](repeating: 0, count: 32)
        guard SecRandomCopyBytes(kSecRandomDefault, random.count, &random) == errSecSuccess else { throw CloudError.invalid("Could not create secure email request") }
        func base64url(_ data: Data) -> String { data.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "") }
        let verifier = base64url(Data(random))
        let challenge = base64url(Data(SHA256.hash(data: Data(verifier.utf8))))
        try storage.saveProof(CloudAuthProof(verifier: verifier, recovery: recovery, createdAt: Date().timeIntervalSince1970))
        body["code_challenge"] = .string(challenge)
        body["code_challenge_method"] = .string("s256")
    }
}
