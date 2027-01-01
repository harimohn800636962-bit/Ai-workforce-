package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val VAULT_TAG = "SecureTokenVault"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "ai_workforce_token_vault_key_v1"
private const val PREFS_NAME = "secure_token_vault"
private const val BACKUP_SUFFIX = "__backup"
private const val UPDATED_SUFFIX = "__updated_at"
private const val GCM_TAG_BITS = 128

enum class VaultSlotCategory(val label: String) {
    AI_PROVIDER("AI Providers"),
    BACKEND("Backend & Auth"),
    CONNECTOR("App Connectors"),
    FIREBASE("Firebase (Read-Only / Auto)")
}

data class TokenVaultSlot(
    val id: String,
    val label: String,
    val category: VaultSlotCategory,
    val description: String,
    val editable: Boolean = true,
    val helperHint: String = "",
    val minLength: Int = 8,
    val requiredPrefix: String? = null
)

data class VaultSlotStatus(
    val slot: TokenVaultSlot,
    val isConfigured: Boolean,
    val maskedValue: String,
    val hasBackup: Boolean,
    val updatedAtMillis: Long
)

object TokenVaultCatalog {
    val slots: List<TokenVaultSlot> = listOf(
        TokenVaultSlot(
            id = "gemini_proxy_token",
            label = "Gemini Backend Proxy Token (Optional)",
            category = VaultSlotCategory.AI_PROVIDER,
            description = "Built-in Gemini uses Firebase AI Logic + App Check automatically (no key required). Use this slot only if you route requests through your own custom HTTPS proxy.",
            helperHint = "Paste your HTTPS proxy bearer token — takes effect without rebuilding the APK.",
            minLength = 12
        ),
        TokenVaultSlot(
            id = "sarvam_proxy_token",
            label = "Sarvam AI Proxy Bearer Token",
            category = VaultSlotCategory.AI_PROVIDER,
            description = "Authorized token for your server-side Sarvam AI HTTPS proxy endpoint.",
            helperHint = "Never paste raw vendor master keys into untrusted endpoints.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "openai_proxy_token",
            label = "OpenAI Compatible Proxy Token",
            category = VaultSlotCategory.AI_PROVIDER,
            description = "Authorized bearer token for your OpenAI-compatible HTTPS backend proxy.",
            helperHint = "Configure your proxy URL in AI Providers.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "anthropic_proxy_token",
            label = "Anthropic Proxy Token",
            category = VaultSlotCategory.AI_PROVIDER,
            description = "Authorized bearer token for your Anthropic HTTPS backend proxy.",
            helperHint = "Keep vendor secrets on your server whenever possible.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "deepseek_proxy_token",
            label = "DeepSeek Proxy Token",
            category = VaultSlotCategory.AI_PROVIDER,
            description = "Authorized bearer token for your DeepSeek HTTPS backend proxy.",
            helperHint = "Keep vendor secrets on your server whenever possible.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "backend_auth_token",
            label = "AI Workforce Backend Auth Token",
            category = VaultSlotCategory.BACKEND,
            description = "Shared bearer token used when calling your own orchestration or automation HTTPS backend.",
            helperHint = "Update or roll back instantly without rebuilding the APK.",
            minLength = 10
        ),
        TokenVaultSlot(
            id = "github_pat",
            label = "GitHub Personal Access Token",
            category = VaultSlotCategory.CONNECTOR,
            description = "Used directly with the official GitHub REST API (https://api.github.com) after you approve repository/read scopes on GitHub.",
            helperHint = "Fine-grained token recommended (minimal read scopes).",
            minLength = 20
        ),
        TokenVaultSlot(
            id = "gmail_oauth_proxy_token",
            label = "Gmail OAuth Proxy Token",
            category = VaultSlotCategory.CONNECTOR,
            description = "Authorized session token for your official Google OAuth Gmail backend proxy (read, search, draft, approved send).",
            helperHint = "For zero-token drafts, use the built-in Android Email Draft action.",
            minLength = 10
        ),
        TokenVaultSlot(
            id = "drive_oauth_proxy_token",
            label = "Google Drive OAuth Proxy Token",
            category = VaultSlotCategory.CONNECTOR,
            description = "Authorized session token for your Google Drive OAuth backend proxy.",
            helperHint = "Local document picking already works via Android SAF with no token.",
            minLength = 10
        ),
        TokenVaultSlot(
            id = "calendar_oauth_proxy_token",
            label = "Google Calendar OAuth Proxy Token",
            category = VaultSlotCategory.CONNECTOR,
            description = "Authorized session token for your Google Calendar OAuth backend proxy.",
            helperHint = "For zero-token events, use the built-in Android Calendar Draft action.",
            minLength = 10
        ),
        TokenVaultSlot(
            id = "custom_mcp_token",
            label = "Custom MCP Gateway Token",
            category = VaultSlotCategory.CONNECTOR,
            description = "Bearer token for your custom HTTPS Model Context Protocol (MCP) tool server.",
            helperHint = "Must be paired with an HTTPS endpoint.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "voice_call_webhook_token",
            label = "Voice-Call Webhook Bearer Token (Optional)",
            category = VaultSlotCategory.BACKEND,
            description = "Authorized token for your optional server-side Twilio/SIP voice-call briefing proxy. Never required for on-device voice briefings or Android Dialer.",
            helperHint = "Used only when you explicitly confirm a voice-call update.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "voice_call_number",
            label = "Preferred Callback Number (Optional)",
            category = VaultSlotCategory.BACKEND,
            description = "Stored encrypted locally for one-tap Dialer or authorized voice-call briefing updates.",
            helperHint = "Include country code (e.g. +91...). Never shared with Firestore.",
            minLength = 8
        ),
        TokenVaultSlot(
            id = "firebase_app_check_auto",
            label = "Firebase App Check (Auto-Managed)",
            category = VaultSlotCategory.FIREBASE,
            description = "Temporary App Check tokens are generated and refreshed automatically by the Firebase SDK (Debug Provider in dev, Play Integrity / reCAPTCHA Enterprise in release). Never store them as permanent credentials.",
            editable = false
        )
    )

