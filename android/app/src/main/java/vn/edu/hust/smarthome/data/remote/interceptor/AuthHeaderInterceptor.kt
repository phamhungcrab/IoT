package vn.edu.hust.smarthome.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import vn.edu.hust.smarthome.core.config.canonicalOrigin
import vn.edu.hust.smarthome.core.config.normalizeOriginUrl
import vn.edu.hust.smarthome.data.local.SessionTokenStore

class AuthHeaderInterceptor(
    private val tokenStore: SessionTokenStore,
    private val activeOriginProvider: (() -> String)? = null
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        if (original.header("Accept") == null) {
            builder.header("Accept", "application/json")
        }
        if (original.header("Accept-Language") == null) {
            builder.header("Accept-Language", "vi")
        }

        val path = original.url.encodedPath
        if (!isPublicAuthExcludedPath(path) && original.header("Authorization") == null) {
            val session = tokenStore.readSession()
            val accessToken = session?.accessToken?.takeIf { it.isNotBlank() }
            val requestOrigin = original.url.canonicalOrigin()
            if (session != null &&
                accessToken != null &&
                isSessionOriginPermitted(
                    sessionOrigin = session.originUrl,
                    requestOrigin = requestOrigin,
                    expectedActiveOrigin = activeOriginProvider?.invoke()
                )
            ) {
                builder.header("Authorization", "Bearer $accessToken")
            }
        }

        return chain.proceed(builder.build())
    }

    companion object {
        fun isPublicAuthExcludedPath(encodedPath: String): Boolean {
            val normalized = encodedPath.trimEnd('/')
            return normalized.endsWith("/auth/login") ||
                normalized.endsWith("/auth/register") ||
                normalized.endsWith("/auth/refresh") ||
                normalized.endsWith("/actuator/health")
        }

        fun isSessionOriginPermitted(
            sessionOrigin: String,
            requestOrigin: String,
            expectedActiveOrigin: String?
        ): Boolean {
            val normalizedRequest = normalizeOriginUrl(requestOrigin)
            val normalizedActive = expectedActiveOrigin?.let(::normalizeOriginUrl).orEmpty()
            if (normalizedActive.isNotEmpty() && normalizedActive != normalizedRequest) {
                return false
            }
            if (sessionOrigin.isNotBlank()) {
                val normalizedSession = normalizeOriginUrl(sessionOrigin)
                if (normalizedSession != normalizedRequest) return false
                if (normalizedActive.isNotEmpty() && normalizedSession != normalizedActive) return false
                return true
            }
            // When activeOriginProvider is wired in production, sessions must carry an explicit bound originUrl
            return expectedActiveOrigin == null
        }
    }
}
