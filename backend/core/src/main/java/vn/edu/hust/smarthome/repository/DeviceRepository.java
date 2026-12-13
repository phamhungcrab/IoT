package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import vn.edu.hust.smarthome.entity.DeviceEntity;

import java.util.List;
import java.util.Optional;

public interface DeviceRepository extends JpaRepository<DeviceEntity, String>, JpaSpecificationExecutor<DeviceEntity> {

    List<DeviceEntity> findByHomeIdOrderByIdAsc(Long homeId);

    Optional<DeviceEntity> findByTbDeviceId(String tbDeviceId);

    Optional<DeviceEntity> findByTbDeviceName(String tbDeviceName);

    List<DeviceEntity> findByRoomId(Long roomId);

    boolean existsByTbDeviceId(String tbDeviceId);

    boolean existsByTbDeviceName(String tbDeviceName);

    boolean existsByTbDeviceIdAndIdNot(String tbDeviceId, String id);

    boolean existsByTbDeviceNameAndIdNot(String tbDeviceName, String id);
}
