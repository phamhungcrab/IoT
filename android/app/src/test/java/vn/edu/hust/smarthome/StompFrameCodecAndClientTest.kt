package vn.edu.hust.smarthome

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import vn.edu.hust.smarthome.data.remote.ws.SmartHomeStompClient
import vn.edu.hust.smarthome.data.remote.ws.StompFrame
import vn.edu.hust.smarthome.data.remote.ws.StompFrameCodec
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState

class StompFrameCodecAndClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun encodeAndDecode_handlesConnectHeadersAndUtf8BodyAndEscaping() {
        val connectRaw = StompFrameCodec.connect(
            hostHeader = "api.taika.id.vn",
            accessToken = "jwt.header.sig",
            heartbeatOutgoingMs = 10_000L,
            heartbeatIncomingMs = 10_000L
        )
        assertTrue(connectRaw.startsWith("CONNECT\n"))
        assertTrue(connectRaw.contains("Authorization:Bearer jwt.header.sig\n"))
        assertTrue(connectRaw.contains("heart-beat:10000,10000\n"))
        assertTrue(connectRaw.endsWith("\u0000"))

        val decodedConnect = StompFrameCodec.decode(connectRaw)
        assertNotNull(decodedConnect)
        assertEquals("CONNECT", decodedConnect!!.command)
        assertEquals("Bearer jwt.header.sig", decodedConnect.headers["Authorization"])

        val encodedMsg = StompFrameCodec.encode(
            StompFrame(
                command = "MESSAGE",
                headers = linkedMapOf(
                    "destination" to "/topic/homes/1/alerts",
                    "x-note" to "a:b\\c\nd"
                ),
                body = """{"message":"Phát hiện chuyển động"}"""
            )
        )
        val decodedMsg = StompFrameCodec.decode(encodedMsg)
        assertNotNull(decodedMsg)
        assertEquals("MESSAGE", decodedMsg!!.command)
        assertEquals("/topic/homes/1/alerts", decodedMsg.headers["destination"])
        assertEquals("a:b\\c\nd", decodedMsg.headers["x-note"])
        assertEquals("""{"message":"Phát hiện chuyển động"}""", decodedMsg.body)
    }

    @Test
    fun decode_returnsNullForHeartbeats() {
        assertNull(StompFrameCodec.decode("\n"))
        assertNull(StompFrameCodec.decode("\r\n\n"))
        assertNull(StompFrameCodec.decode(""))
    }

    @Test
    fun stompClient_sendsJwtInConnectHeaderNotQuery_subscribesAndReceivesMessage() = runBlocking {
        var capturedRequestPath = ""
        var capturedConnectFrame = ""
        var capturedSubscribeFrame = ""

        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val frame = StompFrameCodec.decode(text) ?: return
                    when (frame.command) {
                        "CONNECT" -> {
                            capturedConnectFrame = text
                            webSocket.send(
                                "CONNECTED\nversion:1.2\nheart-beat:10000,10000\n\n\u0000"
                            )
                        }
                        "SUBSCRIBE" -> {
                            capturedSubscribeFrame = text
                            webSocket.send(
                                "MESSAGE\nsubscription:${frame.headers["id"]}\n" +
                                    "destination:/topic/homes/1/telemetry\n\n" +
                                    """{"event_type":"TELEMETRY","home_id":1,"device_id":"d1","values":{"temperature_c":27.5}}""" +
                                    "\u0000"
                            )
                        }
                    }
                }

                override fun onOpen(webSocket: WebSocket, response: Response) {
                    capturedRequestPath = response.request.url.toString()
                }
            })
        )

        val wsUrl = server.url("/smarthome/ws").toString().replaceFirst("http://", "ws://")
        val client = SmartHomeStompClient(
            okHttpClient = OkHttpClient(),
            wsUrlProvider = { wsUrl },
            accessTokenProvider = { "secret-jwt-value" },
            heartbeatMs = 0L
        )

        try {
            val messageDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) {
                    client.messages.first()
                }
            }
            client.acquireSubscription("/topic/homes/1/telemetry")

            val connectedState = withTimeout(5_000L) {
                client.connectionState.first { it == RealtimeConnectionState.CONNECTED }
            }
            assertEquals(RealtimeConnectionState.CONNECTED, connectedState)

            val incoming = messageDeferred.await()
            assertEquals("/topic/homes/1/telemetry", incoming.destination)
            assertTrue(incoming.body.contains("\"temperature_c\":27.5"))

            assertTrue(capturedConnectFrame.contains("Authorization:Bearer secret-jwt-value"))
            assertFalse(capturedRequestPath.contains("secret-jwt-value"))
            assertTrue(capturedSubscribeFrame.contains("destination:/topic/homes/1/telemetry"))
        } finally {
            client.disconnect(clearSubscriptions = true)
        }
    }
}
