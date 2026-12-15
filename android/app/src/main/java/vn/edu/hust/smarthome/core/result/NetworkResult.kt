package vn.edu.hust.smarthome.core.result

import kotlinx.coroutines.CancellationException

sealed interface AppError {
    val userMessage: String
    data class Offline(override val userMessage: String = "Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng.") : AppError
    data class Timeout(override val userMessage: String = "Kết nối tới máy chủ quá thời gian chờ. Vui lòng thử lại.") : AppError
    data class InvalidCredentials(override val userMessage: String) : AppError
    data class Unauthorized(override val userMessage: String = "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.") : AppError
    data class Forbidden(override val userMessage: String = "Bạn không có quyền thực hiện thao tác này.") : AppError
    data class NotFound(override val userMessage: String) : AppError
    data class Conflict(override val userMessage: String) : AppError
    data class ValidationError(override val userMessage: String, val fieldErrors: Map<String, String> = emptyMap()) : AppError
    data class ServerError(val statusCode: Int, override val userMessage: String, val traceId: String? = null) : AppError
    data class Unknown(override val userMessage: String) : AppError
}

sealed interface NetworkResult<out T> {
    data class Success<T>(val data: T) : NetworkResult<T>
    data class Error(val error: AppError, val canRetry: Boolean = true) : NetworkResult<Nothing>
}

inline fun <T, R> NetworkResult<T>.map(transform: (T) -> R): NetworkResult<R> = when (this) {
    is NetworkResult.Success -> NetworkResult.Success(transform(data))
    is NetworkResult.Error -> this
}

inline fun <T> runSuspendCatchingNonCancellation(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}
