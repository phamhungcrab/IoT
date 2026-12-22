package vn.edu.hust.smarthome.service.device;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.repository.DeviceRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceMetaCacheService {

    private static final long CACHE_TTL_MS = 60_000L;

    public record DeviceStreamMeta(
            String deviceId,
            Long homeId,
            Long roomId,
            String tbDeviceId,
            String tbDeviceName,
            String deviceName
    ) {
    }

    private record CacheEntry(DeviceStreamMeta meta, long expiresAtMs) {
        boolean isExpired(long nowMs) {
            return nowMs >= expiresAtMs;
        }
    }

    private final DeviceRepository deviceRepository;
    private final ConcurrentHashMap<String, CacheEntry> byTbDeviceId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CacheEntry> byTbDeviceName = new ConcurrentHashMap<>();

    @Transactional(readOnly = true)
    public Optional<DeviceStreamMeta> resolve(String tbDeviceId, String tbDeviceName) {
        long nowMs = Instant.now().toEpochMilli();

        if (tbDeviceId != null && !tbDeviceId.isBlank()) {
            CacheEntry cached = byTbDeviceId.get(tbDeviceId);
            if (cached != null && !cached.isExpired(nowMs)) {
                return Optional.of(cached.meta());
            }
            Optional<DeviceEntity> found = deviceRepository.findByTbDeviceId(tbDeviceId);
            if (found.isPresent()) {
                return Optional.of(cache(found.get(), nowMs));
            }
        }

        if (tbDeviceName != null && !tbDeviceName.isBlank()) {
            CacheEntry cached = byTbDeviceName.get(tbDeviceName);
            if (cached != null && !cached.isExpired(nowMs)) {
                return Optional.of(cached.meta());
            }
            Optional<DeviceEntity> found = deviceRepository.findByTbDeviceName(tbDeviceName);
            if (found.isPresent()) {
                return Optional.of(cache(found.get(), nowMs));
            }
        }

        return Optional.empty();
    }

    public void evict(String tbDeviceId) {
        if (tbDeviceId == null || tbDeviceId.isBlank()) {
            return;
        }
        CacheEntry removed = byTbDeviceId.remove(tbDeviceId);
        if (removed != null && removed.meta().tbDeviceName() != null) {
            byTbDeviceName.remove(removed.meta().tbDeviceName());
        }
    }

    private DeviceStreamMeta cache(DeviceEntity device, long nowMs) {
        DeviceStreamMeta meta = new DeviceStreamMeta(
                device.getId(),
                device.getHome().getId(),
                device.getRoom() != null ? device.getRoom().getId() : null,
                device.getTbDeviceId(),
                device.getTbDeviceName(),
                device.getName()
        );
        CacheEntry entry = new CacheEntry(meta, nowMs + CACHE_TTL_MS);
        byTbDeviceId.put(device.getTbDeviceId(), entry);
        if (device.getTbDeviceName() != null && !device.getTbDeviceName().isBlank()) {
            byTbDeviceName.put(device.getTbDeviceName(), entry);
        }
        return meta;
    }
}
