package vn.edu.hust.smarthome.ui.screens.homes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.HomeDetail
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeLookupPreview
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.UserSummary
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository

data class CreateHomeAdminDialogState(
    val isOpen: Boolean = false,
    val name: String = "",
    val address: String = "",
    val ownerIdentifier: String = "",
    val lookedUpOwner: UserSummary? = null,
    val isLookingUpOwner: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class EditHomeInfoDialogState(
    val isOpen: Boolean = false,
    val name: String = "",
    val address: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class AddHomeMemberDialogState(
    val isOpen: Boolean = false,
    val usernameOrEmail: String = "",
    val role: HomeRole = HomeRole.MEMBER,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class RoomFormDialogState(
    val isOpen: Boolean = false,
    val editingRoomId: Long? = null,
    val name: String = "",
    val description: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class HomesRoomsUiState(
    val user: UserProfile? = null,
    val homes: List<HomeMembership> = emptyList(),
    val selectedHomeId: Long? = null,
    val activeHomeDetail: HomeDetail? = null,
    val pendingHomeJoinRequests: List<HomeJoinRequest> = emptyList(),
    val homeMembers: List<HomeMember> = emptyList(),
    val rooms: List<RoomInfo> = emptyList(),
    val isLoadingHomeData: Boolean = true,
    val isRefreshingProfile: Boolean = false,
    val isActionBusy: Boolean = false,
    val error: AppError? = null,
    val snackbarMessage: String? = null,
    val showJoinSectionWhenHasHome: Boolean = false,
    val inviteCodeInput: String = "",
    val joinMessageInput: String = "",
    val lookupPreview: HomeLookupPreview? = null,
    val isLookingUpHome: Boolean = false,
    val isSubmittingJoinRequest: Boolean = false,
    val joinSectionError: String? = null,
    val myJoinRequests: List<HomeJoinRequest> = emptyList(),
    val createHomeDialog: CreateHomeAdminDialogState = CreateHomeAdminDialogState(),
    val editHomeDialog: EditHomeInfoDialogState = EditHomeInfoDialogState(),
    val addMemberDialog: AddHomeMemberDialogState = AddHomeMemberDialogState(),
    val roomFormDialog: RoomFormDialogState = RoomFormDialogState(),
    val confirmRemoveMember: HomeMember? = null,
    val confirmDeleteRoom: RoomInfo? = null,
    val showLeaveHomeConfirm: Boolean = false
) {
    val isResidentUser: Boolean
        get() = user != null && !user.isSystemAdmin

    val canManageActiveHome: Boolean
        get() = user?.isSystemAdmin == true ||
            (selectedHomeId != null &&
                activeHomeDetail?.id == selectedHomeId &&
                activeHomeDetail.myHomeRole?.isHomeAdmin == true) ||
            homes.find { it.homeId == selectedHomeId }?.homeRole?.isHomeAdmin == true
}

class HomesRoomsViewModel(
    private val authRepository: AuthRepository,
    private val homeRepository: HomeRepository,
    initialMutationVersion: Int = 0,
    private val onHomeOrRoomMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomesRoomsUiState())
    val uiState: StateFlow<HomesRoomsUiState> = _uiState.asStateFlow()

    private var loadHomeJob: Job? = null
    private var ownerLookupJob: Job? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion

    init {
        viewModelScope.launch {
            authRepository.sessionState
                .map { state ->
                    when (state) {
                        is SessionState.Authenticated -> state.user to state.selectedHomeId
                        else -> null
                    }
                }
                .distinctUntilChanged()
                .collect { pair ->
                    if (pair == null) {
                        loadHomeJob?.cancel()
                        ownerLookupJob?.cancel()
                        return@collect
                    }
                    val (user, selectedHomeId) = pair
                    val effectiveHomeId = when {
                        user.isSystemAdmin -> selectedHomeId
                        selectedHomeId != null && user.homes.any { it.homeId == selectedHomeId } ->
                            selectedHomeId
                        else -> user.homes.firstOrNull()?.homeId
                    }
                    val prev = _uiState.value
                    val homeChanged = prev.user != null &&
                        (prev.selectedHomeId != effectiveHomeId || prev.user.id != user.id)
                    _uiState.update { state ->
                        state.copy(
                            user = user,
                            homes = if (user.isSystemAdmin) state.homes else user.homes.distinctBy { h -> h.homeId },
                            selectedHomeId = effectiveHomeId,
                            isLoadingHomeData = true,
                            activeHomeDetail = if (homeChanged) null else state.activeHomeDetail,
                            pendingHomeJoinRequests = if (homeChanged) emptyList() else state.pendingHomeJoinRequests,
                            homeMembers = if (homeChanged) emptyList() else state.homeMembers,
                            rooms = if (homeChanged) emptyList() else state.rooms,
                            error = if (homeChanged) null else state.error,
                            editHomeDialog = if (homeChanged) EditHomeInfoDialogState() else state.editHomeDialog,
                            addMemberDialog = if (homeChanged) AddHomeMemberDialogState() else state.addMemberDialog,
                            roomFormDialog = if (homeChanged) RoomFormDialogState() else state.roomFormDialog,
                            confirmRemoveMember = if (homeChanged) null else state.confirmRemoveMember,
                            confirmDeleteRoom = if (homeChanged) null else state.confirmDeleteRoom,
                            showLeaveHomeConfirm = if (homeChanged) false else state.showLeaveHomeConfirm
                        )
                    }
                    loadFullHomeManagementState(user, effectiveHomeId)
                }
        }
    }

    fun selectActiveHome(homeId: Long) {
        authRepository.selectHome(homeId)
    }

    fun consumeSnackbar(expected: String? = null) {
        _uiState.update {
            if (expected == null || it.snackbarMessage == expected) {
                it.copy(snackbarMessage = null)
            } else {
                it
            }
        }
    }

    fun syncOnExternalMutation(version: Int) {
        if (version > lastSyncedMutationVersion) {
            lastSyncedMutationVersion = version
            val user = _uiState.value.user ?: return
            loadFullHomeManagementState(user, _uiState.value.selectedHomeId)
        }
    }

    fun refreshHomesAndRooms() {
        if (_uiState.value.isRefreshingProfile) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true, error = null) }
            try {
                when (val res = authRepository.refreshProfile()) {
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isRefreshingProfile = false) }
                        loadFullHomeManagementState(res.data, _uiState.value.selectedHomeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRefreshingProfile = false,
                                error = res.error
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun loadFullHomeManagementState(user: UserProfile, currentSelectedHomeId: Long?) {
        loadHomeJob?.cancel()
        loadHomeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHomeData = true, error = null) }
            try {
                var availableHomes = if (user.isSystemAdmin) {
                    _uiState.value.homes
                } else {
                    user.homes.distinctBy { it.homeId }
                }

                if (user.isSystemAdmin) {
                    when (val listRes = homeRepository.listHomes(page = 0, size = 50)) {
                        is NetworkResult.Success -> {
                            availableHomes = listRes.data.items
                                .distinctBy { it.id }
                                .map { detail ->
                                    HomeMembership(
                                        homeId = detail.id,
                                        homeName = detail.name,
                                        homeRole = HomeRole.ADMIN
                                    )
                                }
                        }
                        is NetworkResult.Error -> {
                            _uiState.update {
                                it.copy(isLoadingHomeData = false, error = listRes.error)
                            }
                            return@launch
                        }
                    }
                }

                val myRequests = if (!user.isSystemAdmin) {
                    when (val myReqRes = homeRepository.getMyJoinRequests(page = 0, size = 20)) {
                        is NetworkResult.Success -> myReqRes.data.items.distinctBy { it.id }
                        is NetworkResult.Error -> _uiState.value.myJoinRequests
                    }
                } else {
                    emptyList()
                }

                val targetHomeId = when {
                    currentSelectedHomeId != null && availableHomes.any { it.homeId == currentSelectedHomeId } ->
                        currentSelectedHomeId
                    availableHomes.isNotEmpty() -> {
                        val firstId = availableHomes.first().homeId
                        if (currentSelectedHomeId != firstId) {
                            authRepository.selectHome(firstId)
                        }
                        firstId
                    }
                    else -> {
                        if (currentSelectedHomeId != null) {
                            authRepository.selectHome(null)
                        }
                        null
                    }
                }

                if (targetHomeId == null) {
                    _uiState.update {
                        it.copy(
                            homes = availableHomes,
                            selectedHomeId = null,
                            activeHomeDetail = null,
                            pendingHomeJoinRequests = emptyList(),
                            homeMembers = emptyList(),
                            rooms = emptyList(),
                            myJoinRequests = myRequests,
                            isLoadingHomeData = false,
                            error = null
                        )
                    }
                    return@launch
                }

                val sameHomeAsLoaded = _uiState.value.activeHomeDetail?.id == targetHomeId
                val detailRes = homeRepository.getHomeDetail(targetHomeId)
                val detail = when (detailRes) {
                    is NetworkResult.Success -> detailRes.data
                    is NetworkResult.Error -> if (sameHomeAsLoaded) _uiState.value.activeHomeDetail else null
                }
                val membersRes = homeRepository.getHomeMembers(targetHomeId)
                val members = when (membersRes) {
                    is NetworkResult.Success -> membersRes.data.distinctBy { it.userId }
                    is NetworkResult.Error -> if (sameHomeAsLoaded) _uiState.value.homeMembers else emptyList()
                }
                val roomsRes = homeRepository.getRooms(homeId = targetHomeId, page = 0, size = 50)
                val roomsList = when (roomsRes) {
                    is NetworkResult.Success -> roomsRes.data.items.distinctBy { it.id }
                    is NetworkResult.Error -> if (sameHomeAsLoaded) _uiState.value.rooms else emptyList()
                }

                val isHomeAdmin = user.isSystemAdmin ||
                    detail?.myHomeRole?.isHomeAdmin == true ||
                    availableHomes.find { it.homeId == targetHomeId }?.homeRole?.isHomeAdmin == true

                val pendingHomeReqs = if (isHomeAdmin) {
                    (homeRepository.getHomeJoinRequests(
                        homeId = targetHomeId,
                        status = JoinRequestStatus.PENDING,
                        page = 0,
                        size = 30
                    ) as? NetworkResult.Success)?.data?.items?.distinctBy { it.id }
                        ?: if (sameHomeAsLoaded) _uiState.value.pendingHomeJoinRequests else emptyList()
                } else {
                    emptyList()
                }

                val firstError = (detailRes as? NetworkResult.Error)?.error
                    ?: (roomsRes as? NetworkResult.Error)?.error
                    ?: (membersRes as? NetworkResult.Error)?.error

                _uiState.update {
                    it.copy(
                        homes = availableHomes,
                        selectedHomeId = targetHomeId,
                        activeHomeDetail = detail,
                        pendingHomeJoinRequests = pendingHomeReqs,
                        homeMembers = members,
                        rooms = roomsList,
                        myJoinRequests = myRequests,
                        isLoadingHomeData = false,
                        error = firstError
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- Join Home Section (ROLE_USER only) ---
    fun toggleJoinSection(show: Boolean) {
        _uiState.update {
            if (show) {
                it.copy(showJoinSectionWhenHasHome = true, joinSectionError = null)
            } else {
                it.copy(
                    showJoinSectionWhenHasHome = false,
                    inviteCodeInput = "",
                    joinMessageInput = "",
                    lookupPreview = null,
                    joinSectionError = null
                )
            }
        }
    }

    fun updateInviteCodeInput(code: String) {
        _uiState.update {
            it.copy(
                inviteCodeInput = code.uppercase(Locale.ROOT),
                lookupPreview = null,
                joinSectionError = null
            )
        }
    }

    fun updateJoinMessageInput(message: String) {
        _uiState.update { it.copy(joinMessageInput = message, joinSectionError = null) }
    }

    fun lookupHomeByInviteCode() {
        val user = _uiState.value.user ?: return
        if (user.isSystemAdmin || _uiState.value.isLookingUpHome) return
        val code = _uiState.value.inviteCodeInput.trim().uppercase(Locale.ROOT)
        if (code.length !in 4..16) {
            _uiState.update {
                it.copy(joinSectionError = "Vui lòng nhập mã mời hợp lệ (4–16 ký tự).")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isLookingUpHome = true, joinSectionError = null, lookupPreview = null)
            }
            try {
                when (val res = homeRepository.lookupHome(inviteCode = code)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(isLookingUpHome = false, lookupPreview = res.data)
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isLookingUpHome = false, joinSectionError = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun submitJoinRequestByCode() {
        val user = _uiState.value.user ?: return
        if (user.isSystemAdmin || _uiState.value.isSubmittingJoinRequest) return
        val code = _uiState.value.inviteCodeInput.trim().uppercase(Locale.ROOT)
        if (code.length !in 4..16) {
            _uiState.update {
                it.copy(joinSectionError = "Vui lòng nhập mã mời hợp lệ (4–16 ký tự).")
            }
            return
        }
        val msg = _uiState.value.joinMessageInput.trim().takeIf { it.isNotEmpty() }
        if (msg != null && msg.length > 255) {
            _uiState.update {
                it.copy(joinSectionError = "Lời nhắn không được quá 255 ký tự.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingJoinRequest = true, joinSectionError = null) }
            try {
                when (val res = homeRepository.requestJoinByCode(inviteCode = code, message = msg)) {
                    is NetworkResult.Success -> {
                        val updatedReqs = listOf(res.data) + _uiState.value.myJoinRequests
                        _uiState.update {
                            it.copy(
                                isSubmittingJoinRequest = false,
                                inviteCodeInput = "",
                                joinMessageInput = "",
                                lookupPreview = null,
                                myJoinRequests = updatedReqs.distinctBy { r -> r.id },
                                snackbarMessage = "Đã gửi yêu cầu tham gia nhà \"${res.data.homeName}\"."
                            )
                        }
                        onHomeOrRoomMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isSubmittingJoinRequest = false,
                                joinSectionError = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun cancelMyJoinRequest(requestId: Long) {
        val user = _uiState.value.user ?: return
        if (user.isSystemAdmin || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.cancelMyJoinRequest(requestId)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                isActionBusy = false,
                                myJoinRequests = state.myJoinRequests.map {
                                    if (it.id == requestId) res.data else it
                                },
                                snackbarMessage = "Đã hủy yêu cầu tham gia nhà."
                            )
                        }
                        onHomeOrRoomMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isActionBusy = false, snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- System Admin Create Home (isSystemAdmin ONLY) ---
    fun openCreateHomeDialog() {
        if (_uiState.value.user?.isSystemAdmin != true) return
        ownerLookupJob?.cancel()
        _uiState.update { it.copy(createHomeDialog = CreateHomeAdminDialogState(isOpen = true)) }
    }

    fun closeCreateHomeDialog() {
        ownerLookupJob?.cancel()
        ownerLookupJob = null
        _uiState.update { it.copy(createHomeDialog = CreateHomeAdminDialogState(isOpen = false)) }
    }

    fun updateCreateHomeForm(
        transform: (CreateHomeAdminDialogState) -> CreateHomeAdminDialogState
    ) {
        _uiState.update { it.copy(createHomeDialog = transform(it.createHomeDialog)) }
    }

    fun lookupOwnerForCreateHome() {
        val dlg = _uiState.value.createHomeDialog
        if (dlg.isLookingUpOwner || dlg.isSubmitting) return
        val idStr = dlg.ownerIdentifier.trim()
        if (idStr.isEmpty()) {
            _uiState.update {
                it.copy(
                    createHomeDialog = it.createHomeDialog.copy(
                        errorMessage = "Vui lòng nhập tên đăng nhập hoặc email của Chủ nhà."
                    )
                )
            }
            return
        }

        ownerLookupJob?.cancel()
        ownerLookupJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    createHomeDialog = it.createHomeDialog.copy(
                        isLookingUpOwner = true,
                        errorMessage = null,
                        lookedUpOwner = null
                    )
                )
            }
            try {
                when (val res = authRepository.lookupUser(idStr)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            if (!state.createHomeDialog.isOpen) return@update state
                            state.copy(
                                createHomeDialog = state.createHomeDialog.copy(
                                    isLookingUpOwner = false,
                                    lookedUpOwner = res.data
                                )
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { state ->
                            if (!state.createHomeDialog.isOpen) return@update state
                            state.copy(
                                createHomeDialog = state.createHomeDialog.copy(
                                    isLookingUpOwner = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun submitCreateHomeAsAdmin() {
        val user = _uiState.value.user ?: return
        if (!user.isSystemAdmin) return
        val dlg = _uiState.value.createHomeDialog
        if (dlg.isSubmitting) return

        val trimmedName = dlg.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(
                    createHomeDialog = it.createHomeDialog.copy(errorMessage = "Tên nhà phải từ 1 đến 120 ký tự.")
                )
            }
            return
        }
        val trimmedOwner = dlg.ownerIdentifier.trim()
        if (dlg.lookedUpOwner == null && trimmedOwner.isEmpty()) {
            _uiState.update {
                it.copy(
                    createHomeDialog = it.createHomeDialog.copy(
                        errorMessage = "Vui lòng nhập tài khoản Chủ nhà."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(createHomeDialog = it.createHomeDialog.copy(isSubmitting = true, errorMessage = null))
            }
            try {
                val resolvedOwner = dlg.lookedUpOwner ?: when (val uRes = authRepository.lookupUser(trimmedOwner)) {
                    is NetworkResult.Success -> uRes.data
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                createHomeDialog = it.createHomeDialog.copy(
                                    isSubmitting = false,
                                    errorMessage = uRes.error.userMessage
                                )
                            )
                        }
                        return@launch
                    }
                }

                val addr = dlg.address.trim().takeIf { it.isNotEmpty() }
                when (
                    val createRes = homeRepository.createHomeAsSystemAdmin(
                        name = trimmedName,
                        adminUserId = resolvedOwner.id,
                        address = addr
                    )
                ) {
                    is NetworkResult.Success -> {
                        val created = createRes.data
                        authRepository.selectHome(created.id)
                        _uiState.update {
                            it.copy(
                                createHomeDialog = CreateHomeAdminDialogState(isOpen = false),
                                selectedHomeId = created.id,
                                snackbarMessage = "Đã tạo nhà \"${created.name}\"."
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, created.id)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                createHomeDialog = it.createHomeDialog.copy(
                                    isSubmitting = false,
                                    errorMessage = createRes.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- Active Home Info, Invite Code & Leave Home ---
    fun regenerateInviteCode() {
        val homeId = _uiState.value.selectedHomeId ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.regenerateInviteCode(homeId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                activeHomeDetail = res.data,
                                snackbarMessage = "Đã tạo mã mời mới."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isActionBusy = false, snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun openEditHomeDialog() {
        if (!_uiState.value.canManageActiveHome) return
        val detail = _uiState.value.activeHomeDetail?.takeIf { it.id == _uiState.value.selectedHomeId }
        val fallbackName = _uiState.value.homes
            .find { it.homeId == _uiState.value.selectedHomeId }?.homeName.orEmpty()
        _uiState.update {
            it.copy(
                editHomeDialog = EditHomeInfoDialogState(
                    isOpen = true,
                    name = detail?.name ?: fallbackName,
                    address = detail?.address.orEmpty()
                )
            )
        }
    }

    fun closeEditHomeDialog() {
        _uiState.update { it.copy(editHomeDialog = EditHomeInfoDialogState(isOpen = false)) }
    }

    fun updateEditHomeForm(transform: (EditHomeInfoDialogState) -> EditHomeInfoDialogState) {
        _uiState.update { it.copy(editHomeDialog = transform(it.editHomeDialog)) }
    }

    fun submitEditHomeInfo() {
        val homeId = _uiState.value.selectedHomeId ?: return
        val dlg = _uiState.value.editHomeDialog
        if (dlg.isSubmitting || !_uiState.value.canManageActiveHome) return

        val trimmedName = dlg.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(
                    editHomeDialog = it.editHomeDialog.copy(errorMessage = "Tên nhà phải từ 1 đến 120 ký tự.")
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(editHomeDialog = it.editHomeDialog.copy(isSubmitting = true, errorMessage = null))
            }
            try {
                when (
                    val res = homeRepository.updateHomeInfo(
                        homeId = homeId,
                        name = trimmedName,
                        address = dlg.address.trim()
                    )
                ) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                activeHomeDetail = res.data,
                                homes = state.homes.map { h ->
                                    if (h.homeId == homeId) h.copy(homeName = res.data.name) else h
                                },
                                editHomeDialog = EditHomeInfoDialogState(isOpen = false),
                                snackbarMessage = "Đã lưu thông tin nhà."
                            )
                        }
                        authRepository.refreshProfile()
                        onHomeOrRoomMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                editHomeDialog = it.editHomeDialog.copy(
                                    isSubmitting = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun toggleLeaveHomeConfirm(show: Boolean) {
        _uiState.update { it.copy(showLeaveHomeConfirm = show) }
    }

    fun confirmLeaveActiveHome() {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        if (user.isSystemAdmin || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.leaveHome(homeId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                showLeaveHomeConfirm = false,
                                snackbarMessage = "Bạn đã rời khỏi nhà."
                            )
                        }
                        authRepository.refreshProfile()
                        onHomeOrRoomMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                showLeaveHomeConfirm = false,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- Review Home Join Requests (Chủ nhà) ---
    fun approveJoinRequest(requestId: Long) {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.approveJoinRequest(homeId = homeId, requestId = requestId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                snackbarMessage = "Đã duyệt thành viên tham gia nhà."
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isActionBusy = false, snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun rejectJoinRequest(requestId: Long) {
        val homeId = _uiState.value.selectedHomeId ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.rejectJoinRequest(homeId = homeId, requestId = requestId)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                isActionBusy = false,
                                pendingHomeJoinRequests = state.pendingHomeJoinRequests.filterNot {
                                    it.id == requestId
                                },
                                snackbarMessage = "Đã từ chối yêu cầu tham gia nhà."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isActionBusy = false, snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- Members Management (Chủ nhà) ---
    fun openAddMemberDialog() {
        if (!_uiState.value.canManageActiveHome) return
        _uiState.update { it.copy(addMemberDialog = AddHomeMemberDialogState(isOpen = true)) }
    }

    fun closeAddMemberDialog() {
        _uiState.update { it.copy(addMemberDialog = AddHomeMemberDialogState(isOpen = false)) }
    }

    fun updateAddMemberForm(transform: (AddHomeMemberDialogState) -> AddHomeMemberDialogState) {
        _uiState.update { it.copy(addMemberDialog = transform(it.addMemberDialog)) }
    }

    fun submitAddMember() {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        val dlg = _uiState.value.addMemberDialog
        if (dlg.isSubmitting || !_uiState.value.canManageActiveHome) return

        val identifier = dlg.usernameOrEmail.trim()
        if (identifier.isEmpty()) {
            _uiState.update {
                it.copy(
                    addMemberDialog = it.addMemberDialog.copy(
                        errorMessage = "Vui lòng nhập tên đăng nhập hoặc email."
                    )
                )
            }
            return
        }

        val wireRole = if (dlg.role.isHomeAdmin) HomeRole.ADMIN else HomeRole.MEMBER
        viewModelScope.launch {
            _uiState.update {
                it.copy(addMemberDialog = it.addMemberDialog.copy(isSubmitting = true, errorMessage = null))
            }
            try {
                when (
                    val res = homeRepository.addHomeMember(
                        homeId = homeId,
                        usernameOrEmail = identifier,
                        homeRole = wireRole
                    )
                ) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                addMemberDialog = AddHomeMemberDialogState(isOpen = false),
                                snackbarMessage = "Đã thêm ${res.data.fullName} vào nhà."
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                addMemberDialog = it.addMemberDialog.copy(
                                    isSubmitting = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun toggleMemberRole(member: HomeMember) {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        val nextRole = if (member.homeRole.isHomeAdmin) HomeRole.MEMBER else HomeRole.ADMIN
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (
                    val res = homeRepository.updateMemberRole(
                        homeId = homeId,
                        userId = member.userId,
                        homeRole = nextRole
                    )
                ) {
                    is NetworkResult.Success -> {
                        val roleLabel = if (nextRole.isHomeAdmin) "Chủ nhà" else "Thành viên"
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                snackbarMessage = "Đã đổi vai trò của ${member.fullName} thành $roleLabel."
                            )
                        }
                        if (member.userId == user.id) {
                            authRepository.refreshProfile()
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(isActionBusy = false, snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun requestRemoveMember(member: HomeMember) {
        _uiState.update { it.copy(confirmRemoveMember = member) }
    }

    fun dismissRemoveMember() {
        _uiState.update { it.copy(confirmRemoveMember = null) }
    }

    fun confirmRemoveMember() {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        val member = _uiState.value.confirmRemoveMember ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.removeHomeMember(homeId = homeId, userId = member.userId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                confirmRemoveMember = null,
                                snackbarMessage = "Đã xóa ${member.fullName} khỏi nhà."
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                confirmRemoveMember = null,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // --- Rooms CRUD (Chủ nhà) ---
    fun openCreateRoomDialog() {
        if (!_uiState.value.canManageActiveHome) return
        _uiState.update { it.copy(roomFormDialog = RoomFormDialogState(isOpen = true)) }
    }

    fun openEditRoomDialog(room: RoomInfo) {
        if (!_uiState.value.canManageActiveHome) return
        _uiState.update {
            it.copy(
                roomFormDialog = RoomFormDialogState(
                    isOpen = true,
                    editingRoomId = room.id,
                    name = room.name,
                    description = room.description.orEmpty()
                )
            )
        }
    }

    fun closeRoomDialog() {
        _uiState.update { it.copy(roomFormDialog = RoomFormDialogState(isOpen = false)) }
    }

    fun updateRoomForm(transform: (RoomFormDialogState) -> RoomFormDialogState) {
        _uiState.update { it.copy(roomFormDialog = transform(it.roomFormDialog)) }
    }

    fun submitRoomForm() {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        val dlg = _uiState.value.roomFormDialog
        if (dlg.isSubmitting || !_uiState.value.canManageActiveHome) return

        val trimmedName = dlg.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(roomFormDialog = it.roomFormDialog.copy(errorMessage = "Tên phòng phải từ 1 đến 120 ký tự."))
            }
            return
        }
        val trimmedDesc = dlg.description.trim()
        if (trimmedDesc.length > 255) {
            _uiState.update {
                it.copy(roomFormDialog = it.roomFormDialog.copy(errorMessage = "Mô tả không được quá 255 ký tự."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(roomFormDialog = it.roomFormDialog.copy(isSubmitting = true, errorMessage = null))
            }
            try {
                val res = if (dlg.editingRoomId == null) {
                    homeRepository.createRoom(
                        homeId = homeId,
                        name = trimmedName,
                        description = trimmedDesc.takeIf { it.isNotEmpty() }
                    )
                } else {
                    homeRepository.updateRoom(
                        homeId = homeId,
                        roomId = dlg.editingRoomId,
                        name = trimmedName,
                        description = trimmedDesc.takeIf { it.isNotEmpty() },
                        clearDescription = if (trimmedDesc.isEmpty()) true else null
                    )
                }
                when (res) {
                    is NetworkResult.Success -> {
                        val msg = if (dlg.editingRoomId == null) {
                            "Đã thêm phòng \"${res.data.name}\"."
                        } else {
                            "Đã cập nhật phòng \"${res.data.name}\"."
                        }
                        _uiState.update {
                            it.copy(
                                roomFormDialog = RoomFormDialogState(isOpen = false),
                                snackbarMessage = msg
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                roomFormDialog = it.roomFormDialog.copy(
                                    isSubmitting = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun requestDeleteRoom(room: RoomInfo) {
        _uiState.update { it.copy(confirmDeleteRoom = room) }
    }

    fun dismissDeleteRoom() {
        _uiState.update { it.copy(confirmDeleteRoom = null) }
    }

    fun confirmDeleteRoom() {
        val user = _uiState.value.user ?: return
        val homeId = _uiState.value.selectedHomeId ?: return
        val room = _uiState.value.confirmDeleteRoom ?: return
        if (!_uiState.value.canManageActiveHome || _uiState.value.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            try {
                when (val res = homeRepository.deleteRoom(homeId = homeId, roomId = room.id)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                confirmDeleteRoom = null,
                                snackbarMessage = "Đã xóa phòng \"${room.name}\"."
                            )
                        }
                        onHomeOrRoomMutated()
                        loadFullHomeManagementState(user, homeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isActionBusy = false,
                                confirmDeleteRoom = null,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    override fun onCleared() {
        loadHomeJob?.cancel()
        ownerLookupJob?.cancel()
        super.onCleared()
    }
}
