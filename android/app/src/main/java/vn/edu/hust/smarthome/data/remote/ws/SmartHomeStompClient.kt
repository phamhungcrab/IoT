package vn.edu.hust.smarthome.data.remote.ws

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState

data class StompIncomingMessage(
    val destination: String,
    val body: String
)

/**
 * Native OkHttp WebSocket STOMP 1.2 client with:
 * - JWT sent strictly inside the STOMP `CONNECT` `Authorization` header (never query string)
 * - Ref-counted topic subscriptions with automatic resubscribe after reconnect
 * - Server/client heartbeat negotiation (default 10s/10s)
 * - Exponential backoff with jitter and single force-refresh retry on auth rejection
 */
class SmartHomeStompClient(
    private val okHttpClient: OkHttpClient,
    private val wsUrlProvider: () -> String,
    private val accessTokenProvider: suspend (forceRefresh: Boolean) -> String?,
    private val isDebugLoggingEnabled: Boolean = false,
    private val logger: (String) -> Unit = { msg -> Log.d("SmartHomeWs", msg) },
    private val heartbeatMs: Long = 10_000L,
    private val reconnectBaseDelayMs: Long = 1_500L,
    private val reconnectMaxDelayMs: Long = 30_000L,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()
    private val subscriptionIdSeq = AtomicInteger(1)
    private val reconnectAttempt = AtomicInteger(0)
    private val sessionGeneration = AtomicLong(0L)

    // destination -> (refCount, subscriptionId)
    private data class SubscriptionEntry(var refCount: Int, val subId: String)
    private val activeSubscriptions = ConcurrentHashMap<String, SubscriptionEntry>()

    @Volatile
    private var currentSocket: WebSocket? = null
    @Volatile
    private var heartbeatJob: Job? = null
    @Volatile
    private var reconnectJob: Job? = null
    @Volatile
    private var connectJob: Job? = null
    @Volatile
    private var authRetriedForCurrentFailure: Boolean = false
    @Volatile
    private var desiredConnected: Boolean = false
    @Volatile
    private var connectedWsUrl: String = ""

    private val _connectionState = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()

    private val _lastErrorMessage = MutableStateFlow<String?>(null)
    val lastErrorMessage: StateFlow<String?> = _lastErrorMessage.asStateFlow()

    private val _messages = MutableSharedFlow<StompIncomingMessage>(extraBufferCapacity = 128)
    val messages: SharedFlow<StompIncomingMessage> = _messages.asSharedFlow()

    fun acquireSubscription(destination: String) {
        var sendSubscribeId: String? = null
        synchronized(lock) {
            val existing = activeSubscriptions[destination]
            if (existing != null) {
                existing.refCount++
            } else {
                val id = "sub-${subscriptionIdSeq.getAndIncrement()}"
                activeSubscriptions[destination] = SubscriptionEntry(refCount = 1, subId = id)
                if (_connectionState.value == RealtimeConnectionState.CONNECTED) {
                    sendSubscribeId = id
                }
            }
            desiredConnected = true
        }

        if (sendSubscribeId != null) {
            sendRaw(StompFrameCodec.subscribe(sendSubscribeId!!, destination))
        } else {
            ensureConnected()
        }
    }

    fun releaseSubscription(destination: String) {
        var unsubscribeId: String? = null
        var shouldDisconnect = false
        synchronized(lock) {
            val entry = activeSubscriptions[destination] ?: return
            entry.refCount--
            if (entry.refCount <= 0) {
                activeSubscriptions.remove(destination)
                if (_connectionState.value == RealtimeConnectionState.CONNECTED) {
                    unsubscribeId = entry.subId
                }
            }
            if (activeSubscriptions.isEmpty()) {
                desiredConnected = false
                shouldDisconnect = true
            }
        }

        if (unsubscribeId != null && !shouldDisconnect) {
            sendRaw(StompFrameCodec.unsubscribe(unsubscribeId!!))
        }
        if (shouldDisconnect) {
            disconnect(clearSubscriptions = false)
        }
    }

    fun disconnect(clearSubscriptions: Boolean = true) {
        val socketToClose: WebSocket?
        synchronized(lock) {
            sessionGeneration.incrementAndGet()
            desiredConnected = false
            authRetriedForCurrentFailure = false
            reconnectAttempt.set(0)
            if (clearSubscriptions) {
                activeSubscriptions.clear()
            }
            heartbeatJob?.cancel()
            heartbeatJob = null
            reconnectJob?.cancel()
            reconnectJob = null
            connectJob?.cancel()
            connectJob = null
            socketToClose = currentSocket
            currentSocket = null
            connectedWsUrl = ""
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
        }

        if (socketToClose != null) {
            runCatching { socketToClose.send(StompFrameCodec.disconnect()) }
            runCatching { socketToClose.close(1000, "Client closed") }
        }
    }

    private fun ensureConnected(forceRefresh: Boolean = false) {
        val targetUrl = wsUrlProvider().trim()
        synchronized(lock) {
            if (!desiredConnected) return
            if (targetUrl.isBlank()) {
                _connectionState.value = RealtimeConnectionState.ERROR
                _lastErrorMessage.value = "Chưa cấu hình địa chỉ máy chủ WebSocket."
                return
            }
            val state = _connectionState.value
            if (currentSocket != null &&
                connectedWsUrl == targetUrl &&
                (state == RealtimeConnectionState.CONNECTED || state == RealtimeConnectionState.CONNECTING)
            ) {
                return
            }
            if (connectJob?.isActive == true && connectedWsUrl == targetUrl) {
                return
            }
            reconnectJob?.cancel()
            reconnectJob = null
            currentSocket?.cancel()
            currentSocket = null
            connectedWsUrl = targetUrl
            val gen = sessionGeneration.incrementAndGet()
            _connectionState.value = if (reconnectAttempt.get() > 0) {
                RealtimeConnectionState.RECONNECTING
            } else {
                RealtimeConnectionState.CONNECTING
            }

            connectJob = scope.launch {
                val token = accessTokenProvider(forceRefresh)
                if (sessionGeneration.get() != gen || !desiredConnected) return@launch
                if (token.isNullOrBlank()) {
                    synchronized(lock) {
                        if (sessionGeneration.get() == gen) {
                            _connectionState.value = RealtimeConnectionState.ERROR
                            _lastErrorMessage.value = "Phiên đăng nhập chưa sẵn sàng cho kết nối trực tiếp."
                        }
                    }
                    return@launch
                }

                debugLog("WS CONNECT -> $targetUrl (attempt=${reconnectAttempt.get()})")
                val request = Request.Builder()
                    .url(targetUrl)
                    .build()

                val ws = okHttpClient.newWebSocket(
                    request,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            if (sessionGeneration.get() != gen) {
                                webSocket.close(1000, "Stale socket")
                                return
                            }
                            debugLog("WS OPEN (${response.code}) -> sending STOMP CONNECT")
                            val hostHeader = request.url.host
                            webSocket.send(
                                StompFrameCodec.connect(
                                    hostHeader = hostHeader,
                                    accessToken = token,
                                    heartbeatOutgoingMs = heartbeatMs,
                                    heartbeatIncomingMs = heartbeatMs
                                )
                            )
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (sessionGeneration.get() != gen) return
                            handleIncomingFrame(gen, webSocket, text)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (sessionGeneration.get() != gen) return
                            debugLog("WS CLOSED ($code)")
                            handleDisconnectEvent(gen, isError = false, detail = null)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (sessionGeneration.get() != gen) return
                            debugLog("WS FAILURE (${response?.code ?: "io"}): ${t.javaClass.simpleName}")
                            val isAuthStatus = response?.code == 401 || response?.code == 403
                            handleDisconnectEvent(
                                gen = gen,
                                isError = true,
                                detail = "Mất kết nối trực tiếp (${t.javaClass.simpleName})",
                                tryAuthRefresh = isAuthStatus
                            )
                        }
                    }
                )
                synchronized(lock) {
                    if (sessionGeneration.get() == gen) {
                        currentSocket = ws
                    } else {
                        ws.cancel()
                    }
                }
            }
        }
    }

    private fun handleIncomingFrame(gen: Long, webSocket: WebSocket, rawText: String) {
        val frame = StompFrameCodec.decode(rawText) ?: return // Heartbeat newline
        when (frame.command) {
            "CONNECTED" -> {
                val negotiatedHeartbeat = parseOutgoingHeartbeatMs(frame.headers["heart-beat"])
                val snapshotSubs: List<Pair<String, String>>
                synchronized(lock) {
                    if (sessionGeneration.get() != gen) return
                    reconnectAttempt.set(0)
                    authRetriedForCurrentFailure = false
                    _connectionState.value = RealtimeConnectionState.CONNECTED
                    _lastErrorMessage.value = null
                    snapshotSubs = activeSubscriptions.entries.map { (dest, entry) -> entry.subId to dest }
                    startHeartbeatLoopLocked(gen, webSocket, negotiatedHeartbeat)
                }
                debugLog("STOMP CONNECTED; resubscribing ${snapshotSubs.size} topic(s)")
                snapshotSubs.forEach { (subId, dest) ->
                    webSocket.send(StompFrameCodec.subscribe(subId, dest))
                }
            }

            "MESSAGE" -> {
                val dest = frame.headers["destination"].orEmpty()
                if (dest.isNotBlank()) {
                    _messages.tryEmit(StompIncomingMessage(destination = dest, body = frame.body))
                }
            }

            "ERROR" -> {
                val msg = frame.headers["message"]?.takeIf { it.isNotBlank() }
                    ?: frame.body.take(120).takeIf { it.isNotBlank() }
                    ?: "Máy chủ từ chối kết nối trực tiếp."
                val looksLikeAuthError = msg.contains("auth", ignoreCase = true) ||
                    msg.contains("token", ignoreCase = true) ||
                    msg.contains("access", ignoreCase = true) ||
                    msg.contains("denied", ignoreCase = true) ||
                    msg.contains("expired", ignoreCase = true)
                debugLog("STOMP ERROR (authRelated=$looksLikeAuthError)")
                _lastErrorMessage.value = msg
                handleDisconnectEvent(
                    gen = gen,
                    isError = true,
                    detail = msg,
                    tryAuthRefresh = looksLikeAuthError
                )
                runCatching { webSocket.close(1008, "STOMP error") }
            }
        }
    }

    private fun handleDisconnectEvent(
        gen: Long,
        isError: Boolean,
        detail: String?,
        tryAuthRefresh: Boolean = false
    ) {
        val shouldRefreshNow: Boolean
        val scheduleReconnectDelayMs: Long?
        synchronized(lock) {
            if (sessionGeneration.get() != gen) return
            heartbeatJob?.cancel()
            heartbeatJob = null
            currentSocket = null
            if (!desiredConnected) {
                _connectionState.value = RealtimeConnectionState.DISCONNECTED
                return
            }
            if (detail != null) {
                _lastErrorMessage.value = detail
            }
            if (tryAuthRefresh && !authRetriedForCurrentFailure) {
                authRetriedForCurrentFailure = true
                shouldRefreshNow = true
                scheduleReconnectDelayMs = null
                _connectionState.value = RealtimeConnectionState.RECONNECTING
            } else {
                shouldRefreshNow = false
                val attempt = reconnectAttempt.incrementAndGet()
                val exp = min(reconnectMaxDelayMs, reconnectBaseDelayMs * (1L shl min(attempt - 1, 5)))
                val jitter = Random.nextLong(0L, (exp / 4L).coerceAtLeast(1L))
                scheduleReconnectDelayMs = min(reconnectMaxDelayMs, exp + jitter)
                _connectionState.value = if (isError) {
                    RealtimeConnectionState.RECONNECTING
                } else {
                    RealtimeConnectionState.RECONNECTING
                }
            }
        }

        if (shouldRefreshNow) {
            reconnectJob = scope.launch {
                delay(250L)
                if (desiredConnected) {
                    ensureConnected(forceRefresh = true)
                }
            }
        } else if (scheduleReconnectDelayMs != null) {
            debugLog("WS scheduling reconnect in ${scheduleReconnectDelayMs}ms")
            reconnectJob = scope.launch {
                delay(scheduleReconnectDelayMs)
                if (desiredConnected) {
                    ensureConnected(forceRefresh = false)
                }
            }
        }
    }

    private fun startHeartbeatLoopLocked(gen: Long, webSocket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        if (intervalMs <= 0L) return
        heartbeatJob = scope.launch {
            while (isActive && sessionGeneration.get() == gen) {
                delay(intervalMs)
                if (sessionGeneration.get() != gen) break
                val sent = runCatching { webSocket.send(StompFrameCodec.HEARTBEAT_FRAME) }.getOrDefault(false)
                if (!sent) break
            }
        }
    }

    private fun parseOutgoingHeartbeatMs(headerValue: String?): Long {
        if (headerValue.isNullOrBlank()) return heartbeatMs
        val parts = headerValue.split(',')
        val serverIncoming = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: return heartbeatMs
        return if (serverIncoming <= 0L) 0L else maxOf(heartbeatMs, serverIncoming)
    }

    private fun sendRaw(frame: String) {
        runCatching { currentSocket?.send(frame) }
    }

    private fun debugLog(message: String) {
        if (isDebugLoggingEnabled) {
            logger(message)
        }
    }
}
