package com.parentguard.grayscaleguard

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the optional parent PIN, and both timer configurations, securely
 * on-device (encrypted). Nothing here ever leaves the phone.
 *
 * Two independent timers:
 * - "Auto-start": turns grayscale ON after the screen has been in normal
 *   color for X time.
 * - "Session length": turns grayscale back OFF automatically after it's
 *   been running for X time.
 */
object SettingsManager {

    private const val PREFS_NAME = "grayscale_guard_secure_prefs"
    private const val KEY_PIN = "parent_pin"

    private const val KEY_AUTO_START_ENABLED = "auto_start_enabled"
    private const val KEY_AUTO_START_SECONDS = "auto_start_seconds"
    private const val DEFAULT_AUTO_START_SECONDS = 15 * 60 // 15 minutes

    private const val KEY_SESSION_ENABLED = "session_enabled"
    private const val KEY_SESSION_SECONDS = "session_seconds"
    private const val DEFAULT_SESSION_SECONDS = 20 * 60 // 20 minutes

    private fun prefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    // --- PIN ---

    fun hasPin(context: Context): Boolean {
        return !prefs(context).getString(KEY_PIN, null).isNullOrEmpty()
    }

    fun setPin(context: Context, pin: String) {
        prefs(context).edit().putString(KEY_PIN, pin).apply()
    }

    fun clearPin(context: Context) {
        prefs(context).edit().remove(KEY_PIN).apply()
    }

    fun checkPin(context: Context, attempt: String): Boolean {
        val savedPin = prefs(context).getString(KEY_PIN, null) ?: return true
        return savedPin == attempt
    }

    // --- Auto-start timer (color -> grayscale) ---

    fun isAutoStartEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_AUTO_START_ENABLED, false)
    }

    fun setAutoStartEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_START_ENABLED, enabled).apply()
    }

    fun getAutoStartSeconds(context: Context): Long {
        return prefs(context).getInt(KEY_AUTO_START_SECONDS, DEFAULT_AUTO_START_SECONDS).toLong()
    }

    fun setAutoStartSeconds(context: Context, totalSeconds: Long) {
        prefs(context).edit().putInt(KEY_AUTO_START_SECONDS, totalSeconds.toInt()).apply()
    }

    // --- Session length (grayscale -> color) ---

    fun isSessionEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_SESSION_ENABLED, false)
    }

    fun setSessionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SESSION_ENABLED, enabled).apply()
    }

    fun getSessionSeconds(context: Context): Long {
        return prefs(context).getInt(KEY_SESSION_SECONDS, DEFAULT_SESSION_SECONDS).toLong()
    }

    fun setSessionSeconds(context: Context, totalSeconds: Long) {
        prefs(context).edit().putInt(KEY_SESSION_SECONDS, totalSeconds.toInt()).apply()
    }
}
