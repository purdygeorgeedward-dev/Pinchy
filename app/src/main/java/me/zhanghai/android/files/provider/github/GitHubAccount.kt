/*
 * Copyright (c) 2026 Pinchy
 * Licensed under the GPL-3.0, like the rest of this app.
 */

package me.zhanghai.android.files.provider.github

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import me.zhanghai.android.files.app.application

/**
 * The user's GitHub token. It is stored encrypted, with a key that stays in the Android Keystore of
 * this phone. It is never written to the app's other settings or to any log.
 */
object GitHubAccount {
    private const val PREFERENCES_NAME = "pinchy_github"
    private const val PREFERENCE_LOGIN = "login"
    private const val PREFERENCE_TOKEN = "token"
    private const val PREFERENCE_IV = "iv"

    private const val KEY_STORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "pinchy_github_token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private val preferences: SharedPreferences
        get() = application.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    val login: String?
        get() = preferences.getString(PREFERENCE_LOGIN, null)

    val isConnected: Boolean
        get() = token != null

    @get:Synchronized
    val token: String?
        get() {
            val encrypted = preferences.getString(PREFERENCE_TOKEN, null) ?: return null
            val iv = preferences.getString(PREFERENCE_IV, null) ?: return null
            return try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE, getOrCreateKey(),
                    GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
                )
                String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)))
            } catch (e: Exception) {
                // For example after a restore on another phone. The user connects again.
                e.printStackTrace()
                null
            }
        }

    @Synchronized
    fun save(login: String, token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray())
        preferences.edit()
            .putString(PREFERENCE_LOGIN, login)
            .putString(PREFERENCE_TOKEN, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(PREFERENCE_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    fun remove() {
        preferences.edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }
}
