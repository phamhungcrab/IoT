package vn.edu.hust.smarthome.data.remote.error

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import retrofit2.HttpException
import retrofit2.Response
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto

object ApiErrorMapper {

    suspend fun <Dto, Domain> executeWrapped(
        isLoginRequest: Boolean = false,
        onUnauthorizedSession: ((String) -> Unit)? = null,
        call: suspend () -> Response<ApiResponseDto<Dto>>,
        mapper: (Dto) -> Domain
    ): NetworkResult<Domain> {
        val response = try {
            call()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return mapThrowable(t, isLoginRequest)
        }

        val body = response.body()
        if (response.isSuccessful && body != null && body.success) {
            val payload = body.data
            if (payload != null) {
                return NetworkResult.Success(mapper(payload))
            }
            return NetworkResult.Error(
                error = AppError.Unknown(body.message ?: "Máy chủ trả về dữ liệu rỗng."),
                canRetry = true
            )
        }

        return mapFailedResponse(
            httpCode = response.code(),
            parsedEnvelope = body,
            rawErrorBody = runCatching { response.errorBody()?.string() }.getOrNull(),
            headerTraceId = response.headers()["X-Trace-Id"],
            isLoginRequest = isLoginRequest,
            onUnauthorizedSession = onUnauthorizedSession
        )
    }

    suspend fun executeVoidWrapped(
        isLoginRequest: Boolean = false,
        onUnauthorizedSession: ((String) -> Unit)? = null,
        call: suspend () -> Response<ApiResponseDto<JsonElement>>
    ): NetworkResult<Unit> {
        val response = try {
            call()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return mapThrowable(t, isLoginRequest)
        }

        val body = response.body()
        if (response.isSuccessful && (body == null || body.success)) {
            return NetworkResult.Success(Unit)
        }

        return mapFailedResponse(
            httpCode = response.code(),
            parsedEnvelope = body,
            rawErrorBody = runCatching { response.errorBody()?.string() }.getOrNull(),
            headerTraceId = response.headers()["X-Trace-Id"],
            isLoginRequest = isLoginRequest,
            onUnauthorizedSession = onUnauthorizedSession
        )
    }

    fun mapFailedResponse(
        httpCode: Int,
        parsedEnvelope: ApiResponseDto<*>?,
        rawErrorBody: String?,
        headerTraceId: String? = null,
        isLoginRequest: Boolean = false,
        onUnauthorizedSession: ((String) -> Unit)? = null
    ): NetworkResult.Error {
        val decodedErrorEnvelope = parsedEnvelope ?: decodeErrorBodyOrNull(rawErrorBody)
        val backendMessage = (decodedErrorEnvelope?.error ?: decodedErrorEnvelope?.message)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val traceId = decodedErrorEnvelope?.traceId ?: headerTraceId
        // Some Backend endpoints (e.g. /devices/rpc/*) answer HTTP 200 with `success=false`
        // and the real status in the envelope `code` (404 schema missing, 408 RPC timeout).
        val envelopeCode = decodedErrorEnvelope?.code?.takeIf { it >= 400 }
        val effectiveCode = when {
            httpCode in 200..299 && envelopeCode != null -> envelopeCode
            httpCode > 0 -> httpCode
            else -> decodedErrorEnvelope?.code ?: 500
        }

        return when (effectiveCode) {
            400, 422 -> NetworkResult.Error(
                error = parseValidationError(backendMessage ?: "Dữ liệu gửi lên không hợp lệ."),
                canRetry = false
            )
            401 -> {
                if (isLoginRequest) {
                    NetworkResult.Error(
                        error = AppError.InvalidCredentials(
                            userMessage = backendMessage ?: "Tên đăng nhập hoặc mật khẩu không chính xác."
                        ),
                        canRetry = false
                    )
                } else {
                    val msg = backendMessage ?: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
                    onUnauthorizedSession?.invoke(msg)
                    NetworkResult.Error(
                        error = AppError.Unauthorized(userMessage = msg),
                        canRetry = false
                    )
                }
            }
            403 -> NetworkResult.Error(
                error = AppError.Forbidden(
                    userMessage = backendMessage ?: "Bạn không có quyền thực hiện thao tác này."
                ),
                canRetry = false
            )
            404 -> NetworkResult.Error(
                error = AppError.NotFound(
                    userMessage = backendMessage ?: "Không tìm thấy thông tin yêu cầu."
                ),
                canRetry = false
            )
            408 -> NetworkResult.Error(
                error = AppError.Timeout(
                    userMessage = backendMessage ?: "Yêu cầu quá thời gian chờ. Vui lòng thử lại."
                ),
                canRetry = true
            )
            409 -> NetworkResult.Error(
                error = AppError.Conflict(
                    userMessage = backendMessage ?: "Thông tin đã tồn tại trên hệ thống."
                ),
                canRetry = false
            )
            429 -> NetworkResult.Error(
                error = AppError.ServerError(
                    statusCode = 429,
                    userMessage = backendMessage ?: "Bạn thao tác quá nhanh. Vui lòng thử lại sau ít phút.",
                    traceId = traceId
                ),
                canRetry = true
            )
            in 500..599 -> NetworkResult.Error(
                error = AppError.ServerError(
                    statusCode = effectiveCode,
                    userMessage = backendMessage ?: "Máy chủ đang bận hoặc gặp sự cố. Vui lòng thử lại sau.",
                    traceId = traceId
                ),
                canRetry = true
            )
            else -> NetworkResult.Error(
                error = AppError.Unknown(
                    userMessage = backendMessage ?: "Không thể hoàn tất yêu cầu lúc này. Vui lòng thử lại sau."
                ),
                canRetry = effectiveCode >= 500
            )
        }
    }

