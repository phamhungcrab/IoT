package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceRpcSupport
import vn.edu.hust.smarthome.domain.model.RpcCommandStatus
import vn.edu.hust.smarthome.domain.model.RpcParamValidator
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetryAttributeScope
import vn.edu.hust.smarthome.domain.model.TelemetryHistoryAgg
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.applyLiveLifecycle
import vn.edu.hust.smarthome.domain.model.applyLiveTelemetry
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository
import vn.edu.hust.smarthome.domain.repository.RealtimeRepository
import vn.edu.hust.smarthome.ui.components.TelemetryHistoryRange

data class RenameAndMoveDialogState(
    val isOpen: Boolean = false,
    val nameText: String = "",
    val selectedRoomId: Long? = null,
    val nameError: String? = null,
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class DeviceDetailUiState(
    val deviceId: String,
    val user: UserProfile? = null,
    val device: SmartDevice? = null,
    val availableRooms: List<RoomInfo> = emptyList(),
    val autoPollEnabled: Boolean = true,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val renameMoveDialog: RenameAndMoveDialogState = RenameAndMoveDialogState(),
    val showRotateTokenConfirm: Boolean = false,
    val isRotatingToken: Boolean = false,
    val rotatedTokenResult: RotatedDeviceToken? = null,
    val showDeleteDeviceConfirm: Boolean = false,
    val isDeletingDevice: Boolean = false,
    val isDeleted: Boolean = false,
    val wsConnectionState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED,
    val selectedHistoryRange: TelemetryHistoryRange = TelemetryHistoryRange.ONE_HOUR,
    val telemetryHistory: DeviceTelemetryHistory? = null,
    val isLoadingHistory: Boolean = false,
    val historyError: String? = null,
    val selectedAttributeScope: TelemetryAttributeScope = TelemetryAttributeScope.CLIENT_SCOPE,
    val scopeAttributes: DeviceScopeAttributes? = null,
    val isLoadingAttributes: Boolean = false,
    val attributesError: String? = null,
    val snackbarMessage: String? = null,
    val rpcSupport: DeviceRpcSupport? = null,
    val isLoadingRpc: Boolean = false,
    val rpcUnavailableReason: String? = null,
    val rpcPendingComponentIds: Set<String> = emptySet(),
    val sduiClientAttributes: Map<String, String> = emptyMap(),
    val sduiSharedAttributes: Map<String, String> = emptyMap()
) {
    val canControlEnvironment: Boolean
        get() {
            val d = device ?: return false
            return user?.canControlBasicEnvironment(d.homeId) == true
        }

    val canControlSecurityAndManage: Boolean
        get() {
            val d = device ?: return false
            return user?.canControlHomeownerSecurity(d.homeId) == true
        }
}

class DeviceDetailViewModel(
    private val deviceId: String,
    private val authRepository: AuthRepository,
    private val homeRepository: HomeRepository,
    private val deviceRepository: DeviceRepository,
    private val realtimeRepository: RealtimeRepository? = null,
    private val onDeviceMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceDetailUiState(deviceId = deviceId))
    val uiState: StateFlow<DeviceDetailUiState> = _uiState.asStateFlow()

    val sessionSamples: StateFlow<List<TelemetrySamplePoint>> =
        deviceRepository.observeSessionSamples(deviceId)

    private var rawDevice: SmartDevice? = null
    private var liveTickerJob: Job? = null
    private var loadJob: Job? = null
    private var historyJob: Job? = null
    private var attributesJob: Job? = null
    private var rpcSupportJob: Job? = null
    private var wsSubscriptionJob: Job? = null
    private var subscribedHomeId: Long? = null
    private var previousWsState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED

    init {
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                val user = (state as? SessionState.Authenticated)?.user
                _uiState.update { it.copy(user = user) }
                if (user == null) {
                    stopRealtimeSubscription()
                }
            }
        }

        observeRealtimeStreams()
        refreshDeviceDetail(silent = false)
        loadTelemetryHistory(_uiState.value.selectedHistoryRange)
        loadDeviceAttributes(_uiState.value.selectedAttributeScope)
        loadRpcSupport()
        startLiveTicker()
    }

    /** Loads `rpc-manifest` + SDUI layout from `GET /devices/rpc/support`. */
    fun loadRpcSupport() {
        rpcSupportJob?.cancel()
        rpcSupportJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRpc = true) }
            when (val res = deviceRepository.getRpcSupport(deviceId)) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingRpc = false,
                            rpcSupport = res.data,
                            rpcUnavailableReason = null
                        )
                    }
                    loadSduiAttributeBindings()
                }
                is NetworkResult.Error -> {
                    val reason = if (res.error is AppError.NotFound) {
                        "Máy chủ chưa có cấu hình điều khiển (rpc-manifest) cho phiên bản firmware của thiết bị này."
                    } else {
                        res.error.userMessage
                    }
                    _uiState.update {
                        it.copy(isLoadingRpc = false, rpcSupport = null, rpcUnavailableReason = reason)
                    }
                }
            }
        }
    }

    private fun loadSduiAttributeBindings() {
        val manifest = _uiState.value.rpcSupport?.manifest ?: return
        val bindings = manifest.sections.flatMap { s ->
            s.components.flatMap { c -> listOfNotNull(c.binding, c.fallbackBinding) + c.fields.mapNotNull { it.binding } }
        }
        viewModelScope.launch {
            if (bindings.any { it.startsWith("attributes.client.") }) {
                val res = deviceRepository.getDeviceAttributes(deviceId, TelemetryAttributeScope.CLIENT_SCOPE)
                if (res is NetworkResult.Success) {
                    _uiState.update { it.copy(sduiClientAttributes = res.data.attributes) }
                }
            }
            if (bindings.any { it.startsWith("attributes.shared.") }) {
                val res = deviceRepository.getDeviceAttributes(deviceId, TelemetryAttributeScope.SHARED_SCOPE)
                if (res is NetworkResult.Success) {
                    _uiState.update { it.copy(sduiSharedAttributes = res.data.attributes) }
                }
            }
        }
    }

    /**
     * Sends a Server-Driven UI command. The UI never keeps an optimistic state:
     * reported fields from the two-way RPC response (and later WS telemetry) drive the controls.
     */
    fun sendSduiCommand(componentId: String, method: String, params: Map<String, Any?>, actionLabel: String) {
        val state = _uiState.value
        val support = state.rpcSupport ?: return
        if (componentId in state.rpcPendingComponentIds) return
        val spec = support.manifest.findMethod(method)
        if (spec == null) {
            showSnackbar("Thiết bị không hỗ trợ lệnh \"$method\".")
            return
        }
        if (!support.manifest.canInvoke(method, state.canControlSecurityAndManage)) {
            showSnackbar("Chỉ Chủ nhà mới có quyền thực hiện thao tác này.")
            return
        }
        RpcParamValidator.validate(spec, params)?.let { msg ->
            showSnackbar(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(rpcPendingComponentIds = it.rpcPendingComponentIds + componentId) }
            try {
                when (val res = deviceRepository.sendRpcCommand(deviceId, spec.method, params, spec)) {
                    is NetworkResult.Success -> {
                        val result = res.data
                        val base = rawDevice
                        val reportedRaw = result.responsePayload.filterKeys {
                            it !in setOf("success", "reason", "method", "status", "command_id", "error")
                        }
                        if (base != null && (result.reportedEnvironment != null || result.reportedSecurity != null || reportedRaw.isNotEmpty())) {
                            val updated = base.applyLiveTelemetry(
                                LiveTelemetryEvent(
                                    eventType = "RPC_RESPONSE",
                                    homeId = base.homeId,
                                    roomId = base.roomId,
                                    deviceId = base.id,
                                    tbDeviceId = base.tbDeviceId,
                                    ts = result.executedAt ?: Instant.now().toString(),
                                    rawValues = reportedRaw,
                                    environmentTelemetry = result.reportedEnvironment,
                                    securityTelemetry = result.reportedSecurity
                                )
                            )
                            rawDevice = updated
                            _uiState.update { it.copy(device = deviceRepository.effectiveDevice(updated)) }
                        } else if (result.status == RpcCommandStatus.APPLIED) {
                            pollLatestTelemetryOrDetail()
                        }
                        val latency = result.latencyMs?.let { " ($it ms)" }.orEmpty()
                        val msg = when (result.status) {
                            RpcCommandStatus.APPLIED -> "Đã thực hiện: $actionLabel$latency"
                            RpcCommandStatus.REJECTED ->
                                "Thiết bị từ chối lệnh${result.rejectReason?.let { ": $it" }.orEmpty()}"
                            RpcCommandStatus.PENDING -> "Đã gửi lệnh: $actionLabel (đang chờ thiết bị xác nhận)"
                            else -> "Đã gửi lệnh: $actionLabel$latency"
                        }
                        _uiState.update {
                            it.copy(
                                rpcPendingComponentIds = it.rpcPendingComponentIds - componentId,
                                snackbarMessage = msg
                            )
                        }
                        if (spec.method == "setThresholds") {
                            loadSduiAttributeBindings()
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                rpcPendingComponentIds = it.rpcPendingComponentIds - componentId,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(rpcPendingComponentIds = it.rpcPendingComponentIds - componentId) }
                throw ce
            }
        }
    }

    private fun observeRealtimeStreams() {
        val rt = realtimeRepository ?: return
        viewModelScope.launch {
            rt.connectionState.collect { connState ->
                val wasRecovering = previousWsState == RealtimeConnectionState.RECONNECTING ||
                    previousWsState == RealtimeConnectionState.ERROR
                previousWsState = connState
                _uiState.update { it.copy(wsConnectionState = connState) }
                if (wasRecovering && connState == RealtimeConnectionState.CONNECTED && _uiState.value.autoPollEnabled) {
                    refreshDeviceDetail(silent = true)
                }
            }
        }
        viewModelScope.launch {
            rt.telemetryEvents.collect(::handleLiveTelemetry)
        }
        viewModelScope.launch {
            rt.lifecycleEvents.collect(::handleLiveLifecycle)
        }
    }

    private fun syncRealtimeSubscription(homeId: Long?) {
        val rt = realtimeRepository ?: return
        if (!_uiState.value.autoPollEnabled || homeId == null) {
            stopRealtimeSubscription()
            return
        }
        if (subscribedHomeId == homeId && wsSubscriptionJob?.isActive == true) return
        wsSubscriptionJob?.cancel()
        subscribedHomeId = homeId
        wsSubscriptionJob = viewModelScope.launch {
            rt.observeDevice(homeId = homeId, deviceId = deviceId).collect {}
        }
    }

    private fun stopRealtimeSubscription() {
        wsSubscriptionJob?.cancel()
        wsSubscriptionJob = null
        subscribedHomeId = null
    }

    private fun handleLiveTelemetry(event: LiveTelemetryEvent) {
        if (event.deviceId != deviceId) return
        val base = rawDevice ?: _uiState.value.device ?: return
        val updated = base.applyLiveTelemetry(event)
        rawDevice = updated
        _uiState.update { it.copy(device = deviceRepository.effectiveDevice(updated)) }
    }

    private fun handleLiveLifecycle(event: LiveLifecycleEvent) {
        if (event.deviceId != deviceId) return
        val base = rawDevice ?: _uiState.value.device ?: return
        val updated = base.applyLiveLifecycle(event)
        rawDevice = updated
        _uiState.update { it.copy(device = deviceRepository.effectiveDevice(updated)) }
    }

    private fun startLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val state = _uiState.value
                if (!state.autoPollEnabled) continue
                if (realtimeRepository != null && state.wsConnectionState == RealtimeConnectionState.CONNECTED) {
                    continue
                }
                pollLatestTelemetryOrDetail()
            }
        }
    }

    private suspend fun pollLatestTelemetryOrDetail() {
        val base = rawDevice
        if (base == null) {
            refreshDeviceDetail(silent = true)
            return
        }
        when (val latestRes = deviceRepository.getLatestTelemetry(deviceId = deviceId, refresh = false)) {
            is NetworkResult.Success -> {
                val latest = latestRes.data
                val mergedRaw = LinkedHashMap<String, String>(base.rawTelemetry)
                mergedRaw.putAll(latest.rawValues)
                val updated = base.copy(
                    environmentTelemetry = latest.environmentTelemetry ?: base.environmentTelemetry,
                    securityTelemetry = latest.securityTelemetry ?: base.securityTelemetry,
                    rawTelemetry = mergedRaw,
                    lastTelemetryTs = latest.lastTelemetryTs ?: base.lastTelemetryTs,
                    isTelemetryStale = if (latest.rawValues.isNotEmpty()) false else base.isTelemetryStale
                )
                rawDevice = updated
                _uiState.update { it.copy(device = deviceRepository.effectiveDevice(updated)) }
            }
            is NetworkResult.Error -> {
                // Keep existing state quietly on silent fallback poll
            }
        }
    }

    fun selectHistoryRange(range: TelemetryHistoryRange) {
        if (_uiState.value.selectedHistoryRange == range && _uiState.value.telemetryHistory != null) return
        _uiState.update { it.copy(selectedHistoryRange = range) }
        loadTelemetryHistory(range)
    }

    fun loadTelemetryHistory(range: TelemetryHistoryRange = _uiState.value.selectedHistoryRange) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
            val end = Instant.now()
            val start = end.minusMillis(range.durationMs)
            val keysParam = resolveHistoryKeysForDevice(rawDevice ?: _uiState.value.device)
            try {
                when (
                    val res = deviceRepository.getTelemetryHistory(
                        deviceId = deviceId,
                        keys = keysParam,
                        startTsIso = start.toString(),
                        endTsIso = end.toString(),
                        intervalMs = range.intervalMs,
                        agg = TelemetryHistoryAgg.AVG
                    )
                ) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoadingHistory = false,
                                telemetryHistory = res.data,
                                historyError = null
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoadingHistory = false,
                                historyError = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun selectAttributeScope(scope: TelemetryAttributeScope) {
        _uiState.update { it.copy(selectedAttributeScope = scope) }
        loadDeviceAttributes(scope)
    }

    fun loadDeviceAttributes(scope: TelemetryAttributeScope = _uiState.value.selectedAttributeScope) {
        attributesJob?.cancel()
        attributesJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttributes = true, attributesError = null) }
            try {
                when (val res = deviceRepository.getDeviceAttributes(deviceId = deviceId, scope = scope)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoadingAttributes = false,
                                scopeAttributes = res.data,
                                attributesError = null
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoadingAttributes = false,
                                attributesError = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun toggleAutoPoll(enabled: Boolean) {
        _uiState.update {
            it.copy(
                autoPollEnabled = enabled,
                snackbarMessage = if (enabled) {
                    "Đã bật tự cập nhật trực tiếp"
                } else {
                    "Đã tạm dừng cập nhật trực tiếp"
                }
            )
        }
        syncRealtimeSubscription(if (enabled) rawDevice?.homeId else null)
        if (enabled) {
            refreshDeviceDetail(silent = true)
        }
    }

    fun refreshDeviceDetail(silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }
            try {
                when (val res = deviceRepository.getDeviceDetail(deviceId)) {
                    is NetworkResult.Success -> {
                        val hadDeviceBefore = rawDevice != null
                        rawDevice = res.data
                        val rooms = if (!silent || _uiState.value.availableRooms.isEmpty()) {
                            when (val rRes = homeRepository.getRooms(homeId = res.data.homeId, page = 0, size = 50)) {
                                is NetworkResult.Success -> rRes.data.items.distinctBy { it.id }
                                is NetworkResult.Error -> _uiState.value.availableRooms
                            }
                        } else {
                            _uiState.value.availableRooms
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                device = deviceRepository.effectiveDevice(res.data),
                                availableRooms = rooms,
                                error = null
                            )
                        }
                        syncRealtimeSubscription(res.data.homeId)
                        if (!hadDeviceBefore && _uiState.value.telemetryHistory?.series.isNullOrEmpty()) {
                            loadTelemetryHistory(_uiState.value.selectedHistoryRange)
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = res.error,
                                canRetry = res.canRetry
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    // Simple Consumer Rename & Room Move Dialog (PATCH /smarthome/api/v1/devices/{deviceId})
    fun openRenameAndMoveDialog() {
        val d = rawDevice ?: _uiState.value.device ?: return
        _uiState.update {
            it.copy(
                renameMoveDialog = RenameAndMoveDialogState(
                    isOpen = true,
                    nameText = d.name,
                    selectedRoomId = d.roomId
                )
            )
        }
        viewModelScope.launch {
            try {
                when (val rRes = homeRepository.getRooms(homeId = d.homeId, page = 0, size = 50)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(availableRooms = rRes.data.items.distinctBy { r -> r.id })
                        }
                    }
                    is NetworkResult.Error -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun closeRenameAndMoveDialog() {
        _uiState.update { it.copy(renameMoveDialog = RenameAndMoveDialogState(isOpen = false)) }
    }

    fun updateRenameText(name: String) {
        _uiState.update {
            it.copy(
                renameMoveDialog = it.renameMoveDialog.copy(
                    nameText = name,
                    nameError = null,
                    generalError = null
                )
            )
        }
    }

    fun selectRenameMoveRoom(roomId: Long?) {
        _uiState.update {
            it.copy(
                renameMoveDialog = it.renameMoveDialog.copy(
                    selectedRoomId = roomId,
                    generalError = null
                )
            )
        }
    }

    fun submitRenameAndMove() {
        val dlg = _uiState.value.renameMoveDialog
        if (dlg.isSubmitting) return

        val trimmedName = dlg.nameText.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(
                    renameMoveDialog = dlg.copy(
                        nameError = "Vui lòng nhập tên thiết bị (1–120 ký tự)."
                    )
                )
            }
            return
        }

        val targetRoomId = dlg.selectedRoomId
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    renameMoveDialog = dlg.copy(
                        isSubmitting = true,
                        nameError = null,
                        generalError = null
                    )
                )
            }
            try {
                val input = PatchDeviceInput(
                    name = trimmedName,
                    roomId = targetRoomId,
                    clearRoom = targetRoomId == null
                )
                when (val res = deviceRepository.patchDevice(deviceId, input)) {
                    is NetworkResult.Success -> {
                        rawDevice = res.data
                        _uiState.update {
                            it.copy(
                                device = deviceRepository.effectiveDevice(res.data),
                                renameMoveDialog = RenameAndMoveDialogState(isOpen = false),
                                snackbarMessage = "Đã cập nhật tên và phòng cho thiết bị."
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                renameMoveDialog = it.renameMoveDialog.copy(
                                    isSubmitting = false,
                                    generalError = res.error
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

    // Rotate Connection Token (POST /devices/{deviceId}/rotate-token)
    fun toggleRotateTokenConfirm(show: Boolean) {
        _uiState.update { it.copy(showRotateTokenConfirm = show) }
    }

    fun dismissRotatedToken() {
        _uiState.update { it.copy(rotatedTokenResult = null) }
    }

    fun confirmRotateDeviceToken() {
        if (!_uiState.value.canControlSecurityAndManage || _uiState.value.isRotatingToken) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRotatingToken = true) }
            try {
                when (val res = deviceRepository.rotateDeviceToken(deviceId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isRotatingToken = false,
                                showRotateTokenConfirm = false,
                                rotatedTokenResult = res.data,
                                snackbarMessage = "Đã cấp lại Mã kết nối mới cho thiết bị."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRotatingToken = false,
                                showRotateTokenConfirm = false,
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

    // Remove / Unbind Device (DELETE /devices/{deviceId})
    fun toggleDeleteDeviceConfirm(show: Boolean) {
        _uiState.update { it.copy(showDeleteDeviceConfirm = show) }
    }

    fun confirmDeleteDevice() {
        if (!_uiState.value.canControlSecurityAndManage || _uiState.value.isDeletingDevice) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingDevice = true) }
            try {
                when (val res = deviceRepository.deleteDevice(deviceId)) {
                    is NetworkResult.Success -> {
                        liveTickerJob?.cancel()
                        _uiState.update {
                            it.copy(
                                isDeletingDevice = false,
                                showDeleteDeviceConfirm = false,
                                isDeleted = true
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isDeletingDevice = false,
                                showDeleteDeviceConfirm = false,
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
        liveTickerJob?.cancel()
        stopRealtimeSubscription()
        loadJob?.cancel()
        historyJob?.cancel()
        attributesJob?.cancel()
        super.onCleared()
    }

    companion object {
        internal fun resolveHistoryKeysForDevice(device: SmartDevice?): String {
            val preferredNumeric = when (device?.deviceType) {
                vn.edu.hust.smarthome.domain.model.DeviceType.ENVIRONMENT ->
                    listOf("temperature_c", "humidity_pct", "light_lux", "light_raw")
                vn.edu.hust.smarthome.domain.model.DeviceType.SECURITY ->
                    listOf("servo_angle", "motion_detected", "alarm_on")
                else ->
                    listOf("temperature_c", "humidity_pct", "light_lux", "light_raw", "servo_angle")
            }
            val observedNumeric = device?.rawTelemetry?.entries.orEmpty()
                .filter { (k, v) ->
                    k != "uptime_ms" && (v.toDoubleOrNull() != null || v == "true" || v == "false")
                }
                .map { it.key }
            return (preferredNumeric + observedNumeric).distinct().joinToString(",")
        }
    }
}
