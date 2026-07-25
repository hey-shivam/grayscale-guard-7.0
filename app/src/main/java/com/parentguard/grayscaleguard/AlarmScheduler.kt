package com.parentguard.grayscaleguard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Manages both timer alarms in one symmetric place, using AlarmManager
 * one-shot alarms (Android wakes the app at the exact time and goes back
 * to sleep in between — no polling loop, no continuous battery drain).
 *
 * Rule kept symmetric everywhere in the app:
 * - Whenever grayscale turns ON (manually or automatically): cancel the
 *   auto-start alarm (no longer needed) and schedule the session-end alarm
 *   (if that feature is enabled).
 * - Whenever grayscale turns OFF (manually or automatically): cancel the
 *   session-end alarm and schedule the auto-start alarm (if enabled).
 */
object AlarmScheduler {

    private const val AUTO_START_REQUEST_CODE = 5001
    private const val SESSION_END_REQUEST_CODE = 5002

    fun onGrayscaleTurnedOn(context: Context) {
        cancelAutoStart(context)
        scheduleSessionEnd(context)
    }

    fun onGrayscaleTurnedOff(context: Context) {
        cancelSessionEnd(context)
        scheduleAutoStart(context)
    }

    /**
     * BUG FIX: routine calls (e.g. every time the app is simply opened to
     * check on it) used to always call scheduleAutoStart(), which reset the
     * countdown back to full duration every time — so opening the app at
     * minute 8 of a 10-minute timer would silently push it back to a fresh
     * 10 minutes. This variant only schedules a NEW alarm if one isn't
     * already pending, leaving an in-progress countdown alone. Use
     * scheduleAutoStart() directly only when you deliberately want to reset
     * the countdown (screen just turned on = a genuinely new usage session,
     * or the user just changed the duration in Settings).
     */
    fun ensureAutoStartScheduled(context: Context) {
        if (GrayscaleHelper.isGrayscaleOn(context)) {
            cancelAutoStart(context)
            return
        }
        if (!SettingsManager.isAutoStartEnabled(context)) {
            cancelAutoStart(context)
            return
        }
        if (isAutoStartPending(context)) return // already counting down, leave it alone
        scheduleAutoStart(context)
    }

    /** If grayscale is currently on and Session length is enabled, applies a newly-saved duration immediately instead of waiting for the next toggle. */
    fun rescheduleSessionIfActive(context: Context) {
        if (GrayscaleHelper.isGrayscaleOn(context)) {
            scheduleSessionEnd(context)
        }
    }

    private fun isAutoStartPending(context: Context): Boolean {
        val intent = Intent(context, GrayscaleTriggerReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context, AUTO_START_REQUEST_CODE, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        return existing != null
    }

    /** Safe to call any time (e.g. on screen-on, or app open) — no-ops correctly if grayscale is already on or the feature is disabled. */
    fun scheduleAutoStart(context: Context) {
        if (GrayscaleHelper.isGrayscaleOn(context)) {
            cancelAutoStart(context)
            return
        }
        if (!SettingsManager.isAutoStartEnabled(context)) {
            cancelAutoStart(context)
            return
        }
        val seconds = SettingsManager.getAutoStartSeconds(context)
        if (seconds <= 0) {
            cancelAutoStart(context)
            return
        }
        val triggerAt = System.currentTimeMillis() + seconds * 1000L
        setExact(context, triggerAt, autoStartPendingIntent(context))
    }

    fun cancelAutoStart(context: Context) {
        alarmManager(context).cancel(autoStartPendingIntent(context))
    }

    private fun scheduleSessionEnd(context: Context) {
        if (!SettingsManager.isSessionEnabled(context)) {
            cancelSessionEnd(context)
            return
        }
        val seconds = SettingsManager.getSessionSeconds(context)
        if (seconds <= 0) {
            cancelSessionEnd(context)
            return
        }
        val triggerAt = System.currentTimeMillis() + seconds * 1000L
        setExact(context, triggerAt, sessionEndPendingIntent(context))
    }

    private fun cancelSessionEnd(context: Context) {
        alarmManager(context).cancel(sessionEndPendingIntent(context))
    }

    private fun setExact(context: Context, triggerAt: Long, pendingIntent: PendingIntent) {
        val am = alarmManager(context)
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } catch (e: SecurityException) {
            // Exact-alarm permission not granted yet; still fires, just less precisely.
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun alarmManager(context: Context): AlarmManager {
        return context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    private fun autoStartPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GrayscaleTriggerReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, AUTO_START_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun sessionEndPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, SessionEndReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, SESSION_END_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
