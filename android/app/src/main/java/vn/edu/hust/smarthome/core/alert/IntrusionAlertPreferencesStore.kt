package vn.edu.hust.smarthome.core.alert

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface IntrusionAlertPreferencesStore {
    val settings: StateFlow<IntrusionAlertSettings>
    fun setAlertsEnabled(enabled: Boolean)
    fun setSirenEnabled(enabled: Boolean)
    fun setVibrateEnabled(enabled: Boolean)
    fun completeOptIn(enabled: Boolean)
}

class SharedPrefsIntrusionAlertStore(
    context: Context
) : IntrusionAlertPreferencesStore {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSettings())
    override val settings: StateFlow<IntrusionAlertSettings> = _settings.asStateFlow()

    override fun setAlertsEnabled(enabled: Boolean) {
        update { it.copy(alertsEnabled = enabled, hasPromptedUser = true) }
    }

    override fun setSirenEnabled(enabled: Boolean) {
        update { it.copy(sirenEnabled = enabled) }
    }

    override fun setVibrateEnabled(enabled: Boolean) {
        update { it.copy(vibrateEnabled = enabled) }
    }

    override fun completeOptIn(enabled: Boolean) {
        update {
            it.copy(
                alertsEnabled = enabled,
                sirenEnabled = if (enabled) true else it.sirenEnabled,
                vibrateEnabled = if (enabled) true else it.vibrateEnabled,
                hasPromptedUser = true
            )
        }
    }

    private fun update(transform: (IntrusionAlertSettings) -> IntrusionAlertSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ALERTS_ENABLED, next.alertsEnabled)
            .putBoolean(KEY_SIREN_ENABLED, next.sirenEnabled)
            .putBoolean(KEY_VIBRATE_ENABLED, next.vibrateEnabled)
            .putBoolean(KEY_HAS_PROMPTED, next.hasPromptedUser)
            .apply()
        _settings.value = next
    }

    private fun readSettings(): IntrusionAlertSettings = IntrusionAlertSettings(
        alertsEnabled = prefs.getBoolean(KEY_ALERTS_ENABLED, false),
        sirenEnabled = prefs.getBoolean(KEY_SIREN_ENABLED, true),
        vibrateEnabled = prefs.getBoolean(KEY_VIBRATE_ENABLED, true),
        hasPromptedUser = prefs.getBoolean(KEY_HAS_PROMPTED, false)
    )

    private companion object {
        const val PREFS_NAME = "smarthome_intrusion_alert_prefs"
        const val KEY_ALERTS_ENABLED = "alerts_enabled"
        const val KEY_SIREN_ENABLED = "siren_enabled"
        const val KEY_VIBRATE_ENABLED = "vibrate_enabled"
        const val KEY_HAS_PROMPTED = "has_prompted_user"
    }
}
