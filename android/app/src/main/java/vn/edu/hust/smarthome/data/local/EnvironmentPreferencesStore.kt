package vn.edu.hust.smarthome.data.local

import android.content.Context
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointOriginValidator
import vn.edu.hust.smarthome.core.config.EndpointSettings

interface EnvironmentPreferencesStore {
    fun load(defaultEnvironment: AppEnvironment = AppEnvironment.DEVELOPMENT): EndpointSettings
    fun save(settings: EndpointSettings)
    fun clear()
}

class SharedPrefsEnvironmentStore(
    context: Context
) : EnvironmentPreferencesStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(defaultEnvironment: AppEnvironment): EndpointSettings {
        val envName = prefs.getString(KEY_ENV, null)
        val env = envName?.let { name ->
            AppEnvironment.entries.firstOrNull { it.name == name }
        } ?: defaultEnvironment
        val rawOverride = prefs.getString(KEY_CUSTOM_ORIGIN, null)
        val validatedOverride = EndpointOriginValidator.validateAndNormalize(env, rawOverride).getOrNull()
        return EndpointSettings(
            environment = env,
            customOriginOverride = validatedOverride
        )
    }

    override fun save(settings: EndpointSettings) {
        prefs.edit()
            .putString(KEY_ENV, settings.environment.name)
            .putString(KEY_CUSTOM_ORIGIN, settings.customOriginOverride)
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "smarthome_environment_config_v1"
        private const val KEY_ENV = "selected_environment"
        private const val KEY_CUSTOM_ORIGIN = "custom_origin_override"
    }
}

class InMemoryEnvironmentStore(
    private var current: EndpointSettings? = null
) : EnvironmentPreferencesStore {
    override fun load(defaultEnvironment: AppEnvironment): EndpointSettings =
        current ?: EndpointSettings(environment = defaultEnvironment)

    override fun save(settings: EndpointSettings) {
        current = settings
    }

    override fun clear() {
        current = null
    }
}
