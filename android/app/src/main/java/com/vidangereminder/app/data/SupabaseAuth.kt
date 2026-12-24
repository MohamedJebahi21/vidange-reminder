package com.vidangereminder.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.MessageDigest
import java.security.SecureRandom

data class AuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtSeconds: Long,
    val recovery: Boolean = false,
)

class SupabaseException(val status: Int, override val message: String) : Exception(message)
data class AuthProof(val verifier: String, val recovery: Boolean, val createdAt: Long)

interface SecureSessionStore {
    fun load(): AuthSession?
    fun save(session: AuthSession)
    fun clear()
    fun loadProof(): AuthProof?
    fun saveProof(proof: AuthProof)
    fun clearProof()
}

/** Refresh tokens are encrypted with an Android Keystore AES-GCM key before being persisted. */
class KeystoreSessionStore(context: Context) : SecureSessionStore {
    private val prefs = context.getSharedPreferences("vidange_auth_v1", Context.MODE_PRIVATE)
    private val alias = "vidange.supabase.session.v1"

    override fun load(): AuthSession? = runCatching {
        val packed = prefs.getString("session", null) ?: return null
        val bytes = Base64.decode(packed, Base64.NO_WRAP)
        val ivLength = bytes[0].toInt() and 0xff
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(1, ivLength + 1)))
        val plain = cipher.doFinal(bytes.copyOfRange(ivLength + 1, bytes.size)).toString(StandardCharsets.UTF_8)
        val j = JSONObject(plain)
        AuthSession(j.getString("userId"), j.optString("email"), j.getString("accessToken"), j.getString("refreshToken"), j.getLong("expiresAtSeconds"), j.optBoolean("recovery"))
    }.getOrNull()

    override fun save(session: AuthSession) {
        val plain = JSONObject().put("userId", session.userId).put("email", session.email)
            .put("accessToken", session.accessToken).put("refreshToken", session.refreshToken)
            .put("expiresAtSeconds", session.expiresAtSeconds).put("recovery", session.recovery).toString().toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val packed = byteArrayOf(iv.size.toByte()) + iv + encrypted
        check(prefs.edit().putString("session", Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) { "Could not persist secure session" }
    }

    override fun clear() { prefs.edit().remove("session").commit() }

    override fun loadProof(): AuthProof? = runCatching {
        val text = readEncrypted("proof") ?: return null
        val j = JSONObject(text)
        AuthProof(j.getString("verifier"), j.getBoolean("recovery"), j.getLong("createdAt"))
    }.getOrNull()
    override fun saveProof(proof: AuthProof) {
        writeEncrypted("proof", JSONObject().put("verifier", proof.verifier).put("recovery", proof.recovery).put("createdAt", proof.createdAt).toString())
    }
    override fun clearProof() { check(prefs.edit().remove("proof").commit()) }
    private fun writeEncrypted(name: String, text: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val packed = byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + cipher.doFinal(text.toByteArray(StandardCharsets.UTF_8))
        check(prefs.edit().putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) { "Could not store authentication request" }
    }
    private fun readEncrypted(name: String): String? {
        val packed = prefs.getString(name, null) ?: return null
        val bytes = Base64.decode(packed, Base64.NO_WRAP)
        val ivLength = bytes[0].toInt() and 0xff
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(1, ivLength + 1)))
        return cipher.doFinal(bytes.copyOfRange(ivLength + 1, bytes.size)).toString(StandardCharsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
}

interface SupabaseTransport {
    suspend fun request(method: String, path: String, accessToken: String? = null, body: String? = null, prefer: String? = null): String
}

class UrlConnectionSupabaseTransport(private val baseUrl: String, private val anonKey: String) : SupabaseTransport {
    override suspend fun request(method: String, path: String, accessToken: String?, body: String?, prefer: String?): String = withContext(Dispatchers.IO) {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", anonKey)
            if (accessToken != null) setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
            if (prefer != null) setRequestProperty("Prefer", prefer)
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw SupabaseException(status, parseError(response, status))
            response
        } finally { connection.disconnect() }
    }

    private fun parseError(body: String, status: Int): String = runCatching {
        val j = JSONObject(body)
        listOf("msg", "message", "error_description", "error").firstNotNullOfOrNull { key -> j.optString(key).takeIf { it.isNotBlank() && it != "null" } }
    }.getOrNull() ?: "Supabase request failed ($status)"
}

class SupabaseAuth(private val configured: Boolean, private val transport: SupabaseTransport, private val store: SecureSessionStore) {
    private val refreshMutex = Mutex()
    val isConfigured: Boolean get() = configured
    fun currentSession(): AuthSession? = store.load()

    suspend fun signUp(email: String, password: String): AuthSession? {
        validate(email, password)
        val json = JSONObject().put("email", email.trim()).put("password", password)
        addProof(json, recovery = false)
        val result = JSONObject(transport.request("POST", "/auth/v1/signup?redirect_to=vidangereminder%3A%2F%2Fauth", body = json.toString()))
        return parseSession(result).also { if (it != null) store.save(it) }
    }

