package com.parentguard.grayscaleguard

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.parentguard.grayscaleguard.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    // Whether the PIN fields are unlocked for editing THIS visit to the
    // screen. Resets to false every time the screen is (re)opened.
    private var pinSectionUnlocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTabs()
        setupTimerTab()
        setupSecurityTab()
    }

    // ---------------- Tabs ----------------

    private fun setupTabs() {
        binding.timerTabButton.setOnClickListener { showTab(timer = true) }
        binding.securityTabButton.setOnClickListener { showTab(timer = false) }
        showTab(timer = true)
    }

    private fun showTab(timer: Boolean) {
        binding.timerTabContent.visibility = if (timer) View.VISIBLE else View.GONE
        binding.securityTabContent.visibility = if (timer) View.GONE else View.VISIBLE

        styleTabButton(binding.timerTabButton, active = timer)
        styleTabButton(binding.securityTabButton, active = !timer)
    }

    private fun styleTabButton(button: android.widget.Button, active: Boolean) {
        if (active) {
            button.setBackgroundResource(R.drawable.bg_gradient_button)
            button.setTextColor(ContextCompat.getColor(this, R.color.on_button))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip_muted)
            button.setTextColor(ContextCompat.getColor(this, R.color.on_surface_secondary))
        }
    }

    // ---------------- Timer tab ----------------

    private fun setupTimerTab() {
        val autoStartSeconds = SettingsManager.getAutoStartSeconds(this)
        binding.autoStartSwitch.isChecked = SettingsManager.isAutoStartEnabled(this)
        setHms(autoStartSeconds, binding.autoStartHours, binding.autoStartMinutes, binding.autoStartSeconds)

        val sessionSeconds = SettingsManager.getSessionSeconds(this)
        binding.sessionSwitch.isChecked = SettingsManager.isSessionEnabled(this)
        setHms(sessionSeconds, binding.sessionHours, binding.sessionMinutes, binding.sessionSeconds)

        // BUG FIX (attempt 2): selectAll() called immediately on focus was
        // being undone by the numeric keyboard resetting the cursor right
        // after it appears. Deferring the selectAll to the next UI frame
        // (via post{}) runs it AFTER the keyboard settles, so it actually
        // sticks this time.
        listOf(
            binding.autoStartHours, binding.autoStartMinutes, binding.autoStartSeconds,
            binding.sessionHours, binding.sessionMinutes, binding.sessionSeconds
        ).forEach { field ->
            field.setOnFocusChangeListener { view, hasFocus ->
                if (hasFocus) {
                    view.post { (view as EditText).selectAll() }
                }
            }
        }

        // BUG FIX: previously, an invalid/blank number field silently
        // blocked saving ANYTHING — including just turning the switch off.
        // That's why turning a timer off sometimes required saving twice.
        // Now: the switch on/off state always saves regardless of the
        // number fields, and the duration is only validated/required when
        // the switch is actually ON.
        binding.saveAutoStartButton.setOnClickListener {
            val enabled = binding.autoStartSwitch.isChecked
            if (enabled) {
                val seconds = readHms(binding.autoStartHours, binding.autoStartMinutes, binding.autoStartSeconds)
                if (seconds <= 0) {
                    Toast.makeText(this, "Enter a duration greater than 0", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                SettingsManager.setAutoStartSeconds(this, seconds)
            }
            SettingsManager.setAutoStartEnabled(this, enabled)
            // Force an immediate reschedule with the new value/state — a
            // deliberate settings change should apply right away, unlike
            // just reopening the app (see AlarmScheduler.ensureAutoStartScheduled).
            AlarmScheduler.scheduleAutoStart(this)
            TimerService.start(this)
            Toast.makeText(this, "Auto-start saved", Toast.LENGTH_SHORT).show()
        }

        binding.saveSessionButton.setOnClickListener {
            val enabled = binding.sessionSwitch.isChecked
            if (enabled) {
                val seconds = readHms(binding.sessionHours, binding.sessionMinutes, binding.sessionSeconds)
                if (seconds <= 0) {
                    Toast.makeText(this, "Enter a duration greater than 0", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                SettingsManager.setSessionSeconds(this, seconds)
            }
            SettingsManager.setSessionEnabled(this, enabled)
            // If grayscale is currently running, apply the new session
            // length immediately instead of waiting for the next toggle.
            AlarmScheduler.rescheduleSessionIfActive(this)
            Toast.makeText(this, "Session length saved", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setHms(totalSeconds: Long, hours: EditText, minutes: EditText, seconds: EditText) {
        hours.setText((totalSeconds / 3600).toString())
        minutes.setText(((totalSeconds % 3600) / 60).toString())
        seconds.setText((totalSeconds % 60).toString())
    }

    private fun readHms(hours: EditText, minutes: EditText, seconds: EditText): Long {
        // BUG FIX: previously, leaving any field blank (e.g. only typing
        // "10" into minutes and leaving hours/seconds empty) blocked saving
        // entirely, forcing you to manually type "0" into the other two.
        // Blank or unparseable fields now just count as 0, same as if you'd
        // typed it yourself.
        val h = hours.text.toString().toLongOrNull()?.coerceAtLeast(0) ?: 0
        val m = minutes.text.toString().toLongOrNull()?.coerceAtLeast(0) ?: 0
        val s = seconds.text.toString().toLongOrNull()?.coerceAtLeast(0) ?: 0
        return h * 3600 + m * 60 + s
    }

    // ---------------- Security tab ----------------

    private fun setupSecurityTab() {
        updatePinStatusText()
        applyPinSectionLockState()

        binding.unlockPinSectionButton.setOnClickListener { attemptUnlockPinSection() }

        binding.savePinButton.setOnClickListener {
            val pin = binding.pinInput.text.toString()
            if (pin.isBlank()) {
                Toast.makeText(this, "Enter a PIN first, or use Remove PIN", Toast.LENGTH_SHORT).show()
            } else {
                SettingsManager.setPin(this, pin)
                binding.pinInput.text?.clear()
                Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show()
                pinSectionUnlocked = false
                updatePinStatusText()
                applyPinSectionLockState()
            }
        }

        binding.removePinButton.setOnClickListener {
            SettingsManager.clearPin(this)
            Toast.makeText(this, "PIN removed — no PIN required now", Toast.LENGTH_SHORT).show()
            pinSectionUnlocked = false
            updatePinStatusText()
            applyPinSectionLockState()
        }
    }

    private fun attemptUnlockPinSection() {
        if (!SettingsManager.hasPin(this)) {
            pinSectionUnlocked = true
            applyPinSectionLockState()
            return
        }

        val options = arrayOf("Enter current PIN", "Forgot PIN — use fingerprint / phone lock")
        AlertDialog.Builder(this)
            .setTitle("Verify it's you")
            .setItems(options) { _, which ->
                if (which == 0) askForCurrentPin() else showBiometricPrompt()
            }
            .show()
    }

    private fun askForCurrentPin() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Current PIN"
        }
        AlertDialog.Builder(this)
            .setTitle("Enter current PIN")
            .setView(input)
            .setPositiveButton("Confirm") { _, _ ->
                if (SettingsManager.checkPin(this, input.text.toString())) {
                    pinSectionUnlocked = true
                    applyPinSectionLockState()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBiometricPrompt() {
        val biometricManager = BiometricManager.from(this)
        val allowed = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = biometricManager.canAuthenticate(allowed)

        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(
                this,
                "No fingerprint or screen lock is set up on this phone yet. " +
                "Set one in your phone's Settings first, or use the current PIN instead.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    pinSectionUnlocked = true
                    applyPinSectionLockState()
                    Toast.makeText(
                        this@SettingsActivity,
                        "Verified — you can now set a new PIN",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Toast.makeText(this@SettingsActivity, "Cancelled: $errString", Toast.LENGTH_SHORT).show()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Grayscale Guard settings")
            .setSubtitle("Use your fingerprint or your phone's lock screen")
            .setAllowedAuthenticators(allowed)
            .build()

        prompt.authenticate(promptInfo)
    }

    private fun applyPinSectionLockState() {
        val locked = SettingsManager.hasPin(this) && !pinSectionUnlocked
        binding.pinInput.isEnabled = !locked
        binding.savePinButton.isEnabled = !locked
        binding.removePinButton.isEnabled = !locked
        binding.unlockPinSectionButton.visibility = if (locked) View.VISIBLE else View.GONE
    }

    private fun updatePinStatusText() {
        binding.pinStatusText.text = if (SettingsManager.hasPin(this)) {
            "PIN is currently SET"
        } else {
            "No PIN set — anyone can turn color back on"
        }
    }
}
