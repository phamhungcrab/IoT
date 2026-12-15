package vn.edu.hust.smarthome.data.repository

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.api.SmartHomeHomeRoomApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeUserApi
import vn.edu.hust.smarthome.data.remote.dto.AddHomeMemberRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateHomeRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateJoinRequestByCodeRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateJoinRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateRoomRequestDto
import vn.edu.hust.smarthome.data.remote.dto.HomeResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PatchRoomRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ReviewJoinRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateHomeMemberRoleRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateHomeRequestDto
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.data.remote.mapper.toWireQueryOrNull
import vn.edu.hust.smarthome.data.remote.mapper.toWireRoleString
import vn.edu.hust.smarthome.domain.model.HomeDetail
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeLookupPreview
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.repository.HomeRepository

class HomeRepositoryImpl(
    private val homeRoomApi: SmartHomeHomeRoomApi,
    private val userApi: SmartHomeUserApi,
    private val onUnauthorizedSession: ((String) -> Unit)? = null,
    private val onHomeMembershipChanged: (suspend () -> Unit)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : HomeRepository {

    private val primaryAdminUserIdByHome = ConcurrentHashMap<Long, Long>()

    override suspend fun listHomes(
        keyword: String?,
        page: Int,
        size: Int
    ): NetworkResult<PagedResult<HomeDetail>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.listHomes(
                    keyword = keyword?.trim()?.takeIf { it.isNotEmpty() },
                    page = page.coerceAtLeast(0),
                    size = size.coerceIn(1, 100)
                )
            },
            mapper = { pageDto ->
                pageDto.toDomain { dto ->
                    cachePrimaryAdmin(dto)
                    dto.toDomain()
                }
            }
        )
    }

    override suspend fun createHomeAsSystemAdmin(
        name: String,
        adminUserId: Long,
        address: String?
    ): NetworkResult<HomeDetail> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.createHome(
                    CreateHomeRequestDto(
                        name = name.trim(),
                        adminUserId = adminUserId,
                        address = address?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { dto ->
                cachePrimaryAdmin(dto)
                dto.toDomain()
            }
        )
        if (result is NetworkResult.Success) {
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun getHomeDetail(homeId: Long): NetworkResult<HomeDetail> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.getHome(homeId = homeId) },
            mapper = { dto ->
                cachePrimaryAdmin(dto)
                dto.toDomain()
            }
        )
    }

    override suspend fun updateHomeInfo(
        homeId: Long,
        name: String?,
        address: String?
    ): NetworkResult<HomeDetail> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.updateHome(
                    homeId = homeId,
                    request = UpdateHomeRequestDto(
                        name = name?.trim()?.takeIf { it.isNotEmpty() },
                        address = address?.trim()
                    )
                )
            },
            mapper = { dto ->
                cachePrimaryAdmin(dto)
                dto.toDomain()
            }
        )
        if (result is NetworkResult.Success) {
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun regenerateInviteCode(homeId: Long): NetworkResult<HomeDetail> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.regenerateInviteCode(homeId = homeId) },
            mapper = { dto ->
                cachePrimaryAdmin(dto)
                dto.toDomain()
            }
        )
    }

    override suspend fun lookupHome(
        homeId: Long?,
        inviteCode: String?
    ): NetworkResult<HomeLookupPreview> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.lookupHome(
                    homeId = homeId,
                    inviteCode = inviteCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun requestJoinByCode(
        inviteCode: String,
        message: String?
    ): NetworkResult<HomeJoinRequest> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.createJoinRequestByCode(
                    CreateJoinRequestByCodeRequestDto(
                        inviteCode = inviteCode.trim().uppercase(),
                        message = message?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun requestJoinByHomeId(
        homeId: Long,
        message: String?
    ): NetworkResult<HomeJoinRequest> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.createJoinRequestByHomeId(
                    homeId = homeId,
                    request = CreateJoinRequestDto(
                        message = message?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getMyJoinRequests(
        status: JoinRequestStatus?,
        page: Int,
        size: Int
    ): NetworkResult<PagedResult<HomeJoinRequest>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                userApi.listMyJoinRequests(
                    status = status?.toWireQueryOrNull(),
                    page = page.coerceAtLeast(0),
                    size = size.coerceIn(1, 100)
                )
            },
            mapper = { pageDto -> pageDto.toDomain { it.toDomain() } }
        )
    }

    override suspend fun cancelMyJoinRequest(requestId: Long): NetworkResult<HomeJoinRequest> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { userApi.cancelMyJoinRequest(requestId = requestId) },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getHomeJoinRequests(
        homeId: Long,
        status: JoinRequestStatus?,
        page: Int,
        size: Int
    ): NetworkResult<PagedResult<HomeJoinRequest>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.listHomeJoinRequests(
                    homeId = homeId,
                    status = status?.toWireQueryOrNull(),
                    page = page.coerceAtLeast(0),
                    size = size.coerceIn(1, 100)
                )
            },
            mapper = { pageDto -> pageDto.toDomain { it.toDomain() } }
        )
    }

    override suspend fun approveJoinRequest(
        homeId: Long,
        requestId: Long,
        reviewNote: String?
    ): NetworkResult<HomeJoinRequest> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.approveJoinRequest(
                    homeId = homeId,
                    requestId = requestId,
                    request = ReviewJoinRequestDto(
                        reviewNote = reviewNote?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { it.toDomain() }
        )
        if (result is NetworkResult.Success) {
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun rejectJoinRequest(
        homeId: Long,
        requestId: Long,
        reviewNote: String?
    ): NetworkResult<HomeJoinRequest> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.rejectJoinRequest(
                    homeId = homeId,
                    requestId = requestId,
                    request = ReviewJoinRequestDto(
                        reviewNote = reviewNote?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getHomeMembers(homeId: Long): NetworkResult<List<HomeMember>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.listHomeMembers(homeId = homeId) },
            mapper = { dtoList ->
                val cachedPrimaryId = primaryAdminUserIdByHome[homeId]
                val mapped = dtoList.map { it.toDomain(primaryAdminUserId = cachedPrimaryId) }
                if (cachedPrimaryId == null) {
                    val admins = mapped.filter { it.homeRole.isHomeAdmin }
                    if (admins.size == 1) {
                        val soleAdminId = admins.first().userId
                        return@executeWrapped mapped.map { member ->
                            if (member.userId == soleAdminId) member.copy(isPrimaryAdmin = true) else member
                        }
                    }
                }
                mapped
            }
        )
    }

    override suspend fun addHomeMember(
        homeId: Long,
        usernameOrEmail: String,
        homeRole: HomeRole
    ): NetworkResult<HomeMember> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.addHomeMember(
                    homeId = homeId,
                    request = AddHomeMemberRequestDto(
                        usernameOrEmail = usernameOrEmail.trim(),
                        homeRole = homeRole.toWireRoleString()
                    )
                )
            },
            mapper = { dto -> dto.toDomain(primaryAdminUserId = primaryAdminUserIdByHome[homeId]) }
        )
    }

    override suspend fun updateMemberRole(
        homeId: Long,
        userId: Long,
        homeRole: HomeRole
    ): NetworkResult<HomeMember> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.updateHomeMemberRole(
                    homeId = homeId,
                    userId = userId,
                    request = UpdateHomeMemberRoleRequestDto(
                        homeRole = homeRole.toWireRoleString()
                    )
                )
            },
            mapper = { dto -> dto.toDomain(primaryAdminUserId = primaryAdminUserIdByHome[homeId]) }
        )
        if (result is NetworkResult.Success) {
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun removeHomeMember(homeId: Long, userId: Long): NetworkResult<Unit> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeVoidWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.removeHomeMember(homeId = homeId, userId = userId) }
        )
        if (result is NetworkResult.Success) {
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun leaveHome(homeId: Long): NetworkResult<Unit> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeVoidWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.leaveHome(homeId = homeId) }
        )
        if (result is NetworkResult.Success) {
            primaryAdminUserIdByHome.remove(homeId)
            notifyMembershipChanged()
        }
        result
    }

    override suspend fun getRooms(
        homeId: Long,
        keyword: String?,
        page: Int,
        size: Int
    ): NetworkResult<PagedResult<RoomInfo>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.listRooms(
                    homeId = homeId,
                    keyword = keyword?.trim()?.takeIf { it.isNotEmpty() },
                    page = page.coerceAtLeast(0),
                    size = size.coerceIn(1, 100)
                )
            },
            mapper = { pageDto -> pageDto.toDomain { it.toDomain() } }
        )
    }

    override suspend fun createRoom(
        homeId: Long,
        name: String,
        description: String?
    ): NetworkResult<RoomInfo> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.createRoom(
                    homeId = homeId,
                    request = CreateRoomRequestDto(
                        name = name.trim(),
                        description = description?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun updateRoom(
        homeId: Long,
        roomId: Long,
        name: String?,
        description: String?,
        clearDescription: Boolean?
    ): NetworkResult<RoomInfo> = withContext(ioDispatcher) {
        val trimmedDesc = description?.trim()
        val shouldClear = clearDescription == true ||
            (clearDescription == null && description != null && trimmedDesc.isNullOrEmpty())

        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                homeRoomApi.patchRoom(
                    homeId = homeId,
                    roomId = roomId,
                    request = PatchRoomRequestDto(
                        name = name?.trim()?.takeIf { it.isNotEmpty() },
                        description = if (shouldClear) null else trimmedDesc?.takeIf { it.isNotEmpty() },
                        clearDescription = if (shouldClear) true else clearDescription
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun deleteRoom(homeId: Long, roomId: Long): NetworkResult<Unit> = withContext(ioDispatcher) {
        ApiErrorMapper.executeVoidWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { homeRoomApi.deleteRoom(homeId = homeId, roomId = roomId) }
        )
    }

    private fun cachePrimaryAdmin(dto: HomeResponseDto) {
        dto.primaryAdmin?.id?.let { adminId ->
            primaryAdminUserIdByHome[dto.id] = adminId
        }
    }

    private suspend fun notifyMembershipChanged() {
        val hook = onHomeMembershipChanged ?: return
        try {
            hook()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal background profile sync; primary mutation succeeded
        }
    }
}
