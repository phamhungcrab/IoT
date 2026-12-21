package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DeviceRepository extends JpaRepository<DeviceEntity, String>, JpaSpecificationExecutor<DeviceEntity> {

    List<DeviceEntity> findByHomeIdOrderByIdAsc(Long homeId);

    long countByHomeId(Long homeId);

    Optional<DeviceEntity> findByTbDeviceId(String tbDeviceId);

    Optional<DeviceEntity> findByTbDeviceName(String tbDeviceName);

    List<DeviceEntity> findByRoomId(Long roomId);

    boolean existsByTbDeviceId(String tbDeviceId);

    boolean existsByTbDeviceName(String tbDeviceName);

    boolean existsByTbDeviceIdAndIdNot(String tbDeviceId, String id);

    boolean existsByTbDeviceNameAndIdNot(String tbDeviceName, String id);

    boolean existsBySerialNumber(String serialNumber);

    boolean existsByCertSerialNumber(String certSerialNumber);

    Optional<DeviceEntity> findBySerialNumber(String serialNumber);

    Optional<DeviceEntity> findByCertSerialNumber(String certSerialNumber);

    List<DeviceEntity> findByIssuerCertSerial(String issuerCertSerial);

    @Query("SELECT d.id FROM DeviceEntity d WHERE d.modelCode = :modelCode")
    List<String> findIdsByModelCode(@Param("modelCode") String modelCode);

    long countByRoomId(Long roomId);

    @Query("SELECT d.room.id, COUNT(d) FROM DeviceEntity d WHERE d.room.id IN :roomIds GROUP BY d.room.id")
    List<Object[]> countByRoomIdIn(@Param("roomIds") Collection<Long> roomIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DeviceEntity d SET d.room = null WHERE d.room.id = :roomId")
    int clearRoomByRoomId(@Param("roomId") Long roomId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE DeviceEntity d
               SET d.connectionStatus = :status,
                   d.lastSeenAt = :eventTs,
                   d.updatedAt = :updatedAt
             WHERE d.id = :deviceId
               AND (d.lastSeenAt IS NULL OR d.lastSeenAt <= :eventTs)
            """)
    int updateConnectionStateIfNewer(
            @Param("deviceId") String deviceId,
            @Param("status") ConnectionStatus status,
            @Param("eventTs") Instant eventTs,
            @Param("updatedAt") Instant updatedAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE DeviceEntity d
               SET d.lastSeenAt = :eventTs,
                   d.updatedAt = :updatedAt
             WHERE d.id = :deviceId
               AND (d.lastSeenAt IS NULL OR d.lastSeenAt < :eventTs)
            """)
    int updateLastSeenAtIfNewer(
            @Param("deviceId") String deviceId,
            @Param("eventTs") Instant eventTs,
            @Param("updatedAt") Instant updatedAt
    );
}
