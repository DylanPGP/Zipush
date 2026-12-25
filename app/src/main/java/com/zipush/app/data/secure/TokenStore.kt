package com.zipush.app.data.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("zipush_secure", Context.MODE_PRIVATE)

    @Volatile private var cached: String? = null
    @Volatile private var cachedId: String? = null

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    data class Account(val id: String, val login: String, val name: String, val avatarUrl: String)

    init { migrateLegacy() }

    private fun migrateLegacy() {
        val ct = prefs.getString("ct", null) ?: return
        val iv = prefs.getString("iv", null) ?: return
        prefs.edit().remove("ct").remove("iv")
            .putString("ct:$LEGACY", ct).putString("iv:$LEGACY", iv)
            .putStringSet("ids", ids() + LEGACY).putString("active", LEGACY).commit()
    }

    private fun ids(): Set<String> = prefs.getStringSet("ids", emptySet()).orEmpty().toSet()

    fun hasToken(): Boolean = activeId() != null

    fun activeId(): String? = prefs.getString("active", null)?.takeIf { it in ids() }

    fun accounts(): List<Account> = ids().sorted().map { id ->
        val m = prefs.getString("meta:$id", null)?.split('\u0001') ?: emptyList()
        Account(id, m.getOrNull(0) ?: id, m.getOrNull(1).orEmpty(), m.getOrNull(2).orEmpty())
    }

    fun setActive(id: String) {
        if (id in ids()) { prefs.edit().putString("active", id).commit(); cached = null; cachedId = null }
    }

    fun saveMeta(a: Account) {
        prefs.edit().putString("meta:${a.id}", listOf(a.login, a.name, a.avatarUrl).joinToString("\u0001")).commit()
    }

    fun save(id: String, token: String) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ct = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv:$id", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ct:$id", Base64.encodeToString(ct, Base64.NO_WRAP))
            .putStringSet("ids", ids() + id)
            .putString("active", id)
            .commit()
        cached = token; cachedId = id
    }

    fun renameLegacy(newId: String) {
        if (LEGACY !in ids() || newId == LEGACY) return
        val e = prefs.edit()
        e.putString("ct:$newId", prefs.getString("ct:$LEGACY", null)).putString("iv:$newId", prefs.getString("iv:$LEGACY", null))
        e.remove("ct:$LEGACY").remove("iv:$LEGACY").remove("meta:$LEGACY")
        e.putStringSet("ids", ids() - LEGACY + newId)
        if (prefs.getString("active", null) == LEGACY) e.putString("active", newId)
        e.commit()
        cached = null; cachedId = null
    }

    fun read(): String? {
        val id = activeId() ?: return null
        if (cachedId == id) cached?.let { return it }
        val iv = prefs.getString("iv:$id", null) ?: return null
        val ct = prefs.getString("ct:$id", null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8).also { cached = it; cachedId = id }
        } catch (e: Exception) {
            remove(id)
            null
        }
    }

    fun remove(id: String) {
        val rest = ids() - id
        val e = prefs.edit().remove("ct:$id").remove("iv:$id").remove("meta:$id").putStringSet("ids", rest)
        if (prefs.getString("active", null) == id) { if (rest.isEmpty()) e.remove("active") else e.putString("active", rest.sorted().first()) }
        e.commit()
        cached = null; cachedId = null
        if (rest.isEmpty()) runCatching { KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS) }
    }

    fun clearAll() {
        cached = null; cachedId = null
        prefs.edit().clear().commit()
        runCatching { KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "zipush_token_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val LEGACY = "_legacy"
    }
}
