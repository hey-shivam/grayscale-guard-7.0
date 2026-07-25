package com.parentguard.grayscaleguard

import android.content.Context
import android.provider.Settings

/**
 * Handles turning Android's built-in "grayscale display" system feature on and off.
 * This uses the same system feature Android normally reserves for color-blindness
 * accessibility support (the "Daltonizer"), set to full grayscale (monochromacy)
 * mode. This gives TRUE black-and-white — not a dimmed/tinted approximation.
 *
 * IMPORTANT: This only works after the app has been granted the WRITE_SECURE_SETTINGS
 * permission via ADB (one-time setup, see README.md).
 */
object GrayscaleHelper {

    private const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val DALTONIZER_MODE = "accessibility_display_daltonizer"
    private const val GRAYSCALE_MODE = 0 // 0 = full grayscale (monochromacy)

    fun isGrayscaleOn(context: Context): Boolean {
        return try {
            val enabled = Settings.Secure.getInt(context.contentResolver, DALTONIZER_ENABLED)
            val mode = Settings.Secure.getInt(context.contentResolver, DALTONIZER_MODE)
            enabled == 1 && mode == GRAYSCALE_MODE
        } catch (e: Settings.SettingNotFoundException) {
            false
        }
    }

    /**
     * Returns true if it worked, false if the permission hasn't been granted yet.
     */
    fun setGrayscale(context: Context, enabled: Boolean): Boolean {
        return try {
            Settings.Secure.putInt(context.contentResolver, DALTONIZER_MODE, GRAYSCALE_MODE)
            Settings.Secure.putInt(
                context.contentResolver,
                DALTONIZER_ENABLED,
                if (enabled) 1 else 0
            )
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
