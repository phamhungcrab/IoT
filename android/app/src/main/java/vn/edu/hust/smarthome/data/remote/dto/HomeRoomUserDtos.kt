package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserSummaryResponseDto(
    val id: Long,
    val username: String = "",
    val email: String? = null,
    @SerialName("full_name")
    val fullName: String = ""
)

@Serializable
data class UpdateMyProfileRequestDto(
    val email: String? = null,
    @SerialName("full_name")
    val fullName: String? = null
)

@Serializable
data class HomeResponseDto(
    val id: Long,
    val name: String = "",
    val address: String? = null,
    @SerialName("primary_admin")
    val primaryAdmin: UserSummaryResponseDto? = null,
    @SerialName("invite_code")
    val inviteCode: String? = null,
    @SerialName("tb_customer_id")
    val tbCustomerId: String? = null,
    @SerialName("my_home_role")
    val myHomeRole: String? = null,
    @SerialName("member_count")
    val memberCount: Long = 0L,
    @SerialName("room_count")
    val roomCount: Long = 0L,
    @SerialName("device_count")
    val deviceCount: Long = 0L,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)

@Serializable
data class CreateHomeRequestDto(
    val name: String,
    val address: String? = null,
    @SerialName("admin_user_id")
    val adminUserId: Long,
    @SerialName("tb_customer_id")
    val tbCustomerId: String? = null,
    @SerialName("member_user_ids")
    val memberUserIds: List<Long>? = null
)

/**
 * Strictly omits tb_customer_id and admin_user_id so HomeRole.ADMIN callers satisfy
 * HomeController @PreAuthorize("#request.tbCustomerId == null and #request.adminUserId == null").
 */
@Serializable
data class UpdateHomeRequestDto(
    val name: String? = null,
    val address: String? = null
)

@Serializable
data class HomeLookupResponseDto(
    val id: Long,
    val name: String = "",
    val address: String? = null,
    @SerialName("primary_admin_name")
    val primaryAdminName: String? = null,
    @SerialName("member_count")
    val memberCount: Int = 0,
    @SerialName("already_member")
    val alreadyMember: Boolean = false,
    @SerialName("has_pending_request")
    val hasPendingRequest: Boolean = false
)

@Serializable
data class CreateJoinRequestByCodeRequestDto(
    @SerialName("invite_code")
    val inviteCode: String,
    val message: String? = null
)

@Serializable
data class CreateJoinRequestDto(
    val message: String? = null
)

@Serializable
data class ReviewJoinRequestDto(
    @SerialName("review_note")
    val reviewNote: String? = null
)

@Serializable
data class HomeJoinRequestResponseDto(
    val id: Long,
    @SerialName("home_id")
    val homeId: Long,
    @SerialName("home_name")
    val homeName: String = "",
    val user: UserSummaryResponseDto? = null,
    val status: String = "UNKNOWN",
    val message: String? = null,
    @SerialName("review_note")
    val reviewNote: String? = null,
    @SerialName("reviewed_by")
    val reviewedBy: UserSummaryResponseDto? = null,
    @SerialName("reviewed_at")
    val reviewedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)

@Serializable
data class HomeMemberResponseDto(
    val id: Long = 0L,
    @SerialName("home_id")
    val homeId: Long = 0L,
    @SerialName("user_id")
    val userId: Long,
    val username: String = "",
    val email: String? = null,
    @SerialName("full_name")
    val fullName: String = "",
    @SerialName("home_role")
    val homeRole: String = "MEMBER",
    @SerialName("joined_at")
    val joinedAt: String? = null
)

@Serializable
data class AddHomeMemberRequestDto(
    @SerialName("user_id")
    val userId: Long? = null,
    @SerialName("username_or_email")
    val usernameOrEmail: String? = null,
    @SerialName("home_role")
    val homeRole: String
)

@Serializable
data class UpdateHomeMemberRoleRequestDto(
    @SerialName("home_role")
    val homeRole: String
)

@Serializable
data class RoomResponseDto(
    val id: Long,
    @SerialName("home_id")
    val homeId: Long,
    val name: String = "",
    val description: String? = null,
    @SerialName("device_count")
    val deviceCount: Long = 0L,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)

@Serializable
data class CreateRoomRequestDto(
    val name: String,
    val description: String? = null
)

@Serializable
data class PatchRoomRequestDto(
    val name: String? = null,
    val description: String? = null,
    @SerialName("clear_description")
    val clearDescription: Boolean? = null
)
