import Foundation

struct CloudScope: Codable, Equatable {
    var initialized = false
    var known: [String: Int] = [:]
    var pending: [String: CloudMutation] = [:]
    var conflicts: [String: CloudConflict] = [:]
    var resolved: [CloudConflict] = []
    var baseline: [String: CloudMutation]?
    var lastSync: TimeInterval?
}

final class CloudJournal: @unchecked Sendable {
    private let lock = NSRecursiveLock()
    private let file: URL
    private var scopes: [String: CloudScope]
    init(directory: URL) throws {
        file = directory.appendingPathComponent("supabase_sync_v1.json")
        let backup = file.appendingPathExtension("bak")
        if !FileManager.default.fileExists(atPath: file.path) && !FileManager.default.fileExists(atPath: backup.path) { scopes = [:] }
        else {
            do { scopes = try JSONDecoder().decode([String: CloudScope].self, from: Data(contentsOf: file)) }
            catch { scopes = try JSONDecoder().decode([String: CloudScope].self, from: Data(contentsOf: backup)) }
        }
    }
    func scope(_ id: String) -> CloudScope {
        lock.lock(); defer { lock.unlock() }
        return scopes[id] ?? CloudScope()
    }
    func removeAccount(_ id: String) throws {
        lock.lock(); defer { lock.unlock() }
        let previous = scopes
        scopes.removeValue(forKey: id)
        do {
            try save()
            let backup = file.appendingPathExtension("bak")
            if FileManager.default.fileExists(atPath: backup.path) { try FileManager.default.removeItem(at: backup) }
        } catch { scopes = previous; throw error }
    }
    func update(_ id: String, _ edit: (inout CloudScope) -> Void) throws {
        lock.lock(); defer { lock.unlock() }
        var next = scope(id)
        edit(&next)
        guard next != scope(id) else { return }
        let previous = scopes
        scopes[id] = next
        do { try save() } catch { scopes = previous; throw error }
    }
    private func save() throws {
        let data = try JSONEncoder().encode(scopes)
        let fm = FileManager.default
        if fm.fileExists(atPath: file.path) {
            let backup = file.appendingPathExtension("bak")
            try? fm.removeItem(at: backup)
            try fm.copyItem(at: file, to: backup)
        }
        try data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
    func recordChanges(_ user: String, old: AppState, new: AppState) throws {
        guard scope(user).initialized else { return }
        try diff(user, from: CloudMapping.rows(old, userId: user), to: CloudMapping.rows(new, userId: user))
    }
    func recoverUnqueued(_ user: String, state: AppState) throws {
        guard let baseline = scope(user).baseline else { return }
        try diff(user, from: baseline, to: CloudMapping.rows(state, userId: user))
    }
    private func diff(_ user: String, from: [String: CloudMutation], to: [String: CloudMutation]) throws {
        try update(user) { scope in
            for key in Set(from.keys).union(to.keys) {
                guard var mutation = to[key] ?? from[key] else { continue }
                if let old = from[key], let new = to[key], CloudMapping.same(new.entity, old.row, new.row) { continue }
                mutation.operationId = UUID().uuidString
                mutation.baseRevision = scope.pending[key]?.baseRevision ?? scope.known[key]
                mutation.row["deleted_at"] = to[key] == nil ? .string(ISO8601DateFormatter().string(from: Date())) : .null
                scope.pending[key] = mutation
                if var conflict = scope.conflicts[key] { conflict.local = mutation.row; scope.conflicts[key] = conflict }
            }
            let baseline = scope.baseline ?? [:]
            let unchanged = baseline.count == to.count && to.allSatisfy { key, value in
                guard let old = baseline[key] else { return false }
                return CloudMapping.same(value.entity, old.row, value.row)
            }
            if !unchanged { scope.baseline = to }
        }
    }
    func acknowledge(_ user: String, mutation: CloudMutation, revision: Int) throws {
        try update(user) { scope in
            if scope.pending[mutation.key]?.operationId == mutation.operationId { scope.pending.removeValue(forKey: mutation.key) }
            else if var newer = scope.pending[mutation.key] { newer.baseRevision = revision; scope.pending[mutation.key] = newer }
            scope.known[mutation.key] = revision
            scope.conflicts.removeValue(forKey: mutation.key)
        }
    }
    func choose(_ user: String, conflict: CloudConflict, local: Bool) throws {
        try update(user) { scope in
            scope.resolved.append(conflict)
            scope.conflicts.removeValue(forKey: conflict.id)
            if local {
                scope.pending[conflict.id] = CloudMutation(entity: conflict.entity, id: conflict.recordId, row: conflict.local,
                    baseRevision: conflict.remoteRevision > 0 ? conflict.remoteRevision : nil)
            } else { scope.pending.removeValue(forKey: conflict.id); scope.known[conflict.id] = conflict.remoteRevision }
        }
    }
}

@MainActor
final class CloudDataAPI {
    let transport: CloudTransport
    init(transport: CloudTransport) { self.transport = transport }
    func snapshot(_ session: CloudSession) async throws -> [String: CloudMutation] {
        var result: [String: CloudMutation] = [:]
        for entity in ["vehicles", "maintenance_records", "app_settings"] {
            let identity = entity == "app_settings" ? "user_id" : "id"
            var cursor: String?
            while true {
                let encoded = cursor?.addingPercentEncoding(withAllowedCharacters: .alphanumerics)
                let after = encoded.map { "&\(identity)=gt.\($0)" } ?? ""
                let data = try await transport.request("GET", "/rest/v1/\(entity)?select=*&order=\(identity).asc&limit=500\(after)", token: session.accessToken, body: nil, prefer: nil)
                let rows = try JSONDecoder().decode([CloudRow].self, from: data)
                for row in rows {
                    guard row.text("user_id").lowercased() == session.userId.lowercased(), row.integer("revision") > 0 else {
                        throw CloudError.invalid("Cloud schema or ownership is invalid. Apply the supplied SQL migration.")
                    }
                    let mutation = CloudMutation(entity: entity, id: row.text(identity), row: row, baseRevision: row.integer("revision"))
                    result[mutation.key] = mutation
                }
                if rows.count < 500 { break }
                guard let next = rows.last?.text(identity), !next.isEmpty, next != cursor else { throw CloudError.invalid("Cloud pagination did not advance") }
                cursor = next
            }
        }
        return result
    }
    func write(_ mutation: CloudMutation, session: CloudSession) async throws -> CloudRow? {
        let identity = mutation.entity == "app_settings" ? "user_id" : "id"
        let method: String, path: String, prefer: String
        if let revision = mutation.baseRevision {
            method = "PATCH"
            let encoded = mutation.id.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? mutation.id
            path = "/rest/v1/\(mutation.entity)?\(identity)=eq.\(encoded)&revision=eq.\(revision)"
            prefer = "return=representation"
        } else {
            method = "POST"
            path = "/rest/v1/\(mutation.entity)?on_conflict=\(mutation.entity == "app_settings" ? "user_id" : "id,user_id")"
            prefer = "resolution=ignore-duplicates,return=representation"
        }
        let data = try await transport.request(method, path, token: session.accessToken, body: mutation.row, prefer: prefer)
        return try JSONDecoder().decode([CloudRow].self, from: data).first
    }
}

final class CloudSyncEngine: @unchecked Sendable {
    let journal: CloudJournal
    let api: CloudDataAPI
    init(journal: CloudJournal, api: CloudDataAPI) { self.journal = journal; self.api = api }
    func importLocal(_ state: AppState, session: CloudSession, remote: [String: CloudMutation]) throws {
        try journal.update(session.userId) { scope in
            for (key, mutation) in CloudMapping.rows(state, userId: session.userId) {
                if let cloud = remote[key] {
                    if CloudMapping.same(mutation.entity, mutation.row, cloud.row) { scope.known[key] = cloud.baseRevision }
                    else { scope.conflicts[key] = CloudConflict(entity: mutation.entity, recordId: mutation.id, local: mutation.row, remote: cloud.row, remoteRevision: cloud.baseRevision ?? 0) }
                } else { scope.pending[key] = mutation }
            }
            scope.baseline = CloudMapping.rows(state, userId: session.userId)
            scope.initialized = true
        }
    }
    func sync(_ session: CloudSession, local: AppState) async throws -> AppState {
        let user = session.userId
        var remote = try await api.snapshot(session)
        let mutations = journal.scope(user).pending.values.sorted { a, b in
            let order: (CloudMutation) -> Int = { m in
                if m.deleted { return m.entity == "maintenance_records" ? 0 : 1 }
                return m.entity == "vehicles" ? 2 : m.entity == "maintenance_records" ? 3 : 4
            }
            return order(a) == order(b) ? a.key < b.key : order(a) < order(b)
        }
        for mutation in mutations {
            if journal.scope(user).conflicts[mutation.key] != nil { continue }
            if mutation.entity == "maintenance_records" && !mutation.deleted {
                let parentId = mutation.row.text("vehicle_id")
                let parent = remote["vehicles:" + parentId]
                if parent == nil || parent?.row.isLive == false {
                    if let original = CloudMapping.rows(local, userId: user)["vehicles:" + parentId] {
                        try journal.update(user) { $0.conflicts[original.key] = CloudConflict(entity: "vehicles", recordId: parentId, local: original.row, remote: parent?.row ?? [:], remoteRevision: parent?.baseRevision ?? 0) }
                    }
                    continue
                }
            }
            let cloud = remote[mutation.key]
            if mutation.baseRevision != cloud?.baseRevision {
                if let cloud, CloudMapping.same(mutation.entity, mutation.row, cloud.row) {
                    try journal.acknowledge(user, mutation: mutation, revision: cloud.baseRevision ?? 1)
                } else {
                    try journal.update(user) { $0.conflicts[mutation.key] = CloudConflict(entity: mutation.entity, recordId: mutation.id,
                        local: journal.scope(user).pending[mutation.key]?.row ?? mutation.row, remote: cloud?.row ?? [:], remoteRevision: cloud?.baseRevision ?? 0) }
                }
                continue
            }
            if cloud == nil && mutation.deleted { try journal.acknowledge(user, mutation: mutation, revision: 0); continue }
            if let written = try await api.write(mutation, session: session) {
                try journal.acknowledge(user, mutation: mutation, revision: written.integer("revision", 1))
                remote[mutation.key] = CloudMutation(entity: mutation.entity, id: mutation.id, row: written, baseRevision: written.integer("revision", 1))
            } else {
                remote = try await api.snapshot(session)
                if let current = remote[mutation.key], CloudMapping.same(mutation.entity, mutation.row, current.row) {
                    try journal.acknowledge(user, mutation: mutation, revision: current.baseRevision ?? 1)
                } else {
                    try journal.update(user) { $0.conflicts[mutation.key] = CloudConflict(entity: mutation.entity, recordId: mutation.id,
                        local: journal.scope(user).pending[mutation.key]?.row ?? mutation.row, remote: remote[mutation.key]?.row ?? [:], remoteRevision: remote[mutation.key]?.baseRevision ?? 0) }
                }
            }
        }
        remote = try await api.snapshot(session)
        for parent in journal.scope(user).conflicts.values where parent.entity == "vehicles" && parent.local.isLive && (parent.remote.isEmpty || !parent.remote.isLive) {
            for record in local.records where record.vehicleId == parent.recordId {
                let key = "maintenance_records:" + record.id
                if journal.scope(user).conflicts[key] == nil, let mutation = CloudMapping.rows(local, userId: user)[key] {
                    let cloud = remote[key]
                    try journal.update(user) { $0.conflicts[key] = CloudConflict(entity: mutation.entity, recordId: mutation.id, local: mutation.row, remote: cloud?.row ?? [:], remoteRevision: cloud?.baseRevision ?? 0) }
                }
            }
        }
        try journal.update(user) { scope in
            for (key, value) in remote where scope.pending[key] == nil && scope.conflicts[key] == nil { scope.known[key] = value.baseRevision }
        }
        let scope = journal.scope(user)
        for (key, value) in scope.pending { remote[key] = value }
        for (key, conflict) in scope.conflicts { remote[key] = CloudMutation(entity: conflict.entity, id: conflict.recordId, row: conflict.local) }
        return try CloudMapping.state(remote, fallback: local)
    }
}