    fun mapThrowable(t: Throwable, isLoginRequest: Boolean = false): NetworkResult.Error {
        if (t is CancellationException) throw t

        return when (t) {
            is SocketTimeoutException -> NetworkResult.Error(
                error = AppError.Timeout(),
                canRetry = true
            )
            is InterruptedIOException -> NetworkResult.Error(
                error = AppError.Timeout(),
                canRetry = true
            )
            is SSLException -> NetworkResult.Error(
                error = AppError.Offline(
                    userMessage = "Không thể thiết lập kết nối bảo mật tới máy chủ. Vui lòng kiểm tra lại mạng hoặc địa chỉ máy chủ."
                ),
                canRetry = true
            )
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException,
            is SocketException -> NetworkResult.Error(
                error = AppError.Offline(),
                canRetry = true
            )
            is HttpException -> mapFailedResponse(
                httpCode = t.code(),
                parsedEnvelope = null,
                rawErrorBody = runCatching { t.response()?.errorBody()?.string() }.getOrNull(),
                headerTraceId = t.response()?.headers()?.get("X-Trace-Id"),
                isLoginRequest = isLoginRequest
            )
            is SerializationException -> NetworkResult.Error(
                error = AppError.Unknown("Dữ liệu phản hồi từ máy chủ chưa hợp lệ. Vui lòng thử lại sau."),
                canRetry = false
            )
            is IOException -> NetworkResult.Error(
                error = AppError.Offline(),
                canRetry = true
            )
            else -> NetworkResult.Error(
                error = AppError.Unknown("Đã xảy ra sự cố không mong muốn. Vui lòng thử lại sau."),
                canRetry = true
            )
        }
    }

    /**
     * Parses Spring Boot GlobalExceptionHandler bean validation strings:
     * "Sai định dạng: username: Kích thước phải từ 3 đến 50; password: Kích thước phải từ 8 đến 100"
     */
    fun parseValidationError(rawMessage: String): AppError.ValidationError {
        val trimmed = rawMessage.trim()
        val beanPrefix = "Sai định dạng:"
        val paramPrefix = "Sai định dạng tham số:"

        if (!trimmed.startsWith(beanPrefix, ignoreCase = true) ||
            trimmed.startsWith(paramPrefix, ignoreCase = true)
        ) {
            return AppError.ValidationError(userMessage = trimmed, fieldErrors = emptyMap())
        }

        val details = trimmed.substring(beanPrefix.length).trim()
        val fieldMap = LinkedHashMap<String, String>()
        for (segment in details.split(";")) {
            val part = segment.trim()
            val colonIdx = part.indexOf(':')
            if (colonIdx > 0 && colonIdx < part.length - 1) {
                val fieldName = part.substring(0, colonIdx).trim()
                val fieldError = part.substring(colonIdx + 1).trim()
                if (fieldName.isNotEmpty() && fieldError.isNotEmpty()) {
                    fieldMap[fieldName] = fieldError
                }
            }
        }

        return AppError.ValidationError(
            userMessage = trimmed,
            fieldErrors = fieldMap
        )
    }

    private fun decodeErrorBodyOrNull(rawErrorBody: String?): ApiResponseDto<JsonElement>? {
        if (rawErrorBody.isNullOrBlank()) return null
        return runCatching {
            SmartHomeJson.decodeFromString(
                ApiResponseDto.serializer(JsonElement.serializer()),
                rawErrorBody
            )
        }.getOrNull()
    }
}