    suspend fun signIn(email: String, password: String): AuthSession {
        validate(email, password)
        val body = JSONObject().put("email", email.trim()).put("password", password).toString()
        val response = JSONObject(transport.request("POST", "/auth/v1/token?grant_type=password", body = body))
        return (parseSession(response) ?: throw SupabaseException(401, "Invalid email or password")).also(store::save)
    }

    suspend fun requestPasswordReset(email: String) {
        if (!isConfigured) throw IllegalStateException("Cloud account is unavailable because Supabase is not configured")
        require(email.trim().contains('@')) { "Enter a valid email address" }
        val body = JSONObject().put("email", email.trim())
        addProof(body, recovery = true)
        transport.request("POST", "/auth/v1/recover?redirect_to=vidangereminder%3A%2F%2Fauth", body = body.toString())
    }

    suspend fun receiveAuthLink(link: String): AuthSession {
        val uri = java.net.URI(link)
        require(uri.scheme == "vidangereminder" && uri.host == "auth") { "Invalid authentication link" }
        val fields = (uri.rawFragment ?: uri.rawQuery ?: "").split('&').mapNotNull {
            val pair = it.split('=', limit = 2)
            if (pair.size == 2) pair[0] to java.net.URLDecoder.decode(pair[1], "UTF-8") else null
        }.toMap()
        fields["error_description"]?.let { throw IllegalArgumentException(it) }
        val code = fields["code"] ?: throw IllegalArgumentException("Open the latest email link on the device that requested it")
        val proof = store.loadProof() ?: throw IllegalArgumentException("Request a new email from this device first")
        require(System.currentTimeMillis() - proof.createdAt in 0..86_400_000L) { "Email request expired. Request a new email." }
        val body = JSONObject().put("auth_code", code).put("code_verifier", proof.verifier)
        val response = JSONObject(transport.request("POST", "/auth/v1/token?grant_type=pkce", body = body.toString()))
        val session = (parseSession(response) ?: throw IllegalArgumentException("Email verification returned no session")).copy(recovery = proof.recovery)
        store.save(session)
        runCatching { store.clearProof() }
        return session
    }

    suspend fun updatePassword(password: String) {
        require(password.length >= 6) { "Password must contain at least 6 characters" }
        val session = validSession() ?: throw IllegalStateException("Open the password reset email first")
        transport.request("PUT", "/auth/v1/user", session.accessToken, JSONObject().put("password", password).toString())
        store.save(session.copy(recovery = false))
    }

    suspend fun signOut() {
        val session = store.load()
        store.clear()
        if (session != null) runCatching { transport.request("POST", "/auth/v1/logout", session.accessToken) }
    }

    suspend fun deleteAccount(): String {
        val session = validSession() ?: throw IllegalStateException("Sign in again to delete your account")
        transport.request("POST", "/functions/v1/delete-account", session.accessToken)
        store.clear()
        runCatching { store.clearProof() }
        return session.userId
    }

    suspend fun validSession(): AuthSession? = refreshMutex.withLock {
        val current = store.load() ?: return@withLock null
        if (current.expiresAtSeconds > System.currentTimeMillis() / 1000 + 60) return@withLock current
        try {
            val body = JSONObject().put("refresh_token", current.refreshToken).toString()
            val refreshed = parseSession(JSONObject(transport.request("POST", "/auth/v1/token?grant_type=refresh_token", body = body)))
                ?: throw SupabaseException(401, "Session refresh failed")
            val preserved = refreshed.copy(recovery = current.recovery)
            store.save(preserved)
            preserved
        } catch (e: Exception) {
            if (e is SupabaseException && e.status in listOf(400, 401)) store.clear()
            throw e
        }
    }

    private fun parseSession(j: JSONObject): AuthSession? {
        val access = j.optString("access_token").takeIf(String::isNotBlank) ?: return null
        val refresh = j.optString("refresh_token").takeIf(String::isNotBlank) ?: return null
        val user = j.optJSONObject("user") ?: throw SupabaseException(500, "Authentication response omitted user details")
        val id = user.optString("id").takeIf(String::isNotBlank) ?: throw SupabaseException(500, "Authentication response omitted user ID")
        val expiresAt = j.optLong("expires_at", System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600))
        return AuthSession(id, user.optString("email"), access, refresh, expiresAt)
    }

    private fun validate(email: String, password: String) {
        if (!isConfigured) throw IllegalStateException("Cloud account is unavailable because Supabase is not configured")
        require(email.trim().contains('@')) { "Enter a valid email address" }
        require(password.length >= 6) { "Password must contain at least 6 characters" }
    }
    private fun addProof(body: JSONObject, recovery: Boolean) {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val challenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII)))
        store.saveProof(AuthProof(verifier, recovery, System.currentTimeMillis()))
        body.put("code_challenge", challenge).put("code_challenge_method", "s256")
    }
}
