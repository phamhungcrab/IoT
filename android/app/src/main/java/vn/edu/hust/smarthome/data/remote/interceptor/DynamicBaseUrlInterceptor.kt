package vn.edu.hust.smarthome.data.remote.interceptor

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import vn.edu.hust.smarthome.core.config.EndpointSettings

/**
 * Rewrites scheme, host, and port on outgoing API calls using the active [EndpointSettings]
 * so switching between Tailscale DEVELOPMENT/TESTING and HTTPS DNS PRODUCTION applies immediately.
 */
class DynamicBaseUrlInterceptor(
    private val endpointSettingsProvider: () -> EndpointSettings
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val targetOrigin = endpointSettingsProvider().activeOriginUrl.toHttpUrlOrNull()
            ?: return chain.proceed(originalRequest)

        val rewrittenUrl = originalRequest.url.newBuilder()
            .scheme(targetOrigin.scheme)
            .host(targetOrigin.host)
            .port(targetOrigin.port)
            .build()

        val rewrittenRequest = originalRequest.newBuilder()
            .url(rewrittenUrl)
            .build()

        return chain.proceed(rewrittenRequest)
    }
}
