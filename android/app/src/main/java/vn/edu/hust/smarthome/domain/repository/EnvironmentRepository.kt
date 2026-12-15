package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.domain.model.ServerHealthStatus

interface EnvironmentRepository {
    val endpointSettings: StateFlow<EndpointSettings>
    suspend fun updateEnvironment(environment: AppEnvironment, customOriginOverride: String? = null): Result<Unit>
    suspend fun resetToDefault()
    suspend fun checkServerHealth(): ServerHealthStatus
}