    fun findById(id: String): TokenVaultSlot? = slots.firstOrNull { it.id == id }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted local credential vault.
 * - Never writes secrets to Firestore, Logcat, or APK resources.
 * - Excluded from Android cloud backup via backup_rules.xml / data_extraction_rules.xml.
 * - Keeps an encrypted rollback slot so previous working tokens can be restored in one tap.
 */
class SecureTokenVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ct.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ct, 0, packed, 1 + iv.size, ct.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? = try {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = packed[0].toInt() and 0xFF
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ct = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    } catch (e: Exception) {
        Log.w(VAULT_TAG, "Unable to decrypt vault entry (${e.javaClass.simpleName}).")
        null
    }

    fun maskSecret(secret: String): String {
        val clean = secret.trim()
        if (clean.isEmpty()) return "Not configured"
        if (clean.length <= 8) return "•".repeat(clean.length)
        return "${clean.take(4)}${"•".repeat((clean.length - 8).coerceIn(4, 12))}${clean.takeLast(4)}"
    }

    fun validateFormat(slotId: String, rawValue: String): String? {
        val slot = TokenVaultCatalog.findById(slotId) ?: return "Unknown token slot."
        if (!slot.editable) return "This credential is auto-managed by Firebase SDK and cannot be edited manually."
        val clean = rawValue.trim()
        if (clean.isEmpty()) return "Token value cannot be empty."
        if (clean.any { it.isWhitespace() }) return "Token must not contain spaces or line breaks."
        if (clean.length < slot.minLength) return "Token looks too short (minimum ${slot.minLength} characters)."
        if (slot.requiredPrefix != null && !clean.startsWith(slot.requiredPrefix)) {
            return "Token must start with '${slot.requiredPrefix}'."
        }
        return null
    }

    fun hasToken(slotId: String): Boolean = !prefs.getString(slotId, null).isNullOrBlank()

