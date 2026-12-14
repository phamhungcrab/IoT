package vn.edu.hust.smarthome.domain.model

enum class SystemRole { ROLE_ADMIN, ROLE_USER, UNKNOWN }
enum class HomeRole { OWNER, ADMIN, MEMBER, UNKNOWN }

data class HomeMembership(val homeId: Long, val homeName: String, val homeRole: HomeRole) {
    val canWriteDevices: Boolean get() = homeRole == HomeRole.OWNER || homeRole == HomeRole.ADMIN
    val canDeleteDevices: Boolean get() = homeRole == HomeRole.OWNER
}

data class UserProfile(
    val id: Long,
    val username: String,
    val email: String,
    val fullName: String,
    val systemRole: SystemRole,
    val isActive: Boolean,
    val createdAt: String?,
    val homes: List<HomeMembership>
) {
    val isSystemAdmin: Boolean get() = systemRole == SystemRole.ROLE_ADMIN
    fun canCreateOrEditDevice(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId && it.canWriteDevices }
    fun canDeleteDevice(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId && it.canDeleteDevices }
    fun canControlDevice(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId && (it.homeRole == HomeRole.OWNER || it.homeRole == HomeRole.ADMIN) }
    fun canControlBasicEnvironment(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId }
    fun canControlHomeownerSecurity(homeId: Long): Boolean =
        canControlDevice(homeId)
}

sealed interface SessionState {
    data object Initializing : SessionState
    data class Authenticated(val user: UserProfile, val selectedHomeId: Long?) : SessionState
    data class Unauthenticated(val expiryReason: String? = null) : SessionState
}
