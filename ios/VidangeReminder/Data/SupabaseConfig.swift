import Foundation

struct SupabaseConfig {
    static let url: URL? = {
        guard let raw = Bundle.main.object(forInfoDictionaryKey: "SUPABASE_URL") as? String,
              let url = URL(string: raw.trimmingCharacters(in: .whitespacesAndNewlines)),
              url.scheme == "https", let host = url.host, !host.isEmpty else { return nil }
        return url
    }()
    static let anonKey: String = (Bundle.main.object(forInfoDictionaryKey: "SUPABASE_ANON_KEY") as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    static var isConfigured: Bool { url != nil && isPublicClientKey(anonKey) }
    static func isPublicClientKey(_ key: String) -> Bool {
        if key.hasPrefix("sb_publishable_") && key.count > 20 { return true }
        if key.hasPrefix("sb_secret_") || key.contains("YOUR_") { return false }
        let parts = key.split(separator: ".")
        guard parts.count == 3 else { return false }
        var payload = String(parts[1]).replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        payload += String(repeating: "=", count: (4 - payload.count % 4) % 4)
        guard let data = Data(base64Encoded: payload), let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return false }
        return object["role"] as? String == "anon"
    }
}

