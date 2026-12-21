package vn.edu.hust.smarthome.domain.model

data class UserSummary(
    val id: Long,
    val username: String,
    val email: String?,
    val fullName: String
)

data class HomeDetail(
    val id: Long,
    val name: String,
    val address: String?,
    val inviteCode: String?,
    val myHomeRole: HomeRole?,
    val primaryAdmin: UserSummary?,
    val memberCount: Int,
    val roomCount: Int,
    val deviceCount: Int,
    val createdAt: String?
)

data class HomeLookupPreview(
    val id: Long,
    val name: String,
    val address: String?,
    val primaryAdminName: String?,
    val memberCount: Int,
    val alreadyMember: Boolean = false,
    val hasPendingRequest: Boolean = false
)

enum class JoinRequestStatus { PENDING, APPROVED, REJECTED, CANCELLED, UNKNOWN }

data class HomeJoinRequest(
    val id: Long,
    val homeId: Long,
    val homeName: String,
    val requester: UserSummary?,
    val status: JoinRequestStatus,
    val message: String?,
    val reviewNote: String?,
    val reviewedBy: UserSummary?,
    val createdAt: String?,
    val reviewedAt: String?
)

data class HomeMember(
    val userId: Long,
    val username: String,
    val email: String?,
    val fullName: String,
    val homeRole: HomeRole,
    val isPrimaryAdmin: Boolean,
    val joinedAt: String?
)

data class RoomInfo(
    val id: Long,
    val homeId: Long,
    val name: String,
    val description: String?,
    val deviceCount: Long,
    val createdAt: String?,
    val updatedAt: String?
)

data class ProvisionChallenge(
    val nonce: String,
    val expiresInSeconds: Long
)

data class RegisterX509DeviceInput(
    val deviceName: String,
    val roomId: Long?,
    val nonce: String,
    val deviceCert: String,
    val intermediateCert: String?,
    val signature: String
)

data class ProvisionedDeviceCredentials(
    val deviceId: String,
    val tbDeviceId: String,
    val serialNumber: String,
    val modelCode: String,
    val deviceType: DeviceType,
    val mqttHost: String,
    val mqttPort: Int,
    val accessToken: String,
    val mqttScheme: String? = null
)

data class RotatedDeviceToken(
    val deviceId: String,
    val tbDeviceId: String,
    val mqttHost: String,
    val mqttPort: Int,
    val accessToken: String,
    val rotatedAt: String?
)
