package vn.edu.hust.smarthome.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp's `RetryAndFollowUpInterceptor` silently re-sends a request once when the
 * server answers `HTTP 408 Request Timeout` (unless `Retry-After > 0`).
 *
 * Backend maps ThingsBoard RPC timeouts to `408` (`rpc.error.timeout`). Without this guard a
 * single tap on a control would execute the device command twice and wait ~2x the RPC timeout,
 * exceeding the client read timeout. For non-idempotent methods we tag the 408 response with
 * `Retry-After: 1` so OkHttp surfaces it to the app instead of replaying the command.
 *
 * Must be registered with [okhttp3.OkHttpClient.Builder.addNetworkInterceptor] so it runs
 * before the follow-up decision is made.
 */
class NoReplayOnRequestTimeoutInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code != HTTP_REQUEST_TIMEOUT) return response
        if (request.method.equals("GET", ignoreCase = true) || request.method.equals("HEAD", ignoreCase = true)) {
            return response
        }
        if (response.header("Retry-After") != null) return response
        return response.newBuilder()
            .header("Retry-After", "1")
            .build()
    }

    private companion object {
        const val HTTP_REQUEST_TIMEOUT = 408
    }
}
