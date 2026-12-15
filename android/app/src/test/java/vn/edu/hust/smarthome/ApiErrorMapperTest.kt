package vn.edu.hust.smarthome

import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper

class ApiErrorMapperTest {

    @Test
    fun `parses Spring Boot 400 bean validation string into fieldErrors map`() {
        val errorBody = """
            {
              "code": 400,
              "data": null,
              "error": "Sai định dạng: username: Kích thước phải từ 3 đến 50; password: Kích thước phải từ 8 đến 100",
              "success": false,
              "timestamp": "2026-12-14T00:38:00Z"
            }
        """.trimIndent()

        val mapped = ApiErrorMapper.mapFailedResponse(
            httpCode = 400,
            parsedEnvelope = null,
            rawErrorBody = errorBody
        )

        assertFalse(mapped.canRetry)
        val validation = mapped.error as AppError.ValidationError
        assertEquals("Kích thước phải từ 3 đến 50", validation.fieldErrors["username"])
        assertEquals("Kích thước phải từ 8 đến 100", validation.fieldErrors["password"])
    }

    @Test
    fun `distinguishes 401 InvalidCredentials on login from 401 Unauthorized on protected call`() {
        val login401Body = """
            {"code":401,"data":null,"error":"Tên đăng nhập hoặc mật khẩu không chính xác","success":false}
        """.trimIndent()

        val loginMapped = ApiErrorMapper.mapFailedResponse(
            httpCode = 401,
            parsedEnvelope = null,
            rawErrorBody = login401Body,
            isLoginRequest = true
        )
        assertTrue(loginMapped.error is AppError.InvalidCredentials)
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác", loginMapped.error.userMessage)
        assertFalse(loginMapped.canRetry)

        var expiredCallbackMessage: String? = null
        val protected401Body = """
            {"code":401,"data":null,"error":"Chưa xác thực hoặc phiên đăng nhập không hợp lệ","success":false}
        """.trimIndent()
        val protectedMapped = ApiErrorMapper.mapFailedResponse(
            httpCode = 401,
            parsedEnvelope = null,
            rawErrorBody = protected401Body,
            isLoginRequest = false,
            onUnauthorizedSession = { expiredCallbackMessage = it }
        )
        assertTrue(protectedMapped.error is AppError.Unauthorized)
        assertEquals("Chưa xác thực hoặc phiên đăng nhập không hợp lệ", expiredCallbackMessage)
    }

    @Test
    fun `maps 403 Forbidden, 404 NotFound, 409 Conflict, and 500 ServerError with traceId`() {
        val forbidden = ApiErrorMapper.mapFailedResponse(
            httpCode = 403,
            parsedEnvelope = null,
            rawErrorBody = """{"code":403,"error":"Bạn không có quyền truy cập vào tài nguyên này","success":false}"""
        )
        assertTrue(forbidden.error is AppError.Forbidden)
        assertFalse(forbidden.canRetry)

        val notFound = ApiErrorMapper.mapFailedResponse(
            httpCode = 404,
            parsedEnvelope = null,
            rawErrorBody = """{"code":404,"error":"Không tìm thấy Device với id: 'x'","success":false}"""
        )
        assertTrue(notFound.error is AppError.NotFound)

        val conflict = ApiErrorMapper.mapFailedResponse(
            httpCode = 409,
            parsedEnvelope = null,
            rawErrorBody = """{"code":409,"error":"Tên đăng nhập 'qa' đã tồn tại","success":false}"""
        )
        assertTrue(conflict.error is AppError.Conflict)

        val serverErr = ApiErrorMapper.mapFailedResponse(
            httpCode = 500,
            parsedEnvelope = null,
            rawErrorBody = """{"code":500,"error":"Đã có lỗi xảy ra","success":false}""",
            headerTraceId = "abc123trace"
        )
        val se = serverErr.error as AppError.ServerError
        assertEquals(500, se.statusCode)
        assertEquals("abc123trace", se.traceId)
        assertTrue(serverErr.canRetry)
    }

    @Test
    fun `maps Timeout and Offline exceptions and rethrows CancellationException`() {
        val timeout = ApiErrorMapper.mapThrowable(SocketTimeoutException("Read timed out"))
        assertTrue(timeout.error is AppError.Timeout)
        assertTrue(timeout.canRetry)

        val offline = ApiErrorMapper.mapThrowable(ConnectException("Failed to connect to /100.72.238.14:8090"))
        assertTrue(offline.error is AppError.Offline)
        assertTrue(offline.canRetry)

        try {
            ApiErrorMapper.mapThrowable(CancellationException("Scope cancelled"))
            fail("CancellationException must always be rethrown")
        } catch (_: CancellationException) {
            // expected
        }
    }
}
