package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class VisionProvider(val displayName: String) {
    GEMINI("Google Gemini"),
    OPENAI("OpenAI Vision"),
    GROQ("Groq Vision"),
    OPENROUTER("OpenRouter"),
    ANTHROPIC("Anthropic Claude"),
    CUSTOM("Custom Provider")
}

class ApiKeyManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateLegacyPrefsIfNeeded()
    }

    companion object {
        private const val PREFS_NAME = "car360_secure_prefs"
        private const val LEGACY_PREFS_NAME = "cars360_prefs"
        private const val KEY_ENCRYPTED_API_KEY = "enc_vision_api_key"
        private const val KEY_LEGACY_CUSTOM_API_KEY = "custom_gemini_api_key"
        private const val KEYSTORE_ALIAS = "car360_api_key_aes_v1"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORM = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val MODEL_CACHE_PREFIX = "cached_models_"
        private const val MODEL_CACHE_TS_PREFIX = "cached_models_ts_"
        private const val MODEL_CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours

        private val PLACEHOLDER_KEYS = setOf(
            "YOUR_GEMINI_API_KEY",
            "MY_GEMINI_API_KEY",
            "YOUR_API_KEY",
            "API_KEY_HERE"
        )
    }

    private fun migrateLegacyPrefsIfNeeded() {
        try {
            val legacyPrefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyRaw = legacyPrefs.getString(KEY_LEGACY_CUSTOM_API_KEY, null)
            if (!legacyRaw.isNullOrBlank()) {
                val cleaned = cleanKey(legacyRaw)
                if (cleaned.isNotBlank() && prefs.getString(KEY_ENCRYPTED_API_KEY, null).isNullOrBlank()) {
                    setCustomApiKey(cleaned)
                }
                legacyPrefs.edit().clear().apply()
            }
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    fun getCustomApiKey(): String {
        val stored = prefs.getString(KEY_ENCRYPTED_API_KEY, "") ?: ""
        if (stored.isBlank()) return ""
        val decrypted = decryptFromStorage(stored)
        return cleanKey(decrypted)
    }

    fun setCustomApiKey(key: String) {
        val sanitized = cleanKey(key)
        if (sanitized.isBlank()) {
            clearCustomApiKey()
            return
        }
        val encrypted = encryptForStorage(sanitized)
        prefs.edit().putString(KEY_ENCRYPTED_API_KEY, encrypted).apply()
        clearAllCachedModels()
    }

    fun clearCustomApiKey() {
        prefs.edit().remove(KEY_ENCRYPTED_API_KEY).apply()
        clearAllCachedModels()
    }

    private fun cleanKey(key: String?): String {
        if (key.isNullOrBlank()) return ""
        val cleaned = key.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .filter { ch -> !ch.isWhitespace() && !ch.isISOControl() && ch.code in 33..126 }
        return if (cleaned in PLACEHOLDER_KEYS) "" else cleaned
    }

    fun getEffectiveApiKey(): String {
        val customKey = getCustomApiKey()
        if (customKey.isNotBlank()) {
            return customKey
        }

        val buildKey = cleanKey(BuildConfig.GEMINI_API_KEY)
        if (buildKey.isNotBlank()) {
            return buildKey
        }

        val envKey = cleanKey(try { System.getenv("GEMINI_API_KEY") } catch (_: Exception) { null })
        if (envKey.isNotBlank()) {
            return envKey
        }

        return ""
    }

    fun hasValidApiKey(): Boolean = getEffectiveApiKey().isNotBlank()

    fun detectProvider(key: String = getEffectiveApiKey()): VisionProvider {
        val cleaned = cleanKey(key)
        return when {
            cleaned.isBlank() -> VisionProvider.CUSTOM
            cleaned.startsWith("AIza") -> VisionProvider.GEMINI
            cleaned.startsWith("sk-or-") -> VisionProvider.OPENROUTER
            cleaned.startsWith("sk-ant-") -> VisionProvider.ANTHROPIC
            cleaned.startsWith("gsk_") -> VisionProvider.GROQ
            cleaned.startsWith("sk-") -> VisionProvider.OPENAI
            else -> VisionProvider.CUSTOM
        }
    }

    fun getMaskedKey(): String {
        val key = getEffectiveApiKey()
        if (key.isBlank()) return "Not Configured"
        if (key.length <= 8) return "••••••••"
        return "${key.take(5)}••••${key.takeLast(4)}"
    }

    fun getCachedModels(provider: String): List<String> {
        val ts = prefs.getLong("$MODEL_CACHE_TS_PREFIX$provider", 0L)
        if (ts == 0L || (System.currentTimeMillis() - ts) > MODEL_CACHE_TTL_MS) {
            return emptyList()
        }
        val raw = prefs.getString("$MODEL_CACHE_PREFIX$provider", "") ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    fun saveCachedModels(provider: String, models: List<String>) {
        if (models.isEmpty()) return
        prefs.edit()
            .putString("$MODEL_CACHE_PREFIX$provider", models.distinct().joinToString(","))
            .putLong("$MODEL_CACHE_TS_PREFIX$provider", System.currentTimeMillis())
            .apply()
    }

    fun invalidateCachedModels(provider: String) {
        prefs.edit()
            .remove("$MODEL_CACHE_PREFIX$provider")
            .remove("$MODEL_CACHE_TS_PREFIX$provider")
            .apply()
    }

    private fun clearAllCachedModels() {
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(MODEL_CACHE_PREFIX) || it.startsWith(MODEL_CACHE_TS_PREFIX) }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    private fun getOrCreateKeyStoreKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    private fun encryptForStorage(plainText: String): String {
        val secretKey = getOrCreateKeyStoreKey()
        if (secretKey != null) {
            try {
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val cipherB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
                return "v1:$ivB64:$cipherB64"
            } catch (_: Throwable) {
                // Fall through to encoded local representation in non-Keystore environments
            }
        }
        val b64 = Base64.encodeToString(plainText.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return "v0:$b64"
    }

    private fun decryptFromStorage(stored: String): String {
        if (stored.startsWith("v1:")) {
            val parts = stored.split(":", limit = 3)
            if (parts.size == 3) {
                val secretKey = getOrCreateKeyStoreKey() ?: return ""
                return try {
                    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
                } catch (_: Throwable) {
                    ""
                }
            }
            return ""
        }
        if (stored.startsWith("v0:")) {
            return try {
                val bytes = Base64.decode(stored.removePrefix("v0:"), Base64.NO_WRAP)
                String(bytes, StandardCharsets.UTF_8)
            } catch (_: Throwable) {
                ""
            }
        }
        return stored
    }
}
