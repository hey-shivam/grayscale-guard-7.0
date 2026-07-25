package com.parentguard.grayscaleguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fired by the session-length alarm once grayscale has been running for
 * the configured duration. Automatically restores color — no PIN needed,
 * since this is an automatic system transition, not a manual bypass
 * attempt.
 */
class SessionEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        GrayscaleHelper.setGrayscale(context, false)
        AlarmScheduler.onGrayscaleTurnedOff(context)
    }
}
