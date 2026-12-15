package vn.edu.hust.smarthome.domain.model

enum class SystemRole { ROLE_ADMIN, ROLE_USER, UNKNOWN }

enum class HomeRole {
    ADMIN,
    MEMBER,
    OWNER, // legacy cached fallback only; NEVER send "OWNER" on wire in v2
    UNKNOWN;

    val isHomeAdmin: Boolean get() = this == ADMIN || this == OWNER
}

data class HomeMembership(val homeId: Long, val homeName: String, val homeRole: HomeRole) {
    val canWriteDevices: Boolean get() = homeRole.isHomeAdmin
    val canDeleteDevices: Boolean get() = homeRole.isHomeAdmin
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
        isSystemAdmin || homes.any { it.homeId == homeId && it.homeRole.isHomeAdmin }
    fun canDeleteDevice(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId && it.homeRole.isHomeAdmin }
    fun canControlDevice(homeId: Long): Boolean =
        isSystemAdmin || homes.any { it.homeId == homeId && it.homeRole.isHomeAdmin }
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
