package vn.edu.hust.smarthome.data.remote.ws

/**
 * Dependency-free STOMP 1.2 frame codec supporting escaping, UTF-8 byte lengths,
 * heartbeat newlines (`\n` / `\r\n`), and null-octet (`\u0000`) termination.
 */
data class StompFrame(
    val command: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String = ""
)

object StompFrameCodec {
    private const val NULL_CHAR = '\u0000'
    const val HEARTBEAT_FRAME = "\n"

    fun connect(
        hostHeader: String? = null,
        accessToken: String,
        heartbeatOutgoingMs: Long = 10_000L,
        heartbeatIncomingMs: Long = 10_000L
    ): String {
        val headers = LinkedHashMap<String, String>()
        headers["accept-version"] = "1.2"
        if (!hostHeader.isNullOrBlank()) {
            headers["host"] = hostHeader
        }
        headers["heart-beat"] = "$heartbeatOutgoingMs,$heartbeatIncomingMs"
        headers["Authorization"] = "Bearer $accessToken"
        return encode(StompFrame(command = "CONNECT", headers = headers))
    }

    fun subscribe(id: String, destination: String): String {
        return encode(
            StompFrame(
                command = "SUBSCRIBE",
                headers = linkedMapOf(
                    "id" to id,
                    "destination" to destination,
                    "ack" to "auto"
                )
            )
        )
    }

    fun unsubscribe(id: String): String {
        return encode(
            StompFrame(
                command = "UNSUBSCRIBE",
                headers = linkedMapOf("id" to id)
            )
        )
    }

    fun disconnect(receiptId: String? = null): String {
        val headers = if (!receiptId.isNullOrBlank()) {
            linkedMapOf("receipt" to receiptId)
        } else {
            emptyMap()
        }
        return encode(StompFrame(command = "DISCONNECT", headers = headers))
    }

    fun encode(frame: StompFrame): String {
        val shouldEscape = frame.command != "CONNECT" && frame.command != "CONNECTED" && frame.command != "STOMP"
        val sb = StringBuilder()
        sb.append(frame.command).append('\n')
        for ((k, v) in frame.headers) {
            val ek = if (shouldEscape) escapeHeader(k) else k
            val ev = if (shouldEscape) escapeHeader(v) else v
            sb.append(ek).append(':').append(ev).append('\n')
        }
        sb.append('\n')
        sb.append(frame.body)
        sb.append(NULL_CHAR)
        return sb.toString()
    }

    /**
     * Parses a complete STOMP text message received from a WebSocket text frame.
     * Returns null for pure heartbeat frames (`\n` / `\r\n`).
     */
    fun decode(rawText: String): StompFrame? {
        var idx = 0
        while (idx < rawText.length && (rawText[idx] == '\n' || rawText[idx] == '\r')) {
            idx++
        }
        if (idx >= rawText.length) {
            return null
        }

        val normalized = rawText.substring(idx).replace("\r\n", "\n")
        val headerEnd = normalized.indexOf("\n\n")
        val headerBlock: String
        val bodyBlock: String
        if (headerEnd >= 0) {
            headerBlock = normalized.substring(0, headerEnd)
            val afterHeaders = normalized.substring(headerEnd + 2)
            val nullPos = afterHeaders.indexOf(NULL_CHAR)
            bodyBlock = if (nullPos >= 0) afterHeaders.substring(0, nullPos) else afterHeaders
        } else {
            val nullPos = normalized.indexOf(NULL_CHAR)
            headerBlock = if (nullPos >= 0) normalized.substring(0, nullPos) else normalized
            bodyBlock = ""
        }

        val lines = headerBlock.split('\n')
        val command = lines.firstOrNull()?.trim().orEmpty()
        if (command.isEmpty()) return null

        val shouldUnescape = command != "CONNECTED" && command != "CONNECT"
        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val rawKey = line.substring(0, colon)
            val rawValue = line.substring(colon + 1)
            val key = if (shouldUnescape) unescapeHeader(rawKey) else rawKey
            val value = if (shouldUnescape) unescapeHeader(rawValue) else rawValue
            // Per STOMP 1.2, first occurrence of repeated header wins
            if (!headers.containsKey(key)) {
                headers[key] = value
            }
        }

        return StompFrame(command = command, headers = headers, body = bodyBlock)
    }

    internal fun escapeHeader(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '\r' -> sb.append("\\r")
                '\n' -> sb.append("\\n")
                ':' -> sb.append("\\c")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    internal fun unescapeHeader(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> sb.append('\\')
                    'r' -> sb.append('\r')
                    'n' -> sb.append('\n')
                    'c' -> sb.append(':')
                    else -> {
                        sb.append('\\')
                        sb.append(value[i + 1])
                    }
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}
