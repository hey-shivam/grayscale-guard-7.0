package com.parentguard.grayscaleguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fired by the auto-start alarm once the screen has been in normal color
 * for the configured duration. Turns grayscale on automatically, then hands
 * off to AlarmScheduler to start the session-length countdown (if enabled).
 */
class GrayscaleTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        GrayscaleHelper.setGrayscale(context, true)
        AlarmScheduler.onGrayscaleTurnedOn(context)
    }
}
