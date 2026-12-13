package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ApiResponseDto<T>(
    val code: Int = 0,
    val data: T? = null,
    val error: String? = null,
    val message: String? = null,
    val success: Boolean = false,
    val timestamp: String? = null,
    @SerialName("trace_id")
    val traceId: String? = null
)

@Serializable
data class PageResponseDto<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 20,
    @SerialName("total_elements")
    val totalElements: Long = 0L,
    @SerialName("total_pages")
    val totalPages: Int = 0,
    @SerialName("has_next")
    val hasNext: Boolean = false
)

@Serializable
data class ActuatorHealthDto(
    val status: String? = null,
    val groups: List<String> = emptyList()
)
