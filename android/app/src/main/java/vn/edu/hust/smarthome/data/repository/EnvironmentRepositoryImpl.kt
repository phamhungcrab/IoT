package vn.edu.hust.smarthome.data.repository

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointOriginValidator
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.core.config.normalizeOriginUrl
import vn.edu.hust.smarthome.data.local.EnvironmentPreferencesStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.dto.ActuatorHealthDto
import vn.edu.hust.smarthome.domain.model.ServerHealthStatus
import vn.edu.hust.smarthome.domain.repository.EnvironmentRepository

class EnvironmentRepositoryImpl(
    private val store: EnvironmentPreferencesStore,
    private val defaultEnvironment: AppEnvironment = AppEnvironment.DEVELOPMENT,
    private val healthHttpClient: OkHttpClient = defaultHealthProbeClient(),
    private val onOriginChanged: ((previousOriginUrl: String, newOriginUrl: String) -> Unit)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : EnvironmentRepository {

    private val _endpointSettings = MutableStateFlow(store.load(defaultEnvironment))
    override val endpointSettings: StateFlow<EndpointSettings> = _endpointSettings.asStateFlow()

    override suspend fun updateEnvironment(
        environment: AppEnvironment,
        customOriginOverride: String?
    ): Result<Unit> = withContext(ioDispatcher) {
        EndpointOriginValidator.validateAndNormalize(environment, customOriginOverride)
            .map { normalizedOverride ->
                val previousOrigin = normalizeOriginUrl(_endpointSettings.value.activeOriginUrl)
                val next = EndpointSettings(
                    environment = environment,
                    customOriginOverride = normalizedOverride
                )
                val nextOrigin = normalizeOriginUrl(next.activeOriginUrl)
                store.save(next)
                _endpointSettings.value = next
                if (previousOrigin != nextOrigin) {
                    onOriginChanged?.invoke(previousOrigin, nextOrigin)
                }
            }
    }

    override suspend fun resetToDefault() = withContext(ioDispatcher) {
        val previousOrigin = normalizeOriginUrl(_endpointSettings.value.activeOriginUrl)
        val next = EndpointSettings(
            environment = defaultEnvironment,
            customOriginOverride = null
        )
        val nextOrigin = normalizeOriginUrl(next.activeOriginUrl)
        store.clear()
        _endpointSettings.value = next
        if (previousOrigin != nextOrigin) {
            onOriginChanged?.invoke(previousOrigin, nextOrigin)
        }
    }

    override suspend fun checkServerHealth(): ServerHealthStatus = withContext(ioDispatcher) {
        val targetUrl = _endpointSettings.value.healthUrl
        val request = Request.Builder()
            .url(targetUrl)
            .get()
            .header("Accept", "application/json")
            .build()

        val startNs = System.nanoTime()
        try {
            healthHttpClient.newCall(request).execute().use { response ->
                val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs).coerceAtLeast(1L)
                val rawBody = response.body?.string().orEmpty()
                val healthDto = runCatching {
                    SmartHomeJson.decodeFromString(ActuatorHealthDto.serializer(), rawBody)
                }.getOrNull()

                val statusLabel = healthDto?.status?.uppercase() ?: "HTTP_${response.code}"
                val isUp = response.isSuccessful && (healthDto?.status.equals("UP", ignoreCase = true))

                ServerHealthStatus(
                    isReachable = isUp,
                    statusText = if (isUp) "UP" else statusLabel,
                    latencyMs = latencyMs,
                    checkedUrl = targetUrl,
                    errorDetail = if (isUp) null else "HTTP ${response.code}: ${rawBody.take(120)}"
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs).coerceAtLeast(1L)
            ServerHealthStatus(
                isReachable = false,
                statusText = "UNREACHABLE",
                latencyMs = latencyMs,
                checkedUrl = targetUrl,
                errorDetail = "${t.javaClass.simpleName}: ${t.message ?: "Connection failed"}"
            )
        }
    }

    companion object {
        fun defaultHealthProbeClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .build()
    }
}
