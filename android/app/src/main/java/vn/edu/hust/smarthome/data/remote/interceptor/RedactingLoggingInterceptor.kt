package vn.edu.hust.smarthome.data.remote.interceptor

import android.util.Log
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer

/**
 * Debug-only HTTP diagnostic interceptor that strictly redacts Authorization/Cookie headers
 * and sensitive JSON credential/token fields before emitting any log line.
 * Completely disabled (no-op) in release builds.
 */
class RedactingLoggingInterceptor(
    private val isEnabled: Boolean,
    private val logger: (String) -> Unit = { message -> Log.d("SmartHomeHttp", message) }
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isEnabled) {
            return chain.proceed(request)
        }

        val startNs = System.nanoTime()
        logger("--> ${request.method} ${request.url}")
        logRedactedHeaders(request.headers)

        request.body?.let { body ->
            if (body.contentLength() in 1..MAX_PEEK_BYTES && !body.isOneShot() && !body.isDuplex()) {
                val buffer = Buffer()
                body.writeTo(buffer)
                val rawBody = buffer.readString(StandardCharsets.UTF_8)
                logger("    ReqBody: ${redactSensitiveJsonFields(rawBody)}")
            }
        }

        val response = try {
            chain.proceed(request)
        } catch (t: Throwable) {
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            logger("<-- HTTP FAILED (${elapsedMs}ms) ${request.method} ${request.url}: ${t.javaClass.simpleName}")
            throw t
        }

        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
        logger("<-- ${response.code} ${response.message} ${response.request.url} (${elapsedMs}ms)")
        logRedactedHeaders(response.headers)

        runCatching {
            val peeked = response.peekBody(MAX_PEEK_BYTES).string()
            if (peeked.isNotBlank()) {
                logger("    RespBody: ${redactSensitiveJsonFields(peeked)}")
            }
        }

        return response
    }

    private fun logRedactedHeaders(headers: Headers) {
        for (i in 0 until headers.size) {
            val name = headers.name(i)
            val value = if (name.lowercase() in REDACTED_HEADERS) "<REDACTED>" else headers.value(i)
            logger("    $name: $value")
        }
    }

    companion object {
        private const val MAX_PEEK_BYTES = 16_384L

        private val REDACTED_HEADERS = setOf(
            "authorization",
            "proxy-authorization",
            "cookie",
            "set-cookie"
        )

        private val SENSITIVE_JSON_FIELD_REGEX = Regex(
            pattern = """("(?:password|current_password|new_password|wifi_password|wifiPassword|access_token|refresh_token|device_access_token|fcm_token|token|signature)"\s*:\s*)"([^"\\]*(?:\\.[^"\\]*)*)"""",
            options = setOf(RegexOption.IGNORE_CASE)
        )

        private val BEARER_TOKEN_REGEX = Regex(
            pattern = """Bearer\s+[A-Za-z0-9\-._~+/]+=*""",
            options = setOf(RegexOption.IGNORE_CASE)
        )

        private val RAW_JWT_FALLBACK_REGEX = Regex(
            pattern = """eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]*"""
        )

        fun redactSensitiveJsonFields(raw: String): String {
            val jsonScrubbed = SENSITIVE_JSON_FIELD_REGEX.replace(raw) { match ->
                "${match.groupValues[1]}\"<REDACTED>\""
            }
            val bearerScrubbed = BEARER_TOKEN_REGEX.replace(jsonScrubbed, "Bearer <REDACTED>")
            return RAW_JWT_FALLBACK_REGEX.replace(bearerScrubbed, "<REDACTED>")
        }
    }
}
