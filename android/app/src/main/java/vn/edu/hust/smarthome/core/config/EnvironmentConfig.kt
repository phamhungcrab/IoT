package vn.edu.hust.smarthome.core.config

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import vn.edu.hust.smarthome.BuildConfig

enum class AppEnvironment(
    val label: String,
    val defaultOriginUrl: String,
    val allowsCleartext: Boolean
) {
    DEVELOPMENT("Development (Tailscale)", BuildConfig.DEFAULT_DEV_ORIGIN_URL, true),
    TESTING("Testing (Tailscale)", BuildConfig.DEFAULT_DEV_ORIGIN_URL, true),
    PRODUCTION("Production (HTTPS DNS)", BuildConfig.DEFAULT_PROD_ORIGIN_URL, false)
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
                IllegalArgumentException("URL máy chủ không hợp lệ. Ví dụ: https://iot.example.com hoặc http://100.72.238.14:8090")
            )

        if (parsed.encodedPath != "/" || parsed.query != null || parsed.fragment != null) {
            return Result.failure(
                IllegalArgumentException("Chỉ nhập Origin URL (scheme://host[:port]), không kèm đường dẫn /smarthome/api/v1.")
            )
        }

        if (!environment.allowsCleartext && !parsed.isHttps) {
            return Result.failure(
                IllegalArgumentException("Môi trường PRODUCTION bắt buộc sử dụng HTTPS (https://).")
            )
        }

        if (!parsed.isHttps && parsed.host.lowercase() !in ALLOWED_CLEARTEXT_HOSTS) {
            return Result.failure(
                IllegalArgumentException(
                    "HTTP cleartext chỉ được phép cho Tailscale dev (${ALLOWED_CLEARTEXT_HOSTS.joinToString(", ")}). Vui lòng dùng HTTPS cho tên miền khác."
                )
            )
        }

        return Result.success(parsed.toString().trimEnd('/'))
    }
}
