package com.vidangereminder.app.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

interface LocalFileCodec {
    fun encode(text: String): String
    fun decode(text: String): String
    fun isEncoded(text: String): Boolean
}

object PlainFileCodec : LocalFileCodec {
    override fun encode(text: String) = text
    override fun decode(text: String) = text
    override fun isEncoded(text: String) = true
}

/** Reads legacy JSON and encrypts new snapshots with a device-bound key. */
class AesFileCodec(private val key: () -> SecretKey = { AndroidFileKeys.get() }) : LocalFileCodec {
    override fun isEncoded(text: String) = text.startsWith("VR1:")
    override fun encode(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val packed = cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return "VR1:" + Base64.getEncoder().encodeToString(packed)
    }
    override fun decode(text: String): String {
        if (!isEncoded(text)) return text
        val packed = Base64.getDecoder().decode(text.removePrefix("VR1:"))
        require(packed.size >= 28) { "Invalid encrypted file" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        return cipher.doFinal(packed.copyOfRange(12, packed.size)).toString(Charsets.UTF_8)
    }
}

private object AndroidFileKeys {
    @Synchronized fun get(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "vidange.local.files.v1"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
}

/** Last known good backup + durable temporary write + atomic replacement. */
class AtomicStore(private val file: File, private val codec: LocalFileCodec = PlainFileCodec) {
    val backup = File(file.path + ".bak")
    fun write(text: String) {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        FileOutputStream(temp).use { stream -> stream.write(codec.encode(text).toByteArray(Charsets.UTF_8)); stream.fd.sync() }
        if (file.exists()) {
            val previous = file.readText()
            if (codec.isEncoded(previous)) Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
            else FileOutputStream(backup).use { stream ->
                stream.write(codec.encode(codec.decode(previous)).toByteArray(Charsets.UTF_8)); stream.fd.sync()
            }
        }
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

