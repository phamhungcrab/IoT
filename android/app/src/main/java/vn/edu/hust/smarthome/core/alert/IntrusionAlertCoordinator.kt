package vn.edu.hust.smarthome.core.alert

import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.RpcCommandStatus
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.FcmPushSyncState
import vn.edu.hust.smarthome.domain.repository.FcmRepository
import vn.edu.hust.smarthome.domain.repository.RealtimeRepository

/**
 * App-wide intrusion & background FCM alert coordinator.
 *
 * - Keeps WebSocket subscription alive for `/topic/homes/{homeId}/alerts` across all screens.
 * - Registers/unregisters the device's FCM token with Backend (`FcmTokenController`) in sync
 *   with user opt-in settings (`settings.alertsEnabled`) so critical alerts arrive even when
 *   the app is minimized or swiped closed.
 * - Deduplicates simultaneous WebSocket + FCM events via [IntrusionAlertDetector].
 */
class IntrusionAlertCoordinator(
    private val authRepository: AuthRepository,
    private val realtimeRepository: RealtimeRepository,
    private val deviceRepository: DeviceRepository,
    private val fcmRepository: FcmRepository,
    private val activeOriginProvider: () -> String,
    private val prefsStore: IntrusionAlertPreferencesStore,
    private val sirenPlayer: IntrusionSirenPlayer,
    private val notificationHelper: IntrusionNotificationHelper,
    private val detector: IntrusionAlertDetector = IntrusionAlertDetector(),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val settings: StateFlow<IntrusionAlertSettings> = prefsStore.settings
    val fcmSyncState: StateFlow<FcmPushSyncState> = fcmRepository.syncState

    private val _activeAlarm = MutableStateFlow<ActiveIntrusionAlarm?>(null)
    val activeAlarm: StateFlow<ActiveIntrusionAlarm?> = _activeAlarm.asStateFlow()

    private val _isSilencingDevice = MutableStateFlow(false)
    val isSilencingDevice: StateFlow<Boolean> = _isSilencingDevice.asStateFlow()

    private val _silenceFeedback = MutableStateFlow<String?>(null)
    val silenceFeedback: StateFlow<String?> = _silenceFeedback.asStateFlow()

    private var observedHomeId: Long? = null
    private var homeSubscriptionJob: Job? = null

    init {
        notificationHelper.ensureChannelsCreated()
        observeSessionForHomeAndPush()
        observeAlertStream()
    }

    fun hasSystemNotificationPermission(): Boolean = notificationHelper.hasNotificationPermission()

    fun setAlertsEnabled(enabled: Boolean) {
        prefsStore.setAlertsEnabled(enabled)
        if (enabled) {
            syncFcmTokenWithBackend(force = true)
        } else {
            dismissAlarm()
            unregisterFcmTokenFromBackend()
        }
    }

    fun setSirenEnabled(enabled: Boolean) {
        prefsStore.setSirenEnabled(enabled)
        if (!enabled) {
            sirenPlayer.stop()
        }
    }

    fun setVibrateEnabled(enabled: Boolean) {
        prefsStore.setVibrateEnabled(enabled)
    }

    fun completeOptIn(enabled: Boolean) {
        prefsStore.completeOptIn(enabled)
        if (enabled) {
            syncFcmTokenWithBackend(force = true)
        } else {
            dismissAlarm()
            unregisterFcmTokenFromBackend()
        }
    }

    fun onFcmTokenRefreshed(newToken: String) {
        scope.launch {
            val session = authRepository.sessionState.value as? SessionState.Authenticated
            fcmRepository.handleTokenRefreshed(
                newToken = newToken,
                userId = session?.user?.id,
                activeOriginUrl = activeOriginProvider(),
                shouldRegisterWithBackend = session != null && settings.value.alertsEnabled
            )
        }
    }

    fun onFcmAlertReceived(incoming: FcmIncomingAlert) {
        if (incoming.isCleared) {
            val current = _activeAlarm.value
            if (current != null && !current.isSimulatedTest &&
                (incoming.event.deviceId == null || current.deviceId == incoming.event.deviceId)
            ) {
                dismissAlarm()
            } else {
                notificationHelper.cancelIntrusionNotification()
            }
            return
        }
        if (!settings.value.alertsEnabled) return
        handleIncomingAlertEvent(incoming.event)
    }

    fun dismissAlarm() {
        sirenPlayer.stop()
        notificationHelper.cancelIntrusionNotification()
        _activeAlarm.value = null
        _silenceFeedback.value = null
    }

    fun consumeSilenceFeedback() {
        _silenceFeedback.value = null
    }

    /**
     * Stops the phone siren and sends `silenceAlarm` RPC to the triggering security node
     * (only available to Home Admin / System Admin).
     */
    fun silenceDeviceAlarm() {
        val alarm = _activeAlarm.value ?: return
        val deviceId = alarm.deviceId?.takeIf { it.isNotBlank() } ?: return
        if (alarm.isSimulatedTest || _isSilencingDevice.value) return

        sirenPlayer.stop()
        notificationHelper.cancelIntrusionNotification()

        scope.launch {
            _isSilencingDevice.value = true
            try {
                when (val res = deviceRepository.sendRpcCommand(deviceId, "silenceAlarm", emptyMap(), null)) {
                    is NetworkResult.Success -> {
                        val msg = when (res.data.status) {
                            RpcCommandStatus.APPLIED -> "Đã tắt còi báo động trên thiết bị."
                            RpcCommandStatus.PENDING -> "Đã gửi lệnh tắt còi đến thiết bị."
                            RpcCommandStatus.REJECTED -> "Thiết bị từ chối lệnh tắt còi."
                            else -> "Đã gửi lệnh tắt còi đến thiết bị."
                        }
                        _activeAlarm.value = null
                        _silenceFeedback.value = msg
                    }
                    is NetworkResult.Error -> {
                        _silenceFeedback.value = res.error.userMessage
                    }
                }
            } finally {
                _isSilencingDevice.value = false
            }
        }
    }

    /**
     * Triggers a realistic local test alert so the user can verify notification permission,
     * alarm ringtone, vibration, and urgent dialog immediately on their phone.
     */
    fun triggerTestAlarm() {
        val currentHomeId = observedHomeId ?: 0L
        val testAlarm = ActiveIntrusionAlarm(
            alarmKey = "test-${System.currentTimeMillis()}",
            homeId = currentHomeId,
            deviceId = null,
            title = "Cảnh báo đột nhập!",
            message = "Mô phỏng: Phát hiện chuyển động bất thường khi nhà đang ở chế độ Vắng nhà.",
            triggeredAt = Instant.now().toString(),
            isSimulatedTest = true,
            canSilenceDevice = false
        )
        fireAlarmOutputs(testAlarm, forceShowEvenIfAlertsOff = true)
    }

    fun stopAllAndReset() {
        homeSubscriptionJob?.cancel()
        homeSubscriptionJob = null
        observedHomeId = null
        detector.reset()
        fcmRepository.resetSyncState()
        dismissAlarm()
    }

    private fun observeSessionForHomeAndPush() {
        scope.launch {
            authRepository.sessionState.collect { session ->
                when (session) {
                    is SessionState.Authenticated -> {
                        val targetHome = session.selectedHomeId ?: session.user.homes.firstOrNull()?.homeId
                        if (targetHome != observedHomeId) {
                            homeSubscriptionJob?.cancel()
                            homeSubscriptionJob = null
                            observedHomeId = targetHome
                            detector.reset()
                            if (targetHome != null) {
                                homeSubscriptionJob = scope.launch {
                                    realtimeRepository.observeHome(targetHome).collect {}
                                }
                            }
                        }
                        if (settings.value.alertsEnabled) {
                            syncFcmTokenWithBackend(force = false)
                        }
                    }
                    is SessionState.Unauthenticated -> {
                        stopAllAndReset()
                    }
                    is SessionState.Initializing -> Unit
                }
            }
        }
    }

    private fun observeAlertStream() {
        scope.launch {
            realtimeRepository.alertEvents.collect { event ->
                val activeHome = observedHomeId
                if (activeHome != null && event.homeId != activeHome) return@collect
                if (!settings.value.alertsEnabled) return@collect
                handleIncomingAlertEvent(event)
            }
        }
    }

    private fun handleIncomingAlertEvent(event: LiveSecurityAlertEvent) {
        val canSilence = canCurrentUserSilenceDevice(event.homeId)
        when (val outcome = detector.classifyAlertEvent(event, canSilence)) {
            is AlertEvaluationOutcome.UrgentAlarm -> fireAlarmOutputs(outcome.alarm)
            is AlertEvaluationOutcome.AdvisoryNotification -> {
                notificationHelper.showAdvisoryNotification(
                    title = outcome.title,
                    message = outcome.message,
                    deviceId = outcome.deviceId
                )
            }
            AlertEvaluationOutcome.Ignore -> Unit
        }
    }

    private fun syncFcmTokenWithBackend(force: Boolean) {
        val session = authRepository.sessionState.value as? SessionState.Authenticated ?: return
        scope.launch {
            fcmRepository.registerCurrentToken(
                userId = session.user.id,
                activeOriginUrl = activeOriginProvider(),
                force = force
            )
        }
    }

    private fun unregisterFcmTokenFromBackend() {
        if (authRepository.sessionState.value !is SessionState.Authenticated) {
            fcmRepository.resetSyncState()
            return
        }
        scope.launch {
            fcmRepository.unregisterCurrentToken()
        }
    }

    private fun fireAlarmOutputs(
        alarm: ActiveIntrusionAlarm,
        forceShowEvenIfAlertsOff: Boolean = false
    ) {
        val currentSettings = settings.value
        if (!forceShowEvenIfAlertsOff && !currentSettings.alertsEnabled) return

        _activeAlarm.value = alarm

        val shouldPlaySiren = currentSettings.sirenEnabled
        val shouldVibrate = currentSettings.vibrateEnabled
        if (shouldPlaySiren || shouldVibrate) {
            sirenPlayer.start(playSound = shouldPlaySiren, vibrate = shouldVibrate)
        }

        notificationHelper.showIntrusionNotification(
            alarm = alarm,
            inAppSirenActive = shouldPlaySiren
        )
    }

    private fun canCurrentUserSilenceDevice(homeId: Long): Boolean {
        val session = authRepository.sessionState.value as? SessionState.Authenticated ?: return false
        return session.user.canControlHomeownerSecurity(homeId)
    }
}
