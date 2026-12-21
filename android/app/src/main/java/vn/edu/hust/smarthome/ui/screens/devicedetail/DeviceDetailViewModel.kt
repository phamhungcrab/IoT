package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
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
import vn.edu.hust.smarthome.domain.model.DeviceRpcManifest
import vn.edu.hust.smarthome.domain.model.DeviceRpcSupport
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.RpcCommandStatus
import vn.edu.hust.smarthome.domain.model.RpcParamValidator
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.SystemRole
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

data class SnackbarNotice(
    val id: Long,
    val message: String
)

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
    val snackbarNotice: SnackbarNotice? = null,
    val rpcSupport: DeviceRpcSupport? = null,
    val isLoadingRpc: Boolean = false,
    val rpcUnavailableReason: String? = null,
    val rpcPendingComponentIds: Set<String> = emptySet(),
    val sduiClientAttributes: Map<String, String> = emptyMap(),
    val sduiSharedAttributes: Map<String, String> = emptyMap()
) {
    val snackbarMessage: String?
        get() = snackbarNotice?.message

    val isSystemAdmin: Boolean
        get() = user?.systemRole == SystemRole.ROLE_ADMIN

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

    val isHomeOwnerOnly: Boolean
        get() = !isSystemAdmin && canControlSecurityAndManage

    val canViewTechnicalAttributes: Boolean
        get() = isSystemAdmin || canControlSecurityAndManage

    val allowedAttributeScopes: List<TelemetryAttributeScope>
        get() = when {
            isSystemAdmin -> TelemetryAttributeScope.entries
            canControlSecurityAndManage -> listOf(
                TelemetryAttributeScope.CLIENT_SCOPE,
                TelemetryAttributeScope.SHARED_SCOPE
            )
            else -> emptyList()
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
    private var sduiAttributesJob: Job? = null
    private var wsSubscriptionJob: Job? = null
    private var subscribedHomeId: Long? = null
    private var lastHistoryKeys: String? = null
    private var needsSyncOnWsConnected: Boolean = false
    private val snackbarSeq = AtomicLong(0L)

    init {
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                val user = (state as? SessionState.Authenticated)?.user
                _uiState.update { current ->
                    val next = current.copy(user = user)
                    when {
                        !next.canViewTechnicalAttributes -> next.copy(
                            scopeAttributes = null,
                            attributesError = null,
                            isLoadingAttributes = false
                        )
                        next.selectedAttributeScope !in next.allowedAttributeScopes -> next.copy(
                            selectedAttributeScope = TelemetryAttributeScope.CLIENT_SCOPE,
                            scopeAttributes = null,
                            attributesError = null
                        )
                        else -> next
                    }
                }
                if (user == null) {
                    stopRealtimeSubscription()
                    attributesJob?.cancel()
                } else if (!_uiState.value.canViewTechnicalAttributes) {
                    attributesJob?.cancel()
                }
            }
        }

        observeRealtimeStreams()
        refreshDeviceDetail(silent = false)
        loadTelemetryHistory(_uiState.value.selectedHistoryRange)
        loadRpcSupport()
        startLiveTicker()
    }

    /** Refreshes device detail, history, attributes (if authorized & opened), and control configuration together. */
    fun refreshAll() {
        refreshDeviceDetail(silent = false)
        loadTelemetryHistory()
        val state = _uiState.value
        if (state.canViewTechnicalAttributes && (state.scopeAttributes != null || state.attributesError != null)) {
            loadDeviceAttributes()
        }
        if (state.rpcSupport == null) {
            loadRpcSupport()
        } else {
            loadSduiAttributeBindings()
        }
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
                        "Thiết bị này chưa có bảng điều khiển từ xa trên máy chủ."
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
        val bindings = collectManifestBindings(manifest)
        val needsClient = bindings.any {
            it.startsWith("attributes.client.") ||
                (it.startsWith("attributes.") && !it.startsWith("attributes.shared."))
        }
        val needsShared = bindings.any {
            it.startsWith("attributes.shared.") ||
                (it.startsWith("attributes.") && !it.startsWith("attributes.client."))
        }
        if (!needsClient && !needsShared) return

        sduiAttributesJob?.cancel()
        sduiAttributesJob = viewModelScope.launch {
            if (needsClient) {
                val res = deviceRepository.getDeviceAttributes(deviceId, TelemetryAttributeScope.CLIENT_SCOPE)
                if (res is NetworkResult.Success) {
                    _uiState.update { state ->
                        state.copy(
                            sduiClientAttributes = res.data.attributes,
                            scopeAttributes = if (state.canViewTechnicalAttributes &&
                                state.scopeAttributes != null &&
                                state.selectedAttributeScope == TelemetryAttributeScope.CLIENT_SCOPE
                            ) {
                                res.data
                            } else {
                                state.scopeAttributes
                            }
                        )
                    }
                }
            }
            if (needsShared) {
                val res = deviceRepository.getDeviceAttributes(deviceId, TelemetryAttributeScope.SHARED_SCOPE)
                if (res is NetworkResult.Success) {
                    _uiState.update { state ->
                        state.copy(
                            sduiSharedAttributes = res.data.attributes,
                            scopeAttributes = if (state.canViewTechnicalAttributes &&
                                state.scopeAttributes != null &&
                                state.selectedAttributeScope == TelemetryAttributeScope.SHARED_SCOPE
                            ) {
                                res.data
                            } else {
                                state.scopeAttributes
                            }
                        )
                    }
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
            showSnackbar("Thiết bị hiện không hỗ trợ thao tác này.")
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
        // Mark pending synchronously before launch to prevent rapid double-tap races and slider snap-back flicker.
        _uiState.update { it.copy(rpcPendingComponentIds = it.rpcPendingComponentIds + componentId) }
        viewModelScope.launch {
            try {
                when (val res = deviceRepository.sendRpcCommand(deviceId, spec.method, params, spec)) {
                    is NetworkResult.Success -> {
                        val result = res.data
                        val base = rawDevice ?: _uiState.value.device
                        val reportedRaw = result.responsePayload.filterKeys {
                            it !in setOf("success", "reason", "method", "status", "command_id", "error")
                        }
                        val canApplyReported = result.status != RpcCommandStatus.TIMEOUT &&
                            result.status != RpcCommandStatus.ERROR
                        if (canApplyReported && base != null && (result.reportedEnvironment != null || result.reportedSecurity != null || reportedRaw.isNotEmpty())) {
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
                        val friendlyReason = formatRpcRejectReason(result.rejectReason)
                        val msg = when (result.status) {
                            RpcCommandStatus.APPLIED -> "Đã thực hiện: $actionLabel"
                            RpcCommandStatus.REJECTED ->
                                "Thiết bị từ chối lệnh${friendlyReason?.let { ": $it" }.orEmpty()}"
                            RpcCommandStatus.PENDING -> "Đã gửi lệnh: $actionLabel (đang chờ thiết bị phản hồi)"
                            RpcCommandStatus.TIMEOUT -> "Thiết bị không phản hồi lệnh: $actionLabel"
                            RpcCommandStatus.ERROR ->
                                "Không thể thực hiện lệnh${friendlyReason?.let { ": $it" }.orEmpty()}"
                            RpcCommandStatus.UNKNOWN -> "Đã gửi lệnh: $actionLabel"
                        }
                        _uiState.update {
                            it.copy(
                                rpcPendingComponentIds = it.rpcPendingComponentIds - componentId,
                                snackbarNotice = nextSnackbar(msg)
                            )
                        }
                        if (result.status == RpcCommandStatus.APPLIED &&
                            shouldRefreshAttributeBindings(support.manifest, componentId, spec.method, reportedRaw.keys)
                        ) {
                            loadSduiAttributeBindings()
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                rpcPendingComponentIds = it.rpcPendingComponentIds - componentId,
                                snackbarNotice = nextSnackbar(res.error.userMessage)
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
                if (connState == RealtimeConnectionState.RECONNECTING ||
                    connState == RealtimeConnectionState.ERROR
                ) {
                    needsSyncOnWsConnected = true
                }
                _uiState.update { it.copy(wsConnectionState = connState) }
                if (needsSyncOnWsConnected && connState == RealtimeConnectionState.CONNECTED) {
                    needsSyncOnWsConnected = false
                    if (_uiState.value.autoPollEnabled) {
                        refreshDeviceDetail(silent = true)
                    }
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
        val base = rawDevice ?: _uiState.value.device
        if (base == null) {
            refreshDeviceDetail(silent = true)
            return
        }
        when (val latestRes = deviceRepository.getLatestTelemetry(deviceId = deviceId, refresh = false)) {
            is NetworkResult.Success -> {
                val latest = latestRes.data
                val mergedRaw = LinkedHashMap<String, String>(base.rawTelemetry)
                mergedRaw.putAll(latest.rawValues)
                val mergedEnv = mergeEnvironmentTelemetry(base.environmentTelemetry, latest.environmentTelemetry)
                val mergedSec = mergeSecurityTelemetry(base.securityTelemetry, latest.securityTelemetry)
                val updated = base.copy(
                    environmentTelemetry = mergedEnv,
                    securityTelemetry = mergedSec,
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
        val state = _uiState.value
        if (state.selectedHistoryRange == range && state.telemetryHistory != null && state.historyError == null) return
        val rangeChanged = state.selectedHistoryRange != range
        _uiState.update {
            it.copy(
                selectedHistoryRange = range,
                telemetryHistory = if (rangeChanged) null else it.telemetryHistory,
                historyError = null
            )
        }
        loadTelemetryHistory(range)
    }

    fun loadTelemetryHistory(range: TelemetryHistoryRange = _uiState.value.selectedHistoryRange) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true, historyError = null) }
            val end = Instant.now()
            val start = end.minusMillis(range.durationMs)
            val keysParam = resolveHistoryKeysForDevice(rawDevice ?: _uiState.value.device)
            lastHistoryKeys = keysParam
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

    fun ensureTechnicalAttributesLoaded() {
        val state = _uiState.value
        if (!state.canViewTechnicalAttributes) return
        if (state.scopeAttributes == null && !state.isLoadingAttributes) {
            loadDeviceAttributes(state.selectedAttributeScope)
        }
    }

    fun selectAttributeScope(scope: TelemetryAttributeScope) {
        val state = _uiState.value
        if (scope !in state.allowedAttributeScopes) return
        if (state.selectedAttributeScope == scope && state.scopeAttributes != null && state.attributesError == null) return
        val scopeChanged = state.selectedAttributeScope != scope
        _uiState.update {
            it.copy(
                selectedAttributeScope = scope,
                scopeAttributes = if (scopeChanged) null else it.scopeAttributes,
                attributesError = null
            )
        }
        loadDeviceAttributes(scope)
    }

    fun loadDeviceAttributes(scope: TelemetryAttributeScope = _uiState.value.selectedAttributeScope) {
        val state = _uiState.value
        if (!state.canViewTechnicalAttributes) {
            attributesJob?.cancel()
            _uiState.update { it.copy(scopeAttributes = null, attributesError = null, isLoadingAttributes = false) }
            return
        }
        val effectiveScope = if (scope in state.allowedAttributeScopes) {
            scope
        } else {
            TelemetryAttributeScope.CLIENT_SCOPE
        }
        if (effectiveScope != state.selectedAttributeScope) {
            _uiState.update { it.copy(selectedAttributeScope = effectiveScope) }
        }
        attributesJob?.cancel()
        attributesJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttributes = true, attributesError = null) }
            try {
                when (val res = deviceRepository.getDeviceAttributes(deviceId = deviceId, scope = effectiveScope)) {
                    is NetworkResult.Success -> {
                        _uiState.update { current ->
                            if (!current.canViewTechnicalAttributes || effectiveScope !in current.allowedAttributeScopes) {
                                return@update current.copy(isLoadingAttributes = false, scopeAttributes = null)
                            }
                            current.copy(
                                isLoadingAttributes = false,
                                scopeAttributes = res.data,
                                attributesError = null,
                                sduiClientAttributes = if (effectiveScope == TelemetryAttributeScope.CLIENT_SCOPE) {
                                    res.data.attributes
                                } else {
                                    current.sduiClientAttributes
                                },
                                sduiSharedAttributes = if (effectiveScope == TelemetryAttributeScope.SHARED_SCOPE) {
                                    res.data.attributes
                                } else {
                                    current.sduiSharedAttributes
                                }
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
                snackbarNotice = nextSnackbar(
                    if (enabled) {
                        "Đã bật tự động cập nhật"
                    } else {
                        "Đã tạm dừng tự động cập nhật"
                    }
                )
            )
        }
        val activeHomeId = (rawDevice ?: _uiState.value.device)?.homeId
        syncRealtimeSubscription(if (enabled) activeHomeId else null)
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
                        val resolvedKeys = resolveHistoryKeysForDevice(res.data)
                        if (!hadDeviceBefore &&
                            (resolvedKeys != lastHistoryKeys || _uiState.value.telemetryHistory?.series.isNullOrEmpty())
                        ) {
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

    fun consumeSnackbar(id: Long? = null) {
        _uiState.update { state ->
            if (id == null || state.snackbarNotice?.id == id) {
                state.copy(snackbarNotice = null)
            } else {
                state
            }
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarNotice = nextSnackbar(message)) }
    }

    private fun nextSnackbar(message: String): SnackbarNotice =
        SnackbarNotice(id = snackbarSeq.incrementAndGet(), message = message)

    // Simple Consumer Rename & Room Move Dialog (PATCH /smarthome/api/v1/devices/{deviceId})
    fun openRenameAndMoveDialog() {
        if (!_uiState.value.canControlSecurityAndManage) return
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
        if (_uiState.value.renameMoveDialog.isSubmitting) return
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
                        val previous = rawDevice ?: _uiState.value.device
                        val merged = if (previous != null && res.data.rawTelemetry.isEmpty() && previous.rawTelemetry.isNotEmpty()) {
                            res.data.copy(
                                connectionStatus = if (res.data.connectionStatus == vn.edu.hust.smarthome.domain.model.ConnectionStatus.UNKNOWN) {
                                    previous.connectionStatus
                                } else {
                                    res.data.connectionStatus
                                },
                                environmentTelemetry = res.data.environmentTelemetry ?: previous.environmentTelemetry,
                                securityTelemetry = res.data.securityTelemetry ?: previous.securityTelemetry,
                                rawTelemetry = previous.rawTelemetry,
                                lastTelemetryTs = res.data.lastTelemetryTs ?: previous.lastTelemetryTs,
                                lastSeenAt = res.data.lastSeenAt ?: previous.lastSeenAt,
                                isTelemetryStale = previous.isTelemetryStale
                            )
                        } else {
                            res.data
                        }
                        rawDevice = merged
                        _uiState.update {
                            it.copy(
                                device = deviceRepository.effectiveDevice(merged),
                                renameMoveDialog = RenameAndMoveDialogState(isOpen = false),
                                snackbarNotice = nextSnackbar("Đã cập nhật thông tin thiết bị.")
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
        if (!show && _uiState.value.isRotatingToken) return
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
                                snackbarNotice = nextSnackbar("Đã tạo mới mã kết nối cho thiết bị.")
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRotatingToken = false,
                                showRotateTokenConfirm = false,
                                snackbarNotice = nextSnackbar(res.error.userMessage)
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
        if (!show && _uiState.value.isDeletingDevice) return
        _uiState.update { it.copy(showDeleteDeviceConfirm = show) }
    }

    fun confirmDeleteDevice() {
        if (!_uiState.value.canControlSecurityAndManage || _uiState.value.isDeletingDevice) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingDevice = true) }
            try {
                when (val res = deviceRepository.deleteDevice(deviceId)) {
                    is NetworkResult.Success -> {
                        cancelBackgroundJobs()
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
                                snackbarNotice = nextSnackbar(res.error.userMessage)
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun cancelBackgroundJobs() {
        liveTickerJob?.cancel()
        stopRealtimeSubscription()
        loadJob?.cancel()
        historyJob?.cancel()
        attributesJob?.cancel()
        rpcSupportJob?.cancel()
        sduiAttributesJob?.cancel()
    }

    private fun collectManifestBindings(manifest: DeviceRpcManifest): List<String> =
        manifest.sections.flatMap { s ->
            s.components.flatMap { c ->
                listOfNotNull(c.binding, c.fallbackBinding) + c.fields.mapNotNull { it.binding }
            }
        }

    private fun shouldRefreshAttributeBindings(
        manifest: DeviceRpcManifest,
        componentId: String,
        method: String,
        reportedKeys: Set<String>
    ): Boolean {
        if (method == "setThresholds") return true
        val invokedComponent = manifest.sections.asSequence()
            .flatMap { it.components.asSequence() }
            .firstOrNull { it.id == componentId }
        val invokedBindings = if (invokedComponent != null) {
            listOfNotNull(invokedComponent.binding, invokedComponent.fallbackBinding) +
                invokedComponent.fields.mapNotNull { it.binding }
        } else {
            emptyList()
        }
        if (invokedBindings.any { it.startsWith("attributes.") }) return true
        if (reportedKeys.isNotEmpty()) {
            val attrKeys = collectManifestBindings(manifest)
                .filter { it.startsWith("attributes.") }
                .map { it.substringAfterLast('.') }
                .toSet()
            if (reportedKeys.any { it in attrKeys }) return true
        }
        return false
    }

    private fun mergeEnvironmentTelemetry(
        existing: EnvironmentTelemetry?,
        incoming: EnvironmentTelemetry?
    ): EnvironmentTelemetry? {
        if (incoming == null) return existing
        if (existing == null) return incoming
        return EnvironmentTelemetry(
            temperatureC = incoming.temperatureC ?: existing.temperatureC,
            humidityPct = incoming.humidityPct ?: existing.humidityPct,
            lightLux = incoming.lightLux ?: existing.lightLux,
            lightRaw = incoming.lightRaw ?: existing.lightRaw,
            lampOn = incoming.lampOn ?: existing.lampOn,
            fanOn = incoming.fanOn ?: existing.fanOn,
            mode = incoming.mode ?: existing.mode,
            sensorHealth = incoming.sensorHealth.takeIf { it != SensorHealth.UNKNOWN } ?: existing.sensorHealth,
            uptimeMs = incoming.uptimeMs ?: existing.uptimeMs
        )
    }

    private fun mergeSecurityTelemetry(
        existing: SecurityTelemetry?,
        incoming: SecurityTelemetry?
    ): SecurityTelemetry? {
        if (incoming == null) return existing
        if (existing == null) return incoming
        return SecurityTelemetry(
            securityMode = incoming.securityMode ?: existing.securityMode,
            motionDetected = incoming.motionDetected ?: existing.motionDetected,
            alarmOn = incoming.alarmOn ?: existing.alarmOn,
            servoAngle = incoming.servoAngle ?: existing.servoAngle,
            eventType = incoming.eventType ?: existing.eventType,
            triggerSource = incoming.triggerSource ?: existing.triggerSource,
            uptimeMs = incoming.uptimeMs ?: existing.uptimeMs
        )
    }

    private fun formatRpcRejectReason(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (trimmed.lowercase(Locale.ROOT)) {
            "busy" -> "Thiết bị đang bận, vui lòng thử lại"
            "invalid_mode" -> "Không thể thực hiện ở chế độ hiện tại"
            "invalid_param", "invalid_params" -> "Giá trị điều khiển không hợp lệ"
            "timeout" -> "Hết thời gian chờ phản hồi"
            "offline" -> "Thiết bị đang ngoại tuyến"
            "unauthorized", "forbidden", "permission_denied" -> "Bạn không có quyền thực hiện thao tác này"
            else -> trimmed
        }
    }

    override fun onCleared() {
        cancelBackgroundJobs()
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
                    k !in setOf("uptime_ms", "buffered") &&
                        (v.toDoubleOrNull() != null || v == "true" || v == "false")
                }
                .map { it.key }
            return (preferredNumeric + observedNumeric).distinct().joinToString(",")
        }
    }
}
