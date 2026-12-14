package vn.edu.hust.smarthome.ui.screens.homes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class HomesRoomsUiState(
    val user: UserProfile? = null,
    val homes: List<HomeMembership> = emptyList(),
    val selectedHomeId: Long? = null,
    val derivedRooms: List<DerivedRoomSummary> = emptyList(),
    val isLoadingRooms: Boolean = false,
    val isRefreshingProfile: Boolean = false,
    val error: AppError? = null
)

class HomesRoomsViewModel(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    initialMutationVersion: Int = 0
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomesRoomsUiState())
    val uiState: StateFlow<HomesRoomsUiState> = _uiState.asStateFlow()

    private var loadRoomsJob: Job? = null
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
                        loadRoomsJob?.cancel()
                        return@collect
                    }
                    val (user, selectedHomeId) = pair
                    val effectiveHomeId = when {
                        user.isSystemAdmin -> selectedHomeId
                        selectedHomeId != null && user.homes.any { it.homeId == selectedHomeId } ->
                            selectedHomeId
                        else -> user.homes.firstOrNull()?.homeId
                    }
                    _uiState.update {
                        it.copy(
                            user = user,
                            homes = user.homes,
                            selectedHomeId = effectiveHomeId
                        )
                    }
                    loadDerivedRooms(user, effectiveHomeId)
                }
        }
    }

    fun selectActiveHome(homeId: Long) {
        authRepository.selectHome(homeId)
    }

    fun syncOnExternalMutation(version: Int) {
        if (version > lastSyncedMutationVersion) {
            lastSyncedMutationVersion = version
            val user = _uiState.value.user ?: return
            loadDerivedRooms(user, _uiState.value.selectedHomeId)
        }
    }

    fun refreshHomesAndRooms() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true, error = null) }
            try {
                when (val res = authRepository.refreshProfile()) {
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isRefreshingProfile = false) }
                        loadDerivedRooms(res.data, _uiState.value.selectedHomeId)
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

    private fun loadDerivedRooms(user: UserProfile, homeId: Long?) {
        if (user.homes.isEmpty() && !user.isSystemAdmin) {
            _uiState.update {
                it.copy(derivedRooms = emptyList(), isLoadingRooms = false, error = null)
            }
            return
        }

        loadRoomsJob?.cancel()
        loadRoomsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRooms = true, error = null) }
            try {
                val filter = DeviceQueryFilter(homeId = homeId, page = 0, size = 100)
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        if (deviceRepository.demoSimulationEnabled.value && res.data.items.isNotEmpty()) {
                            deviceRepository.emitDemoTelemetryTick(res.data.items)
                        }
                        val projected = deviceRepository.effectiveDevices(res.data.items)
                        val rooms = projected
                            .groupBy { it.roomId }
                            .map { (roomId, devices) ->
                                val roomName = devices.firstNotNullOfOrNull { d ->
                                    d.roomName?.takeIf { it.isNotBlank() }
                                } ?: if (roomId != null) "Phòng #$roomId" else "Chưa xếp phòng"
                                DerivedRoomSummary(
                                    roomId = roomId,
                                    displayName = roomName,
                                    totalDevices = devices.size,
                                    onlineDevices = devices.count {
                                        it.connectionStatus == ConnectionStatus.ONLINE
                                    }
                                )
                            }
                            .sortedWith(
                                compareBy<DerivedRoomSummary> { it.roomId == null }
                                    .thenBy { it.displayName }
                            )
                        _uiState.update {
                            it.copy(
                                derivedRooms = rooms,
                                isLoadingRooms = false,
                                error = null
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoadingRooms = false,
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
}
