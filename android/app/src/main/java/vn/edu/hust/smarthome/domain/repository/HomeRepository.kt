package vn.edu.hust.smarthome.domain.repository

import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.HomeDetail
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeLookupPreview
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.RoomInfo

interface HomeRepository {
    suspend fun listHomes(keyword: String? = null, page: Int = 0, size: Int = 20): NetworkResult<PagedResult<HomeDetail>>
    suspend fun createHomeAsSystemAdmin(name: String, adminUserId: Long, address: String? = null): NetworkResult<HomeDetail>
    suspend fun getHomeDetail(homeId: Long): NetworkResult<HomeDetail>
    suspend fun updateHomeInfo(homeId: Long, name: String?, address: String?): NetworkResult<HomeDetail>
    suspend fun regenerateInviteCode(homeId: Long): NetworkResult<HomeDetail>
    suspend fun lookupHome(homeId: Long? = null, inviteCode: String? = null): NetworkResult<HomeLookupPreview>
    suspend fun requestJoinByCode(inviteCode: String, message: String? = null): NetworkResult<HomeJoinRequest>
    suspend fun requestJoinByHomeId(homeId: Long, message: String? = null): NetworkResult<HomeJoinRequest>
    suspend fun getMyJoinRequests(status: JoinRequestStatus? = null, page: Int = 0, size: Int = 20): NetworkResult<PagedResult<HomeJoinRequest>>
    suspend fun cancelMyJoinRequest(requestId: Long): NetworkResult<HomeJoinRequest>
    suspend fun getHomeJoinRequests(homeId: Long, status: JoinRequestStatus? = null, page: Int = 0, size: Int = 20): NetworkResult<PagedResult<HomeJoinRequest>>
    suspend fun approveJoinRequest(homeId: Long, requestId: Long, reviewNote: String? = null): NetworkResult<HomeJoinRequest>
    suspend fun rejectJoinRequest(homeId: Long, requestId: Long, reviewNote: String? = null): NetworkResult<HomeJoinRequest>
    suspend fun getHomeMembers(homeId: Long): NetworkResult<List<HomeMember>>
    suspend fun addHomeMember(homeId: Long, usernameOrEmail: String, homeRole: HomeRole = HomeRole.MEMBER): NetworkResult<HomeMember>
    suspend fun updateMemberRole(homeId: Long, userId: Long, homeRole: HomeRole): NetworkResult<HomeMember>
    suspend fun removeHomeMember(homeId: Long, userId: Long): NetworkResult<Unit>
    suspend fun leaveHome(homeId: Long): NetworkResult<Unit>
    suspend fun getRooms(homeId: Long, keyword: String? = null, page: Int = 0, size: Int = 50): NetworkResult<PagedResult<RoomInfo>>
    suspend fun createRoom(homeId: Long, name: String, description: String? = null): NetworkResult<RoomInfo>
    suspend fun updateRoom(homeId: Long, roomId: Long, name: String?, description: String?, clearDescription: Boolean? = null): NetworkResult<RoomInfo>
    suspend fun deleteRoom(homeId: Long, roomId: Long): NetworkResult<Unit>
}
