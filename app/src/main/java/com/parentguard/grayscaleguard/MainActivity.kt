package com.parentguard.grayscaleguard

import android.Manifest
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.parentguard.grayscaleguard.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toggleButton.setOnClickListener { onToggleClicked() }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // BUG FIX: the auto-timer service used to only start after manually
        // turning grayscale ON, so it was never actually watching for the
        // "auto-trigger after X minutes" case it exists for. It now starts
        // every time the app opens, regardless of current grayscale state.
        TimerService.start(this)

        maybeRequestNotificationPermission()
        maybeRequestBatteryExemption()
        maybeRequestExactAlarmPermission()
        updateUi()
    }

    override fun onResume() {
        super.onResume()
        updateUi()
    }

    private fun onToggleClicked() {
        val currentlyGrayscale = GrayscaleHelper.isGrayscaleOn(this)

        if (currentlyGrayscale) {
            // Trying to turn color back ON — needs the PIN if one is set.
            if (SettingsManager.hasPin(this)) {
                askForPin { turnColorBackOn() }
            } else {
                turnColorBackOn()
            }
        } else {
            // Turning grayscale ON never needs a PIN.
            val success = GrayscaleHelper.setGrayscale(this, true)
            if (success) {
                AlarmScheduler.onGrayscaleTurnedOn(this)
            } else {
                showPermissionMissingDialog()
            }
            updateUi()
        }
    }

    private fun turnColorBackOn() {
        val success = GrayscaleHelper.setGrayscale(this, false)
        if (success) {
            AlarmScheduler.onGrayscaleTurnedOff(this)
        } else {
            showPermissionMissingDialog()
        }
        updateUi()
    }

    private fun askForPin(onCorrect: () -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Enter PIN"
        }

        AlertDialog.Builder(this)
            .setTitle("Enter PIN to restore color")
            .setView(input)
            .setPositiveButton("Confirm") { _, _ ->
                if (SettingsManager.checkPin(this, input.text.toString())) {
                    onCorrect()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPermissionMissingDialog() {
        AlertDialog.Builder(this)
            .setTitle("One-time setup needed")
            .setMessage(
                "This app needs one special permission granted from a computer " +
                "before it can change the screen color. See README.md for the " +
                "one-line command to run (one time only)."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    /**
     * Android 13+ requires runtime permission to show any notification,
     * including the small persistent one the background timer service uses.
     * Without it, the service still runs fine — you'd just never see its
     * notification.
     */
    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /**
     * Without this, many phones (especially budget Android skins like
     * Infinix/Transsion's XOS) silently kill this app's background service
     * after a minute or two, which is why the auto-timer would stop working
     * once you switched to another app.
     */
    private fun maybeRequestBatteryExemption() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            AlertDialog.Builder(this)
                .setTitle("Allow to run in background")
                .setMessage(
                    "For the auto-timer to keep working while you use other apps, " +
                    "please allow this app to ignore battery optimizations on the " +
                    "next screen (tap Allow)."
                )
                .setPositiveButton("Continue") { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
                .setNegativeButton("Skip", null)
                .show()
        }
    }

    private fun maybeRequestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            if (!alarmManager.canScheduleExactAlarms()) {
                // BUG FIX: this used to jump straight to system settings on
                // EVERY app open with no confirmation, which was jarring.
                // Now it asks first, same pattern as the battery dialog.
                AlertDialog.Builder(this)
                    .setTitle("Allow precise timers")
                    .setMessage(
                        "For the auto-start and session timers to fire at the " +
                        "exact time you set, please allow \"Alarms & reminders\" " +
                        "on the next screen."
                    )
                    .setPositiveButton("Continue") { _, _ ->
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                    }
                    .setNegativeButton("Skip", null)
                    .show()
            }
        }
    }

    private fun updateUi() {
        val isGrayscale = GrayscaleHelper.isGrayscaleOn(this)
        binding.toggleButton.text = if (isGrayscale) {
            "Turn Color Back ON"
        } else {
            "Turn Grayscale ON"
        }
        binding.statusText.text = if (isGrayscale) {
            "Status: Grayscale (black & white)"
        } else {
            "Status: Normal color"
        }

        val autoStartOn = SettingsManager.isAutoStartEnabled(this)
        binding.autoStartChip.text = if (autoStartOn) {
            "Auto-start: on, ${formatDuration(SettingsManager.getAutoStartSeconds(this))}"
        } else {
            "Auto-start: off"
        }
        styleChip(binding.autoStartChip, autoStartOn)

        val sessionOn = SettingsManager.isSessionEnabled(this)
        binding.sessionChip.text = if (sessionOn) {
            "Session length: on, ${formatDuration(SettingsManager.getSessionSeconds(this))}"
        } else {
            "Session length: off"
        }
        styleChip(binding.sessionChip, sessionOn)
    }

    private fun styleChip(chip: android.widget.TextView, active: Boolean) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_chip_accent)
            chip.setTextColor(ContextCompat.getColor(this, R.color.chip_text_accent))
        } else {
            chip.setBackgroundResource(R.drawable.bg_chip_muted)
            chip.setTextColor(ContextCompat.getColor(this, R.color.chip_text_muted))
        }
    }

    private fun formatDuration(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return buildString {
            if (h > 0) append("${h}h ")
            if (m > 0 || h > 0) append("${m}m ")
            if (s > 0 && h == 0L) append("${s}s")
        }.trim().ifEmpty { "0s" }
    }
}
