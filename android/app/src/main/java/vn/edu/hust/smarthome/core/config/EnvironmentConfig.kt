package vn.edu.hust.smarthome.core.config

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import vn.edu.hust.smarthome.BuildConfig

enum class AppEnvironment(
    val label: String,
    val defaultOriginUrl: String,
    val allowsCleartext: Boolean
) {
    DEVELOPMENT("Máy chủ nội bộ (Dự phòng)", BuildConfig.DEFAULT_DEV_ORIGIN_URL, true),
    TESTING("Máy chủ thử nghiệm", BuildConfig.DEFAULT_DEV_ORIGIN_URL, true),
    PRODUCTION("Máy chủ chính thức", BuildConfig.DEFAULT_PROD_ORIGIN_URL.ifBlank { "https://api.taika.id.vn" }, false)
}

fun HttpUrl.canonicalOrigin(): String {
    val defaultPort = if (isHttps) 443 else 80
    val portSuffix = if (port == defaultPort) "" else ":$port"
    return "${scheme.lowercase()}://${host.lowercase()}$portSuffix"
}

fun normalizeOriginUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isEmpty()) return ""
    return trimmed.toHttpUrlOrNull()?.canonicalOrigin() ?: trimmed.lowercase()
}

data class EndpointSettings(
    val environment: AppEnvironment,
    val customOriginOverride: String? = null
) {
    val activeOriginUrl: String
        get() = (customOriginOverride?.takeIf { it.isNotBlank() } ?: environment.defaultOriginUrl).trimEnd('/')
    val apiBaseUrl: String get() = "$activeOriginUrl/smarthome/api/v1/"
    val healthUrl: String get() = "$activeOriginUrl/actuator/health"
    val wsUrl: String
        get() {
            val wsOrigin = when {
                activeOriginUrl.startsWith("https://", ignoreCase = true) ->
                    "wss://" + activeOriginUrl.substring(8)
                activeOriginUrl.startsWith("http://", ignoreCase = true) ->
                    "ws://" + activeOriginUrl.substring(7)
                else -> activeOriginUrl
            }
            return "$wsOrigin/smarthome/ws"
        }
    val isHttps: Boolean get() = activeOriginUrl.startsWith("https://", ignoreCase = true)
}

object EndpointOriginValidator {
    val ALLOWED_CLEARTEXT_HOSTS: Set<String> = setOf(
        "100.72.238.14",
        "10.0.2.2",
        "127.0.0.1",
        "localhost"
    )

    fun validateAndNormalize(
        environment: AppEnvironment,
        customOriginOverride: String?
    ): Result<String?> {
        val trimmed = customOriginOverride?.trim()?.trimEnd('/')
        if (trimmed.isNullOrEmpty()) {
            return Result.success(null)
        }

        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(
                IllegalArgumentException("Địa chỉ máy chủ chưa đúng định dạng (ví dụ: https://api.taika.id.vn).")
            )

        if (parsed.encodedPath != "/" || parsed.query != null || parsed.fragment != null) {
            return Result.failure(
                IllegalArgumentException("Vui lòng chỉ nhập địa chỉ máy chủ chính, không kèm đường dẫn phụ.")
            )
        }

        if (!environment.allowsCleartext && !parsed.isHttps) {
            return Result.failure(
                IllegalArgumentException("Máy chủ chính thức yêu cầu địa chỉ bắt đầu bằng https://")
            )
        }

        if (!parsed.isHttps && parsed.host.lowercase() !in ALLOWED_CLEARTEXT_HOSTS) {
            return Result.failure(
                IllegalArgumentException(
                    "Địa chỉ http:// chỉ hỗ trợ máy chủ nội bộ. Vui lòng sử dụng https:// cho tên miền bên ngoài."
                )
            )
        }

        return Result.success(parsed.toString().trimEnd('/'))
    }
}
