package com.vidangereminder.app.data

import com.vidangereminder.app.BuildConfig

object SupabaseConfig {
    val url: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    val anonKey: String = BuildConfig.SUPABASE_ANON_KEY
    val isConfigured: Boolean
        get() = runCatching {
            val uri = java.net.URI(url)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && isPublicClientKey(anonKey)
        }.getOrDefault(false)

    internal fun isPublicClientKey(key: String): Boolean {
        if (key.startsWith("sb_publishable_") && key.length > 20) return true
        if (key.startsWith("sb_secret_") || key.contains("YOUR_")) return false
        return runCatching {
            val payload = java.util.Base64.getUrlDecoder().decode(key.split('.')[1]).toString(Charsets.UTF_8)
            org.json.JSONObject(payload).optString("role") == "anon"
        }.getOrDefault(false)
    }
}

