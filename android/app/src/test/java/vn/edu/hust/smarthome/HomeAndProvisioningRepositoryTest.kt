package vn.edu.hust.smarthome

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.InMemorySessionTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeHomeRoomApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeUserApi
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.remote.interceptor.RedactingLoggingInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.data.repository.HomeRepositoryImpl
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput
import vn.edu.hust.smarthome.domain.model.UserProfile

class HomeAndProvisioningRepositoryTest {

    private fun buildRetrofit(server: MockWebServer, tokenStore: InMemorySessionTokenStore? = null): Retrofit {
        val clientBuilder = OkHttpClient.Builder()
        if (tokenStore != null) {
            clientBuilder.addInterceptor(AuthHeaderInterceptor(tokenStore))
        }
        return Retrofit.Builder()
            .baseUrl(server.url("/smarthome/api/v1/"))
            .client(clientBuilder.build())
            .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Test
    fun `HomeRepository lookupHome handles omitted fields, requestJoinByCode parses 201, and approveJoinRequest triggers membership sync`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            // 1. GET /homes/lookup?inviteCode=HUST9999 (omits address & member_count per Backend v2 HomeLookupResponse)
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 12,
                        "name": "Nhà Thông Minh Bách Khoa",
                        "primary_admin_name": "Nguyễn Văn Chủ Nhà",
                        "already_member": false,
                        "has_pending_request": false
                      }
                    }
                    """.trimIndent()
                )
            )
            // 2. POST /homes/join-requests/by-code -> HTTP 201
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "code": 201,
                      "success": true,
                      "data": {
                        "id": 55,
                        "home_id": 12,
                        "home_name": "Nhà Thông Minh Bách Khoa",
                        "user": {
                          "id": 20,
                          "username": "sv_hust",
                          "email": "sv@hust.edu.vn",
                          "full_name": "Sinh Viên HUST"
                        },
                        "status": "PENDING",
                        "message": "Em xin vào nhà ạ",
                        "created_at": "2026-12-15T08:00:00Z"
                      }
                    }
                    """.trimIndent()
                )
            )
            // 3. POST /homes/12/join-requests/55/approve -> HTTP 200
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 55,
                        "home_id": 12,
                        "home_name": "Nhà Thông Minh Bách Khoa",
                        "user": {
                          "id": 20,
                          "username": "sv_hust",
                          "email": "sv@hust.edu.vn",
                          "full_name": "Sinh Viên HUST"
                        },
                        "status": "APPROVED",
                        "review_note": "Chào mừng em",
                        "reviewed_by": {
                          "id": 1,
                          "username": "chu_nha",
                          "full_name": "Nguyễn Văn Chủ Nhà"
                        },
                        "reviewed_at": "2026-12-15T08:05:00Z"
                      }
                    }
                    """.trimIndent()
                )
            )

            val membershipSyncCount = AtomicInteger(0)
            val retrofit = buildRetrofit(server)
            val repo = HomeRepositoryImpl(
                homeRoomApi = retrofit.create(SmartHomeHomeRoomApi::class.java),
                userApi = retrofit.create(SmartHomeUserApi::class.java),
                onHomeMembershipChanged = { membershipSyncCount.incrementAndGet() }
            )

            val lookupRes = repo.lookupHome(homeId = null, inviteCode = "  hust9999 ")
            assertTrue(lookupRes is NetworkResult.Success)
            val preview = (lookupRes as NetworkResult.Success).data
            assertEquals(12L, preview.id)
            assertEquals("Nhà Thông Minh Bách Khoa", preview.name)
            assertNull(preview.address)
            assertEquals(0, preview.memberCount)
            assertEquals("Nguyễn Văn Chủ Nhà", preview.primaryAdminName)
            assertFalse(preview.alreadyMember)
            assertFalse(preview.hasPendingRequest)

            val lookupReq = server.takeRequest()
            assertEquals("HUST9999", lookupReq.requestUrl?.queryParameter("invite_code"))

            val joinRes = repo.requestJoinByCode(inviteCode = "hust9999", message = "Em xin vào nhà ạ")
            assertTrue(joinRes is NetworkResult.Success)
            val createdReq = (joinRes as NetworkResult.Success).data
            assertEquals(55L, createdReq.id)
            assertEquals(JoinRequestStatus.PENDING, createdReq.status)
            assertEquals(20L, createdReq.requester?.id)

            val recordedJoinBody = server.takeRequest().body.readUtf8()
            assertTrue(recordedJoinBody.contains("\"invite_code\":\"HUST9999\""))
            assertTrue(recordedJoinBody.contains("\"message\":\"Em xin vào nhà ạ\""))

            val approveRes = repo.approveJoinRequest(homeId = 12L, requestId = 55L, reviewNote = "Chào mừng em")
            assertTrue(approveRes is NetworkResult.Success)
            assertEquals(JoinRequestStatus.APPROVED, (approveRes as NetworkResult.Success).data.status)
            assertEquals("Membership hook must fire on join approval", 1, membershipSyncCount.get())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `HomeRepository parses non-paginated getHomeMembers derives primaryAdmin omits restricted fields on updateHomeInfo and never emits wire OWNER`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            // 1. GET /homes/1 -> caches primary_admin.id = 100
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 1,
                        "name": "Biệt Thự Hồ Tây",
                        "address": "Tây Hồ, Hà Nội",
                        "invite_code": "TAYHO123",
                        "my_home_role": "ADMIN",
                        "primary_admin": {
                          "id": 100,
                          "username": "primary_boss",
                          "email": "boss@hust.edu.vn",
                          "full_name": "Chủ Nhà Chính"
                        },
                        "member_count": 3,
                        "room_count": 4,
                        "device_count": 6
                      }
                    }
                    """.trimIndent()
                )
            )
            // 2. PATCH /homes/1 -> must NOT contain tb_customer_id or admin_user_id
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 1,
                        "name": "Biệt Thự Hồ Tây Mới",
                        "address": "Số 18 Tây Hồ",
                        "invite_code": "TAYHO123",
                        "my_home_role": "ADMIN",
                        "primary_admin": {
                          "id": 100,
                          "username": "primary_boss",
                          "full_name": "Chủ Nhà Chính"
                        },
                        "member_count": 3,
                        "room_count": 4,
                        "device_count": 6
                      }
                    }
                    """.trimIndent()
                )
            )
            // 3. GET /homes/1/members -> direct JSON array (NOT PageResponse), two ADMINs where user 100 is primary
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": [
                        {
                          "id": 1,
                          "home_id": 1,
                          "user_id": 100,
                          "username": "primary_boss",
                          "email": "boss@hust.edu.vn",
                          "full_name": "Chủ Nhà Chính",
                          "home_role": "ADMIN",
                          "joined_at": "2026-12-01T00:00:00Z"
                        },
                        {
                          "id": 2,
                          "home_id": 1,
                          "user_id": 101,
                          "username": "co_admin",
                          "email": "coadmin@hust.edu.vn",
                          "full_name": "Đồng Chủ Nhà",
                          "home_role": "ADMIN",
                          "joined_at": "2026-12-02T00:00:00Z"
                        },
                        {
                          "id": 3,
                          "home_id": 1,
                          "user_id": 102,
                          "username": "member_kid",
                          "full_name": "Thành Viên",
                          "home_role": "MEMBER"
                        }
                      ]
                    }
                    """.trimIndent()
                )
            )
            // 4. POST /homes/1/members with HomeRole.OWNER -> must serialize as "ADMIN" on wire
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "code": 201,
                      "success": true,
                      "data": {
                        "id": 4,
                        "home_id": 1,
                        "user_id": 103,
                        "username": "new_admin",
                        "full_name": "Quản Trị Mới",
                        "home_role": "ADMIN"
                      }
                    }
                    """.trimIndent()
                )
            )

            val retrofit = buildRetrofit(server)
            val repo = HomeRepositoryImpl(
                homeRoomApi = retrofit.create(SmartHomeHomeRoomApi::class.java),
                userApi = retrofit.create(SmartHomeUserApi::class.java)
            )

            val detailRes = repo.getHomeDetail(1L)
            assertTrue(detailRes is NetworkResult.Success)
            val home = (detailRes as NetworkResult.Success).data
            assertEquals(HomeRole.ADMIN, home.myHomeRole)
            assertEquals(100L, home.primaryAdmin?.id)
            server.takeRequest()

            val updateRes = repo.updateHomeInfo(homeId = 1L, name = "Biệt Thự Hồ Tây Mới", address = "Số 18 Tây Hồ")
            assertTrue(updateRes is NetworkResult.Success)
            val patchHomeBody = server.takeRequest().body.readUtf8()
            assertFalse("PATCH /homes/{id} must omit tb_customer_id for Home ADMIN PreAuthorize", patchHomeBody.contains("tb_customer_id"))
            assertFalse("PATCH /homes/{id} must omit admin_user_id for Home ADMIN PreAuthorize", patchHomeBody.contains("admin_user_id"))
            assertTrue(patchHomeBody.contains("\"name\":\"Biệt Thự Hồ Tây Mới\""))

            val membersRes = repo.getHomeMembers(1L)
            assertTrue(membersRes is NetworkResult.Success)
            val members = (membersRes as NetworkResult.Success).data
            assertEquals(3, members.size)
            assertTrue("User 100 matches primary_admin.id", members[0].isPrimaryAdmin)
            assertFalse("Co-admin 101 must not be marked primaryAdmin", members[1].isPrimaryAdmin)
            assertEquals(HomeRole.MEMBER, members[2].homeRole)
            server.takeRequest()

            val addRes = repo.addHomeMember(homeId = 1L, usernameOrEmail = "new_admin", homeRole = HomeRole.OWNER)
            assertTrue(addRes is NetworkResult.Success)
            val addMemberBody = server.takeRequest().body.readUtf8()
            assertTrue("Legacy HomeRole.OWNER must serialize strictly as ADMIN on wire", addMemberBody.contains("\"home_role\":\"ADMIN\""))
            assertFalse("Wire JSON must NEVER send removed OWNER enum value", addMemberBody.contains("OWNER"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `HomeRepository executes Rooms CRUD including createRoom 201 patchRoom clear_description and deleteRoom`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            // 1. GET /homes/1/rooms
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "items": [
                          {
                            "id": 10,
                            "home_id": 1,
                            "name": "Phòng Khách",
                            "description": "Tầng 1",
                            "device_count": 2
                          }
                        ],
                        "page": 0,
                        "size": 50,
                        "total_elements": 1,
                        "total_pages": 1,
                        "has_next": false
                      }
                    }
                    """.trimIndent()
                )
            )
            // 2. POST /homes/1/rooms -> 201
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "code": 201,
                      "success": true,
                      "data": {
                        "id": 11,
                        "home_id": 1,
                        "name": "Phòng Ngủ Master",
                        "description": "Tầng 2",
                        "device_count": 0
                      }
                    }
                    """.trimIndent()
                )
            )
            // 3. PATCH /homes/1/rooms/11 with clearDescription
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 11,
                        "home_id": 1,
                        "name": "Phòng Ngủ Lớn",
                        "description": null,
                        "device_count": 0
                      }
                    }
                    """.trimIndent()
                )
            )
            // 4. DELETE /homes/1/rooms/11
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"code":200,"data":null,"message":"Đã xóa phòng","success":true}"""
                )
            )

            val retrofit = buildRetrofit(server)
            val repo = HomeRepositoryImpl(
                homeRoomApi = retrofit.create(SmartHomeHomeRoomApi::class.java),
                userApi = retrofit.create(SmartHomeUserApi::class.java)
            )

            val listRes = repo.getRooms(homeId = 1L)
            assertTrue(listRes is NetworkResult.Success)
            assertEquals(1, (listRes as NetworkResult.Success).data.items.size)
            assertEquals(2L, listRes.data.items[0].deviceCount)
            server.takeRequest()

            val createRes = repo.createRoom(homeId = 1L, name = "Phòng Ngủ Master", description = "Tầng 2")
            assertTrue(createRes is NetworkResult.Success)
            assertEquals(11L, (createRes as NetworkResult.Success).data.id)
            server.takeRequest()

            val patchRes = repo.updateRoom(
                homeId = 1L,
                roomId = 11L,
                name = "Phòng Ngủ Lớn",
                description = "",
                clearDescription = null
            )
            assertTrue(patchRes is NetworkResult.Success)
            assertNull((patchRes as NetworkResult.Success).data.description)
            val patchRoomBody = server.takeRequest().body.readUtf8()
            assertTrue("Empty description update must set clear_description=true", patchRoomBody.contains("\"clear_description\":true"))

            val deleteRes = repo.deleteRoom(homeId = 1L, roomId = 11L)
            assertTrue(deleteRes is NetworkResult.Success)
            assertEquals("DELETE", server.takeRequest().method)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `DeviceRepository executes 2-step X509 provisioning rotateDeviceToken v2 updateDevice and scrubs signature in logs`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            // 1. Step 1: POST /homes/1/devices/provision-challenge
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "nonce": "b64_challenge_nonce_9988",
                        "expires_in_seconds": 180
                      }
                    }
                    """.trimIndent()
                )
            )
            // 2. Step 2: POST /homes/1/devices/register-x509 -> HTTP 201
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "code": 201,
                      "success": true,
                      "data": {
                        "device_id": "dev-x509-01",
                        "tb_device_id": "tb-x509-01",
                        "serial_number": "SN-HUST-NODE-01",
                        "model_code": "ESP32-S3-SEC",
                        "device_type": "OTHER",
                        "mqtt_host": "mqtt.taika.id.vn",
                        "mqtt_port": 8883,
                        "access_token": "tb_mqtt_secret_cred_01"
                      }
                    }
                    """.trimIndent()
                )
            )
            // 3. POST /devices/dev-x509-01/rotate-token
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "device_id": "dev-x509-01",
                        "tb_device_id": "tb-x509-01",
                        "mqtt_host": "mqtt.taika.id.vn",
                        "mqtt_port": 8883,
                        "access_token": "tb_mqtt_rotated_cred_02",
                        "rotated_at": "2026-12-15T12:00:00Z"
                      }
                    }
                    """.trimIndent()
                )
            )
            // 4. PUT /devices/dev-x509-01 (v2 UpdateDeviceRequest: only name & room_id)
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": "dev-x509-01",
                        "home_id": 1,
                        "room_id": 10,
                        "room_name": "Phòng Khách",
                        "name": "Cổng Trung Tâm Tầng 1",
                        "tb_device_id": "tb-x509-01",
                        "tb_device_name": "SN-HUST-NODE-01",
                        "serial_number": "SN-HUST-NODE-01",
                        "model_code": "ESP32-S3-SEC",
                        "device_type": "OTHER",
                        "connection_status": "ONLINE"
                      }
                    }
                    """.trimIndent()
                )
            )

            val retrofit = buildRetrofit(server)
            val repo = DeviceRepositoryImpl(deviceApi = retrofit.create(SmartHomeDeviceApi::class.java))

            val challengeRes = repo.requestProvisionChallenge(homeId = 1L, serialNumber = "  sn-hust-node-01 ")
            assertTrue(challengeRes is NetworkResult.Success)
            val challenge = (challengeRes as NetworkResult.Success).data
            assertEquals("b64_challenge_nonce_9988", challenge.nonce)
            assertEquals(180L, challenge.expiresInSeconds)
            val req1 = server.takeRequest()
            assertEquals("/smarthome/api/v1/homes/1/devices/provision-challenge", req1.path)
            assertTrue(req1.body.readUtf8().contains("\"serial_number\":\"sn-hust-node-01\""))

            val registerRes = repo.registerDeviceX509(
                homeId = 1L,
                input = RegisterX509DeviceInput(
                    deviceName = "Cổng Trung Tâm",
                    roomId = 10L,
                    nonce = challenge.nonce,
                    deviceCert = "-----BEGIN CERTIFICATE-----\nSAMPLE_CERT\n-----END CERTIFICATE-----",
                    intermediateCert = null,
                    signature = "SENSITIVE_ECDSA_SIGNATURE_B64"
                )
            )
            assertTrue(registerRes is NetworkResult.Success)
            val creds = (registerRes as NetworkResult.Success).data
            assertEquals("dev-x509-01", creds.deviceId)
            assertEquals(DeviceType.OTHER, creds.deviceType)
            assertEquals("mqtt.taika.id.vn", creds.mqttHost)
            assertEquals(8883, creds.mqttPort)
            assertEquals("tb_mqtt_secret_cred_01", creds.accessToken)
            val req2Body = server.takeRequest().body.readUtf8()
            assertFalse("RedactingLoggingInterceptor must scrub signature field",
                RedactingLoggingInterceptor.redactSensitiveJsonFields(req2Body).contains("SENSITIVE_ECDSA_SIGNATURE_B64")
            )

            val rotateRes = repo.rotateDeviceToken("dev-x509-01")
            assertTrue(rotateRes is NetworkResult.Success)
            val rotated = (rotateRes as NetworkResult.Success).data
            assertEquals("tb_mqtt_rotated_cred_02", rotated.accessToken)
            assertNotNull(rotated.rotatedAt)
            assertEquals("/smarthome/api/v1/devices/dev-x509-01/rotate-token", server.takeRequest().path)

            val updateRes = repo.updateDevice(
                deviceId = "dev-x509-01",
                input = UpdateDeviceInput(name = "Cổng Trung Tâm Tầng 1", roomId = 10L)
            )
            assertTrue(updateRes is NetworkResult.Success)
            val updateBody = server.takeRequest().body.readUtf8()
            assertTrue(updateBody.contains("\"name\":\"Cổng Trung Tâm Tầng 1\""))
            assertTrue(updateBody.contains("\"room_id\":10"))
            assertFalse("Backend v2 PUT /devices/{id} must not send removed tb_device_id", updateBody.contains("tb_device_id"))
            assertFalse("Backend v2 PUT /devices/{id} must not send removed device_type", updateBody.contains("device_type"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `AuthRepository updateMyProfile updates SessionState and lookupUser resolves UserSummary`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 7,
                        "username": "chu_nha",
                        "email": "updated@hust.edu.vn",
                        "full_name": "Phạm Minh Hưng",
                        "system_role": "ROLE_USER",
                        "is_active": true,
                        "homes": [
                          {"home_id": 1, "home_name": "Nhà Bách Khoa", "home_role": "ADMIN"}
                        ]
                      }
                    }
                    """.trimIndent()
                )
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": 88,
                        "username": "ban_cung_nha",
                        "email": "friend@hust.edu.vn",
                        "full_name": "Trần Văn Bạn"
                      }
                    }
                    """.trimIndent()
                )
            )

            val origin = "http://127.0.0.1:${server.port}"
            val tokenStore = InMemorySessionTokenStore()
            val initialUser = UserProfile(
                id = 7L,
                username = "chu_nha",
                email = "old@hust.edu.vn",
                fullName = "Tên Cũ",
                systemRole = SystemRole.ROLE_USER,
                isActive = true,
                createdAt = null,
                homes = listOf(HomeMembership(homeId = 1L, homeName = "Nhà Bách Khoa", homeRole = HomeRole.OWNER))
            )
            tokenStore.saveTokensAndUser(
                accessToken = "AT_PROFILE_TEST",
                refreshToken = "RT_PROFILE_TEST",
                expiresInSeconds = 900L,
                user = initialUser,
                selectedHomeId = 1L,
                originUrl = origin
            )
            // Verify SessionTokenStore normalizes legacy HomeRole.OWNER to "ADMIN" when persisting
            assertEquals("ADMIN", tokenStore.readSession()!!.userDto.homes.single().homeRole)

            val retrofit = buildRetrofit(server, tokenStore)
            val authRepo = AuthRepositoryImpl(
                authApi = retrofit.create(SmartHomeAuthApi::class.java),
                tokenStore = tokenStore,
                activeOriginProvider = { origin },
                userApi = retrofit.create(SmartHomeUserApi::class.java)
            )
            authRepo.handleTokensRotated(initialUser)

            val updateRes = authRepo.updateMyProfile(fullName = "Phạm Minh Hưng", email = "updated@hust.edu.vn")
            assertTrue(updateRes is NetworkResult.Success)
            val state = authRepo.sessionState.value as SessionState.Authenticated
            assertEquals("Phạm Minh Hưng", state.user.fullName)
            assertEquals("updated@hust.edu.vn", state.user.email)
            assertEquals(1L, state.selectedHomeId)
            assertEquals("Phạm Minh Hưng", tokenStore.readSession()!!.userDto.fullName)

            val patchProfileReq = server.takeRequest()
            assertEquals("PATCH", patchProfileReq.method)
            assertEquals("/smarthome/api/v1/users/me", patchProfileReq.path)

            val lookupRes = authRepo.lookupUser("friend@hust.edu.vn")
            assertTrue(lookupRes is NetworkResult.Success)
            val summary = (lookupRes as NetworkResult.Success).data
            assertEquals(88L, summary.id)
            assertEquals("ban_cung_nha", summary.username)
            assertEquals("Trần Văn Bạn", summary.fullName)
            val lookupReq = server.takeRequest()
            assertEquals("friend@hust.edu.vn", lookupReq.requestUrl?.queryParameter("identifier"))
        } finally {
            server.shutdown()
        }
    }
}