    fun getToken(slotId: String): String? {
        val encoded = prefs.getString(slotId, null) ?: return null
        return decrypt(encoded)
    }

    fun saveToken(slotId: String, rawValue: String): Result<Unit> {
        val validationError = validateFormat(slotId, rawValue)
        if (validationError != null) return Result.failure(IllegalArgumentException(validationError))
        return try {
            val clean = rawValue.trim()
            val encrypted = encrypt(clean)
            val previous = prefs.getString(slotId, null)
            prefs.edit().apply {
                if (!previous.isNullOrBlank()) {
                    putString("$slotId$BACKUP_SUFFIX", previous)
                }
                putString(slotId, encrypted)
                putLong("$slotId$UPDATED_SUFFIX", System.currentTimeMillis())
            }.commit()
            Log.d(VAULT_TAG, "Saved encrypted token for slot=$slotId (value redacted, backupSaved=${!previous.isNullOrBlank()}).")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(VAULT_TAG, "Failed saving token for slot=$slotId (${e.javaClass.simpleName}).")
            Result.failure(IllegalStateException("Secure storage failed on this device."))
        }
    }

    fun rollbackToken(slotId: String): Result<Unit> {
        val backup = prefs.getString("$slotId$BACKUP_SUFFIX", null)
            ?: return Result.failure(IllegalStateException("No previous backup found for this slot."))
        val current = prefs.getString(slotId, null)
        return try {
            prefs.edit().apply {
                putString(slotId, backup)
                if (!current.isNullOrBlank()) putString("$slotId$BACKUP_SUFFIX", current)
                putLong("$slotId$UPDATED_SUFFIX", System.currentTimeMillis())
            }.commit()
            Log.d(VAULT_TAG, "Rolled back encrypted token for slot=$slotId.")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Rollback failed."))
        }
    }

    fun deleteToken(slotId: String): Result<Unit> = try {
        val current = prefs.getString(slotId, null)
        prefs.edit().apply {
            if (!current.isNullOrBlank()) putString("$slotId$BACKUP_SUFFIX", current)
            remove(slotId)
            putLong("$slotId$UPDATED_SUFFIX", System.currentTimeMillis())
        }.commit()
        Log.d(VAULT_TAG, "Cleared token for slot=$slotId (backup retained).")
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(IllegalStateException("Unable to clear token."))
    }

    fun getAllStatuses(): List<VaultSlotStatus> = TokenVaultCatalog.slots.map { slot ->
        if (!slot.editable) {
            VaultSlotStatus(
                slot = slot,
                isConfigured = true,
                maskedValue = "Auto-refreshed by Firebase SDK",
                hasBackup = false,
                updatedAtMillis = 0L
            )
        } else {
            val decrypted = getToken(slot.id)
            VaultSlotStatus(
                slot = slot,
                isConfigured = !decrypted.isNullOrBlank(),
                maskedValue = if (!decrypted.isNullOrBlank()) maskSecret(decrypted) else "Not configured",
                hasBackup = !prefs.getString("${slot.id}$BACKUP_SUFFIX", null).isNullOrBlank(),
                updatedAtMillis = prefs.getLong("${slot.id}$UPDATED_SUFFIX", 0L)
            )
        }
    }

    /** Generates a safe, secret-free JSON configuration summary for backup/guidance. */
    fun exportRedactedConfigSummary(): String = buildString {
        appendLine("{")
        appendLine("  \"vault\": \"AndroidKeyStore-AES256-GCM\",")
        appendLine("  \"slots\": [")
        val items = getAllStatuses()
        items.forEachIndexed { idx, s ->
            val comma = if (idx < items.lastIndex) "," else ""
            appendLine("    { \"id\": \"${s.slot.id}\", \"configured\": ${s.isConfigured}, \"masked\": \"${s.maskedValue}\", \"hasBackup\": ${s.hasBackup} }$comma")
        }
        appendLine("  ]")
        appendLine("}")
    }
}
