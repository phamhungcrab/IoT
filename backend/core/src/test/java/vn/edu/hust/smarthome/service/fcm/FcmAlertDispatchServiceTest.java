package vn.edu.hust.smarthome.service.fcm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.kafka.consumer.SecurityAlert;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.UserFcmTokenRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FcmAlertDispatchServiceTest {

    @Mock
    private FcmAlertCooldownService cooldownService;
    @Mock
    private UserFcmTokenRepository userFcmTokenRepository;
    @Mock
    private HomeRepository homeRepository;
    @Mock
    private FcmPushClient fcmPushClient;
    @Mock
    private FcmTokenService fcmTokenService;

    private SmarthomeProperties properties;
    private FcmAlertDispatchService dispatchService;

    @BeforeEach
    void setUp() {
        properties = new SmarthomeProperties();
        properties.getFcm().setTransientRetryBackoffMs(0L);
        dispatchService = new FcmAlertDispatchService(
                properties,
                cooldownService,
                userFcmTokenRepository,
                homeRepository,
                fcmPushClient,
                fcmTokenService
        );
    }

    @Test
    void dispatch_skipsSeverityNotEnabled() {
        properties.getFcm().setEnabledSeverities(EnumSet.of(AlertSeverity.CRITICAL, AlertSeverity.WARNING));
        SecurityAlert infoAlert = alert(null, AlertType.DEVICE_OFFLINE, AlertSeverity.INFO, "ACTIVE_UNACK", false, false, "Offline");

        dispatchService.dispatch(infoAlert);

        verifyNoInteractions(cooldownService, userFcmTokenRepository, fcmPushClient, fcmTokenService);
    }

    @Test
    void dispatch_skipsClearedAndAcknowledgedAlarmStatus() {
        SecurityAlert cleared = alert("uuid-1", AlertType.HIGH_TEMPERATURE, AlertSeverity.CRITICAL, "CLEARED_UNACK", true, false, "Cleared");
        SecurityAlert acked = alert("uuid-2", AlertType.HIGH_TEMPERATURE, AlertSeverity.CRITICAL, "ACTIVE_ACK", false, true, "Acked");

        dispatchService.dispatch(cleared);
        dispatchService.dispatch(acked);

        verifyNoInteractions(cooldownService, userFcmTokenRepository, fcmPushClient, fcmTokenService);
    }

    @Test
    void dispatch_skipsWhenWithinCooldownWindow() {
        SecurityAlert critical = alert(null, AlertType.INTRUSION_MOTION, AlertSeverity.CRITICAL, "ACTIVE_UNACK", false, false, "Motion");
        when(cooldownService.tryAcquire(1L, "dev-1", "INTRUSION_MOTION")).thenReturn(false);

        dispatchService.dispatch(critical);

        verifyNoInteractions(userFcmTokenRepository, fcmPushClient, fcmTokenService);
    }

    @Test
    void dispatch_formatsHighTemperatureTitleAndPropagatesUuidAlertId() {
        String uuid = "90a8e1cf-9bdb-4c1b-9e94-679ad67e43ce";
        SecurityAlert tempAlert = alert(uuid, AlertType.HIGH_TEMPERATURE, AlertSeverity.CRITICAL, "ACTIVE_UNACK", false, false,
                "Cảnh báo nhiệt độ cao bất thường: 20.9°C");

        when(cooldownService.tryAcquire(1L, "dev-1", "HIGH_TEMPERATURE")).thenReturn(true);
        when(userFcmTokenRepository.findActiveTokensByHomeId(1L)).thenReturn(List.of("tok-1"));
        when(homeRepository.findById(1L)).thenReturn(Optional.of(HomeEntity.builder().id(1L).name("Nhà Hà Nội").build()));
        when(fcmPushClient.sendMulticast(any(), anyList()))
                .thenReturn(new FcmBatchResult(1, List.of(), List.of(), List.of()));

        Locale previousLocale = LocaleContextHolder.getLocale();
        try {
            LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
            dispatchService.dispatch(tempAlert);

            LocaleContextHolder.setLocale(Locale.ENGLISH);
            dispatchService.dispatch(tempAlert);
        } finally {
            LocaleContextHolder.setLocale(previousLocale);
        }

        ArgumentCaptor<FcmAlertPayload> captor = ArgumentCaptor.forClass(FcmAlertPayload.class);
        verify(fcmPushClient, times(2)).sendMulticast(captor.capture(), anyList());

        FcmAlertPayload sentVi = captor.getAllValues().get(0);
        assertEquals(uuid, sentVi.alertId());
        assertEquals("HIGH_TEMPERATURE", sentVi.alertTypeCode());
        assertEquals("ACTIVE_UNACK", sentVi.status());
        assertEquals("Cảnh báo nhiệt độ cao · Nhà Hà Nội", sentVi.title());

        FcmAlertPayload sentEn = captor.getAllValues().get(1);
        assertEquals("High Temperature Alert · Nhà Hà Nội", sentEn.title());
    }

    @Test
    void dispatch_chunksMoreThan500TokensAndDeactivatesInvalidTokens() {
        SecurityAlert critical = alert(null, AlertType.INTRUSION_MOTION, AlertSeverity.CRITICAL, "ACTIVE_UNACK", false, false, "Motion");
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < 520; i++) {
            tokens.add("tok-" + i);
        }

        when(cooldownService.tryAcquire(1L, "dev-1", "INTRUSION_MOTION")).thenReturn(true);
        when(userFcmTokenRepository.findActiveTokensByHomeId(1L)).thenReturn(tokens);
        when(homeRepository.findById(1L)).thenReturn(Optional.of(HomeEntity.builder().id(1L).name("Nhà Hà Nội").build()));
        when(fcmPushClient.sendMulticast(any(FcmAlertPayload.class), anyList()))
                .thenAnswer(inv -> {
                    List<String> batch = inv.getArgument(1);
                    if (batch.size() == 500) {
                        return new FcmBatchResult(499, List.of("tok-0"), List.of(), List.of());
                    }
                    return new FcmBatchResult(19, List.of("tok-519"), List.of(), List.of());
                });

        dispatchService.dispatch(critical);

        ArgumentCaptor<List<String>> batchCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<FcmAlertPayload> payloadCaptor = ArgumentCaptor.forClass(FcmAlertPayload.class);
        verify(fcmPushClient, times(2)).sendMulticast(payloadCaptor.capture(), batchCaptor.capture());

        assertEquals(500, batchCaptor.getAllValues().get(0).size());
        assertEquals(20, batchCaptor.getAllValues().get(1).size());
        assertTrue(payloadCaptor.getValue().title().contains("Nhà Hà Nội"));
        assertTrue(payloadCaptor.getValue().body().contains("[Cảm biến cửa chính]"));

        ArgumentCaptor<Collection<String>> invalidCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fcmTokenService).deactivateInvalidTokens(invalidCaptor.capture());
        assertEquals(2, invalidCaptor.getValue().size());
        assertTrue(invalidCaptor.getValue().containsAll(List.of("tok-0", "tok-519")));
    }

    @Test
    void dispatch_retriesOnlyRetryableSubset() {
        SecurityAlert warning = alert(null, AlertType.ALARM_TRIGGERED, AlertSeverity.WARNING, "ACTIVE_UNACK", false, false, "Alarm");
        when(cooldownService.tryAcquire(1L, "dev-1", "ALARM_TRIGGERED")).thenReturn(true);
        when(userFcmTokenRepository.findActiveTokensByHomeId(1L)).thenReturn(List.of("ok-1", "retry-1", "dead-1"));
        when(homeRepository.findById(1L)).thenReturn(Optional.of(HomeEntity.builder().id(1L).name("Home 1").build()));

        when(fcmPushClient.sendMulticast(any(), anyList()))
                .thenReturn(new FcmBatchResult(1, List.of("dead-1"), List.of("retry-1"), List.of()))
                .thenReturn(new FcmBatchResult(1, List.of(), List.of(), List.of()));

        dispatchService.dispatch(warning);

        ArgumentCaptor<List<String>> batchCaptor = ArgumentCaptor.forClass(List.class);
        verify(fcmPushClient, times(2)).sendMulticast(any(), batchCaptor.capture());
        assertEquals(List.of("ok-1", "retry-1", "dead-1"), batchCaptor.getAllValues().get(0));
        assertEquals(List.of("retry-1"), batchCaptor.getAllValues().get(1));

        verify(fcmTokenService).deactivateInvalidTokens(any());
    }

    private static SecurityAlert alert(
            String alertId,
            AlertType type,
            AlertSeverity severity,
            String status,
            boolean cleared,
            boolean acknowledged,
            String message
    ) {
        return new SecurityAlert(
                alertId,
                1L,
                "dev-1",
                "Cảm biến cửa chính",
                type,
                type.name(),
                severity,
                status,
                cleared,
                acknowledged,
                message,
                Map.of(),
                Instant.now()
        );
    }
}
